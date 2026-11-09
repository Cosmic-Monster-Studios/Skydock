package dev.skydock.engine;

import dev.skydock.ship.Handling;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Engines push through the jets they reach: aft jets cap the drive, side, lift and trim jets open the gate when used, and lift jets hover. */
class VectoringTest {
    private static NozzleState main(double capacity) { return new NozzleState(capacity, 0, 0, 0, 0, 0); }

    @Test void aftNozzlesCapTheirEngines() {
        assertEquals(6.0, Vectoring.forward(7, 6), 1e-12); assertEquals(7.0, Vectoring.forward(7, 9), 1e-12);
        assertEquals(18.0, Vectoring.drive(0, new double[]{11, 7}, new NozzleState[]{main(12), main(9)}, false), 1e-12);
        assertEquals(2.0, Vectoring.drive(2.0, new double[0], new NozzleState[0], false), 0, "old engines push directly");
    }

    @Test void asternUsesReverseNozzlesElseHalfTheMainOnes() {
        assertEquals(3.0, Vectoring.astern(7, new NozzleState(9, 3, 0, 0, 0, 0)), 1e-12);
        assertEquals(3.0, Vectoring.astern(7, main(6)), 1e-12); assertEquals(3.5, Vectoring.astern(7, main(9)), 1e-12);
    }

    @Test void sideLiftAndTrimNozzlesOpenTheGateOnlyWhenUsed() {
        NozzleState n = new NozzleState(0, 0, 2, 2, 4, 2);
        assertTrue(Vectoring.burns(n, 1, 0)); assertTrue(Vectoring.burns(n, -1, 0)); assertTrue(Vectoring.burns(n, 0, .5));
        assertFalse(Vectoring.burns(n, 0, 0)); assertFalse(Vectoring.burns(new NozzleState(0, 0, 0, 0, 4, 0), -1, 0), "lift does nothing going down");
        assertFalse(Vectoring.burns(NozzleState.NONE, 1, 1));
    }

    @Test void nozzlesAddLoadAsThrustersDid() {
        assertEquals(.35, Handling.nozzleLoad(.05, true, 1, 0), 1e-12); assertEquals(.7, Handling.nozzleLoad(.7, true, .5, 0), 1e-12);
        assertEquals(.2, Handling.nozzleLoad(.2, false, 1, 1), 0); assertEquals(.35, Handling.nozzleLoad(.1, true, 0, -1), 1e-12);
    }

    @Test void hoverNeedsFourLiftNozzlesAHolderAndARange() {
        assertTrue(Handling.hovers(-.1, 4, true)); assertFalse(Handling.hovers(-.1, 3, true)); assertFalse(Handling.hovers(-.25, 4, true));
        assertFalse(Handling.hovers(0, 4, true)); assertFalse(Handling.hovers(-.1, 4, false));
        assertTrue(Vectoring.hoverWanted(-.1, 4, true)); assertFalse(Vectoring.hoverWanted(-.1, 4, false), "a lapsed ship sinks");
        NozzleState four = new NozzleState(0, 0, 0, 0, 4, 0);
        assertEquals(0, Vectoring.vertical(-.1, 0, four, true), 0, "holds height");
        assertEquals(.155, Vectoring.vertical(-.1, 1, four, true), 1e-12, "climbs as a neutral ship with lift nozzles");
        assertEquals(-.018, Vectoring.vertical(-.3, 0, four, true), 1e-12, "too heavy: half the sink");
        assertEquals(-.036, Vectoring.vertical(-.3, 0, NozzleState.NONE, true), 1e-12);
    }

    @Test void trimNozzlesSpeedTheDescentUnderShift() {
        NozzleState two = new NozzleState(0, 0, 0, 0, 0, 2);
        assertEquals(-.10, Vectoring.vertical(1, -1, two, true), 1e-12);
        assertEquals(-.06, Vectoring.vertical(1, -1, two, false), 1e-12, "a dry ship's trim jets are cold");
        assertEquals(.08, Vectoring.trimDescent(9), 1e-12); assertEquals(0, Vectoring.trimDescent(0), 0);
    }

    @Test void oldEnginesAloneMatchTodayEverywhere() {
        for (double b = -2; b <= 5; b += .05) for (double c = -1; c <= 1; c += .1) for (boolean p : new boolean[]{true, false})
            assertEquals(b < 0 ? Math.max(-.18, b * .12) : c * Math.min(.16, .035 + b * .025), Vectoring.vertical(b, c, NozzleState.NONE, p), 1e-12);
        for (double t = 0; t <= 6.4; t += .1) assertEquals(t, Vectoring.drive(t, new double[0], new NozzleState[0], true), 0);
        for (double load = 0; load <= 1; load += .05) assertEquals(load, Handling.nozzleLoad(load, false, 1, 1), 0);
    }
}
