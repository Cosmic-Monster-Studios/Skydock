package dev.skydock.chart;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import dev.skydock.ship.Autopilot;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipInteractions;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/** Chart table protocol: the server sends the tiles round the ship and the table's route; the client asks for edits the server re-validates. */
public final class ChartNetwork {
    public static final int ADD = 0, MOVE = 1, REMOVE = 2, ALTITUDE = 3, SPEED = 4, ENGAGE = 5, STOP = 6, PER_PACKET = 4, PUSH_TICKS = 100;
    /** The largest altitude step one {@link #ALTITUDE} action applies, up or down. */
    static final int MAX_STEP = 64;
    public static Consumer<Tiles> tilesReceiver = ignored -> {};
    public static Consumer<State> stateReceiver = ignored -> {};
    /** Server only: per player, what of their last chart they hold and what they were sent lately. Kept across menu opens. */
    private static final Map<UUID, ChartStream> STREAMS = new HashMap<>();
    private ChartNetwork() {}

    /** A button or click on the chart screen; what {@code index}, {@code x}, {@code y} and {@code z} mean depends on {@code action}. */
    public record Action(int containerId, int action, int index, int x, int y, int z) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(Skydock.id("chart_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeVarInt(packet.containerId); buffer.writeVarInt(packet.action); buffer.writeVarInt(packet.index);
            buffer.writeVarInt(packet.x); buffer.writeVarInt(packet.y); buffer.writeVarInt(packet.z);
        }, buffer -> new Action(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** One tile's packed map colours, {@link ChartTiles#TILE_BYTES} of them. */
    public record Tile(int x, int z, byte[] colors) {}

    /**
     * Up to {@link ChartTiles#MAX_TILES} tiles of one chart, and every tile key the chart holds now. The server is the only judge of
     * which tiles exist: the client keeps exactly the held tiles it was sent and drops the rest.
     */
    public record Tiles(UUID chart, List<Long> held, List<Tile> tiles) implements CustomPacketPayload {
        public static final Type<Tiles> TYPE = new Type<>(Skydock.id("chart_tiles"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Tiles> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeUUID(packet.chart);
            buffer.writeVarInt(packet.held.size()); for (long key : packet.held) buffer.writeLong(key);
            buffer.writeVarInt(packet.tiles.size());
            for (Tile t : packet.tiles) { buffer.writeVarInt(t.x); buffer.writeVarInt(t.z); buffer.writeByteArray(t.colors); }
        }, buffer -> {
            UUID chart = buffer.readUUID();
            int heldCount = buffer.readVarInt();
            if (heldCount < 0 || heldCount > ChartTiles.MAX_TILES) throw new IllegalArgumentException("a chart holds " + heldCount + " tiles");
            List<Long> held = new ArrayList<>(heldCount);
            for (int i = 0; i < heldCount; i++) held.add(buffer.readLong());
            int count = buffer.readVarInt();
            if (count < 0 || count > ChartTiles.MAX_TILES) throw new IllegalArgumentException("a chart packet holds " + count + " tiles");
            List<Tile> tiles = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int x = buffer.readVarInt(), z = buffer.readVarInt();
                byte[] colors = buffer.readByteArray(ChartTiles.TILE_BYTES);
                if (colors.length != ChartTiles.TILE_BYTES) throw new IllegalArgumentException("a chart tile holds " + colors.length + " bytes");
                tiles.add(new Tile(x, z, colors));
            }
            return new Tiles(chart, List.copyOf(held), List.copyOf(tiles));
        });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The table's route and, aboard a ship, where the ship and its berth are. */
    public record State(int containerId, CompoundTag state) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Skydock.id("chart_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeVarInt(packet.containerId); buffer.writeNbt(packet.state);
        }, buffer -> {
            int containerId = buffer.readVarInt(); CompoundTag state = buffer.readNbt();
            return new State(containerId, state == null ? new CompoundTag() : state);
        });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT) {
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, Tiles.TYPE, Tiles.CODEC, (packet, context) -> context.queue(() -> tilesReceiver.accept(packet)));
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, State.TYPE, State.CODEC, (packet, context) -> context.queue(() -> stateReceiver.accept(packet)));
        } else {
            NetworkManager.registerS2CPayloadType(Tiles.TYPE, Tiles.CODEC);
            NetworkManager.registerS2CPayloadType(State.TYPE, State.CODEC);
        }
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Action.TYPE, Action.CODEC, (packet, context) -> context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player) handle(player, packet);
        }));
    }

    public static void send(int containerId, int action, int index, int x, int y, int z) { NetworkManager.sendToServer(new Action(containerId, action, index, x, y, z)); }

    /** Forgets what a player who left was sent. */
    public static void forget(ServerPlayer player) { STREAMS.remove(player.getUUID()); }
    /** Forgets every player's record when the server stops. */
    public static void clear() { STREAMS.clear(); }

    /** Sends a newly opened chart everything round the ship, then the route. */
    public static void opened(ServerPlayer player, ChartMenu menu) { push(player, menu); }

    /** Sends the tiles round the ship (or world table) the player lacks or holds an older revision of, within their byte budget, then the route. */
    static void push(ServerPlayer player, ChartMenu menu) {
        MinecraftServer server = player.server;
        Ship ship = ship(server, menu);
        if (player.level().dimension().equals(Level.OVERWORLD) && (menu.ship == null || ship != null)) {
            double x = ship != null ? ship.pose.x() : menu.local.getX() + .5, z = ship != null ? ship.pose.z() : menu.local.getZ() + .5;
            ChartData data = ChartData.get(server, menu.chart);
            ChartStream stream = STREAMS.computeIfAbsent(player.getUUID(), id -> new ChartStream());
            for (Tiles packet : packets(stream, menu.chart, data, x, z, server.getTickCount())) NetworkManager.sendToPlayer(player, packet);
        }
        sendState(player, menu, ship);
    }

    /**
     * One push's packets: the tiles the player lacks near {@code (x, z)}, {@link #PER_PACKET} to a packet, each naming every tile the
     * chart holds. When no tile is due but the chart's tiles changed since the player was last told, one packet carries the list alone.
     */
    static List<Tiles> packets(ChartStream stream, UUID chart, ChartData data, double x, double z, long now) {
        List<Long> keys = data.keys();
        List<Long> due = stream.take(chart, data, keys, data::revision, x, z, now);
        boolean changed = stream.tell(keys);
        List<Long> held = List.copyOf(keys);
        List<Tiles> out = new ArrayList<>();
        List<Tile> batch = new ArrayList<>(PER_PACKET);
        for (long key : due) {
            byte[] colors = data.tile(key);
            if (colors == null) continue;
            // A copy: an integrated server hands the payload over without encoding it.
            batch.add(new Tile(ChartTiles.tileX(key), ChartTiles.tileZ(key), colors.clone()));
            if (batch.size() == PER_PACKET) { out.add(new Tiles(chart, held, List.copyOf(batch))); batch.clear(); }
        }
        if (!batch.isEmpty() || (out.isEmpty() && changed)) out.add(new Tiles(chart, held, List.copyOf(batch)));
        return out;
    }

    /** The keys within one tile of {@code (x, z)} whose revision differs from what was sent; a tile never sent always differs. */
    static List<Long> toSend(Collection<Long> keys, ToIntFunction<Long> revision, Map<Long, Integer> sent, double x, double z) {
        int tileX = ChartTiles.tileOf((int) Math.floor(x)), tileZ = ChartTiles.tileOf((int) Math.floor(z));
        List<Long> out = new ArrayList<>();
        for (Long key : keys) {
            if (Math.abs((long) ChartTiles.tileX(key) - tileX) > 1 || Math.abs((long) ChartTiles.tileZ(key) - tileZ) > 1) continue;
            Integer was = sent.get(key);
            if (was == null || was != revision.applyAsInt(key)) out.add(key);
        }
        return out;
    }

    private static void handle(ServerPlayer player, Action action) {
        if (!(player.containerMenu instanceof ChartMenu menu) || menu.containerId != action.containerId) return;
        long now = player.server.getTickCount();
        if (menu.lastAction == now) return;
        // A ship's chart is only ever opened through the hull, so it must be the remote menu the hull recorded.
        if (menu.ship != null ? !ShipInteractions.validRemoteMenu(player, menu) : !ShipInteractions.menuStillValid(player, menu)) return;
        Ship ship = ship(player.server, menu);
        if (menu.ship != null && ship == null) return;
        ChartTableBlockEntity table = table(player, menu, ship);
        if (table == null) return;
        menu.lastAction = now;
        apply(player, menu, ship, table, action);
        sendState(player, menu, ship);
    }

    private static void apply(ServerPlayer player, ChartMenu menu, Ship ship, ChartTableBlockEntity table, Action action) {
        Level level = ship != null ? player.server.getLevel(ship.dimension) : player.level();
        if (level == null) return;
        int height = ship != null ? hullHeight(ship) : 0, index = action.index;
        boolean inRange = index >= 0 && index < table.waypoints().size();
        switch (action.action) {
            case ADD -> {
                if (table.waypoints().size() >= Route.MAX_WAYPOINTS || !level.getWorldBorder().isWithinBounds((double) action.x, (double) action.z)) return;
                int y = ship != null ? (int) Math.round(ship.pose.y()) : menu.local.getY();
                table.add(new BlockPos(action.x, Route.clampAltitude(y, level.getMinBuildHeight(), level.getMaxBuildHeight(), height), action.z));
            }
            case MOVE -> {
                if (inRange && level.getWorldBorder().isWithinBounds((double) action.x, (double) action.z)) table.move(index, action.x, action.z);
            }
            case REMOVE -> {
                if (!inRange) return;
                // The route notices an emptied table on its own next tick and ends there.
                if (flies(ship, menu)) ship.routeLeg = Route.legAfterRemove(ship.routeLeg, index);
                table.remove(index);
            }
            case ALTITUDE -> {
                if (inRange) table.raise(index, Math.clamp(action.y, -MAX_STEP, MAX_STEP), level.getMinBuildHeight(), level.getMaxBuildHeight(), height);
            }
            case SPEED -> {
                if (action.y >= Telegraph.SLOW && action.y <= Telegraph.FULL) table.routeSpeed(action.y);
            }
            case ENGAGE -> {
                if (ship == null) { ShipManager.tell(player, "message.skydock.route_not_launched"); return; }
                if (!ShipManager.permitted(player, ship)) { ShipManager.tell(player, "message.skydock.device_not_permitted"); return; }
                RouteController.engage(player, ship, menu.local, table);
            }
            case STOP -> {
                // Any table aboard may stop the ship's route, not only the one flying it.
                if (ship != null && ShipManager.permitted(player, ship)) RouteController.stop(player, ship);
            }
            default -> {}
        }
    }

    /** The route flags of a state packet: whether this table flies the ship's route, and whether any table aboard does (any table may stop it). */
    static void routeFlags(CompoundTag state, Ship ship, BlockPos local) {
        boolean flying = RouteController.flying(ship);
        state.putBoolean("RouteFlying", flying);
        state.putBoolean("Engaged", flying && local.equals(ship.routeTable));
    }

    /** What a menu's route flags were when its last state was sent, before any was. */
    static final int UNSENT = -1;

    /** The route flags as one number: 0 with no route, 1 when a route flies the ship, 2 more when this table flies it. */
    static int routeState(Ship ship, BlockPos local) {
        if (!RouteController.flying(ship)) return 0;
        return local.equals(ship.routeTable) ? 3 : 1;
    }

    /** Whether the route started or ended since the menu's last state ({@code sent}) went out, so the chart must hear of it now. */
    static boolean routeChanged(int sent, int now) { return sent != UNSENT && sent != now; }

    /** Sends the chart's state at once when its ship's route started or ended since the last, so its button never shows the old route. */
    static void watch(ServerPlayer player, ChartMenu menu) {
        Ship ship = ship(player.server, menu);
        if (routeChanged(menu.sentRoute, routeState(ship, menu.local))) sendState(player, menu, ship);
    }

    private static void sendState(ServerPlayer player, ChartMenu menu, Ship ship) {
        ChartTableBlockEntity table = table(player, menu, ship);
        if (table == null) return;
        CompoundTag state = new CompoundTag();
        ListTag waypoints = new ListTag();
        for (BlockPos w : table.waypoints()) {
            CompoundTag entry = new CompoundTag(); entry.putInt("X", w.getX()); entry.putInt("Y", w.getY()); entry.putInt("Z", w.getZ()); waypoints.add(entry);
        }
        state.put("Waypoints", waypoints);
        state.putInt("RouteSpeed", table.routeSpeed());
        routeFlags(state, ship, menu.local);
        menu.sentRoute = routeState(ship, menu.local);
        if (ship != null) {
            state.putDouble("ShipX", ship.pose.x()); state.putDouble("ShipZ", ship.pose.z()); state.putDouble("ShipYaw", ship.pose.yaw());
            if (ship.dock != null) { ShipPose berth = ship.homePose(); state.putDouble("BerthX", berth.x()); state.putDouble("BerthZ", berth.z()); }
        }
        NetworkManager.sendToPlayer(player, new State(menu.containerId, state));
    }

    /** The active ship a menu's table rides on; null for a world table or a ship that is gone or not flying. */
    private static Ship ship(MinecraftServer server, ChartMenu menu) {
        if (menu.ship == null) return null;
        Ship ship = ShipManager.get(server, menu.ship);
        return ship != null && ship.phase.equals("active") ? ship : null;
    }
    /** The menu's table, while it still shows the menu's chart. */
    private static ChartTableBlockEntity table(ServerPlayer player, ChartMenu menu, Ship ship) {
        Object be;
        if (menu.ship != null) {
            ServerLevel yard = player.server.getLevel(ShipManager.SHIPYARD);
            if (ship == null || yard == null) return null;
            be = yard.getBlockEntity(ship.yard.offset(menu.local));
        } else be = player.level().getBlockEntity(menu.local);
        return be instanceof ChartTableBlockEntity table && menu.chart.equals(table.chartId()) ? table : null;
    }
    private static boolean flies(Ship ship, ChartMenu menu) { return ship != null && menu.local.equals(ship.routeTable); }
    private static int hullHeight(Ship ship) { return (int) Math.ceil(ship.hullBounds().getYsize()); }
}
