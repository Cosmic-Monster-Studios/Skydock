package dev.skydock.gun;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** The shot impact packet survives the wire, with a struck ship or none. */
class GunNetworkTest {
    @Test void impactsRoundTripWithAndWithoutAShip() {
        for (GunNetwork.Impact impact : List.of(new GunNetwork.Impact(UUID.randomUUID(), new Vec3(3.25, 7.5, -1), GunNetwork.HULL),
                new GunNetwork.Impact(null, new Vec3(100, 64, -20), GunNetwork.TERRAIN))) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            GunNetwork.Impact.CODEC.encode(buffer, impact);
            assertEquals(impact, GunNetwork.Impact.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        }
    }
}
