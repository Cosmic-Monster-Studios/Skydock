package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.engine.EngineShape.Role;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A controller's shape matches, reports what it lacks and gives the swapped states, with vanilla blocks standing in for parts. */
class FormingTest {
    private static final BlockPos AT = new BlockPos(10, 64, 10);
    private static final BiPredicate<BlockState, Role> FITS = (s, r) -> s.is(part(r).getBlock());

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static BlockState part(Role r) {
        return switch (r) {
            case CASING -> Blocks.IRON_BLOCK.defaultBlockState();
            case WORKING -> Blocks.COPPER_BLOCK.defaultBlockState();
            case OUTLET -> Blocks.GOLD_BLOCK.defaultBlockState();
            case CONTROLLER -> Blocks.FURNACE.defaultBlockState();
        };
    }

    private static EngineDesign design(String id) {
        return EngineDesign.byId(id).orElseThrow();
    }

    private static Map<BlockPos, BlockState> build(EngineDesign design, Direction facing) {
        EngineShape shape = EngineShape.of(design);
        Map<BlockPos, BlockState> world = new HashMap<>();
        for (EngineShape.Cell c : shape.cells()) world.put(shape.world(AT, facing, c), part(c.role()));
        return world;
    }

    private static Function<BlockPos, BlockState> air(Map<BlockPos, BlockState> world) {
        return p -> world.getOrDefault(p, Blocks.AIR.defaultBlockState());
    }

    private static Optional<EngineDesign> match(Function<BlockPos, BlockState> at, Direction facing, Era era) {
        return Forming.match(at, AT, facing, era, FITS);
    }

    private static BlockPos firstOf(EngineDesign design, Direction facing, Role role) {
        EngineShape shape = EngineShape.of(design);
        return shape.cells().stream().filter(c -> c.role() == role).findFirst().map(c -> shape.world(AT, facing, c)).orElseThrow();
    }

    @Test void missingTakesAnyMapOfCounts() {
        Forming.Missing none = new Forming.Missing(Map.of(), java.util.List.of());
        assertTrue(none.complete());
        assertEquals(Map.of(Role.WORKING, 2), new Forming.Missing(Map.of(Role.WORKING, 2), java.util.List.of()).counts());
    }

