package dev.skydock.client;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import static org.junit.jupiter.api.Assertions.*;

/** The start gate's board shows every row's rank, player, time, lap and day whole at GUI scale 2 and 3; only a long ship name is cut. */
class BoardLayoutTest {
    static final String SEPARATOR = " · ", ELLIPSIS = "…";
    /** The board's text starts 144 px in and stops 12 px before the screen's right edge. */
    static final int BOARD_LEFT = 144, BOARD_RIGHT = 12;

    /** The vanilla font's advances, near enough: most glyphs 6 px, the narrow ones less, the middle dot and ellipsis as drawn. */
    static int advance(char c) {
        if ("i!.,:;'|·".indexOf(c) >= 0) return 2;
        if (c == 'l') return 3;
        if ("It[] ".indexOf(c) >= 0) return 4;
        if ("fk()*<>\"{}".indexOf(c) >= 0) return 5;
        if (c == '…') return 8;
        return 6;
    }

    static final ToIntFunction<String> WIDTH = s -> { int w = 0; for (char c : s.toCharArray()) w += advance(c); return w; };

    /** The board from the in-game test: a short first row, then nine players with 24-character ship names. */
    static List<BoardLayout.Row> tenRows() {
        String[] players = {"Dev", "Ada", "Brunhilde", "Cassius", "Dorothea", "Evangeline", "Fitzgerald", "Guinevere", "Horatio", "Isambard"};
        List<BoardLayout.Row> rows = new ArrayList<>();
        for (int i = 0; i < players.length; i++)
            rows.add(new BoardLayout.Row((i + 1) + ".", players[i], i == 0 ? "unnamed" : String.format("Long Ship Name Number %02d", i - 1),
                    "1:4" + i + ".51", "lap 1:4" + i + ".51", "day " + (12 + i * 37)));
        return rows;
    }

    /** 1100x700 at GUI scale 2 is 550 scaled pixels wide; 1600x900 at GUI scale 3 is 533. */
    @Test void everyRowShowsItsTimeLapAndDayWholeAtScaleTwoAndThree() {
        for (int window : new int[]{550, 533}) {
            int screen = BoardLayout.screenWidth(window), width = screen - BOARD_LEFT - BOARD_RIGHT;
            assertTrue(screen + 4 <= window, "the screen and its border fit the window");
            List<BoardLayout.Row> rows = tenRows();
            List<BoardLayout.Placed> placed = BoardLayout.place(rows, width, SEPARATOR, ELLIPSIS, WIDTH);
            for (int i = 0; i < rows.size(); i++) {
                BoardLayout.Row row = rows.get(i); BoardLayout.Placed p = placed.get(i);
                assertEquals(row.time(), p.time()); assertEquals(row.lap(), p.lap()); assertEquals(row.day(), p.day());
                assertTrue(p.name().startsWith(row.rank() + " " + row.player() + SEPARATOR), "rank and player whole: " + p.name());
                assertTrue(WIDTH.applyAsInt(p.name()) + BoardLayout.GAP <= p.timeX(), "the name stops before the time");
                assertTrue(p.timeX() + WIDTH.applyAsInt(p.time()) + BoardLayout.GAP <= p.lapX(), "the time stops before the lap");
                assertTrue(p.lapX() + WIDTH.applyAsInt(p.lap()) + BoardLayout.GAP <= p.dayX(), "the lap stops before the day");
                assertEquals(width, p.dayX() + WIDTH.applyAsInt(p.day()), "the day ends at the right edge");
            }
            assertEquals("1. Dev · unnamed", placed.get(0).name());
            assertTrue(placed.get(9).name().endsWith(ELLIPSIS), "a long ship name is cut: " + placed.get(9).name());
            assertTrue(placed.get(9).name().length() > "10. Isambard · Long".length(), "and keeps a useful part: " + placed.get(9).name());
        }
    }

