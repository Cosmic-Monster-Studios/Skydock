package dev.skydock.gun;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** The shot impact and loaded-cannon packets survive the wire, and the loaded set follows the cannons that flip. */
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
    @Test void loadedEventsRoundTrip() {
        UUID ship = UUID.randomUUID();
        for (GunNetwork.Loaded loaded : List.of(GunNetwork.Loaded.snapshot(ship, Set.of(new BlockPos(4, 1, 4), new BlockPos(-2, 3, 7))),
                GunNetwork.Loaded.snapshot(ship, Set.of()),
                new GunNetwork.Loaded(ship, false, Set.of(new BlockPos(1, 2, 3)), Set.of(new BlockPos(-5, 0, 9))))) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            GunNetwork.Loaded.CODEC.encode(buffer, loaded);
            assertEquals(loaded, GunNetwork.Loaded.CODEC.decode(buffer));
            assertEquals(0, buffer.readableBytes());
        }
    }
    @Test void onlyACannonThatFlipsIsSent() {
        UUID ship = UUID.randomUUID();
        BlockPos a = new BlockPos(1, 1, 1), b = new BlockPos(3, 1, 1), c = new BlockPos(5, 1, 1);
        assertNull(GunNetwork.Loaded.change(ship, Set.of(a, b), Set.of(b, a)), "an unchanged set sends nothing");
        GunNetwork.Loaded change = GunNetwork.Loaded.change(ship, Set.of(a, b), Set.of(b, c));
        assertEquals(new GunNetwork.Loaded(ship, false, Set.of(c), Set.of(a)), change, "one event carries just the cells that flipped");
        assertEquals(Set.of(b, c), change.applyTo(Set.of(a, b)));
    }
    @Test void aSnapshotReplacesWhatTheClientHeld() {
        UUID ship = UUID.randomUUID();
        BlockPos a = new BlockPos(1, 1, 1), b = new BlockPos(3, 1, 1);
        assertEquals(Set.of(b), GunNetwork.Loaded.snapshot(ship, Set.of(b)).applyTo(Set.of(a)));
        assertEquals(Set.of(), GunNetwork.Loaded.snapshot(ship, Set.of()).applyTo(Set.of(a, b)), "a stale glow goes out for a late joiner");
    }
}
