package dev.skydock.ship;

import dev.skydock.block.*;
import dev.skydock.fuzz.Fuzz;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DriveDemandTest {
    private static FuelBurner tank(double ticks) { FuelBurner b = new FuelBurner(); b.remaining = ticks; return b; }
    @Test void slowFromRestIsPoweredOnTheFirstTick() {
        double demand = Telegraph.demand(false, 0, 0f, Telegraph.SLOW);
        assertTrue(ShipPhysics.burnGate(false, 0f, 0, 0, demand), "the telegraph alone opens the gate");
        double load = ShipPhysics.burnLoad(0, 0, demand, false, false);
        assertEquals(.05, load, 1e-12, "the floor load applies from rest");
        assertTrue(tank(100).burn(load, () -> 0));
        Ship ship = new Ship(); ship.engines = 1; ship.telegraph = Telegraph.SLOW;
        assertFalse(ShipPhysics.settleDrive(ship, true, EngineTier.BRASS));
        assertTrue(ship.powered); assertEquals(EngineTier.BRASS, ship.bestTier); assertEquals(Telegraph.SLOW, ship.telegraph);
    }
    @Test void asternFromRestBurns() {
        double demand = Telegraph.demand(false, 0, 0f, Telegraph.ASTERN);
        assertEquals(-.5, demand); assertTrue(ShipPhysics.burnGate(false, 0f, 0, 0, demand));
        assertTrue(tank(100).burn(ShipPhysics.burnLoad(0, 0, demand, false, false), () -> 0));
    }
    @Test void aDryShipAtSlowDropsToStop() {
        double demand = Telegraph.demand(false, 0, 0f, Telegraph.SLOW);
        boolean burned = tank(0).burn(ShipPhysics.burnLoad(0, 0, demand, false, false), () -> 0);
        assertFalse(burned);
        Ship ship = new Ship(); ship.engines = 1; ship.telegraph = Telegraph.SLOW; ship.powered = true; ship.bestTier = EngineTier.BRASS;
        assertTrue(ShipPhysics.settleDrive(ship, ShipPhysics.burnGate(false, 0f, 0, 0, demand), null), "the flyer is told");
        assertEquals(Telegraph.STOP, ship.telegraph); assertFalse(ship.powered); assertNull(ship.bestTier);
    }
    @Test void heldWAtFlankStaysAtFlankAndDoublesTheBurn() {
        assertEquals(1, Telegraph.demand(false, 0, 1f, Telegraph.FLANK)); assertTrue(Telegraph.flank(false, 1f, Telegraph.FLANK));
        assertEquals(2, ShipPhysics.burnLoad(1, 0, 1, false, true), 1e-12); assertEquals(1, ShipPhysics.burnLoad(1, 0, 1, false, false), 1e-12);
    }
    @Test void atStopTheGateAndLoadAreTodays() {
        Fuzz.check("stop telegraph flies as before", 2000, (r, log) -> {
            float t = Fuzz.pick(r, -1f, -.4f, 0f, .0005f, .2f, 1f); double a = r.nextDouble() * 2 - 1, s = r.nextDouble() * 2 - 1; boolean c = r.nextInt(4) == 0;
            double demand = Telegraph.demand(c, a, t, Telegraph.STOP); log.append(t).append(' ').append(a).append(' ').append(s).append(' ').append(c);
            assertEquals(c ? a : t, demand, 0, "today's requested");
            assertEquals(c || Math.abs(t) > .001 || Math.abs(a) > .001 || Math.abs(s) > .01, ShipPhysics.burnGate(c, t, a, s, demand));
            assertEquals(FlightDynamics.effectiveLoad(a, s, t, c), ShipPhysics.burnLoad(a, s, demand, c, false), 1e-12);
        });
    }
    @Test void mooringClearsTheDriveTelemetry() {
        Ship ship = new Ship(); ship.velocity = new Vec3(.3, 0, 0); ship.yawVelocity = 1; ship.cruise = true; ship.telegraph = Telegraph.HALF;
        ship.appliedThrottle = .5; ship.appliedClimb = .2; ship.output = .5; ship.powered = true; ship.bestTier = EngineTier.BRASS;
        ShipPhysics.idle(ship);
        assertEquals(Vec3.ZERO, ship.velocity); assertEquals(0, ship.yawVelocity); assertFalse(ship.cruise); assertEquals(Telegraph.STOP, ship.telegraph);
        assertEquals(0, ship.appliedThrottle); assertEquals(0, ship.appliedClimb); assertEquals(0, ship.output); assertFalse(ship.powered); assertNull(ship.bestTier);
    }
}
