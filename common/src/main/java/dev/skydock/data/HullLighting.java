package dev.skydock.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Finds the floors inside a hull where a monster could spawn (a sturdy top under two cells of air, with the hull
 * overhead) and places lanterns until block light reaches every one of them. Overworld monsters need block light 0,
 * so one level of light is enough.
 */
final class HullLighting {
    /** How far from an unlit floor a lantern may stand, so it can reach a corner rather than stand mid-room. */
    private static final int SEARCH = 6;

    private HullLighting() {}

    /** Lights {@code cells} with {@code lantern}, handing each placement to {@code place} (which must add it to {@code cells}). */
    static void light(Map<BlockPos, BlockState> cells, BlockState lantern, BiConsumer<BlockPos, BlockState> place) {
        light(cells, lantern, place, pos -> true);
    }

    /** As {@link #light(Map, BlockState, BiConsumer)}, preferring lanterns where {@code allowed} says, so none goes inside an engine's box while another spot can light the floor. */
    static void light(Map<BlockPos, BlockState> cells, BlockState lantern, BiConsumer<BlockPos, BlockState> place, java.util.function.Predicate<BlockPos> allowed) {
        Set<BlockPos> lit = new HashSet<>();
        for (BlockPos floor : darkFloors(cells)) {
            if (lit.contains(floor) || cells.containsKey(floor)) continue;
            BlockPos best = null;
            long bestScore = Long.MIN_VALUE;
            for (BlockPos candidate : near(cells, floor)) {
                if (!spawnable(cells, candidate) || !allowed.test(candidate)) continue;
                Set<BlockPos> reach = reach(cells, candidate, lantern.getLightEmission());
                long gained = reach.stream().filter(pos -> !lit.contains(pos) && spawnable(cells, pos)).count();
                // Out of the way first (never a doorway, a corridor or the floor in front of an opening), then a corner, then the most floor lit.
                long score = (inTheWay(cells, candidate) ? 0 : 1L << 40) + (corner(cells, candidate) ? 1L << 30 : walls(cells, candidate) * (1L << 20)) + gained;
                if (score > bestScore) { bestScore = score; best = candidate; }
            }
            // With no allowed spot in reach the floor itself takes the lantern: a lit hold matters more than where it stands.
            if (best == null) best = floor;
            place.accept(best, lantern);
            lit.addAll(reach(cells, best, lantern.getLightEmission()));
        }
    }

    /** Covered spawnable floors that no light source in {@code cells} reaches. */
    static List<BlockPos> darkFloors(Map<BlockPos, BlockState> present) {
        Set<BlockPos> lit = new HashSet<>();
        for (Map.Entry<BlockPos, BlockState> cell : present.entrySet())
            if (cell.getValue().getLightEmission() > 0) lit.addAll(reach(present, cell.getKey(), cell.getValue().getLightEmission()));
        int[] box = bounds(present);
        List<BlockPos> dark = new ArrayList<>();
        for (int y = box[1]; y <= box[4]; y++) for (int z = box[2]; z <= box[5]; z++) for (int x = box[0]; x <= box[3]; x++) {
            BlockPos pos = new BlockPos(x, y, z);
            if (spawnable(present, pos) && covered(present, pos, box[4]) && !lit.contains(pos)) dark.add(pos);
        }
        return dark;
    }

    private static boolean spawnable(Map<BlockPos, BlockState> cells, BlockPos pos) {
        if (cells.containsKey(pos) || cells.containsKey(pos.above())) return false;
        BlockState below = cells.get(pos.below());
        return below != null && below.isFaceSturdy(EmptyBlockGetter.INSTANCE, pos.below(), Direction.UP);
    }

    private static boolean covered(Map<BlockPos, BlockState> cells, BlockPos pos, int top) {
        for (int y = pos.getY() + 2; y <= top; y++) if (blocks(cells, new BlockPos(pos.getX(), y, pos.getZ()))) return true;
        return false;
    }

    private static boolean blocks(Map<BlockPos, BlockState> cells, BlockPos pos) {
        BlockState state = cells.get(pos);
        return state != null && state.getLightBlock(EmptyBlockGetter.INSTANCE, pos) >= 15;
    }

    /** The cells a light of {@code level} at {@code source} brightens to at least 1, spreading as block light does. */
    private static Set<BlockPos> reach(Map<BlockPos, BlockState> cells, BlockPos source, int level) {
        Map<BlockPos, Integer> best = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        best.put(source, level);
        queue.add(source);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            int here = best.get(pos);
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (blocks(cells, next)) continue;
                BlockState state = cells.get(next);
                int there = here - Math.max(1, state == null ? 0 : state.getLightBlock(EmptyBlockGetter.INSTANCE, next));
                if (there <= 0 || best.getOrDefault(next, 0) >= there) continue;
                best.put(next, there);
                queue.add(next);
            }
        }
        return best.keySet();
    }

    /** Air cells within {@link #SEARCH} steps of {@code from}, walking only through air. */
    private static Set<BlockPos> near(Map<BlockPos, BlockState> cells, BlockPos from) {
        Set<BlockPos> seen = new LinkedHashSet<>(List.of(from));
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>(List.of(from));
        for (int step = 0; step < SEARCH; step++) {
            ArrayDeque<BlockPos> next = new ArrayDeque<>();
            for (BlockPos pos : frontier) for (Direction direction : Direction.values()) {
                BlockPos to = pos.relative(direction);
                if (!cells.containsKey(to) && seen.add(to)) next.add(to);
            }
            frontier = next;
        }
        return seen;
    }

    /** Walls on two sides that meet, rather than face each other. */
    private static boolean corner(Map<BlockPos, BlockState> cells, BlockPos pos) {
        boolean northSouth = blocks(cells, pos.north()) || blocks(cells, pos.south()), eastWest = blocks(cells, pos.east()) || blocks(cells, pos.west());
        return northSouth && eastWest && !narrow(cells, pos);
    }

    /** In a one-wide gap (walls on opposite sides), or right beside one, where a lantern would block the way through. */
    static boolean inTheWay(Map<BlockPos, BlockState> cells, BlockPos pos) {
        if (narrow(cells, pos)) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(direction);
            if (!blocks(cells, next) && !blocks(cells, next.above()) && narrow(cells, next)) return true;
        }
        return false;
    }

    private static boolean narrow(Map<BlockPos, BlockState> cells, BlockPos pos) {
        return blocks(cells, pos.north()) && blocks(cells, pos.south()) || blocks(cells, pos.east()) && blocks(cells, pos.west());
    }

    private static int walls(Map<BlockPos, BlockState> cells, BlockPos pos) {
        int walls = 0;
        for (Direction direction : Direction.Plane.HORIZONTAL) if (blocks(cells, pos.relative(direction))) walls++;
        return walls;
    }

    private static int[] bounds(Map<BlockPos, BlockState> cells) {
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (BlockPos pos : cells.keySet()) {
            box[0] = Math.min(box[0], pos.getX()); box[1] = Math.min(box[1], pos.getY()); box[2] = Math.min(box[2], pos.getZ());
            box[3] = Math.max(box[3], pos.getX()); box[4] = Math.max(box[4], pos.getY()); box[5] = Math.max(box[5], pos.getZ());
        }
        return box;
    }
}
