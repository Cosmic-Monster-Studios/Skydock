package dev.skydock.client.part;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HandlingPartMotionTest {
    @Test void theGyroCoastsToAStop() {
        Spin spin = new Spin(); spin.speed = 2; spin.advance(0, 0, StabiliserRenderer.COAST);
        for (int tick = 1; tick <= 10; tick++) spin.advance(tick, 0, StabiliserRenderer.COAST);
        assertEquals(.5, spin.speed, 1e-9);
        for (int tick = 11; tick <= 20; tick++) spin.advance(tick, 0, StabiliserRenderer.COAST);
        assertEquals(0, spin.speed);
    }
    @Test void aPauseOrAClockJumpNeverWhirlsTheGyro() {
        Spin spin = new Spin(); spin.speed = 2; spin.advance(100, 2, StabiliserRenderer.COAST);
        double before = spin.angle; spin.advance(10_000, 2, StabiliserRenderer.COAST);
        assertEquals(before + 2 * .25 * 360, spin.angle, 1e-9);
        before = spin.angle; spin.advance(50, 2, StabiliserRenderer.COAST);
        assertEquals(before, spin.angle, "time running backwards adds nothing");
    }
    @Test void finsDeflectWithTheTurn() {
        assertEquals(0, RudderFinRenderer.deflection(0)); assertEquals(12.5, RudderFinRenderer.deflection(.9), 1e-12);
        assertEquals(25, RudderFinRenderer.deflection(1.8)); assertEquals(25, RudderFinRenderer.deflection(3.0)); assertEquals(-25, RudderFinRenderer.deflection(-1.8));
        assertEquals(0, RudderFinRenderer.deflection(Double.NaN));
    }
    @Test void gyroSpinsWhileFuelled() {
        assertEquals(2, StabiliserRenderer.gyroTarget(true)); assertEquals(0, StabiliserRenderer.gyroTarget(false));
    }
}
