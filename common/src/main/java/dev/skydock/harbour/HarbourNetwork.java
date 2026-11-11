package dev.skydock.harbour;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import java.util.function.Consumer;

/**
 * The pump and gantry screens' protocol: the server sends the open screen its quote. The client asks for nothing here; its one request,
 * the screen's button, travels as a vanilla menu button click that {@link HarbourServiceMenu} re-validates.
 */
public final class HarbourNetwork {
    public static Consumer<Quote> clientReceiver = ignored -> {};
    private HarbourNetwork() {}

    /** The quote ({@link HarbourServices#quote}) for the screen open in container {@code containerId}. */
    public record Quote(int containerId, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Quote> TYPE = new Type<>(Skydock.id("harbour_quote"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Quote> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Quote::containerId, ByteBufCodecs.COMPOUND_TAG, Quote::data, Quote::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT)
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, Quote.TYPE, Quote.CODEC, (packet, context) -> context.queue(() -> clientReceiver.accept(packet)));
        else NetworkManager.registerS2CPayloadType(Quote.TYPE, Quote.CODEC);
    }

    public static void send(ServerPlayer player, int containerId, CompoundTag data) { NetworkManager.sendToPlayer(player, new Quote(containerId, data)); }
}
