package dev.skydock.ship;

import dev.skydock.Skydock;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import dev.skydock.data.CollisionRules;
import dev.skydock.data.MassTable;
import dev.skydock.part.ArmourPlateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Collision damage. A ship stopped by an impact above the safe speed spends the impact's energy (half its mass times the excess speed
 * squared) crumpling its hull inward from where it struck, and a ship moving above that speed hurts creatures in its path. Terrain is
 * broken only while {@link #TERRAIN_RULE} is on, and then only soft blocks; crew aboard are never struck by their own ship. Tuning
 * comes from the mass rules' {@code collision} and {@code weapons} objects. A weapon's strike spends its damage on hull cells the same
 * way, without touching the ship's flight. Nothing here runs or is stored between hits: a block either breaks or is left whole.
 */
public final class ShipDamage {
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
            GameRules.register("skydockCollisionDamage", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
    /** A player's ship crashing at speed breaks the soft terrain blocks in its way; off by default. */
    public static final GameRules.Key<GameRules.BooleanValue> TERRAIN_RULE =
            GameRules.register("skydockTerrainDamage", GameRules.Category.MISC, GameRules.BooleanValue.create(false));
    /** The least a breakable cell costs, so leaves and other blocks without hardness still take something to break. */
    public static final double MIN_TOUGHNESS = .25;
    /** How many times its hardness an armour block costs a crash. */
    public static final double ARMOUR_TOUGHNESS = 4;
    public static final ResourceKey<DamageType> STRUCK = ResourceKey.create(Registries.DAMAGE_TYPE, Skydock.id("ship_collision"));
    /** Two ships stopping into each other in one tick must not be damaged twice. */
    private static final Map<Set<UUID>, Long> RECENT_PAIRS = new HashMap<>();
    /**
     * Ships a cannon struck this tick. Their cells and revision change at once, but the full hull refresh (mass, lift, fuel) and the
     * sync to players run once per ship in the next {@link ShipManager#tick}, before its physics, however many shots landed.
     */
    private static final Set<Ship> STRUCK_THIS_TICK = new LinkedHashSet<>();
    private ShipDamage() {}

    /** Loads the class during mod setup so the gamerule exists before any world does. */
    public static void init() {}
    static void clear() { RECENT_PAIRS.clear(); STRUCK_THIS_TICK.clear(); }
    /** Marks {@code ship} for the batched refresh. */
    static void struckThisTick(Ship ship) { STRUCK_THIS_TICK.add(ship); }
    /** The ships struck since the last call, each once, in the order they were first struck; the set is emptied. */
    static List<Ship> drainStruck() {
        if (STRUCK_THIS_TICK.isEmpty()) return List.of();
        List<Ship> out = List.copyOf(STRUCK_THIS_TICK); STRUCK_THIS_TICK.clear();
        return out;
    }

    /** The energy of an impact, in joules: half the mass (kilograms) times the square of the speed over the safe limit (blocks/second). */
    static double energy(double mass, double excessSpeed) {
        return excessSpeed > 0 && mass > 0 ? .5 * mass * excessSpeed * excessSpeed : 0;
    }
    /**
     * The energy each hull takes when two ships meet at {@code excessSpeed} over the safe closing speed: half of what the pair loses,
     * which goes by their reduced mass, so a scout ramming a dreadnought and the dreadnought ramming the scout do the same harm to both.
     */
    static double ramEnergy(double massA, double massB, double excessSpeed) {
        return massA > 0 && massB > 0 ? .5 * energy(massA / (massA + massB) * massB, excessSpeed) : 0;
    }
    /** The toughness points an impact of {@code energy} joules can break. */
    static double points(CollisionRules rules, double energy) { return energy / rules.energyPerToughness(); }
    /** What a cell costs to break, in toughness points: its hardness, never under {@link #MIN_TOUGHNESS}; an unbreakable block has no price. */
    static double toughness(double hardness, boolean armour) {
        return hardness < 0 ? Double.POSITIVE_INFINITY : Math.max(MIN_TOUGHNESS, hardness) * (armour ? ARMOUR_TOUGHNESS : 1);
    }
    /** Harder terrain needs a faster impact to plough; unbreakable blocks (negative hardness) never break. Hull cells answer to energy alone. */
    static boolean breaks(CollisionRules rules, double excessSpeed, float hardness) {
        return hardness >= 0 && excessSpeed > 0 && excessSpeed >= hardness * rules.speedPerHardness();
    }

    /**
     * The cells an impact breaks, in order. The crush starts at the {@code contacts} and works inward: a step against {@code direction}
     * (the ship-local line of travel) is taken before a step sideways, and that before a step back toward the obstacle, so one touching
     * cell opens into a dent that is widest at the skin and deepest behind the contact. Each broken cell spends its {@code cost} from
     * {@code points}. A negative cost is a cell that never breaks and shields nothing (the helm); a cell the points left cannot pay for
     * stays whole and shields what is behind it. At most {@code maxBlocks} cells break, and at most eight times that many are looked at.
     */
    static List<BlockPos> crumple(Map<BlockPos, BlockState> blocks, List<BlockPos> contacts, Vec3 direction, double points, int maxBlocks,
                                  ToDoubleFunction<BlockState> cost) {
        List<BlockPos> broken = new ArrayList<>();
        if (!(points > 0) || maxBlocks <= 0) return broken;
        Vec3 line = direction.lengthSqr() < 1e-12 ? Vec3.ZERO : direction.normalize();
        record Step(BlockPos cell, double depth) {}
        PriorityQueue<Step> open = new PriorityQueue<>(Comparator.comparingDouble(Step::depth)
                .thenComparingDouble(step -> step.cell.getX() * line.x + step.cell.getY() * line.y + step.cell.getZ() * line.z)
                .thenComparingInt(step -> step.cell.getY()).thenComparingInt(step -> step.cell.getX()).thenComparingInt(step -> step.cell.getZ()));
        for (BlockPos contact : contacts) open.add(new Step(contact.immutable(), 0));
        Set<BlockPos> seen = new HashSet<>();
        int looks = maxBlocks * 8 + contacts.size();
        while (!open.isEmpty() && broken.size() < maxBlocks && looks-- > 0) {
            Step step = open.poll();
            if (!seen.add(step.cell)) continue;
            BlockState state = blocks.get(step.cell);
            if (state == null || state.isAir()) continue;
            double price = cost.applyAsDouble(state);
            if (price >= 0) {
                if (price > points) continue;
                points -= price;
                broken.add(step.cell);
            }
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                BlockPos next = step.cell.relative(side);
                if (seen.contains(next) || !blocks.containsKey(next)) continue;
                // 1 for a step straight inward, 2 sideways, 3 back toward the obstacle.
                open.add(new Step(next, step.depth + 2 + side.getStepX() * line.x + side.getStepY() * line.y + side.getStepZ() * line.z));
            }
        }
        return broken;
    }

    /** The horizontal reach of the hull's corners from the pivot: the lever arm a turn strikes with. */
    public static double hullRadius(Ship ship) {
        AABB hull = ship.hullBounds();
        return Math.hypot(Math.max(Math.abs(hull.minX), Math.abs(hull.maxX)), Math.max(Math.abs(hull.minZ), Math.abs(hull.maxZ)));
    }
    /** Blocks per second an impact is judged by: the speed plus the turn (degrees/tick) at {@code radius}, the same for every contact. */
    public static double impactSpeed(Vec3 velocity, double turn, double radius) {
        return (velocity.length() + turnArc(turn, radius)) * 20;
    }
    /** Blocks a point {@code radius} from the pivot sweeps in one tick of a {@code turn} degrees/tick turn. */
    public static double turnArc(double turn, double radius) {
        return Math.abs(Math.toRadians(turn)) * radius;
    }
    /** {@code pose} is the pose the ship could not move into; {@code velocity} and {@code turn} are what it carried into the hit. */
    static void impact(MinecraftServer server, ServerLevel world, Ship ship, ShipPose pose, Vec3 velocity, double turn, List<Ship> neighbors) {
        impact(server, world, ship, pose, velocity, turn, neighbors, 0);
    }
    /** As above, for an impact that already spent {@code ploughed} toughness points breaking terrain (see {@link #plough}). */
    static void impact(MinecraftServer server, ServerLevel world, Ship ship, ShipPose pose, Vec3 velocity, double turn, List<Ship> neighbors, double ploughed) {
        if (!world.getGameRules().getBoolean(RULE)) return;
        CollisionRules rules = MassTable.collision();
        AABB hull = ship.hullBounds();
        double radius = hullRadius(ship), speed = impactSpeed(velocity, turn, radius);
        if (speed <= rules.minSpeed()) return;
        Set<Ship> struck = new LinkedHashSet<>();
        boolean[] terrain = {false};
        List<BlockPos> contacts = contacts(world, ship, pose, breakableNeighbours(ship, neighbors, dev.skydock.race.Races::rivals), struck, terrain);
        if (contacts.isEmpty()) return;
        long now = world.getGameTime();
        struck.removeIf(other -> {
            Long last = RECENT_PAIRS.put(Set.of(ship.id, other.id), now);
            return last != null && now - last < 10;
        });
        RECENT_PAIRS.values().removeIf(tick -> now - tick > 200);
        Vec3 center = pose.toWorld(hull.getCenter());
        world.playSound(null, center.x, center.y, center.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS,
                (float) Math.min(2, .4 + (speed - rules.minSpeed()) * .15), .7f + world.random.nextFloat() * .2f);
        boolean[] ejected = {false};
        // Terrain takes none of the blow, so the hull takes it all; two hulls share what their meeting loses.
        double excess = terrain[0] ? speed - rules.minSpeed() : 0;
        double own = terrain[0] ? Math.max(0, points(rules, energy(ship.mass, excess)) - ploughed) : 0;
        Map<Ship, Double> rams = new LinkedHashMap<>();
        for (Ship other : struck) {
            double closing = impactSpeed(velocity.subtract(other.velocity), turn, radius) - rules.minSpeed();
            double share = points(rules, ramEnergy(ship.mass, other.mass, closing));
            rams.put(other, share);
            if (!terrain[0]) own += share;
        }
        int broken = damageHull(server, world, ship, pose, contacts, own, velocity, rules, ejected);
        if (damagesOthers(rules, ship)) for (Ship other : struck) {
            ShipManager.wake(server, other);
            int rammed = damageHull(server, world, other, other.pose, cellsTouching(other, ship, pose), rams.get(other), velocity.reverse(), rules, ejected);
            // A crew that rams a pirate earns credit for what it broke, as a cannon crew does.
            if (rammed > 0 && ship.kind == ShipKind.PLAYER && ship.pilot != null && other.kind != ShipKind.PLAYER)
                dev.skydock.pirate.PirateDirector.credit(server, other, ship.pilot, rammed);
        }
        // An ejected pod's cell must stop colliding on clients now, not at the next periodic hull sync.
        if (ejected[0]) dev.skydock.network.ShipNetwork.syncPlayers(server);
        ServerPlayer flyer = ShipPhysics.flyerOnline(server, ship);
        if (flyer != null && broken > 0)
            flyer.displayClientMessage(broken == 1 ? Component.translatable("message.skydock.hull_breached_one") : Component.translatable("message.skydock.hull_breached", broken), true);
    }
    /** Whether {@code ship}'s impact breaks the ships it strikes: never a sinking wreck's, so one landing on a bystander's ship leaves it whole. */
    static boolean damagesOthers(CollisionRules rules, Ship ship) { return rules.damageOtherShips() && !ship.wrecked; }
    /** The neighbours a collision can break: not the ship's race rivals, so two ships mid-run cannot ram each other apart. */
    static List<Ship> breakableNeighbours(Ship ship, List<Ship> neighbors, java.util.function.BiPredicate<Ship, Ship> rivals) {
        return neighbors.stream().filter(other -> !rivals.test(ship, other)).toList();
    }
    /** The hull cells touching terrain or another ship at {@code pose}, in surface order; the ships touched are added to {@code struck}. */
    static List<BlockPos> contacts(ServerLevel world, Ship ship, ShipPose pose, List<Ship> neighbors, Set<Ship> struck) {
        return contacts(world, ship, pose, neighbors, struck, new boolean[1]);
    }
    /** As above; {@code terrain[0]} is set when any of the cells touches terrain rather than a ship. */
    static List<BlockPos> contacts(ServerLevel world, Ship ship, ShipPose pose, List<Ship> neighbors, Set<Ship> struck, boolean[] terrain) {
        ShipPose.Transform transform = pose.transform();
        List<BlockPos> contacts = new ArrayList<>();
        // The same broad rejection as flight collision: one clear query rules out every surface touching terrain.
        boolean nearTerrain = ShipPhysics.mayTouchTerrain(world, ship, transform);
        for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
            AABB box = transform.toWorld(surface.box()).deflate(1e-5);
            boolean hit = nearTerrain && world.getBlockCollisions(null, box).iterator().hasNext();
            if (hit) terrain[0] = true;
            for (Ship other : neighbors) if (other.hullWorldBounds().intersects(box) && !ShipCollision.hullShapes(other, other.pose, box).isEmpty()) {
                hit = true;
                struck.add(other);
            }
            if (hit && !contacts.contains(surface.cell())) contacts.add(surface.cell());
        }
        return contacts;
    }

    /** Cells of {@code target} (at its current pose) that the striking ship's collision boxes overlap at {@code pose}. */
    private static List<BlockPos> cellsTouching(Ship target, Ship striker, ShipPose pose) {
        ShipPose.Transform transform = target.transform();
        List<BlockPos> cells = new ArrayList<>();
        for (Ship.Surface surface : target.surfaceCollisionBoxes()) {
            AABB box = transform.toWorld(surface.box()).deflate(1e-5);
            if (!cells.contains(surface.cell()) && !ShipCollision.hullShapes(striker, pose, box).isEmpty()) cells.add(surface.cell());
        }
        return cells;
    }

    private static int damageHull(MinecraftServer server, ServerLevel world, Ship ship, ShipPose pose, List<BlockPos> contacts,
                                  double points, Vec3 direction, CollisionRules rules, boolean[] ejected) {
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (!(points > 0) || yard == null || contacts.isEmpty()) return 0;
        // The helm stays, so a damaged ship can always be flown home; an NPC hull's loot chest stays, so a hard landing keeps the loot.
        List<BlockPos> cells = crumple(ship.blocks, contacts, ShipPose.rotate(direction, -pose.yaw()), points, rules.maxBlocks(),
                crashCost(spared(ship.kind), state -> state.is(SkydockBlocks.ARMOUR)));
        for (BlockPos cell : cells) breakCell(server, world, yard, ship, pose, cell, ship.state(cell), direction, drops(ship), ejected);
        if (!cells.isEmpty()) ShipManager.refresh(server, ship);
        return cells.size();
    }
    /**
     * What each cell costs a crash: nothing can buy a spared cell (-1, passed over) or an unbreakable one (it shields what is behind
     * it); every other cell costs its {@link #toughness}. The impact's energy alone decides what breaks, so a slow heavy hull grinds
     * through iron that a fast light one shatters, and both pay the same price for it.
     */
    static ToDoubleFunction<BlockState> crashCost(Predicate<BlockState> spared, Predicate<BlockState> armour) {
        return state -> spared.test(state) ? -1 : toughness(state.getBlock().defaultDestroyTime(), armour.test(state));
    }

    /** Whether a crash at {@code excessSpeed} breaks a terrain block: only one soft enough for the rules and the speed, and never one that holds anything. */
    static boolean ploughable(CollisionRules rules, double excessSpeed, float hardness, boolean blockEntity) {
        return !blockEntity && hardness <= rules.terrainHardness() && breaks(rules, excessSpeed, hardness);
    }
    /**
     * A crash's first claim on its energy, while {@link #TERRAIN_RULE} is on: the soft terrain blocks a player's hull touches at
     * {@code pose}, the pose it could not move into, are broken without drops, each for its toughness. Blocks with a block entity,
     * Skydock's own blocks, fluids and anything harder than the rules allow are left. Returns the toughness points spent, 0 for none.
     */
    static double plough(ServerLevel world, Ship ship, ShipPose pose, Vec3 velocity, double turn) {
        if (ship.kind != ShipKind.PLAYER || ship.wrecked) return 0;
        if (!world.getGameRules().getBoolean(RULE) || !world.getGameRules().getBoolean(TERRAIN_RULE)) return 0;
        CollisionRules rules = MassTable.collision();
        double excess = impactSpeed(velocity, turn, hullRadius(ship)) - rules.minSpeed();
        double points = points(rules, energy(ship.mass, excess)), spent = 0;
        if (!(points > 0) || rules.terrainBlocks() == 0) return 0;
        ShipPose.Transform transform = pose.transform();
        Set<BlockPos> seen = new HashSet<>();
        int broken = 0;
        for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
            AABB box = transform.toWorld(surface.box()).deflate(1e-5);
            for (BlockPos at : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
                BlockState state = world.getBlockState(at);
                if (state.isAir() || !seen.add(at.immutable())) continue;
                var shape = state.getCollisionShape(world, at);
                if (shape.isEmpty() || !shape.bounds().move(at).intersects(box)) continue;
                float hardness = state.getBlock().defaultDestroyTime();
                if (!ploughable(rules, excess, hardness, state.hasBlockEntity()) || "skydock".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace())) continue;
                double price = toughness(hardness, false);
                if (price > points - spent) continue;
                world.destroyBlock(at, false);
                spent += price;
                if (++broken >= rules.terrainBlocks()) return spent;
            }
        }
        return spent;
    }
    /**
     * The velocity a ship keeps after ploughing through terrain that cost {@code spent} toughness points: the energy left over the safe
     * speed sets the speed left over it, so a heavy ship barely slows in leaves and a light one nearly stops.
     */
    static Vec3 ploughed(Ship ship, Vec3 velocity, double turn, double spent) {
        CollisionRules rules = MassTable.collision();
        double speed = impactSpeed(velocity, turn, hullRadius(ship));
        return velocity.scale(ploughScale(speed, rules.minSpeed(), spent, points(rules, energy(ship.mass, speed - rules.minSpeed()))));
    }
    static double ploughScale(double speed, double minSpeed, double spent, double total) {
        if (!(speed > minSpeed) || !(total > 0)) return 1;
        double left = Math.sqrt(Math.max(0, 1 - spent / total));
        return (minSpeed + (speed - minSpeed) * left) / speed;
    }

    /**
     * Breaks one hull cell, the same way for a crash and a cannon strike: a pod is thrown clear under its balloon instead, and a
     * broken envelope sets off the pop chain. Engines are broken apart as by any other break.
     */
    private static void breakCell(MinecraftServer server, ServerLevel world, ServerLevel yard, Ship ship, ShipPose pose, BlockPos cell,
                                  BlockState state, Vec3 direction, boolean drops, boolean[] ejected) {
        if (state.is(SkydockBlocks.CARGO_POD.get())) { dev.skydock.cargo.PodEntity.eject(world, yard, ship, pose, cell, direction); ejected[0] = true; return; }
        boolean envelope = state.is(SkydockBlocks.ENVELOPES);
        shatter(world, yard, ship, pose, cell, state, drops);
        if (envelope) dev.skydock.part.EnvelopePops.trigger(server, world, ship, cell);
    }

    /**
     * The cells no strike or crash breaks: the helm, and on an NPC hull its chest, the loot chest (every NPC hull has exactly one), so
     * the loot is never shot or crashed away before the crews who sank it can open it.
     */
    static Predicate<BlockState> spared(ShipKind kind) { return spared(kind, s -> s.is(SkydockBlocks.HELM.get())); }
    static Predicate<BlockState> spared(ShipKind kind, Predicate<BlockState> helm) {
        return kind == ShipKind.PLAYER ? helm : helm.or(s -> s.is(net.minecraft.world.level.block.Blocks.CHEST));
    }

    /**
     * How hard a shot strikes a ship: {@code damage} toughness points spent on at most {@code maxCells} cells within {@code radius} of
     * the hit, and {@code dents} dents in an armour plate.
     */
    public record StrikeRules(double damage, int maxCells, double radius, int dents, boolean drops, boolean ignoreGamerule) {}

    /** Whether a broken cell of {@code ship} drops its block and contents: a player's hull does, an NPC hull never, so pirates cannot be farmed for blocks. */
    static boolean drops(Ship ship) { return ship.kind == ShipKind.PLAYER; }
    /** The strike rules for a deck cannon's shot at {@code ship}. */
    public static StrikeRules strikeRules(Ship ship) { return strikeRules(ship, dev.skydock.data.WeaponRules.DEFAULT); }
    /** The strike rules for a {@code weapon}'s shot at {@code ship}: a pirate hull drops nothing and is struck whatever the collision gamerule says. */
    public static StrikeRules strikeRules(Ship ship, dev.skydock.data.WeaponRules weapon) {
        boolean pirate = ship.kind == ShipKind.PIRATE;
        return new StrikeRules(weapon.damage(), weapon.maxCells(), weapon.radius(), weapon.armourDents(), !pirate, pirate);
    }

    /**
     * The cells one shot takes, in order: within {@code radius} of {@code hit}, nearest first, then deeper along {@code direction}
     * (ship-local), then by y, x and z. Each cell taken spends its {@link #toughness} from {@code damage}. A cell {@code absorbs}
     * accepts ends the list (armour takes the shot); a negative hardness is skipped without shielding anything; a cell the damage left
     * cannot pay for ends the list without being taken, so a weak shot leaves a hard block whole.
     */
    static List<BlockPos> strikeCells(Map<BlockPos, BlockState> blocks, BlockPos hit, Vec3 direction, double radius, int budget, double damage,
                                      ToDoubleFunction<BlockState> hardness, Predicate<BlockState> absorbs) {
        List<BlockPos> result = new ArrayList<>();
        if (budget <= 0) return result;
        int reach = (int) Math.floor(radius);
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos c : BlockPos.betweenClosed(hit.offset(-reach, -reach, -reach), hit.offset(reach, reach, reach))) {
            BlockState s = blocks.get(c);
            if (s != null && !s.isAir() && c.distSqr(hit) <= radius * radius) candidates.add(c.immutable());
        }
        candidates.sort(Comparator.<BlockPos>comparingDouble(c -> c.distSqr(hit))
                .thenComparingDouble(c -> -((c.getX() - hit.getX()) * direction.x + (c.getY() - hit.getY()) * direction.y + (c.getZ() - hit.getZ()) * direction.z))
                .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        for (BlockPos c : candidates) {
            BlockState s = blocks.get(c);
            if (absorbs.test(s)) { result.add(c); break; }
            double h = hardness.applyAsDouble(s);
            if (h < 0) continue;
            double price = toughness(h, false);
            if (price > damage) break;
            damage -= price;
            result.add(c);
            if (result.size() == budget) break;
        }
        return result;
    }

    /**
     * How hard a cell is to a shot: the helm is -1, skipped without shielding anything; any other unbreakable block (bedrock, a
     * barrier, a datapack's) is the hardest there is, so the walk stops there; everything else is its destroy time.
     */
    static double strikeHardness(BlockState state, Predicate<BlockState> helm) {
        if (helm.test(state)) return -1;
        float destroyTime = state.getBlock().defaultDestroyTime();
        return destroyTime < 0 ? Float.MAX_VALUE : destroyTime;
    }

    /** An armour block that takes a shot as a dent; a datapack's armour without dents is struck by its hardness. */
    private static boolean dentable(BlockState state) { return state.is(SkydockBlocks.ARMOUR) && state.hasProperty(ArmourPlateBlock.DENTS); }

    /**
     * A shot striking {@code cell} of {@code ship}, travelling along {@code direction} (world space). Breaks, ejects or dents
     * the cells {@link #strikeCells} picks and returns how many; the ship's flight is left as it is.
     */
    public static int strike(MinecraftServer server, ServerLevel world, Ship ship, BlockPos cell, Vec3 direction, StrikeRules rules) {
        // A ship moving between berth and shipyard, or whose shipyard is lost, is never broken or woken.
        if (!ShipEdits.editable(ship)) return 0;
        if (!rules.ignoreGamerule() && !world.getGameRules().getBoolean(RULE)) return 0;
        ShipManager.wake(server, ship);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (yard == null) return 0;
        ShipPose pose = ship.pose;
        List<BlockPos> cells = strikeCells(ship.blocks, cell, ShipPose.rotate(direction, -pose.yaw()), rules.radius(), rules.maxCells(), rules.damage(),
                s -> strikeHardness(s, spared(ship.kind)), ShipDamage::dentable);
        int struck = 0;
        boolean[] ejected = {false};
        boolean cellsChanged = false;
        for (BlockPos c : cells) {
            BlockState state = ship.state(c);
            if (dentable(state)) {
                if (rules.dents() <= 0) continue;
                int dents = state.getValue(ArmourPlateBlock.DENTS);
                for (int i = 0; i < rules.dents() && dents >= 0; i++) dents = ArmourPlateBlock.afterHit(dents);
                if (dents >= 0) {
                    if (ShipEdits.setStateLater(server, ship, c, state.setValue(ArmourPlateBlock.DENTS, dents))) {
                        Vec3 at = ship.blockToWorld(Vec3.atCenterOf(c));
                        world.playSound(null, at.x, at.y, at.z, SkydockSounds.ARMOUR_DENT.get(), SoundSource.BLOCKS, 1f, .9f + world.random.nextFloat() * .2f);
                        struck++;
                    }
                    continue;
                }
            }
            breakCell(server, world, yard, ship, pose, c, state, direction, rules.drops(), ejected);
            // The hull takes the broken cell at once, so a second shot this tick never strikes (or drops) it again.
            BlockState now = yard.getBlockState(ship.yard.offset(c));
            if (ship.blocks.containsKey(c) && !now.equals(ship.blocks.get(c))) { ship.blocks.put(c, now); cellsChanged = true; }
            struck++;
        }
        if (cellsChanged) ship.revision++;
        if (struck > 0) struckThisTick(ship);
        return struck;
    }

    /**
     * Breaks one hull block the vanilla way in the shipyard, so loot, container contents and popped attachments
     * behave as usual, then carries the dropped items out to where the block was in the world. Without {@code drops} the block
     * and its contents are simply gone, with the same particles and cues.
     */
    private static void shatter(ServerLevel world, ServerLevel yard, Ship ship, ShipPose pose, BlockPos cell, BlockState state, boolean drops) {
        BlockPos at = ship.yard.offset(cell);
        Vec3 center = pose.toWorld(Vec3.atCenterOf(cell).subtract(ship.center()));
        // A burst duct hisses where it stood.
        if (state.is(SkydockBlocks.DUCTS)) ShipCues.ductLeak(world, center);
        if (drops) yard.destroyBlock(at, true);
        else {
            // Nothing drops: the block entity goes first so its contents are not spilled, then the cell is cleared.
            yard.removeBlockEntity(at);
            yard.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), dev.skydock.cargo.PodLoading.FLAGS);
        }
        for (ItemEntity item : yard.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.5))) {
            ItemEntity moved = new ItemEntity(world, center.x, center.y, center.z, item.getItem().copy());
            moved.setDefaultPickUpDelay();
            world.addFreshEntity(moved);
            item.discard();
        }
        world.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, BlockPos.containing(center), Block.getId(state));
    }

    /** The least and most a hull's mass scales the harm it does a creature it runs down. */
    static final double MIN_RAM_SCALE = .5, MAX_RAM_SCALE = 4;
    /**
     * The health a creature loses to a hull of {@code mass} kilograms moving {@code excessSpeed} over the safe speed: the rules' damage
     * per speed, scaled by the square root of the mass over the rules' reference mass, so a dreadnought hits harder than a skiff
     * at the same speed without one-shotting everything it brushes.
     */
    static double creatureDamage(CollisionRules rules, double mass, double excessSpeed) {
        if (!(excessSpeed > 0) || !(mass > 0)) return 0;
        double scale = Math.max(MIN_RAM_SCALE, Math.min(MAX_RAM_SCALE, Math.sqrt(mass / rules.entityMass())));
        return excessSpeed * rules.entityDamagePerSpeed() * scale;
    }

    /** Creatures caught by a moving hull are hurt by its speed and mass (see {@link #creatureDamage}) and thrown clear. */
    static void ram(ServerLevel world, Ship ship) {
        CollisionRules rules = MassTable.collision();
        double excess = ship.velocity.length() * 20 - rules.minSpeed();
        if (excess <= 0 || rules.entityDamagePerSpeed() <= 0 || !world.getGameRules().getBoolean(RULE)) return;
        Holder<DamageType> type = world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(STRUCK).orElse(null);
        if (type == null) return;
        ServerPlayer pilot = ShipManager.pilotOnline(world.getServer(), ship);
        for (LivingEntity entity : world.getEntitiesOfClass(LivingEntity.class, ship.hullWorldBounds(), e -> e.isAlive() && !e.isSpectator())) {
            // Crew standing, seated or at the helm move with the hull and are never struck by it.
            if (((ShipAttachmentAccess) entity).skydock$attachment().is(ship.id) || entity.getUUID().equals(ship.pilot) || ship.seated.containsKey(entity.getUUID())) continue;
            if (ShipCollision.shapes(ship, ship.pose, entity.getBoundingBox().inflate(.05)).isEmpty()) continue;
            if (entity.hurt(new DamageSource(type, pilot), (float) creatureDamage(rules, ship.mass, excess))) {
                Vec3 push = ship.velocity.scale(1.5).add(0, .35, 0);
                entity.push(push.x, push.y, push.z);
                entity.hurtMarked = true;
            }
        }
    }
}
