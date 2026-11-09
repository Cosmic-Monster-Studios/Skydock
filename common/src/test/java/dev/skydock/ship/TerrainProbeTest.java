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

    @Test void slowingIsNeededOnlyWhenTheClimbCannotBeMadeInTime() {
        double climb = TerrainProbe.climbRate(5, 0, true);   // the .16 cap: about .123 blocks/tick
        assertEquals(.25 / .325 * .16, climb, 1e-9);
        assertTrue(TerrainProbe.mustSlow(10, climb, 40, .625));   // 40 blocks at 12.5 b/s is 3.2 s, about 7.9 blocks of climb
        assertFalse(TerrainProbe.mustSlow(7, climb, 40, .625));
        assertFalse(TerrainProbe.mustSlow(10, climb, 40, 0));     // stopped: it climbs in place
        assertFalse(TerrainProbe.mustSlow(-3, climb, 10, .625));
        assertTrue(TerrainProbe.mustSlow(1, TerrainProbe.climbRate(-.2, 0, true), 40, .1));   // overweight: no climb at all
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

    @Test void theFourProbesLieBeyondTheBowAlongTheHeading() {
        var p = TerrainProbe.probe(0, 0, 90, 12, (bx, bz) -> bx == 32 ? TerrainProbe.UNKNOWN : bx);   // yaw 90 faces +X; the bow 12 blocks ahead
        assertEquals(List.of(22, TerrainProbe.UNKNOWN, 42, 52), p.stream().map(TerrainProbe.Probe::height).toList());
        assertEquals(List.of(10, 20, 30, 40), p.stream().map(TerrainProbe.Probe::distance).toList());
    }
}
