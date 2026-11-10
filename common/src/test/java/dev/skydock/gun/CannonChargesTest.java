package dev.skydock.gun;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class CannonChargesTest {
    @Test void loadingFillsTheOneStackAndNoMore() {
        assertEquals(4, CannonBlockEntity.loadable(10, 60, 64));
        assertEquals(10, CannonBlockEntity.loadable(10, 0, 64));
        assertEquals(0, CannonBlockEntity.loadable(0, 5, 64));
        assertEquals(0, CannonBlockEntity.loadable(10, 64, 64), "a full cannon takes nothing");
    }
    @Test void onlyCannonsHoldingAChargeShowLoaded() {
        BlockPos full = new BlockPos(1, 1, 1), empty = new BlockPos(3, 1, 1), last = new BlockPos(5, 1, 1);
        Map<BlockPos, Integer> charges = Map.of(full, 64, empty, 0, last, 1);
        assertEquals(Set.of(full, last), CannonBlockEntity.loaded(List.of(full, empty, last), p -> charges.getOrDefault(p, 0)));
        assertEquals(Set.of(), CannonBlockEntity.loaded(List.of(), p -> 64));
    }
    @Test void anUnchangedScanKeepsThePreviousSet() {
        BlockPos a = new BlockPos(1, 1, 1), b = new BlockPos(3, 1, 1);
        Set<BlockPos> previous = Set.of(a);
        assertSame(previous, CannonBlockEntity.loaded(List.of(a, b), p -> p.equals(a) ? 5 : 0, previous), "no cannon flipped, so nothing is allocated or sent");
        Set<BlockPos> both = CannonBlockEntity.loaded(List.of(a, b), p -> 1, previous);
        assertNotSame(previous, both); assertEquals(Set.of(a, b), both);
        assertEquals(Set.of(), CannonBlockEntity.loaded(List.of(b), p -> 0, previous), "a cannon gone from the hull is no longer loaded");
        Set<BlockPos> none = Set.of();
        assertSame(none, CannonBlockEntity.loaded(List.of(), p -> 64, none));
    }
}
