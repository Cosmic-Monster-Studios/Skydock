package dev.skydock.engine;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** A tank's sight glass reaches clients at most every ten ticks, and only when the level it shows changes. */
class SightGlassTest {
    @Test void theLevelIsSixteenStepsAndEmptyOnlyWhenEmpty() {
        assertEquals(0, SightGlass.level(0, 32_000));
        assertEquals(1, SightGlass.level(1, 32_000), "a drop of oil still shows");
        assertEquals(8, SightGlass.level(16_000, 32_000));
        assertEquals(16, SightGlass.level(32_000, 32_000));
        assertEquals(16, SightGlass.level(31_999, 32_000));
    }
    @Test void anUnchangedLevelNeverSends() {
        SightGlass glass = new SightGlass();
        assertFalse(glass.due(5, 0), "the first look only learns what the client was sent with the chunk");
        for (long t = 1; t < 100; t++) assertFalse(glass.due(5, t));
    }
    @Test void changesSendAtMostEveryTenTicks() {
        SightGlass glass = new SightGlass();
        glass.due(5, 0);
        assertTrue(glass.due(6, 3), "the first change goes at once");
        assertFalse(glass.due(7, 4));
        assertFalse(glass.due(8, 12));
        assertTrue(glass.due(8, 13), "a change held back goes ten ticks after the last send, with no further change needed");
        assertFalse(glass.due(8, 40), "and only once");
    }
    @Test void aLevelThatComesBackToWhatWasSentIsNotResent() {
        SightGlass glass = new SightGlass();
        glass.due(5, 0);
        assertTrue(glass.due(6, 1));
        assertFalse(glass.due(7, 5), "held back by the gap");
        assertFalse(glass.due(6, 20), "back at the level sent, so nothing goes");
        assertTrue(glass.due(7, 30));
    }
    @Test void aboardTheFirstLookIsSentToo() {
        SightGlass glass = new SightGlass();
        assertTrue(glass.dueAboard(5, 0), "players tracking a ship were sent no chunk, so a tank that starts ticking says its level");
        assertFalse(glass.dueAboard(5, 1), "and then only changes go");
        assertFalse(glass.dueAboard(6, 2), "held back by the gap");
        assertTrue(glass.dueAboard(6, 10));
    }
}
