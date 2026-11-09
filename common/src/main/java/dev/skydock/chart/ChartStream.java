package dev.skydock.chart;

import java.util.*;
import java.util.function.ToIntFunction;

/**
 * What one player has been sent of their last chart, kept across menu opens, and how many tile bytes went to them lately. A first open
 * of a chart may send 144 KB; after that a player gets at most 64 KB in any five seconds, and tiles held back go out on a later push.
 */
final class ChartStream {
    static final int FIRST_OPEN_BYTES = 9 * ChartTiles.TILE_BYTES, WINDOW_BYTES = 4 * ChartTiles.TILE_BYTES, WINDOW_TICKS = ChartNetwork.PUSH_TICKS;

    private UUID chart;
    /** The chart instance {@link #sent} refers to; a replaced instance restarts its revisions. */
    private Object source;
    private final Map<Long, Integer> sent = new HashMap<>();
    /** The tile keys the player was last told the chart holds; null until told, and again after a chart change. */
    private Set<Long> told;
    /** {tick, bytes} of each tile sent inside the window, oldest first. */
    private final ArrayDeque<long[]> spent = new ArrayDeque<>();
    private long spentBytes;
    /** Until a chart's opening tiles have all gone out, it keeps the first-open budget. */
    private boolean opening;

    /** Picks the tiles to send now, nearest the ship's tile first, and records them as sent. */
    List<Long> take(UUID chart, Object source, Collection<Long> keys, ToIntFunction<Long> revision, double x, double z, long now) {
        if (!chart.equals(this.chart)) opening = true;
        if (!chart.equals(this.chart) || source != this.source) { sent.clear(); told = null; this.chart = chart; this.source = source; }
        sent.keySet().retainAll(new HashSet<>(keys));
        while (!spent.isEmpty() && now - spent.peekFirst()[0] >= WINDOW_TICKS) spentBytes -= spent.removeFirst()[1];
        long budget = (opening ? FIRST_OPEN_BYTES : WINDOW_BYTES) - spentBytes;
        int tileX = ChartTiles.tileOf((int) Math.floor(x)), tileZ = ChartTiles.tileOf((int) Math.floor(z));
        List<Long> wanted = new ArrayList<>(ChartNetwork.toSend(keys, revision, sent, x, z));
        wanted.sort(Comparator.comparingInt(key -> Math.abs(ChartTiles.tileX(key) - tileX) + Math.abs(ChartTiles.tileZ(key) - tileZ)));
        List<Long> out = new ArrayList<>();
        for (Long key : wanted) {
            if (budget < ChartTiles.TILE_BYTES) break;
            out.add(key); sent.put(key, revision.applyAsInt(key));
            spent.addLast(new long[] {now, ChartTiles.TILE_BYTES}); spentBytes += ChartTiles.TILE_BYTES; budget -= ChartTiles.TILE_BYTES;
        }
        if (out.size() == wanted.size()) opening = false;
        return out;
    }

    /** Whether the chart's tile keys differ from those the player was last told; records {@code keys} as told. Call after {@link #take}. */
    boolean tell(Collection<Long> keys) {
        Set<Long> now = new HashSet<>(keys);
        if (now.equals(told)) return false;
        told = now; return true;
    }
}
