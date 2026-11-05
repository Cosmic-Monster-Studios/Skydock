package dev.skydock.client;

import org.junit.jupiter.api.Test;

import static dev.skydock.client.ScrollInput.Route.*;
import static dev.skydock.client.ScrollInput.*;
import static org.junit.jupiter.api.Assertions.*;

class ScrollInputTest {
    @Test void theWheelRingsThePilotsTelegraphInEitherView() {
        assertEquals(TELEGRAPH, route(true, false, false, false)); assertEquals(TELEGRAPH, route(true, false, true, false));
        assertEquals(ZOOM, route(true, false, true, true), "Sprint and scroll zooms");
        assertEquals(ZOOM, route(true, false, false, true), "consumed in first person too: the hotbar never scrolls at the helm");
        assertEquals(ZOOM, route(false, true, true, false), "seated crew zoom with the plain wheel");
        assertEquals(PASS, route(false, true, false, false)); assertEquals(PASS, route(false, false, true, true));
    }
    @Test void fractionsAccumulateToWholeNotches() {
        double[] a = accumulate(0, .4); assertEquals(0, a[0]); assertEquals(.4, a[1], 1e-9);
        a = accumulate(a[1], .7); assertEquals(1, a[0]); assertEquals(.1, a[1], 1e-9);
        a = accumulate(0, -2.5); assertEquals(-2, a[0]); assertEquals(-.5, a[1], 1e-9);
        a = accumulate(.3, -.5); assertEquals(0, a[0]); assertEquals(-.2, a[1], 1e-9);
    }
    @Test void aFastSpinQueuesItsNotchesAndSendsThemOneAtATime() {
        assertEquals(3, queue(0, 3)); assertEquals(5, queue(3, 4), "never more than the five steps between ASTERN and FLANK");
        assertEquals(-5, queue(0, -9)); assertEquals(1, queue(3, -2), "notches the other way cancel");
        assertEquals(1, nextStep(3)); assertEquals(-1, nextStep(-2)); assertEquals(0, nextStep(0));
    }
}
