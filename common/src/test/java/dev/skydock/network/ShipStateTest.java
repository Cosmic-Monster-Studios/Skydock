package dev.skydock.network;

import dev.skydock.block.EngineKind;
import dev.skydock.ship.Ship;
import dev.skydock.ship.Telegraph;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ShipStateTest {
    private static ShipState state(UUID pilot, Vec3 anchor, Map<UUID, BlockPos> seated) { return state(pilot, anchor, seated, ShipState.Drive.NONE); }
    private static ShipState state(UUID pilot, Vec3 anchor, Map<UUID, BlockPos> seated, ShipState.Drive drive) {
        return new ShipState(UUID.randomUUID(), 123456L, 100.25, 80.5, -300.125, 271.5, new Vec3(.25, -.5, 1.5), 1.25,
                true, 0.75, false, true, pilot, anchor, seated, 640, 700.5, Double.NaN, Double.NaN, drive);
    }
    private static ShipState roundTrip(ShipState state) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ShipState.CODEC.encode(buf, state);
        ShipState decoded = ShipState.CODEC.decode(buf);
        assertEquals(0, buf.readableBytes());
        return decoded;
    }
    @Test void landedTravelsInTheFlagByte() {
        ShipState base = state(UUID.randomUUID(), new Vec3(2.5, 1, 4.5), Map.of());
        ShipState landed = new ShipState(base.id(), base.tick(), base.x(), base.y(), base.z(), base.yaw(), base.velocity(), base.yawVelocity(),
                base.cruise(), base.cruiseSpeed(), base.moored(), base.blocked(), base.pilot(), base.pilotAnchor(), base.seated(), base.mass(),
                base.lift(), base.holdAltitude(), base.headingLock(), new ShipState.Drive(Telegraph.FULL, true, 2, 0, 1.0, 600, true));
        assertEquals(landed, roundTrip(landed));
        assertTrue(roundTrip(landed).drive().landed());
        assertFalse(base.sameMotion(landed), "landing sends a pose at once");
        FriendlyByteBuf a = new FriendlyByteBuf(Unpooled.buffer()), b = new FriendlyByteBuf(Unpooled.buffer());
        ShipState.CODEC.encode(a, base); ShipState.CODEC.encode(b, landed);
        assertEquals(a.readableBytes(), b.readableBytes(), "LANDED is a flag bit, not a field");
        Ship server = new Ship(), client = new Ship(); server.landed = true;
        ShipState.Drive.of(server).apply(client);
        assertTrue(client.landed);
    }
    @Test void roundTripsEveryField() {
        Map<UUID, BlockPos> seated = new LinkedHashMap<>();
        seated.put(UUID.randomUUID(), new BlockPos(3, 4, 5)); seated.put(UUID.randomUUID(), new BlockPos(-1, 2, 9));
        ShipState state = state(UUID.randomUUID(), new Vec3(2.5, 1, 4.5), seated);
        assertEquals(state, roundTrip(state));
        ShipState held = new ShipState(state.id(), 7, 1, 2, 3, 4, Vec3.ZERO, 0, false, 0, true, false, null, null, Map.of(), 1, 2, 96.5, 45, ShipState.Drive.NONE);
        assertEquals(held, roundTrip(held));
    }
    @Test void loadedCannonsRoundTripAndSendAtOnce() {
        ShipState empty = state(null, null, Map.of());
        assertEquals(Set.of(), empty.loaded(), "the old constructor carries no loaded cannons");
        ShipState loaded = new ShipState(empty.id(), empty.tick(), empty.x(), empty.y(), empty.z(), empty.yaw(), empty.velocity(), empty.yawVelocity(),
                empty.cruise(), empty.cruiseSpeed(), empty.moored(), empty.blocked(), null, null, Map.of(), empty.mass(), empty.lift(),
                empty.holdAltitude(), empty.headingLock(), empty.drive(), Set.of(new BlockPos(4, 1, 4), new BlockPos(-2, 3, 7)));
        assertEquals(loaded, roundTrip(loaded));
        assertFalse(empty.sameMotion(loaded), "loading or emptying a cannon sends a pose at once");
        Ship client = new Ship();
        roundTrip(loaded).apply(client);
        assertEquals(Set.of(new BlockPos(4, 1, 4), new BlockPos(-2, 3, 7)), client.loadedCannons);
        roundTrip(empty).apply(client);
        assertEquals(Set.of(), client.loadedCannons);
    }
    @Test void roundTripsWithoutPilot() {
        ShipState state = state(null, null, Map.of());
        assertEquals(state, roundTrip(state));
    }
    @Test void encodedSizeIsSmall() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ShipState.CODEC.encode(buf, state(UUID.randomUUID(), new Vec3(2.5, 1, 4.5), Map.of()));
        assertTrue(buf.readableBytes() <= 128, "pose packet is " + buf.readableBytes() + " bytes");
        assertEquals(122, buf.readableBytes(), "F1 adds four bytes to the 117-byte fixture, the loaded-cannon count one more");
    }
    @Test void sameMotionIgnoresOnlyTheTick() {
        ShipState a = state(null, null, Map.of());
        assertTrue(a.sameMotion(new ShipState(a.id(), a.tick() + 20, a.x(), a.y(), a.z(), a.yaw(), a.velocity(), a.yawVelocity(), a.cruise(),
                a.cruiseSpeed(), a.moored(), a.blocked(), null, null, Map.of(), a.mass(), a.lift(), Double.NaN, Double.NaN, ShipState.Drive.NONE)));
        assertFalse(a.sameMotion(new ShipState(a.id(), a.tick(), a.x() + 1, a.y(), a.z(), a.yaw(), a.velocity(), a.yawVelocity(), a.cruise(),
                a.cruiseSpeed(), a.moored(), a.blocked(), null, null, Map.of(), a.mass(), a.lift(), Double.NaN, Double.NaN, ShipState.Drive.NONE)));
    }
    @Test void driveRoundTripsEveryTelegraphTierAndMode() {
        for (int telegraph = -1; telegraph <= 4; telegraph++) for (int tier = -1; tier <= 3; tier++) for (int mode = 0; mode <= 3; mode++)
            for (double output : new double[] {-1, -64 / 127.0, 0, 38 / 127.0, 1}) for (int endurance : new int[] {0, 1200, 65_534, 65_535}) {
                ShipState s = state(null, null, Map.of(), new ShipState.Drive(telegraph, tier >= 0, tier, mode, output, endurance));
                assertEquals(s, roundTrip(s), s.drive().toString());
            }
    }
    private static ShipState withDrive(ShipState a, ShipState.Drive drive) {
        return new ShipState(a.id(), a.tick(), a.x(), a.y(), a.z(), a.yaw(), a.velocity(), a.yawVelocity(), a.cruise(), a.cruiseSpeed(), a.moored(), a.blocked(),
                null, null, Map.of(), a.mass(), a.lift(), Double.NaN, Double.NaN, drive);
    }
    @Test void sameMotionComparesTheDrive() {
        ShipState a = state(null, null, Map.of());
        assertFalse(a.sameMotion(withDrive(a, new ShipState.Drive(1, false, -1, 0, 0, 65535))), "only the drive differs");
        assertTrue(a.sameMotion(withDrive(a, ShipState.Drive.NONE)));
    }
    @Test void theDriveIsQuantisedSoItRoundTripsExactly() {
        Ship ship = new Ship(); ship.telegraph = Telegraph.HALF; ship.output = .3; ship.powered = true; ship.bestKind = EngineKind.TURBINE; ship.endurance = 900;
        assertEquals(new ShipState.Drive(Telegraph.HALF, true, 2, 0, 38 / 127.0, 900), ShipState.Drive.of(ship));
        Ship client = new Ship(); ShipState.Drive.of(ship).apply(client);
        assertEquals(Telegraph.HALF, client.telegraph); assertTrue(client.powered); assertEquals(EngineKind.TURBINE, client.bestKind); assertEquals(900, client.endurance);
        ship.powered = false; assertEquals(-1, ShipState.Drive.of(ship).bestKind(), "a kind means something only while POWERED");
    }
    @Test void oldKindsKeepPlanOnesDriveByte() {
        for (int telegraph = -1; telegraph <= 4; telegraph++) for (int kind = -1; kind <= 3; kind++) for (int autopilot = 0; autopilot <= 3; autopilot++) {
            ShipState.Drive d = new ShipState.Drive(telegraph, kind >= 0, kind, autopilot, 0, 65535);
            int planOne = (telegraph + 1) | (Math.clamp(kind, 0, 3) << 3) | (autopilot << 5);     // plan 1's driveByte
            assertEquals(planOne, d.driveByte(), d.toString());
            assertEquals(d, ShipState.Drive.read(kind >= 0 ? 32 : 0, planOne, 0, 65535), d.toString());
        }
    }
    @Test void everyKindRoundTripsThroughTheDriveByte() {
        for (EngineKind kind : EngineKind.values()) {
            ShipState.Drive d = new ShipState.Drive(Telegraph.FULL, true, kind.ordinal(), 2, 0, 900);
            assertTrue(d.driveByte() >= 0 && d.driveByte() <= 255, kind.name());
            assertEquals(d, ShipState.Drive.read(32, d.driveByte(), 0, 900), kind.name());
        }
    }
}