    @Test void columnsLineUp() {
        List<BoardLayout.Placed> placed = BoardLayout.place(tenRows(), 304, SEPARATOR, ELLIPSIS, WIDTH);
        for (BoardLayout.Placed p : placed) {
            assertEquals(placed.get(0).timeX() + WIDTH.applyAsInt(placed.get(0).time()), p.timeX() + WIDTH.applyAsInt(p.time()), "times right-aligned");
            assertEquals(placed.get(0).lapX() + WIDTH.applyAsInt(placed.get(0).lap()), p.lapX() + WIDTH.applyAsInt(p.lap()), "laps right-aligned");
        }
    }

    @Test void theDreadnoughtTabFitsItsLabel() {
        int[] labels = {WIDTH.applyAsInt("Scout"), WIDTH.applyAsInt("Brig"), WIDTH.applyAsInt("Cruiser"), WIDTH.applyAsInt("Dreadnought")};
        for (int window : new int[]{550, 533, 427}) {
            int total = BoardLayout.screenWidth(window) - BOARD_LEFT - BOARD_RIGHT, gap = 2;
            int[] widths = BoardLayout.tabWidths(labels, total, gap);
            int sum = gap * (widths.length - 1);
            for (int i = 0; i < widths.length; i++) { sum += widths[i]; assertTrue(widths[i] >= labels[i] + 4, "tab " + i + " shows its label at " + window); }
            assertEquals(total, sum, "the tabs fill the board's width");
        }
    }

    @Test void aNarrowBoardFallsBackToEqualTabs() {
        assertArrayEquals(new int[]{42, 42, 42, 42}, BoardLayout.tabWidths(new int[]{30, 20, 38, 64}, 174, 2));
    }

    @Test void aPlayerNameTooLongForTheRowIsCutToo() {
        BoardLayout.Row row = new BoardLayout.Row("1.", "Wwwwwwwwwwwwwwww", "Ship", "1:00.00", "lap 1:00.00", "day 1");
        String name = BoardLayout.name(row, 60, SEPARATOR, ELLIPSIS, WIDTH);
        assertTrue(name.endsWith(ELLIPSIS) && WIDTH.applyAsInt(name) <= 60, name);
        assertEquals("1. Ann · Ship", BoardLayout.name(new BoardLayout.Row("1.", "Ann", "Ship", "", "", ""), 200, SEPARATOR, ELLIPSIS, WIDTH));
    }

    @Test void ellipsizeKeepsWhatFits() {
        assertEquals("abc", BoardLayout.ellipsize("abc", 18, ELLIPSIS, WIDTH));
        assertEquals("ab…", BoardLayout.ellipsize("abcd", 20, ELLIPSIS, WIDTH));
        assertEquals(ELLIPSIS, BoardLayout.ellipsize("abcd", 8, ELLIPSIS, WIDTH));
        assertEquals("", BoardLayout.ellipsize("abcd", 3, ELLIPSIS, WIDTH), "not even the ellipsis fits");
    }

    /** At the 330 floor with long times the name column can be narrower than the ellipsis; it is then left empty, never overlapping. */
    @Test void aNameColumnTooNarrowForTheEllipsisIsLeftEmpty() {
        List<BoardLayout.Row> rows = List.of(new BoardLayout.Row("10.", "Isambard", "Ship", "59:59.99", "lap 59:59.99", "day 123456"));
        for (int width = 0; width <= 200; width++) {
            BoardLayout.Placed p = BoardLayout.place(rows, width, SEPARATOR, ELLIPSIS, WIDTH).get(0);
            assertTrue(p.name().isEmpty() || WIDTH.applyAsInt(p.name()) + BoardLayout.GAP <= p.timeX(), "width " + width + ": " + p.name());
        }
    }

    @Test void aMissingPlayerNameLeavesNoGap() {
        assertEquals("1. · Ship", BoardLayout.name(new BoardLayout.Row("1.", "", "Ship", "", "", ""), 200, SEPARATOR, ELLIPSIS, WIDTH));
    }

    @Test void theScreenWidensWithTheWindowWithinItsBounds() {
        assertEquals(330, BoardLayout.screenWidth(300));
        assertEquals(403, BoardLayout.screenWidth(427));
        assertEquals(460, BoardLayout.screenWidth(1000));
    }
}
