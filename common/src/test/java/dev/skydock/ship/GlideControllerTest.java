package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlideControllerTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Glide.Craft SCOUT = new Glide.Craft(FlightDynamics.inertia(4000), 1, FlightDynamics.turnRate(4000, 16), 0, 0, 0, 0, 1, true);

    /** A fuelled one-engine ship at {@code pose}, moving at {@code velocity}. */
    private static Ship ship(ShipPose pose, Vec3 velocity) {
        Ship ship = new Ship();
        ship.pose = pose; ship.previousPose = pose; ship.velocity = velocity;
        ship.engines = 1; ship.endurance = 600;
        return ship;
    }

    @Test void theBerthHoldBeginsOnceTheRedockRulesHold() {
        Ship ship = ship(new ShipPose(0, 64, 3, 0), Vec3.ZERO);
        GlideController glide = new GlideController(new Glide.Target(Glide.Kind.BERTH, new ShipPose(0, 64, 0, 0)), null, 100);
        assertEquals(GlideController.Event.HOLD, glide.step(ship, SCOUT, 110).event());
        assertEquals(110, glide.holdSince());
        assertEquals(GlideController.Event.STEER, glide.step(ship, SCOUT, 111).event(), "the hold is announced once");
        assertEquals(110, glide.holdSince());
    }
    @Test void postArrivalIsReportedOnceAndThenHolds() {
        ShipPose at = new ShipPose(5, 64, 5, 30);
        Ship ship = ship(at, Vec3.ZERO);
        GlideController glide = new GlideController(new Glide.Target(Glide.Kind.POST, at), BlockPos.ZERO, 100);
        assertEquals(GlideController.Event.ARRIVED, glide.step(ship, SCOUT, 101).event());
        GlideController.Step next = glide.step(ship, SCOUT, 102);
        assertEquals(GlideController.Event.STEER, next.event(), "arrival is announced once");
        assertTrue(Math.abs(next.command().throttle()) < .05, "and the ship keeps station");
    }
    @Test void anArrivalMoorsOnlyWithAClampInReach() {
        assertEquals("message.skydock.glide_moored", GlideController.arrival(true, true));
        assertEquals("message.skydock.glide_no_clamp", GlideController.arrival(false, true));
        assertEquals("message.skydock.glide_no_clamp", GlideController.arrival(false, false));
        assertEquals("message.skydock.glide_cannot_moor", GlideController.arrival(true, false), "a clamp aboard but the post out of its reach");
    }
    @Test void twoMinutesEndAnyGlide() {
        GlideController glide = new GlideController(new Glide.Target(Glide.Kind.LANDING, new ShipPose(0, 60, 0, 0)), null, 100);
        Ship ship = ship(new ShipPose(0, 64, 0, 0), Vec3.ZERO);
        assertNotEquals(GlideController.Event.TIMEOUT, glide.step(ship, SCOUT, 100 + 2399).event());
        assertEquals(GlideController.Event.TIMEOUT, glide.step(ship, SCOUT, 100 + 2400).event());
    }
    @Test void aDryShipEndsABerthOrPostGlideButStillLands() {
        Ship ship = ship(new ShipPose(0, 70, 20, 0), Vec3.ZERO); ship.endurance = 0;
        ShipPose ahead = new ShipPose(0, 70, 0, 0);
        assertEquals(GlideController.Event.NO_FUEL, new GlideController(new Glide.Target(Glide.Kind.BERTH, ahead), null, 100).step(ship, SCOUT, 101).event());
        assertEquals(GlideController.Event.NO_FUEL, new GlideController(new Glide.Target(Glide.Kind.POST, ahead), BlockPos.ZERO, 100).step(ship, SCOUT, 101).event());
        assertEquals(GlideController.Event.STEER, new GlideController(new Glide.Target(Glide.Kind.LANDING, new ShipPose(0, 60, 20, 0)), null, 100).step(ship, SCOUT, 101).event());
    }
    @Test void aGlideStartsAtStopSoItsThrottleIsAnalogue() {
        Ship ship = ship(new ShipPose(0, 64, 8, 0), Vec3.ZERO); ship.cruise = true; ship.telegraph = Telegraph.FULL; ship.holdAltitude = 70; ship.headingLock = 90;
        GlideController.prepare(ship);
        assertFalse(ship.cruise); assertEquals(Telegraph.STOP, ship.telegraph); assertTrue(Double.isNaN(ship.holdAltitude)); assertTrue(Double.isNaN(ship.headingLock));
        assertEquals(.3, Telegraph.demand(ship.cruise, 0, .3f, ship.telegraph), 1e-6, "at STOP the telegraph passes the throttle through, never as a held W");
        assertEquals(-.3, Telegraph.demand(ship.cruise, 0, -.3f, ship.telegraph), 1e-6);
    }
}
