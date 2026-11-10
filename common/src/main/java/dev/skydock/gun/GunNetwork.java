package dev.skydock.gun;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import java.util.function.Consumer;

/** Deck gun protocol: the server tells nearby players where a shot landed, so their clients can spark it. */
public final class GunNetwork {
    public static final int HULL = 0, TERRAIN = 1, CREATURE = 2;
    /** Players this far from an impact see its sparks. */
    static final double HEARD_WITHIN = 128;
    public static Consumer<Impact> clientReceiver = ignored -> {};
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

    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT) {
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, Impact.TYPE, Impact.CODEC, (packet, context) -> context.queue(() -> clientReceiver.accept(packet)));
        } else NetworkManager.registerS2CPayloadType(Impact.TYPE, Impact.CODEC);
    }

    /** Sends {@code impact} to the players in {@code world} within {@value #HEARD_WITHIN} blocks of {@code worldPoint}. */
    public static void send(ServerLevel world, Vec3 worldPoint, Impact impact) {
        for (ServerPlayer player : world.players())
            if (player.distanceToSqr(worldPoint) <= HEARD_WITHIN * HEARD_WITHIN) NetworkManager.sendToPlayer(player, impact);
    }
}
