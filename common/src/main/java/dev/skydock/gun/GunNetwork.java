package dev.skydock.gun;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import dev.skydock.network.ShipNetwork;
import dev.skydock.ship.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Deck gun protocol: the server tells nearby players where a shot landed, so their clients can spark it, and tells the players
 * tracking a launched ship which of its cannons hold a charge, so their barrels glow.
 */
public final class GunNetwork {
    public static final int HULL = 0, TERRAIN = 1, CREATURE = 2;
    /** Players this far from an impact see its sparks. */
    static final double HEARD_WITHIN = 128;
    public static Consumer<Impact> clientReceiver = ignored -> {};
    public static Consumer<Loaded> loadedReceiver = ignored -> {};
    private GunNetwork() {}

    /** Where a shot landed: for a hull hit, {@code point} is in {@code ship}'s block frame; otherwise {@code ship} is null and {@code point} is the world point. */
    public record Impact(UUID ship, Vec3 point, int kind) implements CustomPacketPayload {
        public static final Type<Impact> TYPE = new Type<>(Skydock.id("shot_impact"));
        public static final StreamCodec<FriendlyByteBuf, Impact> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeBoolean(packet.ship != null);
            if (packet.ship != null) buffer.writeUUID(packet.ship);
            buffer.writeDouble(packet.point.x); buffer.writeDouble(packet.point.y); buffer.writeDouble(packet.point.z);
            buffer.writeVarInt(packet.kind);
        }, buffer -> new Impact(buffer.readBoolean() ? buffer.readUUID() : null, new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * The loaded cannons aboard {@code ship}. A snapshot carries every loaded cell and replaces what the client held; otherwise
     * {@code loaded} are the cells that took a charge and {@code emptied} those that spent or lost their last one.
     */
    public record Loaded(UUID ship, boolean snapshot, Set<BlockPos> loaded, Set<BlockPos> emptied) implements CustomPacketPayload {
        public static final Type<Loaded> TYPE = new Type<>(Skydock.id("cannons_loaded"));
        public static final StreamCodec<FriendlyByteBuf, Loaded> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeUUID(packet.ship); buffer.writeBoolean(packet.snapshot);
            writeCells(buffer, packet.loaded); writeCells(buffer, packet.emptied);
        }, buffer -> new Loaded(buffer.readUUID(), buffer.readBoolean(), readCells(buffer), readCells(buffer)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        private static void writeCells(FriendlyByteBuf buffer, Set<BlockPos> cells) {
            buffer.writeVarInt(cells.size());
            for (BlockPos cell : cells) buffer.writeBlockPos(cell);
        }
        private static Set<BlockPos> readCells(FriendlyByteBuf buffer) {
            int count = buffer.readVarInt();
            Set<BlockPos> cells = new HashSet<>();
            for (int i = 0; i < count; i++) cells.add(buffer.readBlockPos());
            return Set.copyOf(cells);
        }
        /** Every cell of {@code loaded}, replacing whatever the client held. */
        public static Loaded snapshot(UUID ship, Set<BlockPos> loaded) { return new Loaded(ship, true, Set.copyOf(loaded), Set.of()); }
        /** The cells that changed between {@code before} and {@code after}; null when none did. */
        public static Loaded change(UUID ship, Set<BlockPos> before, Set<BlockPos> after) {
            Set<BlockPos> added = new HashSet<>(after); added.removeAll(before);
            Set<BlockPos> removed = new HashSet<>(before); removed.removeAll(after);
            return added.isEmpty() && removed.isEmpty() ? null : new Loaded(ship, false, Set.copyOf(added), Set.copyOf(removed));
        }
        /** What a client holding {@code held} holds after this message. */
        public Set<BlockPos> applyTo(Set<BlockPos> held) {
            if (snapshot) return loaded;
            Set<BlockPos> next = new HashSet<>(held); next.removeAll(emptied); next.addAll(loaded);
            return Set.copyOf(next);
        }
    }

    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT) {
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, Impact.TYPE, Impact.CODEC, (packet, context) -> context.queue(() -> clientReceiver.accept(packet)));
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, Loaded.TYPE, Loaded.CODEC, (packet, context) -> context.queue(() -> loadedReceiver.accept(packet)));
        } else {
            NetworkManager.registerS2CPayloadType(Impact.TYPE, Impact.CODEC);
            NetworkManager.registerS2CPayloadType(Loaded.TYPE, Loaded.CODEC);
        }
    }

    /** Tells the players tracking {@code ship} which of its cannons took or lost their charge since {@code before}; nothing when none did. */
    public static void sendLoaded(MinecraftServer server, Ship ship, Set<BlockPos> before, Set<BlockPos> after) {
        Loaded change = Loaded.change(ship.id, before, after);
        if (change == null) return;
        for (ServerPlayer player : ShipNetwork.trackers(server, ship)) NetworkManager.sendToPlayer(player, change);
    }
    /**
     * Tells {@code player}, who has just been sent {@code ship}'s whole hull, every loaded cannon aboard. An empty snapshot is
     * still sent to an armed ship's new tracker, since a client that kept the ship from before may hold a stale set.
     */
    public static void sendLoadedSnapshot(ServerPlayer player, Ship ship) {
        if (ship.loadedCannons.isEmpty() && ship.cannonPositions().isEmpty()) return;
        NetworkManager.sendToPlayer(player, Loaded.snapshot(ship.id, ship.loadedCannons));
    }

    /** Sends {@code impact} to the players in {@code world} within {@value #HEARD_WITHIN} blocks of {@code worldPoint}. */
    public static void send(ServerLevel world, Vec3 worldPoint, Impact impact) {
        for (ServerPlayer player : world.players())
            if (player.distanceToSqr(worldPoint) <= HEARD_WITHIN * HEARD_WITHIN) NetworkManager.sendToPlayer(player, impact);
    }
}
