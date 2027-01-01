package dev.skydock.client;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.*;

/** The dock footer's status lines. */
class FooterStatusTest {
    /** 6 px a character, near the game font's average. */
    private static final ToIntFunction<String> SIX = s -> 6 * s.length();
    /** The vanilla font's advances for the glyphs in these messages: most letters 6 px, a few narrower. */
    private static final ToIntFunction<String> GAME = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', '!', '\'' -> 2;
        case 'l' -> 3;
        case ' ', 't', 'I' -> 4;
        case 'f', 'k' -> 5;
        default -> 6;
    }).sum();
    private static final String MANUAL = "Manual hull detected. Inspect and launch when ready.";

    @Test void aShortMessageStaysOnOneLineWhereItAlwaysWas() {
        FooterStatus.Fit fit = FooterStatus.fit("Ready.", 192, 3, SIX);
        assertEquals(List.of("Ready."), fit.lines());
        assertFalse(fit.cut());
        assertEquals(8, FooterStatus.lineTop(1, false));
        assertEquals(8, FooterStatus.lineTop(1, true));
    }
    @Test void theManualHullMessageShowsWholeAtTheSmallWindow() {
        // 854 x 480 at GUI scale 2: a 419 px screen leaves the status 192 px beside the Build and Cancel buttons.
        assertTrue(GAME.applyAsInt(MANUAL) > 192, "one line cannot hold it");
        FooterStatus.Fit fit = FooterStatus.fit(MANUAL, 192, FooterStatus.maxLines(false), GAME);
        assertFalse(fit.cut());
        assertEquals(List.of("Manual hull detected. Inspect and", "launch when ready."), fit.lines());
        fit.lines().forEach(line -> assertTrue(GAME.applyAsInt(line) <= 192, line));
    }
    @Test void andAtTheNarrowestScreen() {
        // The 286 px floor leaves 105 px.
        FooterStatus.Fit fit = FooterStatus.fit(MANUAL, 105, FooterStatus.maxLines(false), GAME);
        assertFalse(fit.cut(), fit.lines().toString());
        assertEquals(MANUAL, String.join(" ", fit.lines()));
        fit.lines().forEach(line -> assertTrue(GAME.applyAsInt(line) <= 105, line));
    }
    @Test void aMessageTooLongForTheFooterEndsInAnEllipsis() {
        FooterStatus.Fit fit = FooterStatus.fit(MANUAL, 60, 2, SIX);
        assertTrue(fit.cut());
        assertEquals(2, fit.lines().size());
        assertEquals("Manual", fit.lines().get(0));
        assertTrue(fit.lines().get(1).endsWith(FooterStatus.ELLIPSIS));
        assertTrue(SIX.applyAsInt(fit.lines().get(1)) <= 60);
    }
    @Test void aWordWiderThanTheLineIsBroken() {
        FooterStatus.Fit fit = FooterStatus.fit("Shipwrighting", 30, 3, SIX);
        assertEquals(List.of("Shipw", "right", "ing"), fit.lines());
        assertFalse(fit.cut());
    }
    @Test void linesFitInTheFooterWithOrWithoutTheBar() {
        // The status row starts 25 px above the screen's bottom edge; the bar takes its rows 1 to 5.
        for (boolean bar : new boolean[] {false, true}) {
            int lines = FooterStatus.maxLines(bar);
            int top = FooterStatus.lineTop(lines, bar), bottom = top + lines * FooterStatus.LINE_HEIGHT - 1;
            assertTrue(top >= (bar ? 6 : -2), "clear of the bar and the panel above: " + top);
            assertTrue(bottom <= 25, "inside the screen: " + bottom);
        }
        assertEquals(2, FooterStatus.maxLines(true));
        assertEquals(3, FooterStatus.maxLines(false));
    }
    @Test void aShipsTextStaysClearOfTheProgressBarOnAShortScreen() {
        // The text stands 213 px down, under the Decorations button's foot at 207; its third line ends 28 px below its top. The bar starts 24 px above the edge.
        for (int height = 260; height <= 326; height++) {
            int top = FooterStatus.textTop(213, height);
            assertTrue(top + 28 <= height - 24, height + " px: the last line ends at " + (top + 28) + ", the bar starts at " + (height - 24));
            assertTrue(top > 207, height + " px: clear of the button above");
            if (height >= 265) assertEquals(213, top, height + " px: nothing moves where there is room");
        }
    }
    @Test void anEmptyMessageDrawsNothing() {
        assertEquals(List.of(), FooterStatus.fit("  ", 100, 3, SIX).lines());
    }
}
