package dev.skydock.ship;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TerrainProbeTest {
    @Test void theTargetClearsTheHighestGroundAheadByTen() {
        assertEquals(105, TerrainProbe.target(100, 0, new int[] {80, 95, 90, 85}), 1e-9);
        assertEquals(100, TerrainProbe.target(100, 0, new int[] {80, 85, 70, 60}), 1e-9);   // the ground falls away: the waypoint altitude again
        assertEquals(103, TerrainProbe.target(100, 2, new int[] {95, 60, 60, 60}), 1e-9);   // a keel 2 blocks above the pivot
        int u = TerrainProbe.UNKNOWN; assertEquals(100, TerrainProbe.target(100, 0, new int[] {u, u, u, u}), 1e-9);
    }

    @Test void aClimbTakesItsHeightOverTheRateAfterTheHoldTakesUp() {
        double climb = TerrainProbe.climbRate(5, 0, true);   // the .16 cap: about .123 blocks/tick
        assertEquals(.25 / .325 * .16, climb, 1e-9);
        assertEquals(10 / climb + TerrainProbe.CLIMB_LAG, TerrainProbe.climbTicks(10, climb), 1e-9);
        assertEquals(0, TerrainProbe.climbTicks(-3, climb), 1e-12);   // already high enough
        assertEquals(Double.POSITIVE_INFINITY, TerrainProbe.climbTicks(1, TerrainProbe.climbRate(-.2, 0, true)));   // overweight: no climb at all
    }

    @Test void aShipStopsOverItsThrottleRampAndThenTheDrag() {
        // FULL to STOP: the applied throttle falls .1 a tick, ten ticks at speed, then the .97 drag alone: .625 × (10 + .97 / .03).
        assertEquals(10, TerrainProbe.rampTicks(1, 0)); assertEquals(5, TerrainProbe.rampTicks(1, .5)); assertEquals(0, TerrainProbe.rampTicks(.25, .5));
        assertEquals(.625 * (10 + .97 / .03), TerrainProbe.stoppingDistance(.625, 1), 1e-9);
        assertEquals(0, TerrainProbe.stoppingDistance(0, 1), 1e-12);
        assertEquals(.625 * 6, TerrainProbe.run(.625, 0, 10, 6), 1e-9);                     // still inside the ramp
        assertEquals(.625 * 10 + .625 * .97 * (1 - Math.pow(.97, 30)) / .03, TerrainProbe.run(.625, 0, 10, 40), 1e-9);
        assertEquals(.4 * 50, TerrainProbe.run(.4, .4, 0, 50), 1e-9);                         // holding its speed
        assertEquals(Double.POSITIVE_INFINITY, TerrainProbe.run(.4, .2, 3, Double.POSITIVE_INFINITY));   // never stops, never climbs: no end
        // Between the two: settling from .6 toward .3 runs farther than holding .3, less than holding .6.
        double settling = TerrainProbe.run(.6, .3, 2, 60);
        assertTrue(settling > .3 * 60 && settling < .6 * 60);
    }

    @Test void theProbeLooksAsFarAsTheShipNeedsToStopOrClimb() {
        double rate = TerrainProbe.climbRate(5.1, 4, true);   // a buoyant heavy freighter with four lift jets
        double v = .624;                                      // its aether engine's 12.5 blocks a second at FULL
        double reach = TerrainProbe.reach(v, 1, rate);
        assertTrue(reach >= v * TerrainProbe.INTERVAL + TerrainProbe.stoppingDistance(v, 1) + v * TerrainProbe.climbTicks(TerrainProbe.CLEARANCE, rate) - 1e-9);
        assertTrue(reach > 40 && reach <= TerrainProbe.MAX_REACH);
        assertEquals(TerrainProbe.MIN_REACH, TerrainProbe.reach(.05, .25, rate), 1e-9);   // a slow ship still looks 40 blocks out
        assertEquals(TerrainProbe.MAX_REACH, TerrainProbe.reach(.624, 1, 0), 1e-9);        // one that cannot climb looks as far as allowed
    }

    @Test void theClimbRateIsTheHoldsSteadyClimb() {
        assertEquals(.25 / .325 * .06, TerrainProbe.climbRate(1, 0, false), 1e-9);   // min(.16, .035 + 1 × .025)
        assertEquals(0, TerrainProbe.climbRate(-.5, 4, true), 1e-12);
    }

    @Test void aHoveringHeavyShipClimbsAsANeutralOne() {
        assertEquals(.25 / .325 * .155, TerrainProbe.climbRate(-.1, 4, true), 1e-9);   // .035 + min(.12, 4 × .03)
        assertEquals(0, TerrainProbe.climbRate(-.1, 4, false), 1e-12);                  // unpowered: no hover, no climb
        assertEquals(0, TerrainProbe.climbRate(-.1, 3, true), 1e-12);                   // three jets cannot hover it
    }

    @Test void theProbesLieEveryFourBlocksBeyondTheBowOutToTheReach() {
        var p = TerrainProbe.probe(0, 0, 90, 12, 22, (bx, bz) -> bx == 24 ? TerrainProbe.UNKNOWN : bx);   // yaw 90 faces +X; the bow 12 blocks ahead
        assertEquals(List.of(16, 20, TerrainProbe.UNKNOWN, 28, 32), p.stream().map(TerrainProbe.Probe::height).toList());
        assertEquals(List.of(4, 8, 12, 16, 20), p.stream().map(TerrainProbe.Probe::distance).toList());
        assertEquals(TerrainProbe.MAX_REACH / TerrainProbe.SPACING, TerrainProbe.probe(0, 0, 0, 0, 500, (bx, bz) -> 0).size());   // never past the cap
    }
}
