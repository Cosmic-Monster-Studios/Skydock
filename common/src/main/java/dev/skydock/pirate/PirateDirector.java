package dev.skydock.pirate;

import dev.skydock.Skydock;
import dev.skydock.block.SkydockSounds;
import dev.skydock.cargo.CargoPodBlockEntity;
import dev.skydock.cargo.CargoPodItem;
import dev.skydock.cargo.CargoProfile;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoService;
import dev.skydock.cargo.Contract;
import dev.skydock.cargo.PodEntity;
import dev.skydock.cargo.PodTag;
import dev.skydock.chart.Route;
import dev.skydock.data.ShipPattern;
import dev.skydock.data.ShipPatterns;
import dev.skydock.engine.FuelOils;
import dev.skydock.ship.Autopilot;
import dev.skydock.ship.NpcShips;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipDamage;
import dev.skydock.ship.ShipKind;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.ShipSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongFunction;

/**
 * Sends pirates after ships carrying Mate or higher cargo far from spawn: it rolls for each eligible ship every 20 seconds, tries the
 * spawn ahead of its target, and warns the crew when the pirate appears.
 */
public final class PirateDirector {
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
            GameRules.register("skydockPirates", GameRules.Category.MISC, GameRules.BooleanValue.create(true));

    /** Answers whether a harbour lies within {@code range} of {@code at}. Plan 15's harbours set it; until then there are none. */
    @FunctionalInterface public interface HarbourQuery { boolean within(ServerLevel level, Vec3 at, double range); }
    public static HarbourQuery harbourWithin = (l, at, r) -> false;

    /** No encounter starts this close to a harbour. */
    public static final double SAFE_HARBOUR = 512;
    /** Ticks between two rolls for one ship, and the ticks since its last encounter before another may start. */
    public static final int CHECK_TICKS = 400, COOLDOWN = 12_000;
    /** Pirates (pending, live and wrecked) a level holds at most. */
    public static final int MAX_PIRATES = 4;
    /** No encounter starts within this many blocks of the world spawn. */
    public static final double SPAWN_CLEARANCE = 1_000;
    /** The lowest cargo rank hunted: Mate. */
    public static final int MIN_RANK = 2;
    /** A pirate appears 180 to 220 blocks from its target, outside the 60° cone ahead, within 8 blocks of its height. */
    public static final double SPAWN_MIN = 180, SPAWN_MAX = 220, CONE = 30, SPAWN_RISE = 8;
    /** Seconds each spawn position is tried, and the positions tried before the spawn is given up. */
    public static final int TRY_SECONDS = 5, POSITIONS = 8;
    /** Blocks of loaded chunks kept round a spawn position while it is tried. */
    private static final int TICKET_MARGIN = 16;

    /** The quarters a pirate closes from, in {@code Navigation.POINTS} order. */
    static final String[] DIRECTIONS = {"message.skydock.pirate_dir_n", "message.skydock.pirate_dir_ne", "message.skydock.pirate_dir_e", "message.skydock.pirate_dir_se",
            "message.skydock.pirate_dir_s", "message.skydock.pirate_dir_sw", "message.skydock.pirate_dir_w", "message.skydock.pirate_dir_nw"};

    /** Every encounter, by encounter id. */
    static final Map<UUID, PirateEncounter> ENCOUNTERS = new LinkedHashMap<>();
    /** Target ship id to the game time its last encounter started or ended. */
    static final Map<UUID, Long> LAST = new HashMap<>();

    private PirateDirector() {}

    /** Loads the class, which registers {@link #RULE}. */
    public static void init() {}

