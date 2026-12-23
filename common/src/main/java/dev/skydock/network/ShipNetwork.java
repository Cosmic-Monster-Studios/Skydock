package dev.skydock.network;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import dev.skydock.data.MassTable;
import dev.skydock.ship.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Consumer;

public final class ShipNetwork {
    public static final int CONTROL = 0, USE = 1, RELEASE = 2, HELLO = 3, CRUISE = 4, ALTITUDE_HOLD = 5, HEADING_LOCK = 6, TELEGRAPH = 7, SLIDE = 8, FIRE = 9, GLIDE = 10;
    public static Consumer<CompoundTag> clientReceiver = tag -> {};
    public static Consumer<ShipState> poseReceiver = state -> {};
    public static Consumer<Cells> cellsReceiver = cells -> {};
    private static final Map<UUID, Map<UUID, Integer>> sent = new HashMap<>();
    /**
     * Hull payloads are built once per revision and shared by every player that needs them. Each keeps the states it was
     * built from and those of the revision before it, so a player holding {@code previous} gets only the {@code delta}.
     * With no earlier revision known, {@code previous} equals {@code revision} and every send is a full hull. The full hull's
     * parts are built only when a player needs them, so a hull whose cells change tick after tick is not serialised whole each time.
     * {@code touched}: the cells the delta carries for what they show, kept so that a rebuild at the same revision carries them again.
     */
    private record HullParts(int revision, long built, Map<BlockPos, BlockState> states, java.util.function.Supplier<List<ListTag>> parts,
                             int previous, Map<BlockPos, BlockState> previousStates, Set<BlockPos> touched, int changed, List<ListTag> delta) {}
    private static final Map<UUID, HullParts> hulls = new HashMap<>();
    private record PoseSent(ShipState state, long tick) {}
    private static final Map<UUID, PoseSent> poses = new HashMap<>();
    private static final Map<UUID, Long> hellos = new HashMap<>();
    private static final double TRACK_RANGE = 256, UNTRACK_RANGE = 288;
    /** Where each player stood at their last sync. Moving farther than this between the once-a-second syncs syncs them at once. */
    static final double RESYNC_DISTANCE = 16;
    private record SyncedAt(ResourceKey<Level> dimension, Vec3 position) {}
    private static final Map<UUID, SyncedAt> syncedAt = new HashMap<>();
    /**
     * Per player, when each ship they hold went beyond {@code UNTRACK_RANGE}. The ship stays in their manifest for
     * {@code UNTRACK_GRACE} ticks after that, so crossing back over the edge does not send its whole hull again.
     */
    private static final Map<UUID, Map<UUID, Long>> leftRange = new HashMap<>();
    static final long UNTRACK_GRACE = 100;
    private static long deckMoveSequence;

