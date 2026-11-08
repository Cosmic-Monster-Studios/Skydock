package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.engine.EngineShape.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;

/**
 * The forming rules, free of any level: whether the parts around a controller make one of its era's engines, what a design still
 * lacks, and the states a forming or unforming swap writes. {@code at} returns null for an unloaded cell, which never fits;
 * {@code fits} says whether a state is the part a role asks for.
 */
public final class Forming {
    private Forming() {}

    /** What a design still lacks: misfit cells by role (every role present, zero when complete), and the cells holding a foreign block. */
    public record Missing(Map<Role, Integer> counts, List<BlockPos> wrong) {
        public Missing {
            Map<Role, Integer> copy = new EnumMap<>(Role.class);
            copy.putAll(counts);
            counts = Collections.unmodifiableMap(copy);
            wrong = List.copyOf(wrong);
        }

        public boolean complete() {
            return counts.values().stream().allMatch(n -> n == 0);
        }

        /** Every misfit cell, whatever its role. */
        public int total() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    /** The design a builder is closest to finishing, and what it still lacks. */
    public record Nearest(EngineDesign design, Missing missing) {}

    /**
     * The most blocks one check reads, the largest engine's cells. An era's designs overlap, so a check reads each cell once whichever
     * designs ask for it: the turbines' 112 and 241 cells cover 252 blocks, the steam engines' 47 and 112 cover 114. A cell past the
     * cap reads as unloaded, which never fits; no current design reaches it.
     */
    public static final int MAX_READS = 274;

    /** {@code at} reading each block at most once, and no more than {@link #MAX_READS} blocks in all; later blocks read as unloaded. */
    static Function<BlockPos, BlockState> once(Function<BlockPos, BlockState> at) {
        Map<BlockPos, BlockState> read = new java.util.HashMap<>();
        return p -> {
            if (read.containsKey(p)) return read.get(p);
            if (read.size() >= MAX_READS) return null;
            BlockState s = at.apply(p);
            read.put(p.immutable(), s);
            return s;
        };
    }

    /**
     * The largest design of {@code era} whose every cell fits, largest first and stopping at the first complete one, reading each design
     * only up to its first misfit and each block at most once: at most {@link #MAX_READS} reads.
     */
    public static Optional<EngineDesign> match(Function<BlockPos, BlockState> world, BlockPos controller, Direction facing, Era era,
                                               BiPredicate<BlockState, Role> fits) {
        List<EngineDesign> designs = EngineDesign.of(era);
        Function<BlockPos, BlockState> at = once(world);
        for (int i = designs.size() - 1; i >= 0; i--) {
            EngineDesign design = designs.get(i);
            if (fitsWhole(at, controller, facing, design, fits)) return Optional.of(design);
        }
        return Optional.empty();
    }

    private static boolean fitsWhole(Function<BlockPos, BlockState> at, BlockPos controller, Direction facing, EngineDesign design,
                                     BiPredicate<BlockState, Role> fits) {
        EngineShape shape = EngineShape.of(design);
        for (EngineShape.Cell c : shape.cells()) {
            BlockState s = at.apply(shape.world(controller, facing, c));
            if (s == null || !fits.test(s, c.role())) return false;
        }
        return true;
    }

    /**
     * The era's design with the fewest misfit cells, a tie going to the larger, so the hammer, the engine screen and the build ghost
     * name the engine closest to done. Reads each design in full, larger first, and stops at a complete one; each block is read once,
     * at most {@link #MAX_READS} in all.
     */
    public static Optional<Nearest> nearest(Function<BlockPos, BlockState> world, BlockPos controller, Direction facing, Era era,
                                            BiPredicate<BlockState, Role> fits) {
        List<EngineDesign> designs = EngineDesign.of(era);
        Function<BlockPos, BlockState> at = once(world);
        Missing[] missing = new Missing[designs.size()];
        int[] totals = new int[designs.size()];
        Arrays.fill(totals, Integer.MAX_VALUE);
        for (int i = designs.size() - 1; i >= 0; i--) {
            missing[i] = missing(at, controller, facing, designs.get(i), fits);
            totals[i] = missing[i].total();
            if (totals[i] == 0) break;
        }
        int best = nearestIndex(totals);
        return best < 0 ? Optional.empty() : Optional.of(new Nearest(designs.get(best), missing[best]));
    }

    /** The index of the fewest misfits among designs listed smaller first, a tie going to the larger (later) one; -1 for none. */
    static int nearestIndex(int[] totals) {
        int best = -1;
        for (int i = totals.length - 1; i >= 0; i--) if (best < 0 || totals[i] < totals[best]) best = i;
        return best;
    }

    /** One cell that does not yet hold its part: where it is, the role it asks for, and whether a foreign block must be cleared first. */
    public record Misfit(BlockPos pos, Role role, boolean wrong) {}

    /**
     * Every misfit cell of {@code design}, counted by role. A misfit that is neither air, replaceable nor unloaded holds a block
     * the player must clear first, so it is also listed in {@code wrong}.
     */
    public static Missing missing(Function<BlockPos, BlockState> at, BlockPos controller, Direction facing, EngineDesign design,
                                  BiPredicate<BlockState, Role> fits) {
        Map<Role, Integer> counts = new EnumMap<>(Role.class);
        for (Role r : Role.values()) counts.put(r, 0);
        List<BlockPos> wrong = new ArrayList<>();
        for (Misfit m : misfits(at, controller, facing, design, fits)) {
            counts.merge(m.role(), 1, Integer::sum);
            if (m.wrong()) wrong.add(m.pos());
        }
        return new Missing(counts, wrong);
    }

