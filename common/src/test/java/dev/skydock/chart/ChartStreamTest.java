package dev.skydock.chart;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ChartStreamTest {
    static final UUID A = new UUID(1, 1), B = new UUID(2, 2);
    /** The nine tiles round tile (0, 0), each at revision 1. */
    static Map<Long, Integer> square() {
        Map<Long, Integer> revisions = new LinkedHashMap<>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) revisions.put(ChartTiles.key(x, z), 1);
        return revisions;
    }
    static List<Long> take(ChartStream stream, UUID chart, Object source, Map<Long, Integer> revisions, long now) {
        return stream.take(chart, source, revisions.keySet(), revisions::get, 512, 512, now);
    }

    @Test void twoOpensOfTheSameChartInQuickSuccessionSendTheTilesOnce() {
        ChartStream stream = new ChartStream(); Object source = new Object(); Map<Long, Integer> revisions = square();
        assertEquals(9, take(stream, A, source, revisions, 0).size());
        assertEquals(List.of(), take(stream, A, source, revisions, 2));
        assertEquals(List.of(), take(stream, A, source, revisions, 500));   // long after: still nothing changed
    }
    @Test void aChangedTileIsResent() {
        ChartStream stream = new ChartStream(); Object source = new Object(); Map<Long, Integer> revisions = square();
        take(stream, A, source, revisions, 0);
        revisions.put(ChartTiles.key(1, 0), 2);
        assertEquals(List.of(ChartTiles.key(1, 0)), take(stream, A, source, revisions, 100));
        assertEquals(List.of(), take(stream, A, source, revisions, 200));
    }
    @Test void theOwnTileGoesFirst() {
        ChartStream stream = new ChartStream(); Object source = new Object();
        assertEquals(ChartTiles.key(0, 0), take(stream, A, source, square(), 0).getFirst());
    }
    @Test void afterTheFirstOpenAPlayerGetsSixtyFourKilobytesInAnyFiveSeconds() {
        ChartStream stream = new ChartStream(); Object source = new Object(); Map<Long, Integer> revisions = square();
        assertEquals(9, take(stream, A, source, revisions, 0).size());   // 144 KB on the first open
        revisions.replaceAll((k, v) -> 2);
        assertEquals(0, take(stream, A, source, revisions, 50).size());   // the open's bytes are still in the window
        assertEquals(4, take(stream, A, source, revisions, 100).size());
        assertEquals(0, take(stream, A, source, revisions, 150).size());
        assertEquals(4, take(stream, A, source, revisions, 200).size());
        assertEquals(1, take(stream, A, source, revisions, 300).size());   // what was held back goes out later
    }
    @Test void switchingChartsNeverPassesTheFirstOpenBudget() {
        ChartStream stream = new ChartStream();
        assertEquals(9, take(stream, A, new Object(), square(), 0).size());
        assertEquals(0, take(stream, B, new Object(), square(), 1).size());
        assertEquals(9, take(stream, B, new Object(), square(), 100).size());
    }
    @Test void aReplacedChartIsResentWithinTheWindowBudget() {
        ChartStream stream = new ChartStream(); Map<Long, Integer> revisions = square();
        take(stream, A, new Object(), revisions, 0);
        assertEquals(4, take(stream, A, new Object(), revisions, 100).size());   // revisions restarted: nothing counts as sent
    }
    @Test void aTileTheChartDroppedIsForgotten() {
        ChartStream stream = new ChartStream(); Object source = new Object(); Map<Long, Integer> revisions = square();
        take(stream, A, source, revisions, 0);
        revisions.remove(ChartTiles.key(1, 1)); take(stream, A, source, revisions, 100);
        revisions.put(ChartTiles.key(1, 1), 1);   // recharted with the same revision number it had
        assertEquals(List.of(ChartTiles.key(1, 1)), take(stream, A, source, revisions, 200));
    }
}
