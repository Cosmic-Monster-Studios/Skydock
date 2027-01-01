package dev.skydock.ship;

import dev.skydock.Skydock;
import dev.skydock.block.*;
import dev.skydock.data.*;
import dev.skydock.engine.Burner;
import dev.skydock.engine.DuctBlock;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.FuelStores;
import dev.skydock.network.ShipNetwork;
import dev.skydock.part.BrassConduitBlock;
import dev.skydock.part.FuelBunkerBlockEntity;
import dev.skydock.part.SmokestackBlock;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.stream.DoubleStream;

public final class ShipManager {
    public static final ResourceKey<Level> SHIPYARD = ResourceKey.create(Registries.DIMENSION, Skydock.id("shipyard"));
    private static final TicketType<UUID> TICKET = TicketType.create("skydock_ship", UUID::compareTo, 300);
    private static final Map<MinecraftServer, ShipSavedData> SERVERS = new IdentityHashMap<>();
    private static final Map<UUID, Set<ChunkPos>> WORLD_TICKETS = new HashMap<>();
    public record Boarding(UUID ship, Vec3 localFeet) {}
    private static final Map<UUID, Boarding> BOARDING = new HashMap<>();
    private static final Set<UUID> JOINED = new HashSet<>();
    /** Active ships per level. Entity collision asks for these on every move, so the list is kept until the fleet changes. */
    private static final Map<Level, List<Ship>> ACTIVE = new IdentityHashMap<>();
    private static final Map<GlobalPos, Long> LAST_TRANSFER = new HashMap<>();
    /** The game tick each player was last told why the telegraph refused, so a spun wheel answers once a second. */
    private static final Map<UUID, Long> LAST_REFUSAL = new HashMap<>();
    /** The game tick of each player's last glide key press the server acted on. */
    private static final Map<UUID, Long> LAST_GLIDE_PRESS = new HashMap<>();
    public static Collection<Ship> ships(Level level) {
        if (level.isClientSide) return ClientShipAccess.ships(level);
        ShipSavedData data = SERVERS.get(level.getServer());
        if (data == null) return List.of();
        return ACTIVE.computeIfAbsent(level, key -> data.ships.values().stream().filter(s -> s.phase.equals("active") && s.dimension.equals(key.dimension())).toList());
    }
    /** Call whenever a ship is added, removed, or changes phase. */
    public static void fleetChanged() { ACTIVE.clear(); }
    /** The ship's pilot if they are online, else null. */
    public static net.minecraft.server.level.ServerPlayer pilotOnline(MinecraftServer server, Ship ship) {
        return ship.pilot == null ? null : server.getPlayerList().getPlayer(ship.pilot);
    }
    public static Ship get(MinecraftServer server, UUID id) { return ShipSavedData.get(server).ships.get(id); }
    /** The ship whose shipyard region holds {@code yardPos}, in any phase, or null when no ship owns that region. */
    public static Ship byYard(MinecraftServer server, BlockPos yardPos) { return byYard(ShipSavedData.get(server).ships.values(), yardPos); }
    static Ship byYard(Collection<Ship> ships, BlockPos yardPos) {
        BlockPos origin = ShipSavedData.yardOf(ShipSavedData.regionOf(yardPos));
        for (Ship ship : ships) if (origin.equals(ship.yard)) return ship;
        return null;
    }
    public static boolean berthReserved(Level level, BlockPos dock) {
        if (level.isClientSide || level.getServer() == null) return false;
        return ShipSavedData.get(level.getServer()).reserves(level.dimension(), dock, null);
    }
    /** Whether an unfinished transfer targets {@code dock} or overlaps its berth, so no new ship may be built or launched there. */
    public static boolean transferPending(Level level, DockBlockEntity dock) {
        if (level.isClientSide || level.getServer() == null) return false;
        return ShipSavedData.get(level.getServer()).transferHolds(level.dimension(), dock.getBlockPos(), dock.frame().envelope());
    }
    public static void start(MinecraftServer server) {
        ShipSavedData data = ShipSavedData.get(server); SERVERS.put(server, data); fleetChanged();
        for (Ship ship : List.copyOf(data.ships.values())) {
            if (ship.phase.equals("active") || ship.kind != ShipKind.PLAYER) continue;
            if (ship.transferHeld) { logHeld(ship); continue; }
            try { retry(server, ship); }
            catch (Exception e) { Skydock.LOGGER.error("Ship {} transfer remains in its recovery journal", ship.id, e); failed(server, ship); }
        }
    }
    private static void logHeld(Ship ship) {
        String dock = ship.transferDock == null ? "(unknown)" : ship.transferDock.toShortString(), dimension = ship.transferDimension == null ? "(unknown)" : ship.transferDimension.location().toString();
        if (ship.transferQuarantined) Skydock.LOGGER.error("Ship {} was quarantined in the middle of its {} phase and has loaded again; it is not replayed automatically. Its berth at {} in {} stays guarded and reserved until an operator checks it and runs /skydock resume-transfer {}", ship.id, ship.phase, dock, dimension, ship.id);
        else Skydock.LOGGER.error("Ship {} {} phase was held after {} failed retries in a row and is not replayed automatically. Its berth at {} in {} stays guarded and reserved until an operator fixes the cause logged with those failures and runs /skydock resume-transfer {}", ship.id, ship.phase, GIVE_UP, dock, dimension, ship.id);
    }
    /** How often, in server ticks, a paused transfer is tried again. */
    static final int RESUME_TICKS = 200;
    /** Failed retries in a row after which a transfer is held for an operator, about five minutes at {@link #RESUME_TICKS}, so a failure that repeats cannot loop forever. */
    static final int GIVE_UP = 30;
    /** Counts a failed retry of {@code ship}'s transfer; the {@link #GIVE_UP}th in a row holds it, and starts the count again for its release. Returns whether this one held it. */
    static boolean failedRetry(Ship ship) {
        if (++ship.transferFailures < GIVE_UP) return false;
        ship.transferHeld = true; ship.transferFailures = 0; return true;
    }
    /** Counts a failed retry, and once that holds the transfer, saves the hold and tells the log and every online operator. */
    private static void failed(MinecraftServer server, Ship ship) {
        if (!failedRetry(ship)) return;
        ShipSavedData.get(server).setDirty(); logHeld(ship);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.hasPermissions(2)) tell(player, "message.skydock.transfer_held", ship.id.toString(), GIVE_UP);
    }
    /**
     * Retries every paused transfer: the journal is written first (a pause may have come before it reached disk), then the phase is
     * replayed. Each failure is logged and tried again {@link #RESUME_TICKS} later; a finished one updates its dock's status.
     */
    private static void resume(MinecraftServer server, ShipSavedData data) {
        boolean finished = false;
        for (Ship ship : List.copyOf(data.ships.values())) {
            if (ship.phase.equals("active") || ship.transferHeld || ship.kind != ShipKind.PLAYER) continue;
            try { retry(server, ship); }
            catch (Exception e) { Skydock.LOGGER.error("Ship {} transfer is still paused; retrying in {} ticks", ship.id, RESUME_TICKS, e); failed(server, ship); continue; }
            finished = true; Skydock.LOGGER.info("Ship {} paused transfer resumed and finished", ship.id);
        }
        if (finished) ShipNetwork.resync(server);
    }
    /**
     * Replays an unfinished transfer: re-reads what it moves from the live world, writes the journal (a pause may have come before it
     * reached disk), then completes the phase and updates the dock's status. Throws while the transfer is still paused.
     */
    private static void retry(MinecraftServer server, Ship ship) {
        boolean launching = ship.phase.equals("launching"); ResourceKey<Level> where = ship.transferDimension; BlockPos dock = ship.transferDock;
        ShipTransfer.resnapshot(server, ship); ShipTransfer.flush(server); ShipTransfer.complete(server, ship);
        ServerLevel level = where == null ? null : server.getLevel(where);
        if (level != null && dock != null && level.getBlockEntity(dock) instanceof DockBlockEntity entity) {
            if (launching) entity.clearHullMarker("status.skydock.launched"); else entity.markManualHull(ship.blocks.size());
        }
    }
    /** Releases a held transfer (see {@link Ship#transferHeld}) and replays it now: true when it finished, false when it paused again and will retry on its own, up to {@link #GIVE_UP} times. */
    public static boolean releaseHeld(MinecraftServer server, Ship ship) {
        ship.transferHeld = false; ship.transferFailures = 0; ShipSavedData.get(server).setDirty();
        try { retry(server, ship); }
        catch (Exception e) { Skydock.LOGGER.error("Ship {} released transfer is paused; retrying in {} ticks", ship.id, RESUME_TICKS, e); closeMenus(server, ship); failed(server, ship); return false; }
        ShipNetwork.resync(server); return true;
    }
    /** Whether {@code pos} is in the berth of a transfer that has not finished, quarantined records included; like an assembly's cells, no one may break, place or use it until the transfer resumes. */
    public static boolean transferProtects(ServerLevel level, BlockPos pos) {
        ShipSavedData data = SERVERS.get(level.getServer());
        return data != null && data.transferProtects(level.dimension(), pos);
    }
    /**
     * Closes every open menu backed by a container in either copy of a paused transfer's hull, every screen open aboard it, and other
     * mods' screens by its berth. New menus there are refused while it is paused, but one opened before would stay valid, and whatever
     * it took would come back when the retry pastes the hull.
     */
    static void closeMenus(MinecraftServer server, Ship ship) {
        ShipInteractions.closeAboard(server, ship.id);
        Set<Container> held = Collections.newSetFromMap(new IdentityHashMap<>());
        ServerLevel yard = server.getLevel(SHIPYARD), berth = ship.transferDimension == null ? null : server.getLevel(ship.transferDimension);
        if (berth != null && ship.transferOrigin != null) closeBerth(berth, ShipTransfer.berthBox(ship.transferOrigin, DockFrame.rotation(ship.transferFacing), ship.tier));
        for (BlockPos p : ship.blocks.keySet()) {
            if (yard != null) heldContainer(yard, ship.yard.offset(p), held);
            if (berth != null && ship.transferOrigin != null) heldContainer(berth, DockFrame.toWorld(ship.transferOrigin, DockFrame.rotation(ship.transferFacing), p), held);
        }
        if (held.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.containerMenu != player.inventoryMenu && backedBy(player.containerMenu.slots.stream().map(slot -> slot.container).toList(), held)) player.closeContainer();
    }
    /**
     * Closes other mods' screens of players within 16 blocks of {@code berth}. Such a screen does not say which block it shows, so any
     * near enough may show one of the hull's; the dock's own stays, and a chest's is known by its container.
     */
    private static void closeBerth(ServerLevel level, AABB berth) {
        AABB near = berth.inflate(16);
        for (ServerPlayer player : List.copyOf(level.players()))
            if (player.containerMenu != player.inventoryMenu && near.contains(player.position()) && anotherMods(player.containerMenu)) player.closeContainer();
    }
    /** Whether {@code menu} is another mod's. One that names no type, as a horse's does, is not. */
    static boolean anotherMods(AbstractContainerMenu menu) {
        try { ResourceLocation type = BuiltInRegistries.MENU.getKey(menu.getType()); return type != null && Skydock.anotherMods(type); }
        catch (UnsupportedOperationException untyped) { return false; }
    }
    private static void heldContainer(ServerLevel level, BlockPos at, Set<Container> held) {
        if (level.isLoaded(at) && level.getBlockEntity(at) instanceof Container container) held.add(container);
    }
    /** Whether any of a menu's slot containers is one of {@code held}, or a double chest with a half among them. */
    static boolean backedBy(Collection<Container> slots, Set<Container> held) {
        for (Container container : slots)
            if (held.contains(container) || container instanceof CompoundContainer both && held.stream().anyMatch(both::contains)) return true;
        return false;
    }
    public static void stop(MinecraftServer server) { SERVERS.remove(server); WORLD_TICKETS.clear(); BOARDING.clear(); JOINED.clear(); LAST_TRANSFER.clear(); LAST_REFUSAL.clear(); LAST_GLIDE_PRESS.clear(); fleetChanged(); ShipDamage.clear(); dev.skydock.part.EnvelopePops.clear(); ShipInteractions.clear(); Ramps.clear(); }
    /** Launch and redock each flush the journal and chunks to disk, so one berth cannot be cycled every tick. */
    private static boolean settling(ServerPlayer player, BlockPos pos) {
        Long last = LAST_TRANSFER.get(GlobalPos.of(player.level().dimension(), pos));
        if (last != null && player.level().getGameTime() - last < 100) { tell(player, "message.skydock.berth_settling"); return true; }
        return false;
    }
    private static void transferred(ServerPlayer player, BlockPos pos) { LAST_TRANSFER.put(GlobalPos.of(player.level().dimension(), pos.immutable()), player.level().getGameTime()); }
    public static Boarding boarding(Player player) { return BOARDING.get(player.getUUID()); }
    public static void prepareBoarding(ServerPlayer player) {
        if (!JOINED.add(player.getUUID()) || !player.isAlive() || player.isSpectator()) return;
        // A newly joined client may not have received the hull before vanilla starts gravity.
        for (Ship ship : ships(player.level())) {
            AABB feet = player.getBoundingBox().inflate(.05, 1, .05);
            for (var shape : ShipCollision.shapes(ship, ship.pose, feet)) {
                AABB surface = shape.bounds();
                if (Math.abs(surface.maxY - player.getY()) > .6 || surface.maxY > player.getY() + .3) continue;
                Vec3 at = new Vec3(player.getX(), surface.maxY, player.getZ());
                BOARDING.put(player.getUUID(), new Boarding(ship.id, ship.worldToBlock(at)));
                wake(player.getServer(), ship);
                return;
            }
        }
    }
    public static void completeBoarding(ServerPlayer player, UUID id) {
        Boarding boarding = BOARDING.get(player.getUUID());
        if (boarding == null || !boarding.ship.equals(id)) return;
        Ship ship = get(player.getServer(), id);
        BOARDING.remove(player.getUUID());
        if (ship == null || !ship.dimension.equals(player.level().dimension())) return;
        Vec3 feet = ship.blockToWorld(boarding.localFeet);
        player.connection.teleport(feet.x, feet.y, feet.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO); player.setOnGround(true); player.fallDistance = 0;
        attachment(player).attach(ship.id);
    }

    private static ShipAttachment attachment(Entity entity) {
        return ((ShipAttachmentAccess) entity).skydock$attachment();
    }
    private static boolean attachable(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && !entity.noPhysics && !entity.isPassenger() && !(entity instanceof dev.skydock.cargo.PodEntity)
                && !(entity instanceof dev.skydock.gun.AetherShot)
                && (!(entity instanceof Player player) || !player.getAbilities().flying);
    }
    private static Ship findShip(Level level, UUID id) {
        if (id == null) return null;
        return ships(level).stream().filter(ship -> ship.id.equals(id)).findFirst().orElse(null);
    }
    public static void attach(Entity entity, Ship ship) { attachment(entity).attach(ship.id); }
    public static Ship attachedShip(Entity entity) {
        ShipAttachment attachment = attachment(entity);
        Ship ship = findShip(entity.level(), attachment.ship());
        if (ship == null || !attachable(entity) || !entity.level().isClientSide && ShipAttachment.strayed(ship.collisionWorldBounds(), entity.position())) {
            attachment.detach(entity, false);
            return null;
        }
        return ship;
    }
    /** Called immediately before LocalPlayer emits its vanilla movement packet. */
    public static ShipMovementFrame.Frame movementFrame(Entity entity, double shipTime) {
        ShipAttachment attachment = attachment(entity);
        Ship ship = attachedShip(entity);
        if (ship == null) {
            ship = ships(entity.level()).stream()
                    .filter(candidate -> ShipCollision.grabs(candidate, candidate.pose, entity.getBoundingBox(), ShipCollision.climber(entity)))
                    .findFirst().orElse(null);
            if (ship == null) return ShipMovementFrame.Frame.none(0);
            attachment.attach(ship.id);
        }
        Vec3 localFeet = ship.worldToBlock(entity.position());
        boolean departing = !ShipCollision.holds(ship, ship.pose, entity.getBoundingBox(), ShipCollision.climber(entity));
        ShipMovementFrame.Frame frame = new ShipMovementFrame.Frame(0, ship.id, shipTime, localFeet, departing);
        if (departing) attachment.detach(entity, true);
        return frame;
    }
    public static void receiveMovementFrame(ServerPlayer player, ShipMovementFrame.Frame frame) {
        attachment(player).receive(frame);
    }
    /**
     * Re-expresses a verified client-frame target in the server's current ship pose. {@code teleportPending} is whether a teleport
     * was awaiting the client's acceptance before vanilla handled this packet; vanilla then ignores the move, so it cannot attach the
     * player to a ship (fresh or switching) either.
     */
    public static ServerboundMovePlayerPacket rebaseMovement(ServerPlayer player, ServerboundMovePlayerPacket packet, boolean teleportPending) {
        ShipAttachment attachment = attachment(player);
        if (!packet.hasPosition()) return packet;
        ShipMovementFrame.Frame frame = attachment.consume();
        if (frame == null || frame.ship() == null || !attachable(player)) return packet;
        Ship ship = findShip(player.level(), frame.ship());
        if (ship == null) return packet;
        Vec3 packetPosition = new Vec3(packet.getX(player.getX()), packet.getY(player.getY()), packet.getZ(player.getZ()));
        UUID attached = attachment.ship();
        Vec3 rebased;
        // A frame naming another ship means the client left the attached one without the server seeing it go.
        boolean switching = attached != null && !attached.equals(frame.ship());
        if (attached == null || switching) {
            if (teleportPending) return packet;
            rebased = ShipMovementFrame.rebase(frame, frame.ship(), attachment.lastAcceptedSequence(),
                    ship.history, ship.pose, ship.center(), packetPosition);
            if (rebased == null) return packet;
            ShipPose historical = ship.history.sample(frame.shipTime());
            AABB historicalBox = player.getBoundingBox().move(packetPosition.subtract(player.position()));
            AABB currentBox = player.getBoundingBox().move(rebased.subtract(player.position()));
            boolean climber = ShipCollision.climber(player);
            if (!ShipCollision.grabs(ship, historical, historicalBox, climber)
                    || !ShipCollision.grabs(ship, ship.pose, currentBox, climber)) return packet;
            if (switching) attachment.detach(player, false);
            attachment.attach(ship.id);
        } else {
            rebased = ShipMovementFrame.rebase(frame, attached, attachment.lastAcceptedSequence(),
                    ship.history, ship.pose, ship.center(), packetPosition);
            if (rebased == null) return packet;
        }
        attachment.accepted(frame.sequence());
        attachment.detachAfterMovement(frame.departing());
        attachment.acceptedMovementTarget(rebased);
        if (packet instanceof ServerboundMovePlayerPacket.PosRot)
            return new ServerboundMovePlayerPacket.PosRot(rebased.x, rebased.y, rebased.z,
                    packet.getYRot(player.getYRot()), packet.getXRot(player.getXRot()), packet.isOnGround());
        return new ServerboundMovePlayerPacket.Pos(rebased.x, rebased.y, rebased.z, packet.isOnGround());
    }
    /**
     * {@code teleportPending} is whether a teleport was awaiting the client's acceptance before vanilla handled the packet (not after:
     * vanilla's own rubber-band teleport for a rejected move is set during it). With one pending, vanilla ignored the move, and a deck
     * correction would be built from the teleport's destination; without, a player left short of the accepted target is put back on deck.
     */
    public static void finishMovement(ServerPlayer player, boolean teleportPending) {
        ShipAttachment attachment = attachment(player);
        Vec3 target = attachment.consumeAcceptedMovementTarget();
        boolean departing = attachment.consumeDetachAfterMovement();
        if (correctsDeck(target, teleportPending, player.position())) {
            Ship ship = findShip(player.level(), attachment.ship());
            if (ship != null) ShipNetwork.correctDeck(player, ship, ship.worldToBlock(player.position()));
            return;
        }
        if (departing) attachment.detach(player, true);
    }
    /** Whether a move left the player away from its accepted deck target with no teleport pending before it, so the deck must be restored. */
    static boolean correctsDeck(Vec3 target, boolean teleportPending, Vec3 position) { return target != null && !teleportPending && position.distanceToSqr(target) > 1e-6; }
    public static void tell(Player player, String key, Object... args) { player.displayClientMessage(Component.translatable(key, args), false); }
    public static void tell(Player player, Component text) { player.displayClientMessage(text, false); }
    private static DockBlockEntity dock(ServerPlayer player, BlockPos pos) {
        if (player.level().dimension().equals(SHIPYARD)) { tell(player, "message.skydock.no_docks_in_shipyard"); return null; }
        if (!(player.level().getBlockEntity(pos) instanceof DockBlockEntity dock)) { tell(player, "message.skydock.no_dock"); return null; }
        if (!canReachDock(player, dock)) { tell(player, "message.skydock.dock_out_of_reach"); return null; }
        if (dock.owner == null) dock.claim(player);
        if (!dock.canManage(player)) { tell(player, "message.skydock.dock_not_owner"); return null; }
        return dock;
    }
    /** Nobody may use an NPC ship; the kind is checked before the player is touched. */
    public static boolean permitted(Player player, Ship ship) { return ship.kind == ShipKind.PLAYER && shares(player, ship.owner, ship.team); }
    /**
     * Whether {@code player} may open the containers of {@code ship}: only an NPC wreck, by the crews credited with sinking it at first
     * and then by anyone, while its loot window lasts. The kind and wreck checks come first, so a live or player ship never touches the player.
     */
    public static boolean mayLoot(Player player, Ship ship) {
        return ship.kind != ShipKind.PLAYER && ship.wrecked
                && dev.skydock.pirate.Wrecks.mayLoot(player.getUUID(), ship.id, player.getServer().overworld().getGameTime());
    }
    /**
     * Whether {@code player} may use what {@code owner} owns: the owner, or a member of the owner's scoreboard team as it is now.
     * {@code storedTeam}, recorded at claim time, is used only where the owner's name cannot be looked up (on a client).
     */
    public static boolean shares(Player player, UUID owner, String storedTeam) {
        if (owner == null) return false;
        if (owner.equals(player.getUUID())) return true;
        if (player.getTeam() == null) return false;
        MinecraftServer server = player.getServer();
        var cache = server == null ? null : server.getProfileCache();
        ServerPlayer online = server == null ? null : server.getPlayerList().getPlayer(owner);
        String name = online != null ? online.getScoreboardName() : cache == null ? null : cache.get(owner).map(com.mojang.authlib.GameProfile::getName).orElse(null);
        String team = sharedTeam(online != null || cache != null, name, n -> {
            var found = player.level().getScoreboard().getPlayersTeam(n); return found == null ? null : found.getName();
        }, storedTeam);
        return !team.isEmpty() && team.equals(player.getTeam().getName());
    }
    /**
     * The team that shares an owner's ships and docks, or "" for nobody but the owner. With a lookup, it is the owner's current team
     * ({@code teamOf} their name), and an unknown owner shares with no one; without one it falls back to {@code storedTeam}.
     */
    static String sharedTeam(boolean lookedUp, String ownerName, java.util.function.Function<String, String> teamOf, String storedTeam) {
        if (!lookedUp) return storedTeam == null ? "" : storedTeam;
        String team = ownerName == null ? null : teamOf.apply(ownerName);
        return team == null ? "" : team;
    }
    public static void inspect(ServerPlayer player, BlockPos pos) {
        DockBlockEntity dock = dock(player, pos); if (dock == null) return;
        DockValidation result = DockValidation.scan(player.serverLevel(), dock);
        if (!result.blocks().isEmpty()) dock.markManualHull(result.blocks().size());
        else if (dock.manualHull() || dock.assemblyComplete()) dock.clearHullMarker("status.skydock.ready");
        tell(player, result.summary());
        DockFrame frame = dock.frame();
        tell(player, "message.skydock.dock_interior", frame.origin().toShortString(), frame.toWorld(new BlockPos(frame.tier().width - 1, frame.tier().height - 1, frame.tier().length - 1)).toShortString());
    }
    /** A ship whose envelope overlaps a launch envelope: its occupied hull box, its envelope, and the envelope of its own berth. */
    record EnvelopeBlocker(AABB hull, AABB envelope, AABB berth) {
        /** Whether the ship lies in its berth (its envelope is its berth) with no hull block in {@code launch}, so only the berth is in the way. */
        boolean onlyBerthIn(AABB launch) { return !hull.intersects(launch) && same(envelope, berth) && berth.intersects(launch); }
        private static boolean same(AABB a, AABB b) {
            return Math.abs(a.minX - b.minX) < .01 && Math.abs(a.minY - b.minY) < .01 && Math.abs(a.minZ - b.minZ) < .01
                    && Math.abs(a.maxX - b.maxX) < .01 && Math.abs(a.maxY - b.maxY) < .01 && Math.abs(a.maxZ - b.maxZ) < .01;
        }
    }
    /**
     * Why a launch is refused when other ships' envelopes overlap the launch envelope: another dock's berth only when every such ship
     * lies in its own berth with its hull outside the launch envelope, else another ship, which a real ship in the way always is.
     */
    static String envelopeRefusal(AABB launch, List<EnvelopeBlocker> blockers) {
        return blockers.stream().allMatch(b -> b.onlyBerthIn(launch)) ? "message.skydock.envelope_berth" : "message.skydock.envelope_occupied";
    }
    public static void launch(ServerPlayer player, BlockPos pos) {
        DockBlockEntity dock = dock(player, pos); if (dock == null) return;
        if (dock.assemblyJob() != null) { tell(player, "message.skydock.wait_assembly"); return; }
        if (settling(player, pos)) return;
        MinecraftServer server = player.getServer(); ShipSavedData data = ShipSavedData.get(server);
        if (data.reserves(player.level().dimension(), pos, null)) { tell(player, "message.skydock.berth_reserved_launched"); return; }
        if (data.transferHolds(player.level().dimension(), pos, dock.frame().envelope())) { tell(player, "message.skydock.berth_transfer_pending"); return; }
        // Before the hull is read: a barrel closes its lid, and nothing more goes in or out by a screen of the berth's copy.
        closeBerth(player.serverLevel(), dock.frame().envelope());
        DockValidation result = DockValidation.scan(player.serverLevel(), dock);
        if (!result.valid()) { tell(player, result.summary()); return; }
        if (server.getLevel(SHIPYARD) == null) { tell(player, "message.skydock.shipyard_missing"); return; }
        Ship ship = new Ship(); ship.owner = dock.owner; ship.team = dock.team; ship.tier = dock.tier();
        ship.dimension = player.level().dimension(); ship.dock = pos.immutable();
        DockFrame frame = dock.frame(); ship.dockFacing = frame.facing();
        BlockPos origin = frame.origin();
        ship.blocks.putAll(result.blocks()); result.blocks().forEach((p, state) -> { if (!state.isAir()) ship.blueprint.put(p, state); });
        ship.mass = result.mass(); ship.lift = result.lift(); ship.cells = result.cells(); ship.engines = result.engines();
        ship.name = dock.shipName();
        ship.initializePivot();
        ship.pose = Ship.berthPose(frame, BlockPos.ZERO, ship.center());
        ship.previousPose = ship.pose;
        List<EnvelopeBlocker> blockers = ships(player.level()).stream().filter(s -> s.bounds().intersects(ship.bounds()))
                .map(s -> new EnvelopeBlocker(s.hullWorldBounds(), s.bounds(), s.berthFrame().envelope())).toList();
        if (!blockers.isEmpty()) { tell(player, envelopeRefusal(ship.bounds(), blockers)); return; }
        int region = data.nextRegion++;
        if (region >= 1_000_000) { tell(player, "message.skydock.shipyard_full"); return; }
        ship.yard = ShipSavedData.yardOf(region);
        ShipTransfer.snapshot(ship, player.serverLevel(), origin, frame.rotation());
        ship.phase = "launching"; ship.transferStep = Ship.Step.STARTED; ship.transferOrigin = origin; ship.transferFacing = frame.facing(); ship.transferDock = pos; ship.transferDimension = ship.dimension;
        data.ships.put(ship.id, ship);
        try {
            ShipTransfer.flush(server); forceTickets(server, ship); ShipTransfer.complete(server, ship); ShipNames.writeYard(server, ship); transferred(player, pos); ShipNetwork.resync(server);
            dock.clearHullMarker("status.skydock.launched");
            tell(player, "message.skydock.launched", ship.blocks.size());
        } catch (Exception ex) {
            Skydock.LOGGER.error("Launch retained in journal for {}", ship.id, ex);
            closeMenus(server, ship); tell(player, "message.skydock.transfer_paused");
        }
    }
    public static void redockNearest(ServerPlayer player, BlockPos pos) {
        DockBlockEntity dock = dock(player, pos); if (dock == null) return;
        Ship ship = ships(player.level()).stream().filter(s -> s.kind == ShipKind.PLAYER && permitted(player, s))
                .min(Comparator.comparingDouble(s -> s.bounds().getCenter().distanceToSqr(Vec3.atCenterOf(pos)))).orElse(null);
        if (ship == null) { tell(player, "message.skydock.no_owned_ship"); return; }
        redock(player, ship, dock, true);
    }
    /**
     * Redocks {@code ship} into {@code dock}, from the controller or from the helm at the end of a glide. {@code needReach}: the player
     * must be in reach of the dock, as at its controller. True once the transfer starts.
     */
    public static boolean redock(ServerPlayer player, Ship ship, DockBlockEntity dock, boolean needReach) {
        if (needReach && !canReachDock(player, dock)) { tell(player, "message.skydock.dock_out_of_reach"); return false; }
        if (!dock.canManage(player)) { tell(player, "message.skydock.dock_not_owner"); return false; }
        BlockPos pos = dock.getBlockPos();
        if (dock.assemblyJob() != null) { tell(player, "message.skydock.cancel_before_redock"); return false; }
        if (settling(player, pos)) return false;
        wake(player.getServer(), ship);
        if (dock.tier().ordinal() < ship.tier.ordinal()) { tell(player, "message.skydock.berth_too_small"); return false; }
        ShipSavedData data = ShipSavedData.get(player.getServer());
        if (data.reserves(ship.dimension, pos, ship.id)) { tell(player, "message.skydock.berth_reserved_other"); return false; }
        if (data.transferHolds(ship.dimension, pos, dock.frame().envelope())) { tell(player, "message.skydock.berth_transfer_pending"); return false; }
        // A smaller hull is centred in the berth's local frame, then the whole berth is turned to the dock's facing.
        DockFrame frame = dock.frame();
        BlockPos offset = new BlockPos((frame.tier().width - ship.tier.width) / 2, 0, (frame.tier().length - ship.tier.length) / 2);
        BlockPos origin = frame.toWorld(offset);
        ShipPose berth = Ship.berthPose(frame, offset, ship.center());
        if (!Navigation.redockReady(Navigation.berth(ship.pose, new Vec3(berth.x(), berth.y(), berth.z()), frame.yaw()), ship.velocity.length())) {
            tell(player, "message.skydock.redock_alignment"); return false;
        }
        ServerLevel world = player.serverLevel();
        if (Ramps.occupied(world, ship)) { tell(player, "message.skydock.ramp_occupied"); return false; }
        Set<BlockPos> solid = new HashSet<>();
        for (var entry : ship.blocks.entrySet()) {
            BlockPos at = DockFrame.toWorld(origin, frame.rotation(), entry.getKey());
            if (!world.getBlockState(at).isAir()) { tell(player, "message.skydock.berth_obstructed", at.toShortString()); return false; }
            if (!entry.getValue().isAir()) solid.add(at);
        }
        // The hull's blocks would land on anything alive standing where they go; its own riders move with it.
        Entity standing = world.getEntities((Entity) null, frame.envelope(), e -> e instanceof net.minecraft.world.entity.LivingEntity living && living.isAlive()
                && !living.isSpectator() && !rides(e, ship) && inCells(solid, e.getBoundingBox())).stream().findFirst().orElse(null);
        if (standing != null) { tell(player, "message.skydock.berth_occupied", standing.getDisplayName(), standing.blockPosition().toShortString()); return false; }
        // The berth receives the hull with its ramps stowed and its storage shut.
        ShipInteractions.closeAboard(player.getServer(), ship.id);
        Ramps.retract(player.getServer(), ship);
        Autopilot.end(player.getServer(), ship, null);
        refresh(player.getServer(), ship); ShipTransfer.snapshot(ship, player.getServer().getLevel(SHIPYARD), ship.yard, net.minecraft.world.level.block.Rotation.NONE);
        dev.skydock.cargo.PodEntity.freeNetted(world, ship);
        ShipPose old = ship.pose; ship.pose = berth; ship.relocations++;
        carry(world, ship, old);
        ship.velocity = Vec3.ZERO; ship.pilot = null; ship.seated.clear();
        ship.phase = "redocking"; ship.transferStep = Ship.Step.STARTED; ship.transferOrigin = origin; ship.transferFacing = frame.facing(); ship.transferDock = pos; ship.transferDimension = world.dimension();
        fleetChanged();
        try {
            ShipTransfer.flush(player.getServer()); ShipTransfer.complete(player.getServer(), ship); transferred(player, pos); ShipNetwork.resync(player.getServer());
            dock.markManualHull(ship.blocks.size());
            // The hull brings its name, and the plates it carries, to whichever dock receives it.
            String name = ShipNames.afterRedock(dock.shipName(), ship.name);
            if (!name.equals(dock.shipName())) dock.setShipName(name);
            tell(player, "message.skydock.redocked");
        }
        catch (Exception ex) { Skydock.LOGGER.error("Redock retained in journal for {}", ship.id, ex); closeMenus(player.getServer(), ship); tell(player, "message.skydock.transfer_paused"); }
        return true;
    }
    /** Whether {@code box} overlaps any of {@code cells}; touching a cell's face does not count. */
    static boolean inCells(Set<BlockPos> cells, AABB box) {
        AABB inner = box.deflate(1e-7);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(inner.minX, inner.minY, inner.minZ), BlockPos.containing(inner.maxX, inner.maxY, inner.maxZ)))
            if (cells.contains(p)) return true;
        return false;
    }
    /** Whether {@code entity} travels with {@code ship}: its pilot, seated or boarding crew, or attached to its deck. */
    private static boolean rides(Entity entity, Ship ship) {
        Boarding boarding = BOARDING.get(entity.getUUID());
        return entity.getUUID().equals(ship.pilot) || ship.seated.containsKey(entity.getUUID()) || boarding != null && boarding.ship.equals(ship.id) || attachment(entity).is(ship.id);
    }
    /** The launched ship whose home berth is {@code dock} in {@code dimension}: the one an anchor bound to that dock summons. */
    static boolean summonable(Ship ship, ResourceKey<Level> dimension, BlockPos dock) {
        return ship.kind == ShipKind.PLAYER && ship.phase.equals("active") && ship.dimension.equals(dimension) && dock.equals(ship.dock);
    }
    /** Brings the ship launched from {@code dock} to hover beside the player, stopped and moored; true when it came. */
    public static boolean summon(ServerPlayer player, ResourceKey<Level> dimension, BlockPos dock) {
        if (!player.level().dimension().equals(dimension)) { tell(player, "message.skydock.summon_dimension"); return false; }
        MinecraftServer server = player.getServer(); ServerLevel level = player.serverLevel();
        Ship ship = ShipSavedData.get(server).ships.values().stream().filter(s -> summonable(s, dimension, dock)).findFirst().orElse(null);
        if (ship == null) { tell(player, "message.skydock.summon_no_ship"); return false; }
        if (!permitted(player, ship)) { tell(player, "message.skydock.summon_not_permitted"); return false; }
        // A dormant ship's chunks, and whoever is on it, may be unloaded: wake it and ask again once they load. No use or cooldown is spent.
        // It keeps stirring for a second after waking and until the entities under it load, so a held use cannot outrun them.
        if (!ship.yardLost && (ship.dormant || ShipSleep.stirring(server.overworld().getGameTime(), ship.wokeAt, entitiesLoaded(level, ship)))) {
            wake(server, ship); tell(player, "message.skydock.summon_stirring"); return false;
        }
        if (aboard(level, ship)) { tell(player, "message.skydock.summon_aboard"); return false; }
        ShipPose spot = null;
        for (ShipPose pose : SummonPlacement.candidates(player.position(), player.getYRot(), ship.hullBounds()))
            if (roomFor(level, ship, pose)) { spot = pose; break; }
        if (spot == null) { tell(player, "message.skydock.summon_no_room"); return false; }
        wake(server, ship);
        // Nobody is on a ramp (aboard refused the summon otherwise): the hull warps stowed, and onMoored lowers its ramps at the new spot.
        Ramps.retract(server, ship);
        Vec3 from = ship.hullWorldBounds().getCenter();
        // Items, orbs, boats and minecarts on the hull turn and move with it, about the old pivot into the new pose, and are left at rest.
        ShipPose old = ship.pose;
        List<Entity> cargo = level.getEntities((Entity) null, old.toWorld(ship.hullBounds()).inflate(ShipCollision.ATTACHMENT_HEIGHT + 1), e -> carriedWith(ship, e));
        dev.skydock.cargo.PodEntity.freeNetted(level, ship);
        ship.relocate(spot);
        float turn = (float) Mth.wrapDegrees(spot.yaw() - old.yaw());
        for (Entity e : cargo) { e.setPos(spot.toWorld(old.toLocal(e.position()))); e.setYRot(e.getYRot() + turn); e.setDeltaMovement(Vec3.ZERO); e.fallDistance = 0; attachment(e).attach(ship.id); }
        ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.appliedThrottle = ship.appliedClimb = 0;
        ship.throttle = ship.steering = ship.climb = 0; ship.cruise = false; ship.cruiseSpeed = 0; ship.telegraph = Telegraph.STOP;
        ship.holdAltitude = Double.NaN; ship.headingLock = Double.NaN; ship.moored = true; ship.landed = false; ship.blocked = false; ship.idleTicks = 0;
        Autopilot.lapse(server, ship);
        dev.skydock.race.Races.summoned(server, ship);
        // The stale state is cleared above; the skids are probed where the ship now rests, before its ramps lower.
        ship.landed = Touchdown.restsOnSkids(!ship.skidSurfaces().isEmpty(), () -> ShipPhysics.skidClearances(level, ship, ship.pose));
        long tick = server.overworld().getGameTime();
        ship.history.accept(tick, ship.pose, ship.velocity, ship.yawVelocity);
        fleetChanged(); forceTickets(server, ship);
        Moorings.onMoored(server, ship);
        ShipNetwork.syncPose(server, ship); ShipNetwork.syncPlayers(server);
        ShipSavedData.get(server).setDirty();
        warpEffect(level, from, ship.hullBounds().getSize(), net.minecraft.core.particles.ParticleTypes.PORTAL);
        warpEffect(level, ship.hullWorldBounds().getCenter(), ship.hullBounds().getSize(), net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL);
        tell(player, "message.skydock.summoned");
        return true;
    }
    /** A deep ender whoosh and a cloud of portal particles the size of the hull, where a warped ship left or arrived. */
    private static void warpEffect(ServerLevel level, Vec3 at, double size, net.minecraft.core.particles.SimpleParticleType particle) {
        level.playSound(null, at.x, at.y, at.z, net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 8, .5f);
        double spread = Math.max(1, size / 4);
        level.sendParticles(particle, at.x, at.y, at.z, (int) Math.min(400, 40 * spread), spread, spread / 2, spread, .5);
    }
    /** Whether every chunk under the hull and its deployed gangways (and a block round them) has its entities loaded, so anyone aboard is in the level to be seen. */
    private static boolean entitiesLoaded(ServerLevel level, Ship ship) {
        AABB box = ship.collisionWorldBounds().inflate(1);
        for (int cx = SectionPos.blockToSectionCoord(Mth.floor(box.minX)); cx <= SectionPos.blockToSectionCoord(Mth.floor(box.maxX)); cx++)
            for (int cz = SectionPos.blockToSectionCoord(Mth.floor(box.minZ)); cz <= SectionPos.blockToSectionCoord(Mth.floor(box.maxZ)); cz++)
                if (!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(cx, cz))) return false;
        return true;
    }
    /** The hull box raised 2 blocks: where to look for living things a warp would leave behind. */
    static AABB deckBox(AABB hull) { return hull.expandTowards(0, 2, 0); }
    /** Where a summon looks for creatures aboard: the deck box of the hull and its deployed gangways, and 2 blocks round them. */
    static AABB aboardBox(AABB collisionWorld) { return deckBox(collisionWorld).minmax(collisionWorld.inflate(2)); }
    /** Whether a box stands on the hull's blocks or overlaps one of them: a creature there is aboard, unlike one in the air beside a diagonal hull or a mast. */
    static boolean onHull(Ship ship, ShipPose pose, AABB box) { return ShipCollision.supported(ship, pose, box) || !ShipCollision.shapes(ship, pose, box.deflate(1e-3)).isEmpty(); }
    /** Whether the hull cell a point is in, or the cell below or above it, holds a hull block: a fish in a tank, a bat under a ceiling or a mob mid-hop is aboard. */
    static boolean inHullCell(Ship ship, ShipPose pose, Vec3 feet) {
        BlockPos cell = BlockPos.containing(pose.toLocal(feet).add(ship.center()));
        for (BlockPos p : new BlockPos[]{cell, cell.below(), cell.above()}) { BlockState state = ship.blocks.get(p); if (state != null && !state.isAir()) return true; }
        return false;
    }
    /** Whether an entity stops a summon: only a living, awake creature does, when it is attached to the hull or stands on, in or beside a block of it. Items, orbs, boats and minecarts ride along instead. */
    static boolean blocksSummon(Class<?> type, boolean alive, boolean spectator, boolean attached, boolean onHullOrInCell) {
        return net.minecraft.world.entity.LivingEntity.class.isAssignableFrom(type) && alive && !spectator && (attached || onHullOrInCell);
    }
    /** Whether a type is never carried by a warp: hanging things (frames, paintings, leash knots) pop off, pods fall through hulls, shots fly on, and display, marker and interaction entities are not cargo. */
    static boolean neverCarried(Class<?> type) {
        return net.minecraft.world.entity.decoration.BlockAttachedEntity.class.isAssignableFrom(type) || dev.skydock.cargo.PodEntity.class.isAssignableFrom(type)
                || dev.skydock.gun.AetherShot.class.isAssignableFrom(type)
                || net.minecraft.world.entity.Display.class.isAssignableFrom(type) || net.minecraft.world.entity.Marker.class.isAssignableFrom(type)
                || net.minecraft.world.entity.Interaction.class.isAssignableFrom(type);
    }
    /**
     * Whether an entity goes with the hull when it warps: a non-living, attachable one of a carriable type that is attached to this ship, or
     * unattached and resting on its blocks. One attached to another ship stays with that ship, and one only beside or under the hull stays put.
     */
    static boolean carriedWith(Class<?> type, boolean attachable, boolean attachedHere, boolean attachedElsewhere, boolean supported) {
        return !net.minecraft.world.entity.LivingEntity.class.isAssignableFrom(type) && !neverCarried(type) && attachable && !attachedElsewhere && (attachedHere || supported);
    }
    private static boolean onHullOrInCell(Ship ship, Entity e) {
        return onHull(ship, ship.pose, e.getBoundingBox()) || inHullCell(ship, ship.pose, e.position()) || Ramps.onRamp(ship, e.getBoundingBox());
    }
    private static boolean attachedTo(Ship ship, Entity e) { Ship on = attachedShip(e); return on != null && on.id.equals(ship.id); }
    private static boolean carriedWith(Ship ship, Entity e) {
        Ship on = attachedShip(e); boolean here = on != null && on.id.equals(ship.id);
        return carriedWith(e.getClass(), attachable(e), here, on != null && !here, ShipCollision.supported(ship, ship.pose, e.getBoundingBox()));
    }
    private static boolean aboard(ServerLevel level, Ship ship) {
        if (ship.pilot != null || !ship.seated.isEmpty() || BOARDING.values().stream().anyMatch(b -> b.ship().equals(ship.id))) return true;
        // Players, mobs, pets and villagers count whether or not they are attached, when they stand on or in the hull's blocks or in, on or under a hull cell; loose items and the like do not.
        return !level.getEntities((Entity) null, aboardBox(ship.collisionWorldBounds()),
                e -> blocksSummon(e.getClass(), e.isAlive(), e.isSpectator(), attachedTo(ship, e), onHullOrInCell(ship, e))).isEmpty();
    }
    /** A summoned hull must land in loaded chunks, clear of terrain, fluids, other ships and every entity but what rides along with it (and loose items and orbs), the summoner included. */
    static boolean roomFor(ServerLevel level, Ship ship, ShipPose pose) {
        AABB box = pose.toWorld(ship.hullBounds());
        if (!level.hasChunksAt(Mth.floor(box.minX), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxZ))) return false;
        if (!level.getEntities((Entity) null, box, e -> !e.isSpectator() && !looseInCell(e.getClass()) && !carriedWith(ship, e)).isEmpty()) return false;
        List<Ship> others = ships(level).stream().filter(s -> s != ship).toList();
        if (ShipPhysics.collides(level, ship, pose, ShipPhysics.ground(level, ship, pose), others, false)) return false;
        // Surface boxes only see the shell; this also catches terrain or water inside the hull.
        for (var entry : ship.blocks.entrySet()) if (!entry.getValue().isAir() && groundAt(level, ship, pose, entry.getKey())) return false;
        return true;
    }
    /** Terrain or fluid in the world block at a hull cell's centre. */
    static boolean groundAt(ServerLevel level, Ship ship, ShipPose pose, BlockPos cell) {
        BlockPos at = BlockPos.containing(pose.toWorld(Vec3.atCenterOf(cell).subtract(ship.center())));
        BlockState there = level.getBlockState(at);
        return !there.getFluidState().isEmpty() || !there.getCollisionShape(level, at).isEmpty();
    }
    /** Whether one hull cell at {@code pose} is free in the world: no terrain or fluid, no other ship's hull and no entity but spectators and loose items or orbs, much as {@link #roomFor} asks of a whole hull. */
    public static boolean cellClear(ServerLevel level, Ship ship, ShipPose pose, BlockPos cell) {
        AABB box = pose.transform().toWorld(new AABB(cell).move(ship.center().scale(-1))).deflate(1e-3);
        if (groundAt(level, ship, pose, cell) || level.getBlockCollisions(null, box).iterator().hasNext() || level.containsAnyLiquid(box)) return false;
        for (Ship other : ships(level)) if (other != ship && other.hullWorldBounds().intersects(box) && !ShipCollision.hullShapes(other, other.pose, box).isEmpty()) return false;
        return level.getEntities((Entity) null, box, e -> !e.isSpectator() && !looseInCell(e.getClass())).isEmpty();
    }
    /** The shipyard box of a hull, 2 blocks wider all round: loose items and orbs in it came from the ship. */
    static AABB yardBox(Ship ship) { Vec3 c = ship.center(); return ship.hullBounds().move(c.x + ship.yard.getX(), c.y + ship.yard.getY(), c.z + ship.yard.getZ()).inflate(2); }
    /** Where a point of the ship's shipyard region is in the world now. */
    static Vec3 yardToWorld(Ship ship, Vec3 yardPos) { return ship.blockToWorld(yardPos.subtract(Vec3.atLowerCornerOf(ship.yard))); }
    /** A loose entity's world motion: its motion in the north-frame shipyard turned with the hull, plus the hull's own. */
    static Vec3 worldMotion(Vec3 yardMotion, double yaw, Vec3 shipVelocity) { return ShipPose.rotate(yardMotion, yaw).add(shipVelocity); }
    /** Ticks a dropped item lies in the shipyard before it is moved out; a hopper aboard takes one within its 8-tick cooldown. */
    static final int LOOSE_ITEM_AGE = 40;
    /** Ticks an item in or on a hopper aboard waits for it; after that it goes out anyway, so a locked or full hopper never lets it despawn in the shipyard. */
    static final int COLLECTOR_WAIT = 200;
    /**
     * Whether a loose entity in the shipyard goes out to the world: every orb, an item at least {@link #COLLECTOR_WAIT} ticks old,
     * and an item at least {@link #LOOSE_ITEM_AGE} ticks old that is not in or directly above a collector cell (a hopper aboard takes it).
     */
    static boolean relocates(boolean item, int age, BlockPos cell, java.util.function.Predicate<BlockPos> collector) {
        return !item || age >= COLLECTOR_WAIT || age >= LOOSE_ITEM_AGE && !collector.test(cell) && !collector.test(cell.below());
    }
    /** Whether a block entity pulls in items lying in or on it: a hopper does; a chest, jukebox or dispenser holds items but never collects them. */
    static boolean collects(net.minecraft.world.level.block.entity.BlockEntity be) { return be instanceof net.minecraft.world.level.block.entity.Hopper; }
    /** Items and orbs made aboard (jukebox discs, composters, dispensers, popped attachments) land in the shipyard; this moves them out beside the hull. */
    private static void returnLoose(ServerLevel yard, ServerLevel world, Ship ship) {
        java.util.function.Predicate<BlockPos> collector = p -> collects(yard.getBlockEntity(p));
        for (Entity loose : yard.getEntities((Entity) null, yardBox(ship), e -> e.isAlive() && looseInCell(e.getClass())
                && relocates(e instanceof net.minecraft.world.entity.item.ItemEntity, e.tickCount, e.blockPosition(), collector)))
            loose.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(world, yardToWorld(ship, loose.position()),
                    worldMotion(loose.getDeltaMovement(), ship.pose.yaw(), ship.velocity), loose.getYRot() + (float) ship.pose.yaw(), loose.getXRot(),
                    net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING));
    }
    /** Dropped items and experience orbs lying in a cell do not keep a block out of it; they are pushed aside like any block placement does. */
    static boolean looseInCell(Class<?> type) { return net.minecraft.world.entity.item.ItemEntity.class.isAssignableFrom(type) || net.minecraft.world.entity.ExperienceOrb.class.isAssignableFrom(type); }
    public static boolean canReachDock(Player player, DockBlockEntity dock) {
        if (player.distanceToSqr(Vec3.atCenterOf(dock.getBlockPos())) <= 64) return true;
        HitResult hit = player.pick(player.blockInteractionRange(), 1, false);
        return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                && player.level().getBlockState(block.getBlockPos()).is(SkydockBlocks.HELM.get())
                && dock.frame().envelope().contains(Vec3.atCenterOf(block.getBlockPos()));
    }
    /** The docks in loaded chunks within seven chunks of {@code pos} whose berth holds it. */
    public static List<DockBlockEntity> docksAround(ServerLevel level, BlockPos pos) {
        List<DockBlockEntity> candidates = new ArrayList<>();
        ChunkPos center = new ChunkPos(pos);
        for (int x = center.x - 7; x <= center.x + 7; x++) for (int z = center.z - 7; z <= center.z + 7; z++) {
            var chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk != null) for (var entity : chunk.getBlockEntities().values())
                if (entity instanceof DockBlockEntity dock && dock.frame().envelope().contains(Vec3.atCenterOf(pos))) candidates.add(dock);
        }
        return candidates;
    }
    public static void deviceOnGround(ServerPlayer player, DeviceBlock.Kind kind, BlockPos pos) {
        if (kind != DeviceBlock.Kind.HELM) { tell(player, "message.skydock.device_aboard"); return; }
        if (player.level().dimension().equals(SHIPYARD)) return;
        List<DockBlockEntity> candidates = docksAround(player.serverLevel(), pos);
        if (candidates.isEmpty()) { tell(player, "message.skydock.helm_no_dock"); return; }
        if (candidates.size() > 1) { tell(player, "message.skydock.helm_many_docks"); return; }
        DockBlockEntity dock = dock(player, candidates.getFirst().getBlockPos());
        if (dock != null) dev.architectury.registry.menu.MenuRegistry.openExtendedMenu(player, dock, buffer -> buffer.writeBlockPos(dock.getBlockPos()));
    }
    public static void control(ServerPlayer player, float throttle, float steering, float climb) {
        for (Ship ship : ships(player.level())) if (player.getUUID().equals(ship.pilot)) {
            if (!Float.isFinite(throttle) || !Float.isFinite(steering) || !Float.isFinite(climb)) return;
            for (Autopilot.Input input : Autopilot.inputs(throttle, steering, climb)) if (Autopilot.onInput(player.getServer(), ship, input)) switch (input) {
                case STEER -> steering = 0;
                case THRUST -> throttle = 0;
                case CLIMB -> climb = 0;
                default -> {}
            }
            ship.throttle = Math.clamp(throttle, -1, 1); ship.steering = Math.clamp(steering, -1, 1); ship.climb = Math.clamp(climb, -1, 1);
            ship.lastInputTick = player.level().getGameTime();
        }
    }
    /** The pilot's slide axis, -1 (port) to 1 (starboard); it lapses on its own timestamp. */
    public static void slide(ServerPlayer player, float axis) {
        if (!Float.isFinite(axis)) return;
        for (Ship ship : ships(player.level())) if (player.getUUID().equals(ship.pilot)) {
            float slide = Math.abs(axis) > .001f && Autopilot.onInput(player.getServer(), ship, Autopilot.Input.SLIDE) ? 0 : axis;
            ship.slide = Math.clamp(slide, -1, 1);
            ship.slideTick = player.level().getGameTime();
        }
    }
    static boolean slideExpired(boolean piloted, long now, long slideTick) { return !piloted || now - slideTick > 10; }
    /** Clears the ship's pilot, their anchor and their inputs. */
    static void dropPilot(Ship ship) { ship.pilot = null; ship.pilotAnchor = null; ship.throttle = ship.steering = ship.climb = ship.slide = 0; }
    public static void release(ServerPlayer player) {
        for (Ship ship : ships(player.level())) {
            if (player.getUUID().equals(ship.pilot)) {
                dropPilot(ship);
                if (ship.cruise) tell(player, Component.translatable("message.skydock.helm_released_cruise", Component.keybind("key.skydock.cruise")));
                else if (ship.telegraph != Telegraph.STOP) tell(player, Component.translatable("message.skydock.helm_released_telegraph", Component.translatable(Telegraph.key(ship.telegraph))));
                else tell(player, "message.skydock.helm_released");
            }
            ship.seated.remove(player.getUUID());
        }
    }
    public static void toggleCruise(ServerPlayer player) {
        Ship ship = ships(player.level()).stream().filter(s -> permitted(player, s))
                .filter(s -> player.getUUID().equals(s.pilot) || s.pose.toWorld(s.hullBounds()).inflate(1).contains(player.position()))
                .min(Comparator.comparingDouble(s -> player.getUUID().equals(s.pilot) ? -1 : s.pose.toWorld(s.hullBounds()).distanceToSqr(player.position()))).orElse(null);
        if (ship == null) { tell(player, "message.skydock.cruise_board"); return; }
        Autopilot.onInput(player.getServer(), ship, Autopilot.Input.TOGGLE);
        if (ship.cruise) { ship.cruise = false; tell(player, "message.skydock.cruise_off"); }
        else {
            if (ship.moored) { tell(player, "message.skydock.cruise_unmoor"); return; }
            if (ship.engines == 0) { tell(player, "message.skydock.cruise_no_engine"); return; }
            double speed = ship.velocity.dot(ShipPose.rotate(new Vec3(0, 0, -1), ship.pose.yaw()));
            double speedLimit = ShipPhysics.installedMaxSpeed(ship);
            ship.cruiseSpeed = Math.abs(speed) < .03 ? .18 : Math.clamp(speed, -speedLimit, speedLimit);
            ship.telegraph = Telegraph.STOP;
            ship.cruise = true;
            tell(player, Component.translatable("message.skydock.cruise_engaged", Component.keybind("key.forward"), Component.keybind("key.back"),
                    Component.keybind("key.skydock.release"), Component.keybind("key.skydock.cruise")));
        }
        ShipNetwork.syncPose(player.getServer(), ship);
    }
    private static Ship piloting(ServerPlayer player) { return ships(player.level()).stream().filter(s -> player.getUUID().equals(s.pilot)).findFirst().orElse(null); }
    /**
     * The pilot's glide key: starts a glide to the berth, the nearest mooring post or the ground, in that order; during a glide it cancels,
     * or redocks once the berth hold has lasted {@link Glide#REDOCK_DELAY}. One press per {@link Glide#PRESS_GAP} ticks counts.
     */
    public static void glide(ServerPlayer player) {
        Ship ship = piloting(player); MinecraftServer server = player.getServer();
        if (ship == null || server == null) { tell(player, "message.skydock.glide_helm"); return; }
        long now = server.overworld().getGameTime();
        Long last = LAST_GLIDE_PRESS.get(player.getUUID());
        if (last != null && now - last >= 0 && now - last < Glide.PRESS_GAP) return;
        LAST_GLIDE_PRESS.put(player.getUUID(), now);
        if (ship.autopilot instanceof GlideController running) {
            switch (Glide.press(running.target().kind(), running.holdSince(), now)) {
                case CANCEL -> Autopilot.end(server, ship, "message.skydock.glide_cancelled");
                case REDOCK -> glideRedock(player, ship);
                case IGNORE -> {}
            }
            return;
        }
        if (ship.autopilot != null) { Autopilot.onInput(server, ship, Autopilot.Input.GLIDE_KEY); return; }
        if (ship.engines == 0) { tell(player, "message.skydock.glide_no_engine"); return; }
        // A landed hull with no lift to spare cannot lift off, so a glide would sit out its two minutes.
        if (ship.landed && ship.lift < ship.mass) { tell(player, "message.skydock.glide_overweight"); return; }
        ServerLevel level = player.serverLevel();
        // isLoaded first: getBlockEntity would load the berth's chunk on the server thread.
        Optional<ShipPose> berth = ship.dock != null && level.isLoaded(ship.dock) && level.getBlockEntity(ship.dock) instanceof DockBlockEntity
                ? Optional.of(ship.homePose()) : Optional.empty();
        Optional<BlockPos> post = Moorings.nearestPost(level, ship.hullWorldBounds(), Glide.POST_RANGE);
        Optional<ShipPose> postPose = Optional.empty();
        double postRise = 0;
        if (post.isPresent()) {
            Vec3 centre = Vec3.atCenterOf(post.get()), cell = Glide.nearestCell(ship, centre);
            postPose = Optional.of(Glide.postTarget(ship.pose, cell, centre));
            postRise = centre.y - ship.pose.toWorld(cell).y;
        }
        boolean skids = ship.blocks.values().stream().anyMatch(s -> s.is(SkydockBlocks.SKIDS));
        OptionalDouble drop = Glide.skidDrop(Glide.skidPoints(ship, s -> s.is(SkydockBlocks.SKIDS)), ship.pose, level, Glide.LANDING_RANGE);
        Glide.Choice choice = Glide.choose(ship.pose, ship.velocity, berth, postPose, postRise, skids, ship.landed, drop, ship.handling().sideNozzles() > 0);
        if (!choice.admitted()) {
            if (choice.detail() == null) tell(player, choice.refusal());
            else tell(player, choice.refusal(), choice.detail());
            return;
        }
        // On HELD or REFUSED the moorings have already told the pilot why.
        if (ship.moored && Moorings.requestUnmoor(server, ship, player) != Moorings.Unmoor.NOW) return;
        Glide.Target target = choice.target();
        GlideController.prepare(ship);
        Autopilot.engage(server, ship, new GlideController(target, target.kind() == Glide.Kind.POST ? post.orElse(null) : null, now));
        String started = switch (target.kind()) {
            case BERTH -> "message.skydock.glide_berth";
            case POST -> "message.skydock.glide_post";
            case LANDING -> "message.skydock.glide_landing";
        };
        tell(player, Component.translatable(started, Component.keybind("key.skydock.glide")));
    }
    /** The second press at the berth: the redock rules apply as at the controller, without its reach. */
    private static void glideRedock(ServerPlayer player, Ship ship) {
        ServerLevel level = player.serverLevel();
        if (ship.dock == null || !level.isLoaded(ship.dock) || !(level.getBlockEntity(ship.dock) instanceof DockBlockEntity dock)) { tell(player, "message.skydock.no_dock"); return; }
        redock(player, ship, dock, false);
    }
    /**
     * Steps the telegraph one notch, from the nearest step when cruising (which it turns off). Returns whether anything changed and, if so,
     * rings the bell at {@code bellAt} and resyncs the pose.
     */
    public static boolean stepTelegraph(MinecraftServer server, Ship ship, int delta, Vec3 bellAt) {
        Autopilot.onInput(server, ship, Autopilot.Input.TELEGRAPH);
        double cruisePower = ship.cruiseSpeed / ShipPhysics.installedMaxSpeed(ship);
        int from = Telegraph.next(ship.cruise, cruisePower, ship.telegraph, 0);
        int step = Telegraph.next(ship.cruise, cruisePower, ship.telegraph, delta);
        boolean changed = ship.cruise || step != ship.telegraph;
        ship.cruise = false; ship.telegraph = step; ship.telegraphTick = server.overworld().getGameTime();
        if (changed) {
            ring(server, ship, bellAt);
            if (Telegraph.whistles(from, step)) whistle(server, ship);
            ShipNetwork.syncPose(server, ship);
        }
        return changed;
    }
    /** Blows the whistle of a formed steam engine aboard, the deep one of a medium engine when there is one; nothing without one. */
    private static void whistle(MinecraftServer server, Ship ship) {
        ServerLevel level = server.getLevel(ship.dimension);
        if (level == null) return;
        BlockPos at = null;
        boolean deep = false;
        for (BlockPos p : ship.enginePositions()) {
            EngineDesign design = EngineControllerBlock.design(ship.state(p));
            if (design == null || design.era() != Era.STEAM) continue;
            boolean medium = design.kind() == EngineKind.STEAM_MEDIUM;
            if (at == null || (medium && !deep)) { at = p; deep = medium; }
        }
        if (at != null) ShipCues.whistle(level, ship.blockToWorld(Vec3.atCenterOf(at)), deep);
    }
    /** Most engine telegraph blocks that answer a ring. */
    private static final int MAX_ANSWERING_BELLS = 8;
    private static final double BELL_SPACING_SQ = 16;
    /** Rings the bell at {@code bellAt}, then at each engine telegraph block aboard (up to eight, none within 4 blocks of the first) and in the pilot's ear. */
    private static void ring(MinecraftServer server, Ship ship, Vec3 bellAt) {
        ServerLevel level = server.getLevel(ship.dimension);
        if (level == null) return;
        ShipCues.telegraphBell(level, bellAt);
        int answering = 0;
        for (var entry : ship.blocks.entrySet()) {
            if (answering == MAX_ANSWERING_BELLS) break;
            if (!entry.getValue().is(SkydockBlocks.ENGINE_TELEGRAPH.get())) continue;
            Vec3 at = ship.blockToWorld(Vec3.atCenterOf(entry.getKey()));
            if (at.distanceToSqr(bellAt) <= BELL_SPACING_SQ) continue;
            ShipCues.telegraphBell(level, at); answering++;
        }
        ServerPlayer pilot = ship.pilot == null ? null : server.getPlayerList().getPlayer(ship.pilot);
        if (pilot != null && pilot.level() == level && pilot.getEyePosition().distanceToSqr(bellAt) > BELL_SPACING_SQ) ShipCues.telegraphBell(level, pilot.getEyePosition());
    }
    /** The pilot rings the telegraph one step up or down; other deltas, non-pilots and steps within two ticks of the last are ignored. */
    public static void telegraph(ServerPlayer player, int delta) {
        Ship ship = piloting(player); MinecraftServer server = player.getServer();
        if ((delta != 1 && delta != -1) || ship == null || server == null) return;
        if (!Telegraph.ready(server.overworld().getGameTime(), ship.telegraphTick, 2)) return;
        String refusal = Telegraph.refusal(ship.moored, ship.engines, ship.telegraph);
        if (refusal != null) { refuse(player, refusal, server.overworld().getGameTime()); return; }
        stepTelegraph(server, ship, delta, player.getEyePosition());
    }
    private static void refuse(ServerPlayer player, String key, long now) {
        if (!Telegraph.ready(now, LAST_REFUSAL.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2), Telegraph.REFUSAL_GAP)) return;
        LAST_REFUSAL.put(player.getUUID(), now); tell(player, key);
    }
    /** The pilot sets the telegraph to a named step; only STOP is allowed when the ship cannot be driven. */
    public static void setTelegraph(ServerPlayer player, int step) {
        Ship ship = piloting(player); MinecraftServer server = player.getServer();
        if (ship == null || server == null) { tell(player, "message.skydock.hold_helm"); return; }
        Autopilot.onInput(server, ship, Autopilot.Input.TELEGRAPH);
        if (step != Telegraph.STOP) {
            String refusal = Telegraph.refusal(ship.moored, ship.engines, Telegraph.STOP);
            if (refusal != null) { tell(player, refusal); return; }
        }
        ship.cruise = false; ship.telegraph = Telegraph.clamp(step); ship.telegraphTick = server.overworld().getGameTime();
        ring(server, ship, player.getEyePosition()); ShipNetwork.syncPose(server, ship);
    }
    public static void toggleAltitudeHold(ServerPlayer player) {
        Ship ship = piloting(player); if (ship == null) { tell(player, "message.skydock.hold_helm"); return; }
        Autopilot.onInput(player.getServer(), ship, Autopilot.Input.TOGGLE);
        if (Double.isNaN(ship.holdAltitude)) { ship.holdAltitude = ship.pose.y(); tell(player, "message.skydock.altitude_hold_on", String.format(java.util.Locale.ROOT, "%.0f", ship.holdAltitude)); }
        else { ship.holdAltitude = Double.NaN; tell(player, "message.skydock.altitude_hold_off"); }
        ShipNetwork.syncPose(player.getServer(), ship);
    }
    public static void toggleHeadingLock(ServerPlayer player) {
        Ship ship = piloting(player); if (ship == null) { tell(player, "message.skydock.hold_helm"); return; }
        Autopilot.onInput(player.getServer(), ship, Autopilot.Input.TOGGLE);
        if (Double.isNaN(ship.headingLock)) { ship.headingLock = Navigation.snapHeading(ship.pose.yaw()); tell(player, "message.skydock.heading_lock_on", String.format(java.util.Locale.ROOT, "%.0f", ship.headingLock)); }
        else { ship.headingLock = Double.NaN; tell(player, "message.skydock.heading_lock_off"); }
        ShipNetwork.syncPose(player.getServer(), ship);
    }
    public static void tick(MinecraftServer server) {
        ShipSavedData data = SERVERS.get(server); if (data == null) return;
        JOINED.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        BOARDING.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) prepareBoarding(player);
        ServerLevel yard = server.getLevel(SHIPYARD);
        // Cannon shots land during the level ticks that follow this one, so the ships struck last tick are refreshed (mass, lift, fuel) once
        // here, before their physics, and go out with this tick's sync, however many shots landed.
        boolean struck = false;
        for (Ship ship : ShipDamage.drainStruck()) if (ShipEdits.editable(ship) && data.ships.get(ship.id) == ship) { refresh(server, ship); struck = true; }
        long tick = server.overworld().getGameTime();
        boolean awake = false, changed = false;
        if (tick % RESUME_TICKS == 0) resume(server, data);
        for (Ship ship : List.copyOf(data.ships.values())) {
            if (!ship.phase.equals("active")) continue;
            ServerLevel level = server.getLevel(ship.dimension); if (level == null) continue;
            if (ship.yardLost) { if (!ship.dormant) { releaseTickets(server, ship); ship.dormant = true; } continue; }
            if (ship.yardParked && (!ship.moored || ship.cruise || ship.pilot != null || !ship.seated.isEmpty()))
                wake(server, ship);
            // Spread the once-a-second work across ticks so a large fleet does not rescan all at once.
            if ((tick + Math.floorMod(ship.id.hashCode(), 20)) % 20 == 0) {
                boolean near = playerWithin(server, ship.dimension, ship.bounds(), ShipSleep.WAKE_RANGE);
                if (ship.dormant && near) track(server, ship);
                if (!ship.dormant) {
                    boolean approaching = ship.yardParked && playerWithin(server, ship.dimension, ship.hullWorldBounds(), ShipSleep.APPROACH_RANGE);
                    if (approaching) {
                        // Let the tickets bring the yard in before the next hull scan.
                        wake(server, ship);
                    } else {
                        forceTickets(server, ship);
                        if (!ship.yardParked) refresh(server, ship);
                    }
                    if (ship.yardLost) continue;
                    // A landed ship that never moves is not probed by physics; its ground may have gone.
                    if (ship.landed) ship.landed = Touchdown.stillLanded(ShipPhysics.skidClearances(level, ship, ship.pose));
                    // An unattended cruising ship would fly on for ever, loading chunks as it goes.
                    ship.unattendedTicks = ShipSleep.nextUnattended(playerWithin(server, ship.dimension, ship.hullWorldBounds(), ShipSleep.ATTEND_RANGE), ship.unattendedTicks);
                    // An NPC ship flies on its own: it never lapses and never sleeps (its director removes it instead).
                    if (lapses(ship)) {
                        ShipSleep.lapseDrive(ship, false, false, ship.unattendedTicks);
                        if (ShipSleep.cruiseLapses(false, false, ship.unattendedTicks)) Autopilot.lapse(server, ship);
                    }
                    // A parked yard holds no growing gardens (they keep it from parking), and its chunks are not loaded.
                    if (!ship.yardParked) Gardens.tick(server, yard, ship, tick);
                    if (lapses(ship)) {
                        boolean crewed = ship.pilot != null || !ship.seated.isEmpty() || BOARDING.values().stream().anyMatch(b -> b.ship.equals(ship.id));
                        // A sunk hull lying on the ground can fall no further. Only a ship that would otherwise sink is probed.
                        boolean grounded = ship.landed || (!ship.moored && ship.lift < ship.mass && ShipPhysics.grounded(level, ship));
                        boolean restful = ShipSleep.restful(crewed, ship.cruise, ship.telegraph != Telegraph.STOP || ship.autopilotMode != 0, ship.velocity.lengthSqr(), ship.moored, ship.lift, ship.mass, grounded);
                        ship.idleTicks = ShipSleep.nextIdle(restful, near, ship.idleTicks);
                        if (ShipSleep.sleeps(restful, near, ship.idleTicks)) { releaseTickets(server, ship); ship.dormant = true; }
                        else if (yard != null && !ship.yardParked) tryParkYard(data, yard, ship, tick, restful);
                    }
                }
            }
            if (ship.dormant) continue;
            if (!ship.yardParked) awake = true;
            ship.previousPose = ship.pose;
            if (ship.pilot != null) {
                ServerPlayer pilot = server.getPlayerList().getPlayer(ship.pilot);
                if (lapses(ship)) {
                    if (pilot == null && (ship.cruise || ship.telegraph != Telegraph.STOP)) ShipSleep.lapseDrive(ship, true, crewAboard(server, ship, null), ship.unattendedTicks);
                    if (pilot == null) Autopilot.lapse(server, ship);
                }
                if (pilot == null || !pilot.isAlive() || !permitted(pilot, ship) || pilot.level() != level || ship.pilotHelm == null ||
                        pilot.position().distanceToSqr(ship.blockToWorld(Vec3.atCenterOf(ship.pilotHelm))) > 36) ship.pilot = null;
            }
            if (ship.pilot == null) ship.pilotAnchor = null;
            if (ship.pilot == null || tick - ship.lastInputTick > 10) ship.throttle = ship.steering = ship.climb = 0;
            if (slideExpired(ship.pilot != null, tick, ship.slideTick)) ship.slide = 0;
            // After both expiries, so neither zeroes what the autopilot writes.
            Autopilot.tick(server, level, ship);
            ShipPhysics.step(server, level, ship);
            ship.history.accept(tick, ship.pose, ship.velocity, ship.yawVelocity);
            carry(level, ship, ship.previousPose);
            ShipDamage.ram(level, ship);
            if (!ship.yardParked && yard != null && tick % 10 == 0) returnLoose(yard, level, ship);
            if (tick % 2 == 0) {
                // Hands, hoppers and shots change a cannon's charges in the shipyard; only the cannons that flipped are sent, so barrels glow.
                // A live pirate's guns need no charges, so they always glow; its wreck's go dark.
                if (yard != null && !ship.yardParked) {
                    boolean primed = dev.skydock.gun.GunRules.primed(ship.kind, ship.wrecked);
                    Set<BlockPos> loaded = dev.skydock.gun.CannonBlockEntity.loaded(ship.cannonPositions(),
                            cell -> primed ? 1 : yard.getBlockEntity(ship.yard.offset(cell)) instanceof dev.skydock.gun.CannonBlockEntity cannon ? cannon.charges() : 0, ship.loadedCannons);
                    if (loaded != ship.loadedCannons) { dev.skydock.gun.GunNetwork.sendLoaded(server, ship, ship.loadedCannons, loaded); ship.loadedCannons = loaded; }
                }
                ShipNetwork.syncPose(server, ship, false);
            }
            // An NPC ship is never saved, so its flight never makes the ship data dirty.
            if (ship.kind == ShipKind.PLAYER) {
                SavedState state = new SavedState(ship.pose, ship.velocity, ship.phase, ship.moored, ship.cruise, ship.pilot, ship.seated.size(), ship.revision, ship.mass, ship.lift, ship.holdAltitude, ship.headingLock, ship.cruiseSpeed, ship.telegraph, ship.landed, ship.routeTable, ship.routeLeg);
                if (!state.equals(ship.savedState)) { ship.savedState = state; changed = true; }
            }
        }
        // Region tickets load chunks, but an empty dimension otherwise stops BE ticks after 300 ticks.
        if (yard != null && awake) yard.resetEmptyTime();
        // A block change aboard that no use resynced (a lamp going out on a scheduled tick after its lever) reaches players now, not with the refresh.
        boolean watched = yard != null && !HullWatch.SERVER.apply(data.ships.values(), yard::getBlockState,
                at -> yard.getBlockEntity(at) instanceof BlockEntity shown ? shown.getUpdateTag(server.registryAccess()) : null, tick).isEmpty();
        boolean hullsChanged = watched || struck;
        ShipInteractions.tick(server);
        if (tick % 20 == 0) ShipNetwork.syncPlayers(server);
        else { if (hullsChanged) ShipNetwork.syncHulls(server); ShipNetwork.syncMovedPlayers(server); }
        if (changed) data.setDirty();
    }
    /** Whether the drive lapses, the autopilot's end rules and sleep apply to {@code ship}: a player's ship, never an NPC one. */
    static boolean lapses(Ship ship) { return ship.kind == ShipKind.PLAYER; }
    private record SavedState(ShipPose pose, Vec3 velocity, String phase, boolean moored, boolean cruise, UUID pilot, int seated, int revision, double mass, double lift, double holdAltitude, double headingLock, double cruiseSpeed, int telegraph, boolean landed, BlockPos routeTable, int routeLeg) {}
    private static void tryParkYard(ShipSavedData data, ServerLevel yard, Ship ship, long tick, boolean restful) {
        ship.yardIdleTicks = ShipSleep.nextYardIdle(ship.yardIdleTicks, ship.moored, restful,
                ship.moored && restful && playerWithin(yard.getServer(), ship.dimension, ship.hullWorldBounds(), ShipSleep.PARK_RANGE));
        if (ship.yardIdleTicks < ShipSleep.PARK_AFTER || tick < data.nextYardRelease) return;
        ship.yardIdleTicks = 0;
        if (!ShipSleep.idleYard(yard, ship)) return;
        releaseYard(yard, ship);
        ship.yardParked = true;
        data.nextYardRelease = tick + ShipSleep.YARD_RELEASE_INTERVAL;
    }
    private static boolean playerWithin(MinecraftServer server, ResourceKey<Level> dimension, AABB box, double range) {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.level().dimension().equals(dimension) && box.distanceToSqr(player.position()) <= range * range) return true;
        return false;
    }
    /** Whether an online player other than {@code except} (null for none) rides the ship: seated, boarding, or standing on its deck. */
    private static boolean crewAboard(MinecraftServer server, Ship ship, UUID except) {
        if (BOARDING.entrySet().stream().anyMatch(b -> b.getValue().ship.equals(ship.id) && !b.getKey().equals(except))) return true;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (!player.getUUID().equals(except) && player.level().dimension().equals(ship.dimension) && (ship.seated.containsKey(player.getUUID()) || attachment(player).is(ship.id))) return true;
        return false;
    }
    /**
     * A player leaving the game who piloted, sat on or stood on a cruising ship turns its cruise off at once when no other crew is
     * aboard, so a pilot who released the helm before logging out does not leave the ship flying on. Players removed by a server
     * shutdown are not leaving the ship: cruise is saved as it was.
     */
    public static void playerLeft(ServerPlayer player) {
        LAST_REFUSAL.remove(player.getUUID()); LAST_GLIDE_PRESS.remove(player.getUUID()); dev.skydock.gun.PilotFire.forget(player.getUUID());
        MinecraftServer server = player.getServer(); ShipSavedData data = server == null || !server.isRunning() ? null : SERVERS.get(server); if (data == null) return;
        ShipAttachment attached = attachment(player); UUID id = player.getUUID();
        for (Ship ship : data.ships.values()) {
            if (!lapses(ship)) continue;
            boolean rode = id.equals(ship.pilot) || ship.seated.containsKey(id) || attached.is(ship.id);
            if ((ship.cruise || ship.telegraph != Telegraph.STOP) && rode) ShipSleep.lapseDrive(ship, true, crewAboard(server, ship, id), 0);
            if (ship.autopilot != null && Autopilot.lapses(ship.autopilot.mode()) && (id.equals(ship.pilot) || ShipSleep.cruiseLapses(rode, crewAboard(server, ship, id), 0))) Autopilot.end(server, ship, null);
        }
    }
    /** Tracking a hull needs the real-world chunks. Only using it needs its parked shipyard. */
    public static void track(MinecraftServer server, Ship ship) {
        if (!ship.dormant) return;
        ship.wokeAt = server.overworld().getGameTime();
        ship.dormant = false;
        ship.idleTicks = 0;
        forceTickets(server, ship);
    }
    /** Call before touching a ship's shipyard blocks. A parked ship still has its world entities. */
    public static void wake(MinecraftServer server, Ship ship) {
        ship.yardIdleTicks = 0;
        boolean parked = ship.yardParked;
        ship.yardParked = false;
        if (ship.dormant) track(server, ship);
        else if (parked) forceTickets(server, ship);
    }
    /** Whether every cell that held a block at the last refresh now reads air: the yard was deleted, not edited. False for a hull with no blocks. */
    static boolean hullVanished(Map<BlockPos, BlockState> hull, java.util.function.Function<BlockPos, BlockState> now) {
        boolean any = false;
        for (var entry : hull.entrySet()) if (!entry.getValue().isAir()) { if (!now.apply(entry.getKey()).isAir()) return false; any = true; }
        return any;
    }
    /** A railing's, conduit's, duct's or smokestack's connections as its yard neighbours now stand; any other state comes back unchanged. */
    private static BlockState resolvedConnections(BlockState state, BlockPos pos, ServerLevel yard) {
        if (state.is(SkydockBlocks.TIMBER_RAILING.get())) return FenceConnections.resolve(state, pos, yard::getBlockState, yard);
        BlockState linked = DuctBlock.resolve(BrassConduitBlock.resolve(state, pos, yard::getBlockState), pos, yard::getBlockState);
        return SmokestackBlock.resolve(linked, pos, yard::getBlockState);
    }
    /** Re-reads the hull from the shipyard. A hull that vanished whole keeps its stored states, and the ship is held dormant for an operator. */
    public static void refresh(MinecraftServer server, Ship ship) {
        ServerLevel yard = server.getLevel(SHIPYARD); if (yard == null) return;
        if (hullVanished(ship.blocks, p -> yard.getBlockState(ship.yard.offset(p)))) {
            if (!ship.yardLost) {
                Skydock.LOGGER.error("Ship {} from the dock at {} in {} lost every hull block from its shipyard region at {}; it stays dormant until an operator runs /skydock repair-yard {}",
                        ship.id, ship.dock.toShortString(), ship.dimension.location(), ship.yard.toShortString(), ship.id);
                ship.yardLost = true; releaseTickets(server, ship); ship.dormant = true;
            }
            return;
        }
        boolean changed = false; double oilTicks = 0, crystalTicks = 0; long bunkerTicks = 0;
        // For the engines on each shared store (furnace fuel, oil and crystals): the full-load ticks each holds itself and its burn rate in
        // furnace ticks per full-load tick. A turbine in a pack without fuel oil can burn nothing, so it is on no store.
        DoubleStream.Builder solidOwn = DoubleStream.builder(), oilOwn = DoubleStream.builder(), crystalOwn = DoubleStream.builder();
        DoubleStream.Builder solidRates = DoubleStream.builder(), oilRates = DoubleStream.builder(), crystalRates = DoubleStream.builder();
        HullStats stats = new HullStats(HullStats.Classifier.TAGS);
        for (var entry : ship.blocks.entrySet()) {
            BlockPos worldPos = ship.yard.offset(entry.getKey());
            BlockState now = yard.getBlockState(worldPos);
            BlockState connected = resolvedConnections(now, worldPos, yard);
            if (connected != now) {
                yard.setBlock(worldPos, connected, net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                        | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
                now = connected;
            }
            if (now != entry.getValue()) { entry.setValue(now); changed = true; }
            if (now.isAir()) continue;
            stats.add(now, false);
            if (HullStats.Classifier.TAGS.engine(now)) {
                EngineDesign design = EngineControllerBlock.design(now);
                double own = yard.getBlockEntity(worldPos) instanceof Burner engine ? engine.fuelTicks() : 0;
                if (design == null) { solidOwn.add(own); solidRates.add(1 / EngineTier.from(now).fuelEfficiency); }
                else switch (design.era()) {
                    case STEAM -> { solidOwn.add(own); solidRates.add(EngineControllerBlockEntity.burnPerTick(1, design)); }
                    case TURBINE -> { if (dev.skydock.engine.FuelOils.available()) { oilOwn.add(own); oilRates.add(EngineControllerBlockEntity.burnPerTick(1, design)); } }
                    case AETHER -> { crystalOwn.add(own); crystalRates.add(EngineControllerBlockEntity.burnPerTick(1, design)); }
                }
            } else if (now.is(SkydockBlocks.FUEL_BUNKERS)) {
                if (yard.getBlockEntity(worldPos) instanceof FuelBunkerBlockEntity bunker) bunkerTicks += bunker.burnTime();
            } else if (now.is(SkydockBlocks.OIL_TANKS)) {
                if (yard.getBlockEntity(worldPos) instanceof dev.skydock.engine.OilTankBlockEntity tank)
                    oilTicks += tank.amount() * dev.skydock.engine.FuelOils.energy(tank.fluid());
            } else if (now.is(SkydockBlocks.CRYSTAL_RACKS)) {
                if (yard.getBlockEntity(worldPos) instanceof dev.skydock.engine.CrystalRackBlockEntity rack)
                    crystalTicks += (double) rack.crystals() * FuelStores.CRYSTAL_TICKS;
            }
        }
        ship.mass = stats.mass(); ship.lift = stats.lift(); ship.cells = stats.liftSources(); ship.engines = stats.engines();
        if (ship.engines == 0) ship.telegraph = Telegraph.STOP;
        // Until the last engine runs dry: each burns its own fuel, then the bunkers, Oil Tanks or Crystal Racks it draws on, at its own rate.
        ship.endurance = DriveTelemetry.reported(DriveTelemetry.endurance(ship.engines,
                new DriveTelemetry.Store(solidOwn.build().toArray(), solidRates.build().toArray(), bunkerTicks),
                new DriveTelemetry.Store(oilOwn.build().toArray(), oilRates.build().toArray(), oilTicks),
                new DriveTelemetry.Store(crystalOwn.build().toArray(), crystalRates.build().toArray(), crystalTicks)), ship.wrecked);
        ServerLevel shipWorld = server.getLevel(ship.dimension);
        if (shipWorld != null) dev.skydock.part.EnvelopePops.fireCheck(server, shipWorld, ship);
        // syncPlayers later this tick resends only hulls whose revision moved; resync would resend every hull.
        if (changed) ship.revision++;
        // After the revision moves, so the skids are read from the hull as it now is.
        if (ship.landed && shipWorld != null) ship.landed = Touchdown.stillLanded(ShipPhysics.skidClearances(shipWorld, ship, ship.pose));
    }
    /** Re-pastes the ship's stored hull states into its shipyard region and wakes it; block-entity contents are not restored. Returns the blocks pasted. */
    public static int repairYard(MinecraftServer server, Ship ship) {
        ServerLevel yard = server.getLevel(SHIPYARD); if (yard == null) return 0;
        ship.yardLost = false; ship.dormant = true; wake(server, ship);
        int pasted = ShipTransfer.pasteStates(ship, yard);
        ship.revision++; refresh(server, ship); fleetChanged();
        ShipSavedData.get(server).setDirty(); ShipNetwork.resync(server);
        return pasted;
    }
    public static void carry(Level level, Ship ship, ShipPose previous) {
        List<Entity> riders = new ArrayList<>(level.getEntities((Entity) null,
                previous.toWorld(ship.collisionBounds()).inflate(ShipCollision.ATTACHMENT_HEIGHT + 1)));
        if (!level.isClientSide) BOARDING.forEach((id, boarding) -> {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (boarding.ship.equals(ship.id) && player != null && player.level() == level && !riders.contains(player)) riders.add(player);
        });
        for (Entity entity : riders) {
            ShipAttachment attachment = attachment(entity);
            if (!attachable(entity)) { attachment.detach(entity, false); continue; }
            boolean seated = ship.seated.containsKey(entity.getUUID());
            boolean piloting = entity.getUUID().equals(ship.pilot) && ship.pilotAnchor != null;
            Boarding boarding = level.isClientSide ? null : BOARDING.get(entity.getUUID());
            boolean joining = boarding != null && boarding.ship.equals(ship.id);
            boolean attached = attachment.is(ship.id);
            if (!seated && !piloting && !joining) {
                if (attachment.ship() != null && !attached) {
                    Ship other = findShip(level, attachment.ship());
                    if (other == null || ShipAttachment.strayed(other.collisionWorldBounds(), entity.position())) attachment.detach(entity, false);
                }
                if (attachment.ship() != null && !attached) continue;
                if (!attached && ShipCollision.grabs(ship, previous, entity.getBoundingBox(), ShipCollision.climber(entity))) {
                    attachment.attach(ship.id);
                    attached = true;
                }
                if (!attached) continue;
                if (!ShipCollision.holds(ship, previous, entity.getBoundingBox(), ShipCollision.climber(entity))) {
                    attachment.detach(entity, true);
                    continue;
                }
            } else attachment.attach(ship.id);
            Vec3 local = previous.toLocal(entity.position());
            Vec3 next = ship.pose.toWorld(local);
            if (seated) {
                // A seat holds its sitter at the cell centre; a cannon's crew stands behind its breech.
                BlockPos cell = ship.seated.get(entity.getUUID());
                next = ship.blockToWorld(Vec3.atLowerCornerOf(cell).add(CrewStation.offset(ship.state(cell))));
            }
            if (piloting) next = ship.blockToWorld(ship.pilotAnchor);
            if (joining) next = ship.blockToWorld(boarding.localFeet);
            Vec3 carrierVelocity = next.subtract(entity.position());
            entity.setPos(next);
            attachment.carried(carrierVelocity);
            if (attached && !seated && !piloting && !joining) {
                double turn = net.minecraft.util.Mth.wrapDegrees(ship.pose.yaw() - previous.yaw());
                Vec3 velocity = entity.getDeltaMovement();
                Vec3 horizontal = ShipPose.rotate(new Vec3(velocity.x, 0, velocity.z), turn);
                entity.setDeltaMovement(horizontal.x, velocity.y, horizontal.z);
            }
            if (level.isClientSide && entity instanceof Player player && player.isLocalPlayer()) {
                float turn = (float) net.minecraft.util.Mth.wrapDegrees(ship.pose.yaw() - previous.yaw());
                entity.setYRot(entity.getYRot() + turn);
            }
            if (seated || piloting || joining) {
                entity.fallDistance = 0;
                entity.setDeltaMovement(Vec3.ZERO);
                entity.setOnGround(true);
            }
        }
    }
    private static Set<ChunkPos> chunks(AABB box) {
        Set<ChunkPos> result = new HashSet<>();
        for (int x = net.minecraft.util.Mth.floor(box.minX) >> 4; x <= net.minecraft.util.Mth.floor(box.maxX) >> 4; x++)
            for (int z = net.minecraft.util.Mth.floor(box.minZ) >> 4; z <= net.minecraft.util.Mth.floor(box.maxZ) >> 4; z++) result.add(new ChunkPos(x, z));
        return result;
    }
    static void forceTickets(MinecraftServer server, Ship ship) {
        ServerLevel yard = server.getLevel(SHIPYARD), world = server.getLevel(ship.dimension); if (yard == null || world == null) return;
        if (!ship.yardParked) for (ChunkPos cp : yardChunks(ship)) yard.getChunkSource().addRegionTicket(TICKET, cp, 2, ship.id);
        // Lead along the velocity so a cruising hull finds its path already loaded.
        Set<ChunkPos> next = chunks(ship.bounds().inflate(16).expandTowards(ship.velocity.scale(40)));
        Set<ChunkPos> old = WORLD_TICKETS.getOrDefault(ship.id, Set.of());
        for (ChunkPos cp : old) if (!next.contains(cp)) world.getChunkSource().removeRegionTicket(TICKET, cp, 2, ship.id);
        for (ChunkPos cp : next) world.getChunkSource().addRegionTicket(TICKET, cp, 2, ship.id);
        WORLD_TICKETS.put(ship.id, next);
    }
    /** Adds or removes a ship-style region ticket on one chunk, under {@code key}; it lapses by itself like every ship ticket. */
    static void ticket(ServerLevel level, ChunkPos chunk, UUID key, boolean add) {
        if (add) level.getChunkSource().addRegionTicket(TICKET, chunk, 2, key);
        else level.getChunkSource().removeRegionTicket(TICKET, chunk, 2, key);
    }
    private static Set<ChunkPos> yardChunks(Ship ship) {
        return chunks(new AABB(ship.yard).expandTowards(ship.tier.width, ship.tier.height, ship.tier.length));
    }
    private static void releaseYard(ServerLevel yard, Ship ship) {
        for (ChunkPos cp : yardChunks(ship)) yard.getChunkSource().removeRegionTicket(TICKET, cp, 2, ship.id);
    }
    public static void releaseTickets(MinecraftServer server, Ship ship) {
        ServerLevel yard = server.getLevel(SHIPYARD), world = server.getLevel(ship.dimension);
        if (yard != null && !ship.yardParked) releaseYard(yard, ship);
        ship.yardIdleTicks = 0;
        if (world != null) for (ChunkPos cp : WORLD_TICKETS.getOrDefault(ship.id, Set.of())) world.getChunkSource().removeRegionTicket(TICKET, cp, 2, ship.id);
        WORLD_TICKETS.remove(ship.id);
    }
    // No client class references in the dedicated-server class loader.
    public static final class ClientShipAccess {
        public static java.util.function.Function<Level, Collection<Ship>> provider = l -> List.of();
        static Collection<Ship> ships(Level level) { return provider.apply(level); }
    }
}
