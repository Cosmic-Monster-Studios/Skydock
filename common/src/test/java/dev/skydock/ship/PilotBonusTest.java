package dev.skydock.ship;

import dev.skydock.block.*;
import dev.skydock.fuzz.Fuzz;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PilotBonusTest {
    private static FuelBurner tank(double ticks) { FuelBurner b = new FuelBurner(); b.remaining = ticks; return b; }
    @Test void aSpeedBonusRaisesTheSpeedLimit() {
        PilotAttributes.Bonus bonus = new PilotAttributes.Bonus(1.5, 1, 1);
        for (EngineTier tier : EngineTier.values()) for (boolean flank : new boolean[] {false, true})
            assertEquals(1.5 * ShipPhysics.speedLimit(tier.maxSpeed, flank, PilotAttributes.Bonus.NONE), ShipPhysics.speedLimit(tier.maxSpeed, flank, bonus), 1e-12);
    }
    @Test void doubleFuelEfficiencyHalvesTheBurn() {
        double load = ShipPhysics.burnLoad(1, 0, 1, false, false), efficient = ShipPhysics.pilotLoad(load, new PilotAttributes.Bonus(1, 1, 2));
        assertEquals(load / 2, efficient, 1e-12);
        FuelBurner a = tank(100), b = tank(100);
        assertTrue(a.burn(load, () -> 0)); assertTrue(b.burn(efficient, () -> 0));
        assertEquals((100 - a.remaining) / 2, 100 - b.remaining, 1e-12, "the efficient tank loses half as much");
        assertEquals(.8 * load, ShipPhysics.pilotLoad(load, new PilotAttributes.Bonus(1, 1, 1.25)), 1e-12, "1.25 burns 20% less");
    }
    @Test void aTurnBonusScalesTheTurnRate() {
        assertEquals(1.5 * FlightDynamics.turnRate(30000, 60), FlightDynamics.turnRate(30000, 60, 1.5), 1e-12);
    }
    @Test void noPilotFliesUnchanged() {
        assertSame(PilotAttributes.Bonus.NONE, PilotAttributes.Bonus.of(null, new Ship()), "no pilot needs no server lookup");
        Fuzz.check("no bonus is today's physics", 2000, (r, log) -> {
            double a = r.nextDouble() * 2 - 1, s = r.nextDouble() * 2 - 1, d = r.nextDouble() * 2 - 1, mass = r.nextDouble() * 200000, length = r.nextDouble() * 120;
            boolean c = r.nextBoolean(), flank = r.nextBoolean(); EngineTier tier = Fuzz.pick(r, EngineTier.values());
            log.append(a).append(' ').append(s).append(' ').append(d).append(' ').append(c).append(' ').append(flank).append(' ').append(tier);
            assertEquals(FlightDynamics.effectiveLoad(a, s, d, c) * (flank ? Telegraph.FLANK_FUEL : 1),
                    ShipPhysics.pilotLoad(ShipPhysics.burnLoad(a, s, d, c, flank), PilotAttributes.Bonus.NONE), 0);
            assertEquals(tier.maxSpeed * (flank ? Telegraph.FLANK_SPEED : 1), ShipPhysics.speedLimit(tier.maxSpeed, flank, PilotAttributes.Bonus.NONE), 0);
            assertEquals(FlightDynamics.turnRate(mass, length), FlightDynamics.turnRate(mass, length, PilotAttributes.Bonus.NONE.turnRate()), 0);
        });
    }
    @Test void bonusesAreCapped() {
        PilotAttributes.Bonus wild = new PilotAttributes.Bonus(40, 0, Double.NaN);
        assertEquals(PilotAttributes.MAX, wild.speed()); assertEquals(PilotAttributes.MIN, wild.turnRate()); assertEquals(1, wild.fuelEfficiency());
    }
}