    public record Snapshot(CompoundTag data) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(Skydock.id("snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.of((b, p) -> b.writeNbt(p.data), b -> new Snapshot(b.readNbt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record Input(int action, float thrust, float yaw, float vertical) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(Skydock.id("input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.action); b.writeFloat(p.thrust); b.writeFloat(p.yaw); b.writeFloat(p.vertical);
        }, b -> new Input(b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record Use(UUID ship, double tick, Vec3 eye, Vec3 ray) implements CustomPacketPayload {
        public static final Type<Use> TYPE = new Type<>(Skydock.id("use"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.of((b, p) -> {
            b.writeUUID(p.ship); b.writeDouble(p.tick);
            b.writeDouble(p.eye.x); b.writeDouble(p.eye.y); b.writeDouble(p.eye.z);
            b.writeDouble(p.ray.x); b.writeDouble(p.ray.y); b.writeDouble(p.ray.z);
        }, b -> new Use(b.readUUID(), b.readDouble(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), new Vec3(b.readDouble(), b.readDouble(), b.readDouble())));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record BoardReady(UUID ship) implements CustomPacketPayload {
        public static final Type<BoardReady> TYPE = new Type<>(Skydock.id("board_ready"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BoardReady> CODEC = StreamCodec.of((b, p) -> b.writeUUID(p.ship), b -> new BoardReady(b.readUUID()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record DeckMove(long sequence, UUID ship, double shipTime, Vec3 localFeet, boolean departing) implements CustomPacketPayload {
        public static final Type<DeckMove> TYPE = new Type<>(Skydock.id("deck_move"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DeckMove> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarLong(p.sequence); b.writeBoolean(p.ship != null);
            if (p.ship != null) {
                b.writeUUID(p.ship); b.writeDouble(p.shipTime);
                b.writeDouble(p.localFeet.x); b.writeDouble(p.localFeet.y); b.writeDouble(p.localFeet.z);
                b.writeBoolean(p.departing);
            }
        }, b -> {
            long sequence = b.readVarLong();
            if (!b.readBoolean()) return new DeckMove(sequence, null, 0, Vec3.ZERO, false);
            return new DeckMove(sequence, b.readUUID(), b.readDouble(),
                    new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readBoolean());
        });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    /**
     * What another mod's screen aboard will look up on the client: each cell's block, and its block entity's data as any chunk would
     * send it. {@code aboard} with no cells: the block in use is on a ship, and its screen will find nothing. Not {@code aboard}: the use is over.
     */
    public record Cells(boolean aboard, List<Cell> cells) implements CustomPacketPayload {
        public record Cell(BlockPos pos, BlockState state, CompoundTag data) {}
        public static final Type<Cells> TYPE = new Type<>(Skydock.id("cells"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Cells> CODEC = StreamCodec.of((b, p) -> {
            b.writeBoolean(p.aboard);
            b.writeCollection(p.cells, (to, cell) -> { to.writeBlockPos(cell.pos); to.writeVarInt(Block.getId(cell.state)); to.writeNbt(cell.data); });
        }, b -> new Cells(b.readBoolean(), b.readList(from -> new Cell(from.readBlockPos(), Block.stateById(from.readVarInt()), from.readNbt()))));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    /** Sent before a use of another mod's block aboard, so its screen finds {@code cells} of the shipyard on the client. An empty set still says the block is aboard. */
    public static void openCells(ServerPlayer player, ServerLevel yard, Set<BlockPos> cells) {
        List<Cells.Cell> sent = new ArrayList<>();
        for (BlockPos at : cells) {
            BlockEntity entity = yard.getBlockEntity(at);
            if (entity != null) sent.add(new Cells.Cell(at, yard.getBlockState(at), entity.getUpdateTag(yard.registryAccess()).copy()));
        }
        NetworkManager.sendToPlayer(player, new Cells(true, sent));
    }
    /** Sent once that use, or the screen it opened, is over. */
    public static void closeCells(ServerPlayer player) { NetworkManager.sendToPlayer(player, new Cells(false, List.of())); }
    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT) NetworkManager.registerReceiver(NetworkManager.Side.S2C, Cells.TYPE, Cells.CODEC,
                (packet, context) -> context.queue(() -> cellsReceiver.accept(packet)));
        else NetworkManager.registerS2CPayloadType(Cells.TYPE, Cells.CODEC);
        if (Platform.getEnvironment() == Env.CLIENT) NetworkManager.registerReceiver(NetworkManager.Side.S2C, Snapshot.TYPE, Snapshot.CODEC,
                (packet, context) -> context.queue(() -> clientReceiver.accept(packet.data)));
        else NetworkManager.registerS2CPayloadType(Snapshot.TYPE, Snapshot.CODEC);
        if (Platform.getEnvironment() == Env.CLIENT) NetworkManager.registerReceiver(NetworkManager.Side.S2C, ShipState.TYPE, ShipState.CODEC,
                (packet, context) -> context.queue(() -> poseReceiver.accept(packet)));
        else NetworkManager.registerS2CPayloadType(ShipState.TYPE, ShipState.CODEC);
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, BoardReady.TYPE, BoardReady.CODEC, (packet, context) -> context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player) ShipManager.completeBoarding(player, packet.ship);
        }));
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, DeckMove.TYPE, DeckMove.CODEC, (packet, context) -> context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player)
                ShipManager.receiveMovementFrame(player, new ShipMovementFrame.Frame(packet.sequence, packet.ship,
                        packet.shipTime, packet.localFeet, packet.departing));
        }));
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Use.TYPE, Use.CODEC, (packet, context) -> context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator())
                ShipInteractions.useViewed(player, packet.ship, packet.tick, packet.eye, packet.ray);
        }));
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Input.TYPE, Input.CODEC, (packet, context) -> context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) return;
            switch (packet.action) {
                case CONTROL -> ShipManager.control(player, packet.thrust, packet.yaw, packet.vertical);
                case USE -> ShipInteractions.useFromLook(player);
                case RELEASE -> ShipManager.release(player);
                case HELLO -> {
                    // The client says hello once per world join; a flood of them must not resend every hull.
                    long now = player.serverLevel().getGameTime();
                    Long last = hellos.put(player.getUUID(), now);
                    if (last != null && now - last < 40) return;
                    ShipManager.prepareBoarding(player); sent.remove(player.getUUID()); leftRange.remove(player.getUUID()); syncPlayer(player, true);
                }
                case CRUISE -> ShipManager.toggleCruise(player);
                case ALTITUDE_HOLD -> ShipManager.toggleAltitudeHold(player);
                case HEADING_LOCK -> ShipManager.toggleHeadingLock(player);
                case SLIDE -> ShipManager.slide(player, packet.thrust);
                case TELEGRAPH -> ShipManager.telegraph(player, (int) Math.signum(packet.yaw));
                case GLIDE -> ShipManager.glide(player);
                case FIRE -> dev.skydock.gun.PilotFire.fire(player, packet.thrust > .5f);
            }
        }));
    }
    private static void send(ServerPlayer player, CompoundTag data) { NetworkManager.sendToPlayer(player, new Snapshot(data)); }
    public static void input(int action, float thrust, float yaw, float vertical) { NetworkManager.sendToServer(new Input(action, thrust, yaw, vertical)); }
    public static void use(UUID ship, double tick, Vec3 eye, Vec3 ray) { NetworkManager.sendToServer(new Use(ship, tick, eye, ray)); }
    public static void boardReady(UUID ship) { NetworkManager.sendToServer(new BoardReady(ship)); }
    public static void deckMove(ShipMovementFrame.Frame frame) {
        frame = frame.withSequence(++deckMoveSequence);
        NetworkManager.sendToServer(new DeckMove(frame.sequence(), frame.ship(), frame.shipTime(), frame.localFeet(), frame.departing()));
    }
    public static void reset() { sent.clear(); hulls.clear(); poses.clear(); hellos.clear(); syncedAt.clear(); leftRange.clear(); }
    public static void correctDeck(ServerPlayer player, Ship ship, Vec3 localFeet) {
        CompoundTag msg = new CompoundTag();
        msg.putString("Kind", "deck_correction"); msg.putUUID("Id", ship.id);
        msg.putDouble("LocalX", localFeet.x); msg.putDouble("LocalY", localFeet.y); msg.putDouble("LocalZ", localFeet.z);
        send(player, msg);
    }
    public static void resync(MinecraftServer server) { sent.clear(); syncPlayers(server); }
    /** The players in {@code ship}'s dimension who hold it: those its hull has been sent to and who still track it. */
    public static List<ServerPlayer> trackers(MinecraftServer server, Ship ship) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Map<UUID, Integer> held = sent.get(player.getUUID());
            if (held != null && held.containsKey(ship.id) && player.level().dimension().equals(ship.dimension)) out.add(player);
        }
        return out;
    }
    public static void syncPlayers(MinecraftServer server) {
        sent.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        hellos.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        syncedAt.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        leftRange.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        Set<UUID> fleet = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) for (Ship ship : ShipManager.ships(level)) fleet.add(ship.id);
        hulls.keySet().retainAll(fleet); poses.keySet().retainAll(fleet);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) syncPlayer(player, true);
    }
    /**
     * Runs on the ticks between the once-a-second {@link #syncPlayers}: a player who teleported, respawned, changed dimension
     * or flew more than {@link #RESYNC_DISTANCE} since their last sync is synced now, so a hull they arrive beside reaches them
     * on the next tick rather than up to a second later. Players who stay put cost one map lookup and one distance each.
     * A player whose client has not said hello yet is left to the hello, which sends them every hull anyway.
     */
    public static void syncMovedPlayers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!hellos.containsKey(player.getUUID())) continue;
            SyncedAt last = syncedAt.get(player.getUUID());
            if (last == null || movedFar(last.dimension.equals(player.level().dimension()), last.position, player.position())) syncPlayer(player, false);
        }
    }
    /** Sends every player who has said hello the hulls whose revision moved since their last sync; the manifest only if the ships they hold changed. */
    public static void syncHulls(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) if (hellos.containsKey(player.getUUID())) syncPlayer(player, false);
    }
    /** Whether a ship that went out of range at {@code leftAt} is still held for the player at {@code now}. */
    static boolean heldOutOfRange(long leftAt, long now) { return now - leftAt <= UNTRACK_GRACE; }
    static boolean movedFar(boolean sameDimension, Vec3 synced, Vec3 now) {
        return !sameDimension || synced.distanceToSqr(now) > RESYNC_DISTANCE * RESYNC_DISTANCE;
    }
    /** With {@code always} false the manifest is sent only when the set of ships the player holds changed. */
    private static void syncPlayer(ServerPlayer player, boolean always) {
        syncedAt.put(player.getUUID(), new SyncedAt(player.level().dimension(), player.position()));
        Map<UUID, Integer> seen = sent.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        Map<UUID, Long> left = leftRange.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        Set<UUID> before = always ? Set.of() : Set.copyOf(seen.keySet());
        long now = player.getServer().overworld().getGameTime();
        ListTag manifest = new ListTag(); Set<UUID> active = new HashSet<>();
        for (Ship ship : ShipManager.ships(player.level())) {
            // A wider release range keeps a player on the boundary from receiving the whole hull again and again.
            boolean held = seen.containsKey(ship.id);
            double range = held ? UNTRACK_RANGE : TRACK_RANGE;
            if (ship.bounds().distanceToSqr(player.position()) > range * range) {
                // A hull that just went out of range is kept a few seconds, so a player who swings back over the edge
                // (a teleport there and back, a flight along it) does not get the whole hull sent again.
                if (!held || !heldOutOfRange(left.computeIfAbsent(ship.id, k -> now), now)) continue;
                active.add(ship.id); CompoundTag id = new CompoundTag(); id.putUUID("Id", ship.id); manifest.add(id);
                continue;
            }
            left.remove(ship.id);
            ShipManager.track(player.getServer(), ship);
            active.add(ship.id); CompoundTag id = new CompoundTag(); id.putUUID("Id", ship.id); manifest.add(id);
            Integer have = seen.get(ship.id);
            if (!Objects.equals(have, ship.revision)) {
                HullParts hull = hullParts(player.getServer(), ship);
                switch (HullDiff.plan(have, hull.previous, hull.revision, hull.changed, hull.states.size())) {
                    case DELTA -> sendShip(player, ship, "blocks_delta", hull.delta, hull.previous);
                    case FULL -> sendShip(player, ship, "blocks", hull.parts.get(), hull.previous);
                    case NONE -> {}
                }
                seen.put(ship.id, hull.revision);
                // A player who starts tracking the ship learns which barrels glow and how full each Oil Tank is; after that only changes reach them.
                if (have == null) { dev.skydock.gun.GunNetwork.sendLoadedSnapshot(player, ship); dev.skydock.engine.OilTankBlockEntity.sendLevels(player, ship); }
            }
        }
        seen.keySet().retainAll(active); left.keySet().retainAll(active);
        if (!always && active.equals(before)) return;
        CompoundTag msg = new CompoundTag(); msg.putString("Kind", "manifest"); msg.put("Ships", manifest);
        // The client's collision warnings go red only above the speed that breaks blocks here; with crash damage off, never.
        msg.putDouble("MinSpeed", player.serverLevel().getGameRules().getBoolean(ShipDamage.RULE) ? MassTable.collision().minSpeed() : Double.MAX_VALUE);
        send(player, msg);
    }
    /** Sends a full hull ({@code "blocks"}) or the cells changed since {@code from} ({@code "blocks_delta"}), in parts. */
    private static void sendShip(ServerPlayer player, Ship ship, String kind, List<ListTag> cells, int from) {
        int parts = cells.size();
        for (int part = 0; part < parts; part++) {
            CompoundTag msg = ship.save(player.registryAccess(), false);
            ShipManager.Boarding boarding = ShipManager.boarding(player);
            if (boarding != null && boarding.ship().equals(ship.id)) {
                msg.putBoolean("Boarding", true);
                msg.putDouble("BoardX", boarding.localFeet().x); msg.putDouble("BoardY", boarding.localFeet().y); msg.putDouble("BoardZ", boarding.localFeet().z);
            }
            // Hull refreshes can run before this tick's physics; stamp the pose, not the send time.
            msg.putLong("Tick", ship.history.latestTick(player.getServer().overworld().getGameTime()));
            msg.putString("Kind", kind); msg.putInt("Part", part); msg.putInt("Parts", parts);
            if (kind.equals("blocks_delta")) { msg.putInt("From", from); msg.putInt("To", ship.revision); }
            msg.put("CellsData", cells.get(part)); send(player, msg);
        }
    }
    /**
     * Cell lists in 256-block parts. Block-entity visuals can change without a revision, so a cached copy also ages out;
     * that rebuild keeps the previous revision, so the delta stays based on what players were last sent.
     */
    private static HullParts hullParts(MinecraftServer server, Ship ship) {
        long now = server.overworld().getGameTime();
        HullParts cached = hulls.get(ship.id);
        if (cached != null && cached.revision == ship.revision && now - cached.built < 200) return cached;
        Map<BlockPos, BlockState> states = new LinkedHashMap<>(ship.blocks);
        int previous = ship.revision; Map<BlockPos, BlockState> previousStates = null;
        if (cached != null && cached.revision != ship.revision) { previous = cached.revision; previousStates = cached.states; }
        else if (cached != null) { previous = cached.previous; previousStates = cached.previousStates; }
        // Parked hulls only have passive block entities with no update data.
        var yard = ship.yardParked() ? null : server.getLevel(ShipManager.SHIPYARD);
        Map<BlockPos, BlockState> changed = previousStates == null ? Map.of() : HullDiff.diff(previousStates, states, Blocks.AIR.defaultBlockState());
        Set<BlockPos> touched = ship.carry(changed.keySet());
        if (cached != null && cached.revision == ship.revision) touched.addAll(cached.touched);
        if (previousStates != null) changed = HullDiff.with(changed, touched, states);
        HullParts hull = new HullParts(ship.revision, now, states, com.google.common.base.Suppliers.memoize(() -> cellParts(server, yard, ship, states)), previous, previousStates,
                touched, changed.size(), cellParts(server, yard, ship, changed));
        hulls.put(ship.id, hull);
        return hull;
    }
    private static List<ListTag> cellParts(MinecraftServer server, ServerLevel yard, Ship ship, Map<BlockPos, BlockState> cells) {
        List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(cells.entrySet());
        List<ListTag> parts = new ArrayList<>();
        for (int part = 0; part < HullDiff.parts(blocks.size()); part++) {
            ListTag list = new ListTag();
            for (int i = part * 256; i < Math.min(blocks.size(), (part + 1) * 256); i++) {
                var e = blocks.get(i); CompoundTag entry = new CompoundTag();
                entry.putLong("Pos", e.getKey().asLong()); entry.putInt("State", Block.getId(e.getValue()));
                var be = yard == null || !e.getValue().hasBlockEntity() ? null : yard.getBlockEntity(ship.yard.offset(e.getKey()));
                if (be != null) entry.put("Data", be.getUpdateTag(server.registryAccess()).copy());
                list.add(entry);
            }
            parts.add(list);
        }
        return List.copyOf(parts);
    }
    public static void syncPose(MinecraftServer server, Ship ship) { syncPose(server, ship, true); }
    /** With {@code always} false, an unchanged ship only sends a heartbeat once a second instead of ten poses. */
    public static void syncPose(MinecraftServer server, Ship ship, boolean always) {
        long now = server.overworld().getGameTime();
        ShipState next = ShipState.of(ship, ship.history.latestTick(now));
        PoseSent last = poses.get(ship.id);
        if (!always && last != null && now - last.tick < 20 && last.state.sameMotion(next)) return;
        poses.put(ship.id, new PoseSent(next, now));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) if (player.level().dimension().equals(ship.dimension) && sent.getOrDefault(player.getUUID(), Map.of()).containsKey(ship.id)) NetworkManager.sendToPlayer(player, next);
    }
}
