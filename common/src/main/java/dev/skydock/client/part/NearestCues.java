package dev.skydock.client.part;

import java.util.function.Consumer;

/**
 * The nearest {@code capacity} cues offered during one client tick, played on the next: engines draw one at a time, so the whole tick's
 * offers are known only once it has passed. Cues held from any earlier tick are dropped, never played late.
 */
final class NearestCues<T> {
    private final Object[] cues;
    private final double[] distances;
    private int count;
    private long tick = Long.MIN_VALUE;

    NearestCues(int capacity) { cues = new Object[capacity]; distances = new double[capacity]; }

    /**
     * Offers {@code cue} at {@code distance} during {@code now}. A new tick first hands the last tick's cues to {@code play} (only when
     * that tick was the one just before), nearest first.
     */
    void offer(long now, T cue, double distance, Consumer<T> play) {
        roll(now, play);
        if (count < cues.length) { cues[count] = cue; distances[count++] = distance; return; }
        int far = 0;
        for (int i = 1; i < count; i++) if (distances[i] > distances[far]) far = i;
        if (distance < distances[far]) { cues[far] = cue; distances[far] = distance; }
    }
    /** Moves on to {@code now}, playing the cues held for the tick just before it and dropping any older. */
    @SuppressWarnings("unchecked")
    void roll(long now, Consumer<T> play) {
        if (now == tick) return;
        if (now == tick + 1) {
            // Nearest first: an insertion sort over at most a handful of cues.
            for (int i = 1; i < count; i++)
                for (int j = i; j > 0 && distances[j - 1] > distances[j]; j--) {
                    double d = distances[j]; distances[j] = distances[j - 1]; distances[j - 1] = d;
                    Object c = cues[j]; cues[j] = cues[j - 1]; cues[j - 1] = c;
                }
            for (int i = 0; i < count; i++) play.accept((T) cues[i]);
        }
        java.util.Arrays.fill(cues, 0, count, null);
        count = 0;
        tick = now;
    }
}
