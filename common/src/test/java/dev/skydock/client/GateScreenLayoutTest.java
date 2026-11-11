package dev.skydock.client;

import dev.skydock.race.RaceSavedData;
import org.junit.jupiter.api.Test;
import static dev.skydock.client.GateScreen.*;
import static org.junit.jupiter.api.Assertions.*;

/** A full board fits the start gate's panel, below the tier tabs and clear of the Reset button, on a small window. */
class GateScreenLayoutTest {
    /** The vanilla font's line height. */
    static final int FONT = 9;

    @Test void tenRowsFitThePanelAboveReset() {
        int lastRowEnd = ROWS_Y + (RaceSavedData.BOARD_ROWS - 1) * BOARD_ROW + FONT;
        assertTrue(ROWS_Y >= TABS_Y + TAB_HEIGHT, "the first row clears the tabs");
        assertTrue(lastRowEnd <= PANEL_END, "row 10 ends inside the panel");
        assertTrue(PANEL_END < RESET_Y, "the panel ends above Reset");
        assertTrue(RESET_Y + RESET_HEIGHT <= START_HEIGHT, "Reset sits inside the screen");
        assertTrue(START_HEIGHT + 4 <= 240, "the screen and its border fit a 480-pixel window at GUI scale 2");
    }
}