    /** Everything that must hold before a ship is rolled for, cargo rank last because it is the dear one to find. */
    record Check(boolean active, boolean flying, boolean overworld, double spawnDistance, boolean nearHarbour, int cargoRank, boolean crewAboard,
                 long sinceLast, int pirates, boolean hunted, boolean peaceful, boolean collisionDamage, boolean rule) {}
    static boolean eligible(Check c) {
        return c.active() && c.flying() && c.overworld() && c.spawnDistance() >= SPAWN_CLEARANCE && !c.nearHarbour() && c.cargoRank() >= MIN_RANK
                && c.crewAboard() && c.sinceLast() >= COOLDOWN && c.pirates() < MAX_PIRATES && !c.hunted() && !c.peaceful() && c.collisionDamage() && c.rule();
    }
    /** The chance a roll sends a pirate: 1% a rank from Mate, at most 5%. */
    static double chance(int rank) { return rank < MIN_RANK ? 0 : Math.min(rank, 5) * .01; }
    /** The best rank among pods whose contract stands and which are neither delivered nor lost; 0 for none. */
    static int cargoRank(Collection<PodTag> pods, LongFunction<Contract> contracts) {
        int best = 0;
        for (PodTag pod : pods) {
            Contract contract = contracts.apply(pod.contract());
            if (contract == null || contract.delivered.contains(pod.index()) || contract.lost.contains(pod.index())) continue;
            best = Math.max(best, contract.rankLevel);
        }
        return best;
    }
    /** A spawn position: 180 to 220 blocks out, at a bearing outside the 60° cone ahead of {@code targetYaw}, within 8 blocks of its height. */
    static Vec3 spawnPoint(Vec3 target, double targetYaw, RandomSource random) {
        double distance = SPAWN_MIN + random.nextDouble() * (SPAWN_MAX - SPAWN_MIN);
        double bearing = Math.toRadians(targetYaw + CONE + random.nextDouble() * (360 - 2 * CONE));
        double dy = (random.nextDouble() * 2 - 1) * SPAWN_RISE;
        return new Vec3(target.x + Math.sin(bearing) * distance, target.y + dy, target.z - Math.cos(bearing) * distance);
    }
    /** Encounters of every phase in {@code dimension}. */
    static int pirates(Collection<PirateEncounter> encounters, ResourceKey<Level> dimension) {
        int n = 0;
        for (PirateEncounter e : encounters) if (e.dimension.equals(dimension)) n++;
        return n;
    }
    /** Whether a pending or live pirate already hunts {@code target}; a wreck hunts no one. */
    static boolean hunted(Collection<PirateEncounter> encounters, UUID target) {
        for (PirateEncounter e : encounters) if (e.target.equals(target) && e.phase != PirateEncounter.Phase.WRECK) return true;
        return false;
    }
    /** A pending spawn is dropped once its target is gone, moored or landed, or out of the overworld. */
    static boolean abandonsSpawn(boolean targetPresent, boolean flying, boolean overworld) { return !targetPresent || !flying || !overworld; }
    /** The lang key of the quarter {@code to} lies in, seen from {@code from}. */
    static String directionKey(Vec3 from, Vec3 to) {
        double bearing = Math.toDegrees(Math.atan2(to.x - from.x, -(to.z - from.z)));
        return DIRECTIONS[(int) Math.floorMod(Math.round(bearing / 45), 8L)];
    }
    /** A ship's pose point, the keel-level pivot its altitude hold compares with. */
    static Vec3 centre(Ship ship) { return new Vec3(ship.pose.x(), ship.pose.y(), ship.pose.z()); }

