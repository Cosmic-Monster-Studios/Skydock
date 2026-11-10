package dev.skydock.gun;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
