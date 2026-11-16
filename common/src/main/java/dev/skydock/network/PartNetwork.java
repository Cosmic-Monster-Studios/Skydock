package dev.skydock.network;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import dev.skydock.ship.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Events of a part aboard a launched ship (a bell rung, a cannon fired, an Oil Tank's sight glass at a new level), sent to every player tracking the ship rather than
 * resending its hull. In the world the same ids travel as block events to the part's {@link dev.skydock.block.PartBlockEntity}.
 */
public final class PartNetwork {
    public static final int BELL = 1, CANNON_FIRE = 2, OIL_LEVEL = 3;
    public static Consumer<PartEvent> clientReceiver = ignored -> {};
    private PartNetwork() {}

    /** {@code event} happened to the part at {@code cell} aboard {@code ship}; {@code data} is the event's own detail. */
    public record PartEvent(UUID ship, BlockPos cell, int event, int data) implements CustomPacketPayload {
        public static final Type<PartEvent> TYPE = new Type<>(Skydock.id("part_event"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PartEvent> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeUUID(packet.ship); buffer.writeBlockPos(packet.cell); buffer.writeVarInt(packet.event); buffer.writeVarInt(packet.data);
        }, buffer -> new PartEvent(buffer.readUUID(), buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT) {
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, PartEvent.TYPE, PartEvent.CODEC, (packet, context) -> context.queue(() -> clientReceiver.accept(packet)));
        } else NetworkManager.registerS2CPayloadType(PartEvent.TYPE, PartEvent.CODEC);
    }

    /** Tells every player tracking {@code ship} that {@code event} happened at {@code cell}. */
    public static void send(MinecraftServer server, Ship ship, BlockPos cell, int event, int data) {
        PartEvent packet = new PartEvent(ship.id, cell.immutable(), event, data);
        for (ServerPlayer player : ShipNetwork.trackers(server, ship)) NetworkManager.sendToPlayer(player, packet);
    }

    /** Tells {@code player} alone, who has just been sent {@code ship}'s hull, the state {@code event} carries for the part at {@code cell}. */
    public static void sendTo(ServerPlayer player, Ship ship, BlockPos cell, int event, int data) {
        NetworkManager.sendToPlayer(player, new PartEvent(ship.id, cell.immutable(), event, data));
    }
}
