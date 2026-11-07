package dev.skydock.ship;

import dev.skydock.fuzz.Fuzz;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.skydock.ship.StandIns.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandlingTest {
    @BeforeAll static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void finsNeedAirflowAndSideNozzlesShareTheirCap() {
        assertEquals(.25, Handling.airflow(0)); assertEquals(.5, Handling.airflow(.1), 1e-12); assertEquals(1, Handling.airflow(.2)); assertEquals(1, Handling.airflow(.6));
        assertEquals(.25, Handling.airflow(-1)); assertEquals(.25, Handling.airflow(Double.NaN));
        assertEquals(1.15, Handling.turnFactor(1, 1, 0), 1e-12); assertEquals(1.6, Handling.turnFactor(4, 1, 0), 1e-12); assertEquals(1.6, Handling.turnFactor(9, 1, 0), 1e-12);
        assertEquals(1.15, Handling.turnFactor(4, .25, 0), 1e-12); assertEquals(1, Handling.turnFactor(0, 1, 0)); assertEquals(1, Handling.turnFactor(-2, 1, -3));
        assertEquals(1.3, Handling.turnFactor(0, .25, 2), 1e-12);                  // a jet needs no airflow
        assertEquals(1.45, Handling.turnFactor(2, .5, 2), 1e-12);
        assertEquals(1.6, Handling.turnFactor(4, 1, 2), 1e-12);                    // one shared cap (C39)
        assertEquals(2.88, Math.min(Handling.MAX_TURN, 1.8 * Handling.turnFactor(4, 1, 0)), 1e-12);
    }

    @Test void stabiliserAuthorityScalesWithMass() {
        assertEquals(.5, Handling.authority(2, 100_000), 1e-12);                   // two on a 100,000 kg Dreadnought
        assertEquals(1, Handling.authority(1, 25_000)); assertEquals(1, Handling.authority(1, 20_000)); assertEquals(0, Handling.authority(0, 5_000));
        assertEquals(1, Handling.authority(2, 0)); assertEquals(1, Handling.authority(2, -5)); assertEquals(0, Handling.authority(2, Double.NaN)); assertEquals(0, Handling.authority(-1, 5_000));
        assertEquals(.24, Handling.lateralDamping(1), 1e-12); assertEquals(.45, Handling.settleStep(1), 1e-12); assertEquals(.24, Handling.rampStep(1), 1e-12);
        assertEquals(.365, Handling.settleStep(.5), 1e-12); assertEquals(.21, Handling.rampStep(.5), 1e-12);
    }

    @Test void liftNozzlesHelpClimbAndSlowTheSinkOnlyWhenPowered() {
        assertEquals(.06, Handling.climbAuthority(1, 0, true), 1e-12); assertEquals(.16, Handling.climbAuthority(5, 0, false), 1e-12);
        assertEquals(.12, Handling.climbAuthority(1, 2, true), 1e-12); assertEquals(.18, Handling.climbAuthority(1, 10, true), 1e-12);
        assertEquals(.06, Handling.climbAuthority(1, 2, false), 1e-12); assertEquals(.28, Handling.climbAuthority(10, 4, true), 1e-12);
        assertEquals(-.06, Handling.sink(-.5, 0, true), 1e-12); assertEquals(-.18, Handling.sink(-2, 0, true), 1e-12);
        assertEquals(-.135, Handling.sink(-2, 2, true), 1e-12); assertEquals(-.09, Handling.sink(-2, 8, true), 1e-12); assertEquals(-.18, Handling.sink(-2, 4, false), 1e-12);
        assertEquals(.016, Handling.slideAcceleration(2, .5), 1e-12); assertEquals(.02, Handling.slideAcceleration(10, 1), 1e-12); assertEquals(0, Handling.slideAcceleration(0, .5));
    }

    @Test void handlingCountsTheHullsParts() {
        HullStats stats = HullStats.of(List.of(FIN, FIN, FIN, STABILISER, STABILISER,
                nozzle(Direction.EAST), nozzle(Direction.WEST), nozzle(Direction.DOWN), nozzle(Direction.SOUTH)), StandIns.CLASSIFIER);
        assertEquals(new Handling(3, 2, 2, 1, .5), Handling.of(stats, 100_000));
        assertEquals(Handling.NONE, Handling.of(HullStats.of(List.of(PLANKS), StandIns.CLASSIFIER), 10));
    }

    @Test void zeroPartsReproduceTodaysLiteralsExactly() {
        Fuzz.check("Handling identity", 20000, (r, log) -> {
            double mass = r.nextDouble() * 300_000, length = 1 + r.nextDouble() * 95, v = r.nextDouble() * .7;
            double b = -3 + r.nextDouble() * 11, steer = r.nextDouble() * 2 - 1;
            boolean powered = r.nextBoolean();
            log.append("mass=").append(mass).append(" length=").append(length).append(" v=").append(v)
                    .append(" buoyancy=").append(b).append(" steer=").append(steer).append(" powered=").append(powered);
            double factor = Handling.turnFactor(0, Handling.airflow(v), 0);
            assertEquals(1.0, factor, 0);
            double rate = FlightDynamics.turnRate(mass, length);
            assertEquals(rate, Math.min(Handling.MAX_TURN, rate * factor), 0);
            assertEquals(steer, steer / factor, 0);
            double k = Handling.authority(0, mass);
            assertEquals(.12, Handling.lateralDamping(k), 0);
            assertEquals(.28, Handling.settleStep(k), 0);
            assertEquals(.18, Handling.rampStep(k), 0);
            assertEquals(Math.min(.16, .035 + b * .025), Handling.climbAuthority(b, 0, powered), 0);
            assertEquals(Math.max(-.18, b * .12), Handling.sink(b, 0, powered), 0);
        });
    }

    @Test void handlingStaysInRangeForAnyInput() {
        Fuzz.check("Handling ranges", 20000, (r, log) -> {
            int fins = Fuzz.edgyInt(r), stabilisers = Fuzz.edgyInt(r), side = Fuzz.edgyInt(r), lift = Fuzz.edgyInt(r);
            double mass = Fuzz.edgyDouble(r), length = Fuzz.edgyDouble(r), v = Fuzz.edgyDouble(r);
            double b = (r.nextDouble() * 2 - 1) * 1e6;
            boolean powered = r.nextBoolean();
            double finiteMass = Double.isFinite(mass) ? Math.abs(mass) : 0, inertia = FlightDynamics.inertia(finiteMass);
            log.append("fins=").append(fins).append(" stabilisers=").append(stabilisers).append(" side=").append(side).append(" lift=").append(lift)
                    .append(" mass=").append(mass).append(" length=").append(length).append(" v=").append(v)
                    .append(" buoyancy=").append(b).append(" powered=").append(powered);
            double k = Handling.authority(stabilisers, mass), airflow = Handling.airflow(v), factor = Handling.turnFactor(fins, airflow, side);
            assertTrue(k >= 0 && k <= 1, "authority " + k);
            assertTrue(airflow >= .25 && airflow <= 1, "airflow " + airflow);
            assertTrue(factor >= 1 && factor <= 1.6, "turn factor " + factor);
            if (Double.isFinite(length))    // a negative mass makes turnRate NaN, so it takes the same |finite mass| as inertia
                assertTrue(Math.min(Handling.MAX_TURN, FlightDynamics.turnRate(finiteMass, length) * factor) <= 3.0, "turn");
            double damping = Handling.lateralDamping(k), settle = Handling.settleStep(k), ramp = Handling.rampStep(k);
            assertTrue(damping >= .12 && damping <= .24, "lateral damping " + damping);
            assertTrue(settle >= .28 && settle <= .45 + 1e-12, "settle step " + settle);    // .28 + .17 rounds to .45000000000000007
            assertTrue(ramp >= .18 && ramp <= .24, "ramp step " + ramp);
            double climb = Handling.climbAuthority(b, lift, powered), sink = Handling.sink(b, lift, powered);
            assertTrue(climb <= .28, "climb authority " + climb);
            if (b < 0) assertTrue(sink >= -.18 && sink <= 0, "sink " + sink);
            double slide = Handling.slideAcceleration(side, inertia);
            assertTrue(slide >= 0 && slide <= .04, "slide " + slide);
            for (double result : new double[] {k, airflow, factor, damping, settle, ramp, climb, sink, slide})
                assertFalse(Double.isNaN(result), "NaN result");
        });
    }
}
