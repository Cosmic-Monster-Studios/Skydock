package dev.skydock.network;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PartEventTest {
    @Test void aPartEventRoundTrips() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        var event = new PartNetwork.PartEvent(new UUID(1, 2), new BlockPos(3, -4, 5), PartNetwork.BELL, 7);
        PartNetwork.PartEvent.CODEC.encode(buffer, event);
        assertEquals(event, PartNetwork.PartEvent.CODEC.decode(buffer)); assertEquals(0, buffer.readableBytes());
    }
}