    /** Online players piloting, seated on, attached to or standing in the hull of {@code ship}. */
    public static List<ServerPlayer> crew(MinecraftServer server, Ship ship) {
        List<ServerPlayer> crew = new ArrayList<>();
        AABB hull = ship.hullWorldBounds().inflate(1);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.level().dimension().equals(ship.dimension)) continue;
            Ship attached = ShipManager.attachedShip(player);
            if (player.getUUID().equals(ship.pilot) || ship.seated.containsKey(player.getUUID()) || attached != null && attached.id.equals(ship.id)
                    || hull.contains(player.position())) crew.add(player);
        }
        return crew;
    }

    /**
     * The nearest player in {@code level} to {@code at}, never a spectator, so an operator watching neither keeps an encounter or wreck
     * from ending nor puts a pirate to flight; null when there is none.
     */
    static ServerPlayer nearestPlayer(ServerLevel level, Vec3 at) {
        ServerPlayer best = null; double bestSq = Double.POSITIVE_INFINITY;
        for (ServerPlayer player : level.players()) { if (player.isSpectator()) continue; double d = player.position().distanceToSqr(at); if (d < bestSq) { bestSq = d; best = player; } }
        return best;
    }

    public static void tick(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        long now = overworld.getGameTime();
        for (PirateEncounter e : List.copyOf(ENCOUNTERS.values())) {
            if (e.phase == PirateEncounter.Phase.PENDING || (now + Math.floorMod(e.id.hashCode(), 20)) % 20 != 0) continue;
            try { lifecycle(server, e, now); }
            catch (RuntimeException ex) { Skydock.LOGGER.error("Pirate encounter {} with ship {} failed; removing it", e.id, e.pirate, ex); endBroken(server, e, now); }
        }
        if (now % 20 == 0) for (PirateEncounter e : List.copyOf(ENCOUNTERS.values())) if (e.phase == PirateEncounter.Phase.PENDING) {
            try { pendingStep(server, e, now); }
            catch (RuntimeException ex) {
                // once the pirate is in the sky only the guarded ending removes it; dropping it as a spawn would leave it flying for ever
                if (failsAsSpawn(e)) { Skydock.LOGGER.error("Pirate spawn for ship {} failed; giving it up", e.target, ex); dropPending(server, e, now); }
                else { Skydock.LOGGER.error("Pirate encounter {} with ship {} failed as it began; removing it", e.id, e.pirate, ex); endBroken(server, e, now); }
            }
        }
        for (Ship ship : List.copyOf(ShipManager.ships(overworld))) {
            if (ship.kind != ShipKind.PLAYER || (now + Math.floorMod(ship.id.hashCode(), CHECK_TICKS)) % CHECK_TICKS != 0) continue;
            try { consider(server, overworld, ship, now); }
            catch (RuntimeException e) { Skydock.LOGGER.error("Could not roll for pirates on ship {}", ship.id, e); }
        }
    }

    /** Whether a pending step that threw is given up as a spawn: only while no ship is in the sky, else the encounter ends as a broken one. */
    static boolean failsAsSpawn(PirateEncounter e) { return e.phase == PirateEncounter.Phase.PENDING && e.pirate == null; }

    /**
     * One second of a live or wrecked encounter. One whose pirate ship is gone (removed some other way) is dropped, its stolen pods
     * settled. A live pirate is counted, and wrecked when crippled or after a minute with no engine; otherwise its end counters run (all but abandonment once its brain
     * has looked round), and it leaves when one runs out, or after three minutes of fleeing. A wreck takes its own step.
     */
    private static void lifecycle(MinecraftServer server, PirateEncounter e, long now) {
        ShipSavedData data = ShipSavedData.get(server);
        Ship pirate = e.pirate == null ? null : ShipManager.get(server, e.pirate);
        if (pirate == null) {
            if (e.pirate != null) NpcShips.settleAndTell(server, NpcShips.takeStolen(data, e.pirate));
            if (e.pirate != null) Wrecks.forget(e.pirate);
            ENCOUNTERS.remove(e.id);
            if (e.phase == PirateEncounter.Phase.LIVE) LAST.put(e.target, now);
            return;
        }
        if (e.phase == PirateEncounter.Phase.WRECK) { Wrecks.tick(server, e, pirate); return; }
        int count = cells(pirate);
        e.credit.lost(now, e.blocks - count);
        e.blocks = count;
        e.powerlessTicks = PirateBrain.count(pirate.engines == 0, e.powerlessTicks);
        if (PirateBrain.crippled(e.launchBlocks, count, pirate.lift, pirate.mass, pirate.engines) || PirateBrain.beatenPowerless(e.powerlessTicks)) {
            Wrecks.wreck(server, e, pirate);
            return;
        }
        Ship target = ShipManager.get(server, e.target);
        ServerLevel level = server.getLevel(pirate.dimension);
        Vec3 me = centre(pirate);
        ServerPlayer nearest = level == null ? null : nearestPlayer(level, me);
        double nearestDistance = nearest == null ? Double.POSITIVE_INFINITY : nearest.position().distanceTo(me);
        boolean crewAboard = target != null && !crew(server, target).isEmpty();
        // abandonment needs nothing from the brain, so it runs even before the brain's first look
        e.abandonedTicks = PirateBrain.count(PirateBrain.abandoned(crewAboard, nearestDistance), e.abandonedTicks);
        if (e.facts != null) {
            e.lostContactTicks = PirateBrain.count(PirateBrain.lostContact(e.facts), e.lostContactTicks);
            e.escapeTicks = PirateBrain.count(e.state == PirateBrain.State.FLEE && nearestDistance > PirateBrain.CONTACT_RANGE, e.escapeTicks);
            e.fleeTicks = PirateBrain.count(e.state == PirateBrain.State.FLEE, e.fleeTicks);
        }
        if (PirateBrain.ends(e.lostContactTicks, e.abandonedTicks, e.escapeTicks, e.fleeTicks)) depart(server, e, pirate, target, now);
    }
    /** A live pirate leaves: its stolen pods are lost to their contracts, its target's crew are told, and it and its encounter go. */
    private static void depart(MinecraftServer server, PirateEncounter e, Ship pirate, Ship target, long now) {
        List<dev.skydock.cargo.PodCargo> stolen = NpcShips.takeStolen(ShipSavedData.get(server), pirate.id);
        NpcShips.settleAndTell(server, stolen);
        if (target != null) for (ServerPlayer player : crew(server, target))
            ShipManager.tell(player, stolen.isEmpty() ? "message.skydock.pirate_broke_off" : "message.skydock.pirate_escaped", Component.translatable(pirate.name));
        if (!NpcShips.remove(server, pirate)) {
            Skydock.LOGGER.warn("Pirate ship {} could not be removed as its encounter ended", pirate.id);
            Autopilot.end(server, pirate, null);
        }
        LAST.put(e.target, now);
        ENCOUNTERS.remove(e.id);
    }
    /** An encounter whose step threw: its pods settle, its ship and wreck go, so it never holds a place in the cap for ever. */
    private static void endBroken(MinecraftServer server, PirateEncounter e, long now) {
        ENCOUNTERS.remove(e.id);
        try { releaseTickets(server, e); }
        catch (RuntimeException ex) { Skydock.LOGGER.error("Could not release the spawn tickets of pirate encounter {}", e.id, ex); }
        LAST.put(e.target, now);
        if (e.pirate == null) return;
        Wrecks.forget(e.pirate);
        try {
            NpcShips.settleAndTell(server, NpcShips.takeStolen(ShipSavedData.get(server), e.pirate));
            Ship pirate = ShipManager.get(server, e.pirate);
            if (pirate != null && !NpcShips.remove(server, pirate)) Autopilot.end(server, pirate, null);
        } catch (RuntimeException ex) { Skydock.LOGGER.error("Could not remove pirate ship {}", e.pirate, ex); }
    }

    /**
     * Records that {@code player}'s shot or ram broke {@code cells} cells of {@code pirate}, for the credit when it sinks; nothing for a
     * ship no live encounter flies.
     */
    public static void credit(MinecraftServer server, Ship pirate, UUID player, int cells) {
        if (cells <= 0 || player == null) return;
        long now = server.overworld().getGameTime();
        for (PirateEncounter e : ENCOUNTERS.values())
            if (e.phase == PirateEncounter.Phase.LIVE && pirate.id.equals(e.pirate)) { e.credit.hit(now, player, cells); return; }
    }

    /** Rolls for a pirate on {@code ship}, when it is eligible. */
    private static void consider(MinecraftServer server, ServerLevel level, Ship ship, long now) {
        Vec3 at = centre(ship);
        BlockPos spawn = level.getSharedSpawnPos();
        double spawnDistance = Math.hypot(at.x - (spawn.getX() + .5), at.z - (spawn.getZ() + .5));
        Long last = LAST.get(ship.id);
        boolean collision = level.getGameRules().getBoolean(ShipDamage.RULE), rule = level.getGameRules().getBoolean(RULE);
        boolean flying = !ship.moored && !ship.landed, active = ship.phase.equals("active"), overworld = ship.dimension.equals(Level.OVERWORLD);
        long sinceLast = last == null ? Long.MAX_VALUE : now - last;
        int pirates = pirates(ENCOUNTERS.values(), Level.OVERWORLD);
        boolean hunted = hunted(ENCOUNTERS.values(), ship.id), peaceful = level.getDifficulty() == Difficulty.PEACEFUL;
        // the cheap rules first, with the rank assumed to pass; the harbour and crew lookups only for a ship those leave in
        if (!eligible(new Check(active, flying, overworld, spawnDistance, false, MIN_RANK, true, sinceLast, pirates, hunted, peaceful, collision, rule))) return;
        boolean nearHarbour = harbourWithin.within(level, at, SAFE_HARBOUR);
        List<ServerPlayer> crew = crew(server, ship);
        if (!eligible(new Check(active, flying, overworld, spawnDistance, nearHarbour, MIN_RANK, !crew.isEmpty(), sinceLast, pirates, hunted, peaceful, collision, rule))) return;
        CargoSavedData cargo = CargoSavedData.get(server);
        int rank = cargoRank(pods(server, ship, crew), id -> { Map.Entry<UUID, Contract> held = cargo.findContract(id); return held == null ? null : held.getValue(); });
        if (!eligible(new Check(active, flying, overworld, spawnDistance, nearHarbour, rank, !crew.isEmpty(), sinceLast, pirates, hunted, peaceful, collision, rule))) return;
        RandomSource random = level.getRandom();
        if (random.nextDouble() >= chance(rank)) return;
        LAST.put(ship.id, now);
        pattern(PirateFleet.pick(rank, ship.tier, PirateDirector::tierOf, random)).ifPresent(pattern -> {
            PirateEncounter e = new PirateEncounter(UUID.randomUUID(), ship.id, Level.OVERWORLD, rank, pattern);
            ENCOUNTERS.put(e.id, e);
        });
    }
    static dev.skydock.data.DockTier tierOf(ResourceLocation id) { return ShipPatterns.get(id).map(ShipPattern::tier).orElse(null); }
    /** The pattern {@code picked} flies as in this pack (its steam twin without fuel oil), when it is loaded. */
    static Optional<ShipPattern> pattern(Optional<ResourceLocation> picked) {
        return picked.map(id -> PirateFleet.resolve(id, FuelOils.available(), original -> ShipPatterns.steamTwin(original).map(ShipPattern::id).orElse(null)))
                .flatMap(ShipPatterns::get);
    }
    /**
     * The crew whose carried pods count toward the hunt: only those {@code permitted} on the ship (its owner and team). A passenger with
     * a Mate pod in a pocket never brings pirates onto someone else's ship; the ship's own crew still cannot dodge by carrying cargo.
     */
    static <P> List<P> podCarriers(List<P> crew, java.util.function.Predicate<P> permitted) { return crew.stream().filter(permitted).toList(); }
    /** The pods aboard: in the hull's cargo pods and in the inventories of the crew permitted on it. */
    private static List<PodTag> pods(MinecraftServer server, Ship ship, List<ServerPlayer> crew) {
        List<PodTag> pods = new ArrayList<>();
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        // the pod cells cached on the hull, not a walk of every block
        if (yard != null && ship.yard != null) for (BlockPos cell : ship.podPositions())
            if (yard.getBlockEntity(ship.yard.offset(cell)) instanceof CargoPodBlockEntity pod && pod.cargo() != null) pods.add(pod.cargo().tag());
        for (ServerPlayer player : podCarriers(crew, p -> ShipManager.permitted(p, ship))) {
            Inventory inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) CargoPodItem.tag(inventory.getItem(i)).ifPresent(pods::add);
        }
        return pods;
    }

    /** One second of a pending spawn: dropped when its target is safe, else one try at its position. */
    private static void pendingStep(MinecraftServer server, PirateEncounter e, long now) {
        Ship target = ShipManager.get(server, e.target);
        boolean present = target != null && target.phase.equals("active");
        ServerLevel level = server.getLevel(e.dimension);
        if (abandonsSpawn(present, present && !target.moored && !target.landed, present && target.dimension.equals(Level.OVERWORLD)) || level == null || e.pattern == null) {
            dropPending(server, e, now);
            return;
        }
        Vec3 aim = centre(target);
        if (e.pending.at == null) {
            Vec3 at = spawnPoint(aim, target.pose.yaw(), level.getRandom());
            Ship probe = NpcShips.prototype(e.pattern, e.dimension, new ShipPose(at.x, at.y, at.z, PirateBrain.bearing(at, aim)));
            int y = Route.clampAltitude((int) Math.round(at.y), level.getMinBuildHeight(), level.getMaxBuildHeight(), (int) Math.ceil(probe.hullBounds().getYsize()));
            e.pending.at = new Vec3(at.x, y, at.z);
            probe.pose = new ShipPose(at.x, y, at.z, probe.pose.yaw()); probe.previousPose = probe.pose;
            AABB box = probe.hullWorldBounds().inflate(TICKET_MARGIN);
            for (int x = SectionPos.blockToSectionCoord(Mth.floor(box.minX)); x <= SectionPos.blockToSectionCoord(Mth.floor(box.maxX)); x++)
                for (int z = SectionPos.blockToSectionCoord(Mth.floor(box.minZ)); z <= SectionPos.blockToSectionCoord(Mth.floor(box.maxZ)); z++) {
                    ChunkPos chunk = new ChunkPos(x, z);
                    NpcShips.addTicket(server, e.dimension, chunk, e.id); e.pending.ticket(chunk);
                }
        }
        Vec3 at = e.pending.at;
        Ship pirate = NpcShips.spawn(server, level, e.pattern, new ShipPose(at.x, at.y, at.z, PirateBrain.bearing(at, aim)));
        // known at once, so a failure from here on removes the ship with the encounter
        if (pirate != null) e.pirate = pirate.id;
        PirateEncounter.Pending.Step step = e.pending.step(pirate != null);
        if (step != PirateEncounter.Pending.Step.RETRY) releaseTickets(server, e);
        switch (step) {
            case DROP -> dropPending(server, e, now);
            case SPAWNED -> spawned(server, e, target, pirate);
            default -> {}
        }
    }
    private static void releaseTickets(MinecraftServer server, PirateEncounter e) {
        for (ChunkPos chunk : e.pending.release()) NpcShips.removeTicket(server, e.dimension, chunk, e.id);
    }
    /** Gives a pending spawn up: its tickets go, the target's cooldown starts, and an operator who called it is told. */
    private static void dropPending(MinecraftServer server, PirateEncounter e, long now) {
        releaseTickets(server, e);
        ENCOUNTERS.remove(e.id);
        LAST.put(e.target, now);
        ServerPlayer caller = e.requestedBy == null ? null : server.getPlayerList().getPlayer(e.requestedBy);
        if (caller != null) ShipManager.tell(caller, "message.skydock.pirate_spawn_failed");
    }
    /** The pirate is in the sky: its brain takes the helm and the target's crew hear the klaxon. */
    private static void spawned(MinecraftServer server, PirateEncounter e, Ship target, Ship pirate) {
        e.pirate = pirate.id;
        e.launchBlocks = e.blocks = cells(pirate);
        e.phase = PirateEncounter.Phase.LIVE;
        Autopilot.engage(server, pirate, new PirateBrain(e));
        CargoSavedData cargo = CargoSavedData.get(server);
        String direction = directionKey(centre(target), centre(pirate));
        for (ServerPlayer player : crew(server, target)) {
            // a warning that fails costs that player the klaxon, never the encounter
            try {
                player.playNotifySound(SkydockSounds.PIRATE_KLAXON.get(), SoundSource.HOSTILE, 1, 1);
                ShipManager.tell(player, "message.skydock.pirate_sighted", Component.translatable(pirate.name), Component.translatable(direction));
                CargoProfile profile = cargo.peek(player.getUUID());
                profile.pirateEncounters++;
                cargo.keep(player.getUUID(), profile); cargo.setDirty();
                CargoService.sync(player);
            } catch (RuntimeException ex) { Skydock.LOGGER.error("Could not warn {} of pirate ship {}", player.getGameProfile().getName(), pirate.id, ex); }
        }
    }
    /** The hull's non-air cells. */
    public static int cells(Ship ship) {
        int n = 0;
        for (BlockState state : ship.blocks.values()) if (!state.isAir()) n++;
        return n;
    }

    /**
     * A pirate's shot hunting {@code hunted} landed at {@code point}: each crew member of that ship within {@link PirateBrain#KNOCK_RANGE}
     * who holds a contract pod, on a hull with no pod of its own, has one pod knocked out of their hands. It drifts off from where they
     * stand with the ship's motion and a lift, for a net or a quick hand to catch.
     */
    public static void shotLanded(ServerLevel world, UUID hunted, Vec3 point) {
        MinecraftServer server = world.getServer();
        Ship ship = ShipManager.get(server, hunted);
        if (ship == null || !ship.dimension.equals(world.dimension())) return;
        int hullPods = -1;
        for (ServerPlayer player : crew(server, ship)) {
            double distance = player.getBoundingBox().distanceToSqr(point);
            if (distance > PirateBrain.KNOCK_RANGE * PirateBrain.KNOCK_RANGE) continue;
            Inventory inventory = player.getInventory();
            int slot = -1;
            for (int i = 0; i < inventory.getContainerSize() && slot < 0; i++) if (CargoPodItem.tag(inventory.getItem(i)).isPresent()) slot = i;
            if (hullPods < 0) hullPods = PirateBrain.podCells(ship).size();
            if (!PirateBrain.knocksPod(Math.sqrt(distance), slot >= 0, hullPods)) continue;
            ItemStack stack = inventory.removeItem(slot, 1);
            Knock knock = knock(ship, player.position());
            CargoPodItem.cargo(stack).ifPresent(cargo -> PodEntity.throwOut(world, cargo, knock.position(), knock.velocity(), knock.ejectedFrom()));
        }
    }
    /** How a knocked pod leaves a crew member: from where they stand, with the ship's motion and a lift. */
    record Knock(Vec3 position, Vec3 velocity, UUID ejectedFrom) {}
    /**
     * The knock for a crew member of {@code hunted} standing at {@code at}. It counts as ejected by the hunted ship, so that ship's own
     * nets leave it alone for the ejection grace, as for a pod thrown out in a crash, rather than catching it straight back.
     */
    static Knock knock(Ship hunted, Vec3 at) { return new Knock(at, hunted.velocity.add(0, .4, 0), hunted.id); }

    /** The cargo rank an operator's spawn of a {@code tier} pirate stands for: Scout 2 to Dreadnought 5. */
    static int operatorRank(dev.skydock.data.DockTier tier) { return tier.ordinal() + 2; }
    /** Whether the level already holds all its pirates, or {@code target} is already hunted. */
    static boolean busy(Collection<PirateEncounter> encounters, ResourceKey<Level> dimension, UUID target) {
        return pirates(encounters, dimension) >= MAX_PIRATES || hunted(encounters, target);
    }
    /** The name a pirate from {@code pattern} flies under: its original's for a steam twin, as {@link NpcShips#prototype} names it. */
    static Component pirateName(ShipPattern pattern) { return Component.translatable("pattern.skydock." + pattern.unlockId().getPath() + ".name"); }

    /**
     * Calls a {@code tier} pirate on the flying Overworld ship {@code player} is aboard. The roll and the other rules are skipped; the
     * caps (four a world, one a ship) are not.
     */
    public static void spawnFor(ServerPlayer player, dev.skydock.data.DockTier tier) {
        MinecraftServer server = player.server;
        Ship target = shipAboard(server, player);
        if (target == null || target.kind != ShipKind.PLAYER || !target.phase.equals("active") || target.moored || target.landed || !target.dimension.equals(Level.OVERWORLD)) {
            ShipManager.tell(player, "message.skydock.pirate_spawn_board"); return;
        }
        if (busy(ENCOUNTERS.values(), Level.OVERWORLD, target.id)) { ShipManager.tell(player, "message.skydock.pirate_spawn_busy"); return; }
        Optional<ShipPattern> pattern = pattern(PirateFleet.firstOfTier(tier, PirateDirector::tierOf));
        if (pattern.isEmpty()) { ShipManager.tell(player, "message.skydock.pirate_spawn_unknown"); return; }
        PirateEncounter e = new PirateEncounter(UUID.randomUUID(), target.id, Level.OVERWORLD, operatorRank(tier), pattern.get());
        e.requestedBy = player.getUUID();
        ENCOUNTERS.put(e.id, e);
        LAST.put(target.id, server.overworld().getGameTime());
        ShipManager.tell(player, "message.skydock.pirate_spawning", pirateName(pattern.get()));
    }
    /** The ship {@code player} is attached to, pilots or sits on. */
    private static Ship shipAboard(MinecraftServer server, ServerPlayer player) {
        Ship attached = ShipManager.attachedShip(player);
        if (attached != null) return attached;
        for (Ship ship : dev.skydock.ship.ShipSavedData.get(server).ships.values())
            if (player.getUUID().equals(ship.pilot) || ship.seated.containsKey(player.getUUID())) return ship;
        return null;
    }

    /**
     * Removes every pirate, live and wrecked: their stolen pods are settled as an escape settles them, their ships removed, pending
     * spawns dropped with their tickets, and every wreck forgotten. Cooldowns stay. Returns the ships removed.
     */
    public static int clear(MinecraftServer server) {
        dev.skydock.ship.ShipSavedData data = dev.skydock.ship.ShipSavedData.get(server);
        for (UUID id : List.copyOf(data.npcLive.keySet())) NpcShips.settleAndTell(server, NpcShips.takeStolen(data, id));
        int removed = 0;
        for (Ship ship : List.copyOf(data.ships.values())) if (ship.kind != ShipKind.PLAYER && NpcShips.remove(server, ship)) removed++;
        for (PirateEncounter e : ENCOUNTERS.values()) if (e.phase == PirateEncounter.Phase.PENDING) releaseTickets(server, e);
        ENCOUNTERS.clear();
        Wrecks.clear();
        return removed;
    }

    /** Forgets every encounter, every cooldown and every wreck. It never touches {@code server}, which may be null. */
    public static void stop(MinecraftServer server) {
        ENCOUNTERS.clear();
        LAST.clear();
        Wrecks.clear();
    }
}