    @Test void aCompleteShapeMatchesInEveryFacing() {
        EngineDesign small = design("steam_engine_small");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            assertEquals(Optional.of(small), match(air(build(small, facing)), facing, Era.STEAM), facing.getName());
        }
    }

    @Test void theLargerDesignWinsWhenBothFit() {
        EngineDesign medium = design("steam_engine_medium");
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(medium, Direction.SOUTH);
        // The small shape is not a subset of the medium's: add its two cells the medium lacks, outside the medium's shape.
        build(small, Direction.SOUTH).forEach(world::putIfAbsent);
        // Their roles also differ where the shapes overlap, so judge by part alone: any part fits any role.
        BiPredicate<BlockState, Role> anyPart = (s, r) -> FITS.test(s, Role.CASING) || FITS.test(s, Role.WORKING)
                || FITS.test(s, Role.OUTLET) || FITS.test(s, Role.CONTROLLER);
        assertTrue(Forming.missing(air(world), AT, Direction.SOUTH, small, anyPart).complete(), "the small shape also fits inside the medium");
        assertEquals(Optional.of(medium), Forming.match(air(world), AT, Direction.SOUTH, Era.STEAM, anyPart));
        assertEquals(Optional.of(medium), match(air(world), Direction.SOUTH, Era.STEAM));
    }

    @Test void oneMissingCellCountsAgainstItsRole() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.EAST);
        world.remove(firstOf(small, Direction.EAST, Role.WORKING));
        Forming.Missing missing = Forming.missing(air(world), AT, Direction.EAST, small, FITS);
        assertEquals(1, missing.counts().get(Role.WORKING));
        assertEquals(0, missing.counts().get(Role.CASING));
        assertEquals(0, missing.counts().get(Role.OUTLET));
        assertEquals(0, missing.counts().get(Role.CONTROLLER));
        assertTrue(missing.wrong().isEmpty(), "an air cell is missing, not wrong");
        assertEquals(Optional.empty(), match(air(world), Direction.EAST, Era.STEAM));
    }

    @Test void aWrongBlockIsListed() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.NORTH);
        BlockPos casing = firstOf(small, Direction.NORTH, Role.CASING);
        world.put(casing, Blocks.STONE.defaultBlockState());
        Forming.Missing missing = Forming.missing(air(world), AT, Direction.NORTH, small, FITS);
        assertEquals(java.util.List.of(casing), missing.wrong());
        assertEquals(1, missing.counts().get(Role.CASING));
        assertEquals(Optional.empty(), match(air(world), Direction.NORTH, Era.STEAM));
    }

    @Test void aReplaceableBlockIsMissingButNotWrong() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.SOUTH);
        world.put(firstOf(small, Direction.SOUTH, Role.OUTLET), Blocks.SHORT_GRASS.defaultBlockState());
        Forming.Missing missing = Forming.missing(air(world), AT, Direction.SOUTH, small, FITS);
        assertEquals(1, missing.counts().get(Role.OUTLET));
        assertTrue(missing.wrong().isEmpty());
    }

    @Test void cellsOutsideTheShapeAreIgnored() {
        EngineDesign small = design("steam_engine_small");
        EngineShape shape = EngineShape.of(small);
        Map<BlockPos, BlockState> world = build(small, Direction.WEST);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (EngineShape.Cell c : shape.cells()) {
            BlockPos p = shape.world(AT, Direction.WEST, c);
            minX = Math.min(minX, p.getX()); minY = Math.min(minY, p.getY()); minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX()); maxY = Math.max(maxY, p.getY()); maxZ = Math.max(maxZ, p.getZ());
        }
        int stone = 0;
        for (BlockPos p : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (!world.containsKey(p)) {
                world.put(p.immutable(), Blocks.STONE.defaultBlockState());
                stone++;
            }
        }
        assertTrue(stone > 0, "the steam small leaves gaps in its bounding box");
        assertEquals(Optional.of(small), match(air(world), Direction.WEST, Era.STEAM));
    }

    @Test void anUnloadedCellNeverFits() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.SOUTH);
        BlockPos unloaded = firstOf(small, Direction.SOUTH, Role.CASING);
        Function<BlockPos, BlockState> at = p -> p.equals(unloaded) ? null : air(world).apply(p);
        assertEquals(Optional.empty(), match(at, Direction.SOUTH, Era.STEAM));
        Forming.Missing missing = Forming.missing(at, AT, Direction.SOUTH, small, FITS);
        assertEquals(1, missing.counts().get(Role.CASING));
        assertTrue(missing.wrong().isEmpty(), "an unloaded cell is not known to be wrong");
    }

    @Test void aCellOfAnotherEngineNeverFits() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.SOUTH);
        world.put(firstOf(small, Direction.SOUTH, Role.WORKING), Blocks.BEDROCK.defaultBlockState());
        assertEquals(Optional.empty(), match(air(world), Direction.SOUTH, Era.STEAM));
    }

    @Test void unformingRestoresEveryOtherCellOnce() {
        EngineDesign small = design("steam_engine_small");
        EngineShape shape = EngineShape.of(small);
        BlockPos broken = firstOf(small, Direction.EAST, Role.WORKING);
        Map<BlockPos, BlockState> states = Forming.unformStates(AT, Direction.EAST, small, FormingTest::part, Set.of(broken));
        assertEquals(45, states.size());
        assertFalse(states.containsKey(broken));
        assertFalse(states.containsKey(AT));
        for (EngineShape.Cell c : shape.cells()) {
            BlockPos p = shape.world(AT, Direction.EAST, c);
            if (p.equals(broken) || c.role() == Role.CONTROLLER) continue;
            assertEquals(part(c.role()), states.get(p), c.index() + " " + c.role());
        }
        assertEquals(46, Forming.unformStates(AT, Direction.EAST, small, FormingTest::part).size());
    }

    @Test void unformingNowTouchesOnlyCellsThatStillHoldTheBody() {
        EngineDesign small = design("steam_engine_small");
        EngineShape shape = EngineShape.of(small);
        BlockState body = Blocks.BEDROCK.defaultBlockState();
        BlockPos broken = firstOf(small, Direction.WEST, Role.WORKING);
        Map<BlockPos, BlockState> world = new HashMap<>();
        Set<BlockPos> empty = new HashSet<>(), foreign = new HashSet<>(), unloaded = new HashSet<>();
        for (EngineShape.Cell c : shape.cells()) {
            BlockPos p = shape.world(AT, Direction.WEST, c);
            if (c.role() == Role.CONTROLLER) world.put(p, part(Role.CONTROLLER));
            else if (p.equals(broken)) continue;
            else if (c.index() % 7 == 1) empty.add(p);
            else if (c.index() % 7 == 2) { foreign.add(p); world.put(p, Blocks.DIRT.defaultBlockState()); }
            else if (c.index() % 7 == 3) unloaded.add(p);
            else world.put(p, body);
        }
        Function<BlockPos, BlockState> at = p -> unloaded.contains(p) ? null : world.getOrDefault(p, Blocks.AIR.defaultBlockState());
        Map<BlockPos, BlockState> states = Forming.unformStates(at, AT, Direction.WEST, small, FormingTest::part, Set.of(broken),
                (s, c) -> s.is(body.getBlock()));
        int bodies = 0;
        for (EngineShape.Cell c : shape.cells()) {
            BlockPos p = shape.world(AT, Direction.WEST, c);
            if (body.equals(world.get(p))) {
                bodies++;
                assertEquals(part(c.role()), states.get(p), "cell " + c.index());
            } else {
                assertFalse(states.containsKey(p), "cell " + c.index() + " gained a part");
            }
        }
        assertEquals(bodies, states.size());
        assertTrue(!empty.isEmpty() && !foreign.isEmpty() && !unloaded.isEmpty());
        assertFalse(states.containsKey(broken));
        assertFalse(states.containsKey(AT));
    }

    @Test void unformingNowAsksAboutTheCellEachStateShouldBe() {
        EngineDesign small = design("steam_engine_small");
        EngineShape shape = EngineShape.of(small);
        Map<BlockPos, BlockState> world = build(small, Direction.SOUTH);
        Map<BlockPos, Integer> asked = new HashMap<>();
        Forming.unformStates(air(world), AT, Direction.SOUTH, small, FormingTest::part, Set.of(), (s, c) -> {
            asked.put(shape.world(AT, Direction.SOUTH, c), c.index());
            return true;
        });
        assertEquals(46, asked.size());
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() != Role.CONTROLLER) assertEquals(c.index(), asked.get(shape.world(AT, Direction.SOUTH, c)));
        }
    }

    @Test void aFormedEngineIsLostOnlyWhenACellHoldsSomethingElse() {
        EngineDesign small = design("steam_engine_small");
        EngineShape shape = EngineShape.of(small);
        BlockState body = Blocks.BEDROCK.defaultBlockState();
        BiPredicate<BlockState, EngineShape.Cell> holds = (s, c) -> s.is(body.getBlock());
        Map<BlockPos, BlockState> world = new HashMap<>();
        for (EngineShape.Cell c : shape.cells()) world.put(shape.world(AT, Direction.NORTH, c), c.role() == Role.CONTROLLER ? part(Role.CONTROLLER) : body);
        assertFalse(Forming.lost(air(world), AT, Direction.NORTH, small, holds), "every body in place");

        BlockPos casing = firstOf(small, Direction.NORTH, Role.CASING), working = firstOf(small, Direction.NORTH, Role.WORKING);
        Map<BlockPos, BlockState> holes = new HashMap<>(world);
        holes.remove(casing);
        holes.remove(working);
        assertFalse(Forming.lost(air(holes), AT, Direction.NORTH, small, holds), "air is an assembly still placing cells");

        Function<BlockPos, BlockState> unloaded = p -> p.equals(casing) ? null : world.get(p);
        assertFalse(Forming.lost(unloaded, AT, Direction.NORTH, small, holds), "an unloaded cell is not read");

        Map<BlockPos, BlockState> loose = new HashMap<>(holes);
        loose.put(working, part(Role.WORKING));
        assertTrue(Forming.lost(air(loose), AT, Direction.NORTH, small, holds), "a part where a body stood");

        Map<BlockPos, BlockState> foreign = new HashMap<>(world);
        foreign.put(casing, Blocks.DIRT.defaultBlockState());
        assertTrue(Forming.lost(air(foreign), AT, Direction.NORTH, small, holds), "a foreign block where a body stood");
    }

    @Test void formStatesSkipTheController() {
        EngineDesign small = design("steam_engine_small");
        EngineShape shape = EngineShape.of(small);
        BlockState[] bodies = {Blocks.BEDROCK.defaultBlockState(), Blocks.OBSIDIAN.defaultBlockState()};
        Map<BlockPos, BlockState> states = Forming.formStates(AT, Direction.NORTH, small, i -> bodies[i % 2]);
        assertEquals(46, states.size());
        assertFalse(states.containsKey(AT));
        Set<BlockPos> seen = new HashSet<>();
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() == Role.CONTROLLER) continue;
            BlockPos p = shape.world(AT, Direction.NORTH, c);
            assertEquals(bodies[c.index() % 2], states.get(p), "cell " + c.index());
            assertTrue(seen.add(p));
        }
    }

    @Test void aCheckReadsAtMostTheEngineCells() {
        EngineDesign aether = design("aether_engine_large");
        Map<BlockPos, BlockState> drive = build(aether, Direction.SOUTH);
        AtomicInteger reads = new AtomicInteger();
        Function<BlockPos, BlockState> counted = p -> { reads.incrementAndGet(); return air(drive).apply(p); };
        assertEquals(Optional.of(aether), match(counted, Direction.SOUTH, Era.AETHER));
        assertTrue(reads.get() <= 274, reads.get() + " reads for the aether drive");

        EngineDesign medium = design("steam_engine_medium");
        Map<BlockPos, BlockState> steam = build(medium, Direction.WEST);
        reads.set(0);
        Function<BlockPos, BlockState> countedSteam = p -> { reads.incrementAndGet(); return air(steam).apply(p); };
        assertEquals(Optional.of(medium), match(countedSteam, Direction.WEST, Era.STEAM));
        assertTrue(reads.get() <= 112, reads.get() + " reads for the steam medium");
    }
    @Test void aCheckThatFallsBackToASmallerDesignStillReadsAtMost274Blocks() {
        for (Era era : Era.values()) {
            java.util.List<EngineDesign> designs = EngineDesign.of(era);
            if (designs.size() < 2) continue;
            // Every cell any of the era's designs asks for holds its part, but one cell only the largest design has, read last, is empty.
            Map<BlockPos, BlockState> world = new HashMap<>();
            // Largest first, so where two designs ask for different parts the next design down gets its own.
            for (EngineDesign d : designs.reversed()) world.putAll(build(d, Direction.NORTH));
            // Each block is read once, so no check of this era can read more than the blocks its designs cover between them.
            Set<BlockPos> covered = new HashSet<>();
            for (EngineDesign d : designs) covered.addAll(build(d, Direction.NORTH).keySet());
            assertTrue(covered.size() <= Forming.MAX_READS, covered.size() + " blocks under the " + era + " designs");
            EngineDesign largest = designs.getLast();
            EngineShape shape = EngineShape.of(largest);
            Set<BlockPos> smaller = new HashSet<>();
            for (EngineDesign d : designs.subList(0, designs.size() - 1)) smaller.addAll(build(d, Direction.NORTH).keySet());
            BlockPos gap = null;
            for (EngineShape.Cell c : shape.cells()) {
                BlockPos p = shape.world(AT, Direction.NORTH, c);
                if (!smaller.contains(p)) gap = p;
            }
            world.remove(gap);
            AtomicInteger reads = new AtomicInteger();
            Function<BlockPos, BlockState> counted = p -> { reads.incrementAndGet(); return air(world).apply(p); };
            assertEquals(Optional.of(designs.get(designs.size() - 2)), match(counted, Direction.NORTH, era), era.name());
            assertTrue(reads.get() <= Forming.MAX_READS, reads.get() + " reads for " + era);
            reads.set(0);
            Forming.nearest(counted, AT, Direction.NORTH, era, FITS);
            assertTrue(reads.get() <= Forming.MAX_READS, reads.get() + " reads for the nearest " + era);
        }
    }

    @Test void aCheckReadsEachBlockOnceAndNoMoreThanTheCap() {
        AtomicInteger reads = new AtomicInteger();
        Function<BlockPos, BlockState> once = Forming.once(p -> { reads.incrementAndGet(); return Blocks.STONE.defaultBlockState(); });
        once.apply(AT);
        once.apply(AT.immutable());
        assertEquals(1, reads.get());
        for (int i = 0; i < 400; i++) once.apply(AT.above(i + 1));
        assertEquals(Forming.MAX_READS, reads.get());
        assertEquals(null, once.apply(AT.below()), "a block past the cap reads as unloaded");
    }

    @Test void theRimTouchesOnlyBlocksOutsideTheEngine() {
        EngineDesign aether = design("aether_engine_large");
        Set<BlockPos> footprint = build(aether, Direction.EAST).keySet();
        java.util.List<Forming.Face> rim = Forming.rim(footprint);
        for (Forming.Face face : rim) {
            assertFalse(footprint.contains(face.outside()), "a rim block is never one of the engine's cells");
            assertTrue(footprint.contains(face.outside().relative(face.toward())), "each face looks at one of the engine's cells");
        }
        int faces = 0;
        for (BlockPos cell : footprint) for (Direction d : Direction.values()) if (!footprint.contains(cell.relative(d))) faces++;
        assertEquals(faces, rim.size(), "every outer face of the engine, once");
        assertEquals(Set.of(new Forming.Face(AT.north(), Direction.SOUTH), new Forming.Face(AT.south(), Direction.NORTH),
                new Forming.Face(AT.east(), Direction.WEST), new Forming.Face(AT.west(), Direction.EAST),
                new Forming.Face(AT.above(), Direction.DOWN), new Forming.Face(AT.below(), Direction.UP)), Set.copyOf(Forming.rim(Set.of(AT))));
    }

    @Test void aMissingTotalSumsEveryRole() {
        assertEquals(0, new Forming.Missing(Map.of(), java.util.List.of()).total());
        assertEquals(7, new Forming.Missing(Map.of(Role.CASING, 4, Role.WORKING, 2, Role.OUTLET, 1), java.util.List.of()).total());
    }

    @Test void theNearestIndexHasFewestMissingAndTiesGoToTheLarger() {
        assertEquals(0, Forming.nearestIndex(new int[]{3, 9}));
        assertEquals(1, Forming.nearestIndex(new int[]{9, 3}));
        assertEquals(1, Forming.nearestIndex(new int[]{5, 5}), "a tie goes to the larger design");
        assertEquals(2, Forming.nearestIndex(new int[]{4, 4, 4}));
        assertEquals(0, Forming.nearestIndex(new int[]{2}));
        assertEquals(-1, Forming.nearestIndex(new int[]{}));
    }

    @Test void aBareControllerIsNearestToTheSmallerDesign() {
        Map<BlockPos, BlockState> world = new HashMap<>(Map.of(AT, part(Role.CONTROLLER)));
        EngineDesign small = design("steam_engine_small");
        Forming.Nearest nearest = Forming.nearest(air(world), AT, Direction.SOUTH, Era.STEAM, FITS).orElseThrow();
        assertEquals(small, nearest.design());
        assertEquals(small.cells() - 1, nearest.missing().total());
        assertEquals(design("turbine_engine_medium"), Forming.nearest(air(world), AT, Direction.SOUTH, Era.TURBINE, FITS).orElseThrow().design());
    }

    @Test void anAlmostBuiltLargerDesignIsNearest() {
        EngineDesign medium = design("steam_engine_medium");
        Map<BlockPos, BlockState> world = build(medium, Direction.EAST);
        world.remove(firstOf(medium, Direction.EAST, Role.WORKING));
        world.remove(firstOf(medium, Direction.EAST, Role.OUTLET));
        Forming.Nearest nearest = Forming.nearest(air(world), AT, Direction.EAST, Era.STEAM, FITS).orElseThrow();
        assertEquals(medium, nearest.design());
        assertEquals(Map.of(Role.CASING, 0, Role.WORKING, 1, Role.OUTLET, 1, Role.CONTROLLER, 0), nearest.missing().counts());
    }

    @Test void aCompleteDesignIsNearestWithNothingMissing() {
        EngineDesign large = design("turbine_engine_large");
        Forming.Nearest nearest = Forming.nearest(air(build(large, Direction.NORTH)), AT, Direction.NORTH, Era.TURBINE, FITS).orElseThrow();
        assertEquals(large, nearest.design());
        assertTrue(nearest.missing().complete());
    }

    @Test void misfitsListEachCellTheGhostShowsWithItsRole() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.WEST);
        BlockPos working = firstOf(small, Direction.WEST, Role.WORKING), outlet = firstOf(small, Direction.WEST, Role.OUTLET);
        BlockPos casing = firstOf(small, Direction.WEST, Role.CASING);
        world.remove(working);
        world.put(outlet, Blocks.SHORT_GRASS.defaultBlockState());
        world.put(casing, Blocks.STONE.defaultBlockState());
        java.util.List<Forming.Misfit> misfits = Forming.misfits(air(world), AT, Direction.WEST, small, FITS);
        assertEquals(Set.of(new Forming.Misfit(working, Role.WORKING, false), new Forming.Misfit(outlet, Role.OUTLET, false),
                new Forming.Misfit(casing, Role.CASING, true)), new HashSet<>(misfits));
        assertEquals(3, misfits.size());
        Forming.Missing missing = Forming.missing(air(world), AT, Direction.WEST, small, FITS);
        assertEquals(missing.total(), misfits.size(), "the ghost and the counts agree");
        assertEquals(java.util.List.of(casing), missing.wrong());
    }

    @Test void aCompleteShapeHasNoMisfitsAndAnUnloadedCellIsOne() {
        EngineDesign small = design("steam_engine_small");
        Map<BlockPos, BlockState> world = build(small, Direction.SOUTH);
        assertTrue(Forming.misfits(air(world), AT, Direction.SOUTH, small, FITS).isEmpty());
        BlockPos casing = firstOf(small, Direction.SOUTH, Role.CASING);
        Function<BlockPos, BlockState> unloaded = p -> p.equals(casing) ? null : air(world).apply(p);
        assertEquals(java.util.List.of(new Forming.Misfit(casing, Role.CASING, false)), Forming.misfits(unloaded, AT, Direction.SOUTH, small, FITS));
    }
}
