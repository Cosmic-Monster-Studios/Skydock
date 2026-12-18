package dev.skydock.ship;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ShipyardSaveScanTest {
    private final ShipyardSaveScan<String> scan = new ShipyardSaveScan<>();

    private static Long2ObjectLinkedOpenHashMap<String> holders(int n) {
        var map = new Long2ObjectLinkedOpenHashMap<String>();
        for (int i = 0; i < n; i++) map.put(i % 2 == 0 ? i : -i, "holder" + i);
        return map;
    }
    private ObjectIterator<String> next(Long2ObjectLinkedOpenHashMap<String> map) {
        return scan.nextBatch(map, map.values().iterator());
    }

    @Test void reachesEveryHolderInOrderThenWraps() {
        var map = holders(46777);
        List<String> seen = new ArrayList<>();
        for (int tick = 0; tick < 20; tick++) {
            var batch = next(map);
            int before = seen.size();
            batch.forEachRemaining(seen::add);
            assertTrue(seen.size() - before <= Math.ceilDiv(map.size(), 20));
            assertThrows(NoSuchElementException.class, batch::next);
        }
        assertEquals(new ArrayList<>(map.values()), seen);
        assertEquals("holder0", next(map).next());
    }

    @Test void earlyStopResumesWithoutSkippingEvenWhenTheMapIsReplaced() {
        var map = holders(3000);
        var first = next(map);
        for (int i = 0; i < 20; i++) assertEquals("holder" + i, first.next());
        assertTrue(first.hasNext());
        assertTrue(next(map).hasNext()); // a tick with no budget
        var replacement = map.clone();
        replacement.put(20L, "new holder");
        assertEquals("new holder", next(replacement).next());
        replacement.remove(20L);
        var original = replacement.values().iterator();
        assertSame(original, scan.nextBatch(replacement, original));
        assertEquals("holder0", next(replacement).next());
    }

    @Test void removingTheTailCannotLeaveAnEmptyCursor() {
        var map = holders(3000);
        var first = next(map);
        for (int i = 0; i < 2000; i++) {
            if (!first.hasNext()) first = next(map);
            first.next();
        }
        while (map.size() > 2000) map.removeLast();
        assertEquals("holder0", next(map).next());
    }

    @Test void ordinarySmallYardsUseTheOriginalIterator() {
        for (int size : new int[]{0, 1, ShipyardSaveScan.MIN_BATCH}) {
            var map = holders(size);
            var original = map.values().iterator();
            assertSame(original, scan.nextBatch(map, original));
        }
    }
}
