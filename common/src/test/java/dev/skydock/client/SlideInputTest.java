package dev.skydock.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlideInputTest {
    @Test void slideKeysWorkOnlyAtASideNozzleHelmWithNoScreen() {
        assertTrue(SlideInput.active(true, 1, false));
        assertFalse(SlideInput.active(true, 0, false)); assertFalse(SlideInput.active(false, 2, false)); assertFalse(SlideInput.active(true, 2, true));
    }
    @Test void pressingSendsAtOnceAndHoldingEverySecondTick() {
        assertTrue(SlideInput.send(1, 0, 7)); assertFalse(SlideInput.send(1, 1, 9)); assertTrue(SlideInput.send(1, 1, 10));
        assertTrue(SlideInput.send(-1, 1, 11), "reversing sends at once");
    }
    @Test void releasingSendsOneStop() { assertTrue(SlideInput.send(0, -1, 13)); assertFalse(SlideInput.send(0, 0, 14)); assertFalse(SlideInput.send(0, 0, 15)); }
    @Test void dropAndInventoryStayUnlessASideNozzleHelmSharesTheirKey() {
        assertTrue(SlideInput.drains(true, 2, true));
        assertFalse(SlideInput.drains(true, 0, true), "a ship without side nozzles");
        assertFalse(SlideInput.drains(false, 2, true), "seated or walking");
        assertFalse(SlideInput.drains(true, 2, false), "Slide rebound to other keys");
    }
}