    /**
     * Each misfit cell of {@code design} in cell order, as the build ghost shows them: {@code wrong} when it holds a block that is
     * neither air, replaceable nor unloaded. {@link #missing} counts the same cells.
     */
    public static List<Misfit> misfits(Function<BlockPos, BlockState> at, BlockPos controller, Direction facing, EngineDesign design,
                                       BiPredicate<BlockState, Role> fits) {
        EngineShape shape = EngineShape.of(design);
        List<Misfit> misfits = new ArrayList<>();
        for (EngineShape.Cell c : shape.cells()) {
            BlockPos p = shape.world(controller, facing, c);
            BlockState s = at.apply(p);
            if (s != null && fits.test(s, c.role())) continue;
            misfits.add(new Misfit(p, c.role(), s != null && !s.isAir() && !s.canBeReplaced()));
        }
        return misfits;
    }

    /** A block just outside an engine, {@code outside}, and the side of it, {@code toward}, that touches one of the engine's cells. */
    public record Face(BlockPos outside, Direction toward) {}

    /**
     * Every face where a block outside {@code footprint} touches one of its cells, so the blocks around a formed engine can be told its
     * cells changed shape without any cell inside being touched. A block touching several cells is listed once per face.
     */
    public static List<Face> rim(Set<BlockPos> footprint) {
        List<Face> faces = new ArrayList<>();
        for (BlockPos cell : footprint) for (Direction d : Direction.values()) {
            BlockPos outside = cell.relative(d);
            if (!footprint.contains(outside)) faces.add(new Face(outside, d.getOpposite()));
        }
        return faces;
    }

    /** The body state of every cell but the controller's, {@code body} giving the state for a cell index. */
    public static Map<BlockPos, BlockState> formStates(BlockPos controller, Direction facing, EngineDesign design, IntFunction<BlockState> body) {
        EngineShape shape = EngineShape.of(design);
        Map<BlockPos, BlockState> states = new LinkedHashMap<>();
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() == Role.CONTROLLER) continue;
            states.put(shape.world(controller, facing, c), body.apply(c.index()));
        }
        return states;
    }

    /** The part state of every cell but the controller's, {@code part} giving the state for a role. */
    public static Map<BlockPos, BlockState> unformStates(BlockPos controller, Direction facing, EngineDesign design, Function<Role, BlockState> part) {
        return unformStates(controller, facing, design, part, Set.of());
    }

    /** As {@link #unformStates(BlockPos, Direction, EngineDesign, Function)}, leaving out the cells in {@code gone} (already broken). */
    public static Map<BlockPos, BlockState> unformStates(BlockPos controller, Direction facing, EngineDesign design, Function<Role, BlockState> part,
                                                         Set<BlockPos> gone) {
        EngineShape shape = EngineShape.of(design);
        Map<BlockPos, BlockState> states = new LinkedHashMap<>();
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() == Role.CONTROLLER) continue;
            BlockPos p = shape.world(controller, facing, c);
            if (!gone.contains(p)) states.put(p, part.apply(c.role()));
        }
        return states;
    }

    /**
     * Whether a formed engine has lost a cell: some loaded cell but the controller's holds a block other than air that {@code holds}
     * rejects as this engine's body there. Air and unloaded cells are tolerated, so an engine whose controller an assembly placed
     * first, formed, is kept while its other cells are still arriving.
     */
    public static boolean lost(Function<BlockPos, BlockState> at, BlockPos controller, Direction facing, EngineDesign design,
                               BiPredicate<BlockState, EngineShape.Cell> holds) {
        EngineShape shape = EngineShape.of(design);
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() == Role.CONTROLLER) continue;
            BlockState now = at.apply(shape.world(controller, facing, c));
            if (now != null && !now.isAir() && !holds.test(now, c)) return true;
        }
        return false;
    }

    /**
     * Whether hammer repair puts a lost {@code cell} of a formed engine back formed, keeping a formed controller over a whole body.
     * A body cell comes back as its body while the controller at {@code controller} still stands formed as this engine
     * ({@code formed}), else as its part; the controller comes back formed only when every other cell still {@code holds} this engine's
     * body, else unformed. An unloaded cell (null) is not formed.
     */
    public static boolean restoresFormed(Function<BlockPos, BlockState> at, BlockPos controller, Direction facing, EngineDesign design,
                                         EngineShape.Cell cell, Predicate<BlockState> formed, BiPredicate<BlockState, EngineShape.Cell> holds) {
        if (cell.role() != Role.CONTROLLER) {
            BlockState now = at.apply(controller);
            return now != null && formed.test(now);
        }
        EngineShape shape = EngineShape.of(design);
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() == Role.CONTROLLER) continue;
            BlockState now = at.apply(shape.world(controller, facing, c));
            if (now == null || !holds.test(now, c)) return false;
        }
        return true;
    }

    /**
     * The unforming swap as it may be written now: the part state of every cell but the controller's whose live state {@code holds}
     * says is still this engine's body for that cell. A cell that is empty, unloaded, broken ({@code gone}) or holds anything else is
     * left alone, so unforming never puts a part where no body stood.
     */
    public static Map<BlockPos, BlockState> unformStates(Function<BlockPos, BlockState> at, BlockPos controller, Direction facing, EngineDesign design,
                                                         Function<Role, BlockState> part, Set<BlockPos> gone,
                                                         BiPredicate<BlockState, EngineShape.Cell> holds) {
        EngineShape shape = EngineShape.of(design);
        Map<BlockPos, BlockState> states = new LinkedHashMap<>();
        for (EngineShape.Cell c : shape.cells()) {
            if (c.role() == Role.CONTROLLER) continue;
            BlockPos p = shape.world(controller, facing, c);
            if (gone.contains(p)) continue;
            BlockState now = at.apply(p);
            if (now != null && holds.test(now, c)) states.put(p, part.apply(c.role()));
        }
        return states;
    }
}
