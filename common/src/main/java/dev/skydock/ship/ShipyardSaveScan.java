package dev.skydock.ship;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.NoSuchElementException;

/**
 * Spread the shipyard's opportunistic save checks over up to one second when time permits.
 * Vanilla still decides which holders to save and can stop early at its time or write limit.
 * Keep only the last visited key between ticks. The published chunk map can be replaced.
 */
public final class ShipyardSaveScan<T> {
    static final int MIN_BATCH = 1024;
    private boolean resume;
    private long last;

    public ObjectIterator<T> nextBatch(Long2ObjectLinkedOpenHashMap<T> visible, ObjectIterator<T> original) {
        if (visible.size() <= MIN_BATCH || (resume && !visible.containsKey(last))) {
            // Small yards and a lost cursor use the ordinary full sweep.
            resume = false;
            return original;
        }
        // Fastutil starts immediately after the supplied key in insertion order.
        LongIterator keys = resume && visible.lastLongKey() != last
                ? visible.keySet().iterator(last) : visible.keySet().iterator();
        return new ObjectIterator<>() {
            private int remaining = Math.max(MIN_BATCH, Math.ceilDiv(visible.size(), 20));

            @Override public boolean hasNext() { return remaining > 0 && keys.hasNext(); }
            @Override public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                remaining--;
                last = keys.nextLong();
                resume = keys.hasNext();
                return visible.get(last);
            }
        };
    }
}
