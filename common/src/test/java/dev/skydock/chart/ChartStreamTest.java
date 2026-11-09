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

    /** Runs one server push for a real chart into the client's cache, as {@link ChartNetwork#push} does. */
    static void push(ChartStream stream, ChartData data, double x, double z, long now) {
        for (ChartNetwork.Tiles packet : ChartNetwork.packets(stream, A, data, x, z, now)) dev.skydock.client.ClientCharts.receiveTiles(packet);
    }
    static void chart(ChartData data, int tileX, int tileZ, byte colour) { data.set(tileX * ChartTiles.TILE_BLOCKS + 5, tileZ * ChartTiles.TILE_BLOCKS + 5, colour); }
    static double centre(int tile) { return tile * ChartTiles.TILE_BLOCKS + 512; }

    @Test void revisitingAnAreaKeepsAllOfTheChartsTilesOnTheClient() {
        dev.skydock.client.ClientCharts.clear();
        ChartStream stream = new ChartStream(); ChartData data = new ChartData(); long now = 0;
        chart(data, 0, 0, (byte) 4); push(stream, data, centre(0), centre(0), now);   // home H
        for (int i = 1; i <= 15; i++) { chart(data, i * 3, 0, (byte) 4); now += 200; push(stream, data, centre(i * 3), centre(0), now); }
        chart(data, 0, 0, (byte) 4); now += 200; push(stream, data, centre(0), centre(0), now);   // back over H, unchanged: fresh again on the server
        chart(data, 99, 0, (byte) 4); now += 200; push(stream, data, centre(99), centre(0), now);   // a new area: the server drops its least recent
        assertEquals(Set.copyOf(data.keys()), dev.skydock.client.ClientCharts.keys(A));
        assertNotNull(dev.skydock.client.ClientCharts.tile(A, ChartTiles.key(0, 0)), "home is still drawn");
        dev.skydock.client.ClientCharts.clear();
    }

    @Test void aServerSideEvictionRemovesTheTileFromTheClient() {
        dev.skydock.client.ClientCharts.clear();
        ChartStream stream = new ChartStream(); ChartData data = new ChartData(); long now = 0;
        chart(data, 0, 0, (byte) 4); push(stream, data, centre(0), centre(0), now);
        assertEquals(Set.of(ChartTiles.key(0, 0)), dev.skydock.client.ClientCharts.keys(A));
        for (int i = 1; i <= 16; i++) chart(data, i * 3, 0, (byte) 4);   // charted far from where the next push looks
        assertFalse(data.keys().contains(ChartTiles.key(0, 0)));
        now += 200; push(stream, data, centre(500), centre(0), now);   // nothing near to send: the key list alone goes
        assertEquals(Set.of(), dev.skydock.client.ClientCharts.keys(A));
        assertTrue(ChartNetwork.packets(stream, A, data, centre(500), centre(0), now + 200).isEmpty(), "an unchanged list is not resent");
        dev.skydock.client.ClientCharts.clear();
    }
}
