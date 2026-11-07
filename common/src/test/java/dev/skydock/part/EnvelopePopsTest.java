package dev.skydock.part;

import dev.skydock.ship.Ship;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LiquidBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EnvelopePopsTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static BlockPos x(int n) { return new BlockPos(n, 0, 0); }
    private static Set<BlockPos> line(int... xs) { Set<BlockPos> out = new HashSet<>(); for (int n : xs) out.add(x(n)); return out; }

    @Test void popTotalCountsOnlyCellsThatChanged() {
        java.util.Map<java.util.UUID, Integer> totals = new java.util.HashMap<>();
        java.util.UUID id = java.util.UUID.randomUUID();
        assertEquals(0, EnvelopePops.tally(totals, id, 0), "nothing changed, nothing announced");
        assertTrue(totals.isEmpty());
        assertEquals(2, EnvelopePops.tally(totals, id, 2));
        assertEquals(2, EnvelopePops.tally(totals, id, 0) + totals.get(id), "a no-op tick leaves the total alone");
        assertEquals(5, EnvelopePops.tally(totals, id, 3));
    }

    @Test void eachRingReachesTwoBlocksFurther() {
        assertEquals(List.of(Set.of(x(1), x(2)), Set.of(x(3), x(4)), Set.of(x(5))), EnvelopePops.rings(line(1, 2, 3, 4, 5), BlockPos.ZERO, 2, 64, 20));
    }
    @Test void platesBetweenEnvelopesDoNotStopTheChain() { assertEquals(List.of(Set.of(x(2)), Set.of(x(4)), Set.of(x(6))), EnvelopePops.rings(line(2, 4, 6), BlockPos.ZERO, 2, 64, 20)); }
    @Test void aDiagonalTwoAwayStillCatches() { assertEquals(List.of(Set.of(new BlockPos(2, 2, 2))), EnvelopePops.rings(Set.of(new BlockPos(2, 2, 2)), BlockPos.ZERO, 2, 64, 20)); }
    @Test void aThreeBlockGapStopsIt() { assertTrue(EnvelopePops.rings(line(3, 4), BlockPos.ZERO, 2, 64, 20).isEmpty()); }
    @Test void theChainStopsAtSixtyFourCells() {
        Set<BlockPos> cube = new HashSet<>(); BlockPos.betweenClosed(0, 0, 0, 4, 4, 4).forEach(p -> cube.add(p.immutable()));
        var rings = EnvelopePops.rings(cube, BlockPos.ZERO, 2, 64, 20);
        assertEquals(64, rings.stream().mapToInt(Set::size).sum());
        assertTrue(rings.stream().noneMatch(r -> r.contains(BlockPos.ZERO)), "the broken cell is not popped again");
    }
    @Test void theChainStopsAfterTwentyRings() {
        Set<BlockPos> spaced = new HashSet<>(); for (int i = 2; i <= 60; i += 2) spaced.add(x(i));
        var rings = EnvelopePops.rings(spaced, BlockPos.ZERO, 2, 64, 20);
        assertEquals(20, rings.size()); assertEquals(Set.of(x(40)), rings.getLast());
    }
    @Test void aFireChainCountsItsBurningCell() {
        Set<BlockPos> cube = new HashSet<>(); BlockPos.betweenClosed(0, 0, 0, 4, 4, 4).forEach(p -> cube.add(p.immutable()));
        var fire = EnvelopePops.chain(cube, BlockPos.ZERO, true);
        assertEquals(Set.of(BlockPos.ZERO), fire.getFirst()); assertEquals(64, fire.stream().mapToInt(Set::size).sum());
        assertEquals(EnvelopePops.rings(cube, BlockPos.ZERO, 2, 64, 20), EnvelopePops.chain(cube, BlockPos.ZERO, false), "a crash chain is its rings alone");
        Set<BlockPos> spaced = new HashSet<>(); for (int i = 0; i <= 60; i += 2) spaced.add(x(i));
        var line = EnvelopePops.chain(spaced, x(0), true);
        assertEquals(20, line.size()); assertEquals(Set.of(x(38)), line.getLast());
    }
    @Test void aChainScheduledDuringAPopKeepsItsFirstRing() {
        List<Deque<Set<BlockPos>>> chains = new ArrayList<>();
        chains.add(new ArrayDeque<>(List.of(Set.of(x(1)), Set.of(x(2))))); chains.add(new ArrayDeque<>(List.of(Set.of(x(5)))));
        assertEquals(Set.of(x(1), x(5)), EnvelopePops.advance(chains)); assertEquals(1, chains.size(), "a spent chain is dropped");
        chains.add(new ArrayDeque<>(List.of(Set.of(x(9)), Set.of(x(10)))));
        assertEquals(Set.of(x(2), x(9)), EnvelopePops.advance(chains));
        assertEquals(List.of(Set.of(x(10))), List.copyOf(chains.getFirst()));
    }
    @Test void chainsOnShipsInTransferAreDropped() {
        assertFalse(EnvelopePops.keeps(null));
        Ship s = new Ship(); assertTrue(EnvelopePops.keeps(s));
        s.phase = "redocking"; assertFalse(EnvelopePops.keeps(s));
        s.phase = "active"; s.yardLost = true; assertFalse(EnvelopePops.keeps(s));
    }
    @Test void fireIsCheckedOncePerSecond() { assertTrue(EnvelopePops.fireCheckDue(120, 100)); assertFalse(EnvelopePops.fireCheckDue(119, 100)); }
    @Test void fireNeedsCrashDamageAndAShipInFlight() {
        assertTrue(EnvelopePops.fireRuleApplies(true, false, false));
        assertFalse(EnvelopePops.fireRuleApplies(false, false, false), "gamerule off");
        assertFalse(EnvelopePops.fireRuleApplies(true, true, false), "moored");
        assertFalse(EnvelopePops.fireRuleApplies(true, false, true), "landed");
    }
    @Test void fireSoulFireLavaAndLitCampfiresAreHot() {
        for (Block b : List.of(Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.LAVA)) assertTrue(EnvelopePops.hot(b.defaultBlockState()), b.toString());
        assertTrue(EnvelopePops.hot(Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 4)), "flowing lava");
        assertTrue(EnvelopePops.hot(Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)));
        assertTrue(EnvelopePops.hot(Blocks.SOUL_CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)));
        assertFalse(EnvelopePops.hot(Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false)));
        assertFalse(EnvelopePops.hot(Blocks.TORCH.defaultBlockState())); assertFalse(EnvelopePops.hot(Blocks.MAGMA_BLOCK.defaultBlockState()));
    }
    @Test void onlyFireAndLavaBurnAtTheCellItself() {
        assertTrue(EnvelopePops.burnsHere(Blocks.FIRE.defaultBlockState())); assertTrue(EnvelopePops.burnsHere(Blocks.LAVA.defaultBlockState()));
        assertTrue(EnvelopePops.burnsHere(Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 4)), "flowing lava");
        assertFalse(EnvelopePops.burnsHere(Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)));
    }
}
