package dev.skydock.data;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A walk through a ship in a player's own body, which is 0.6 wide and 1.8 high, steps and jumps up to 1.2, climbs rungs, and never drops
 * where it could not get back up. Blocks have the shapes they have in the game; doors and gates stand open, since the crew opens them. A
 * look from a player's eyes stops at the first block in its way.
 */
final class CrewWalk {
    /** The body is tried at every eighth of a block across; heights are kept to a thirty-second. */
    private static final int ACROSS = 8, UP = 32;
    private static final double HALF = .3, TALL = 1.8, EYE = 1.62, JUMP = 1.2, PULL = .25, HAIR = 1e-4;
    /** Under a docked hull: the ground its controller stands on, a block below the hull's lowest layer. */
    private static final int GROUND = -1;
    /** The most treads a boarding ramp lowers, each half a block below the last (RampGeometry). */
    private static final int TREADS = 12;

    private final Map<BlockPos, String> cells;
    /** The box walked in, in cells: its low corner in the ship's own, and its size. */
    private int west, low, north, wide, high, deep;
    /** By cell of that box: what a body meets, what a look meets, as boxes of {x, y, z, x, y, z}; and whether it is a rung. */
    private double[][][] body, look;
    private boolean[] rung;
    private boolean docked;
    private final LongOpenHashSet stood = new LongOpenHashSet();
    private final LongArrayFIFOQueue next = new LongArrayFIFOQueue();
    /** Where eyes have been, by column: a few to each cell and height. */
    private Map<Long, List<double[]>> eyes;

    CrewWalk(Map<BlockPos, String> cells) { this.cells = cells; }

    // ---- Where the crew gets ----

    /** Walks the ship from beside its helm as far as it goes, flying: there is nothing but air round the hull. False when nobody can stand at the helm. */
    boolean from(BlockPos helm) {
        lay(3);
        begin(helm);
        boolean stands = !next.isEmpty();
        while (!next.isEmpty()) step(next.dequeueLong());
        return stands;
    }

    /** Whether the crew comes down from the helm to the ground beside the docked ship, by rungs or steps, and so gets aboard from there. Its ramps are up: they come down only where it moors after a flight. */
    boolean boards(BlockPos helm) {
        docked = true;
        lay(TREADS + 3);
        for (int x = 0; x < wide; x++) for (int z = 0; z < deep; z++) body[at(x, GROUND - 1 - low, z)] = CUBE;
        begin(helm);
        int ground = (GROUND - low) * UP;
        while (!next.isEmpty()) {
            long key = next.dequeueLong();
            int x = (int) (key >> 40) / ACROSS, z = (int) (key >> 20 & 0xfffff) / ACROSS;
            if ((key & 0xfffff) == ground && (x < TREADS || z < TREADS || x >= wide - TREADS || z >= deep - TREADS)) return true;
            step(key);
        }
        return false;
    }

    /** The boarding ramps that nobody gets down from the helm, once the ship has moored and all of them are out. */
    List<BlockPos> idleRamps(BlockPos helm) {
        lay(TREADS + 3);
        List<BlockPos> idle = new ArrayList<>(cells.keySet().stream().filter(p -> cells.get(p).startsWith("skydock:boarding_ramp")).toList());
        for (BlockPos ramp : idle) lower(ramp, facing(cells.get(ramp)));
        begin(helm);
        while (!next.isEmpty() && !idle.isEmpty()) {
            long key = next.dequeueLong();
            idle.removeIf(ramp -> onTread(key, ramp, facing(cells.get(ramp)), treads(ramp)));
            step(key);
        }
        return idle;
    }
    private boolean onTread(long key, BlockPos ramp, Direction way, int i) {
        BlockPos p = ramp.relative(way, i);
        return (int) (key >> 40) / ACROSS == p.getX() - west && (int) (key >> 20 & 0xfffff) / ACROSS == p.getZ() - north && 2 * (key & 0xfffff) == (2 * (ramp.getY() - low) + 2 - i) * UP;
    }

    /** Whether somebody stood on both sides of a door and in its way. */
    boolean passes(BlockPos door) {
        Direction way = facing(cells.get(door));
        for (int side = -1; side <= 1; side++) {
            BlockPos at = door.relative(way, side);
            if (looks().getOrDefault(column(at.getX() - west, at.getZ() - north), List.of()).stream().noneMatch(eye -> Math.abs(eye[1] - EYE + low - door.getY()) <= 1.25)) return false;
        }
        return true;
    }

    /** Whether somebody who walked here can use the block at {@code p}: a look at it from within {@code reach} meets nothing before it. */
    boolean reaches(BlockPos p, double reach) {
        double[] b = {1, 1, 1, 0, 0, 0};
        for (double[] box : look[at(p.getX() - west, p.getY() - low, p.getZ() - north)]) for (int a = 0; a < 3; a++) { b[a] = Math.min(b[a], box[a]); b[a + 3] = Math.max(b[a + 3], box[a + 3]); }
        List<double[]> marks = new ArrayList<>();
        for (Direction d : Direction.values()) marks.add(new double[] {mark(b, 0, d.getStepX()), mark(b, 1, d.getStepY()), mark(b, 2, d.getStepZ())});
        return sees(p, reach, marks, false);
    }
    /** A point four fifths of the way from the middle of a box to its side. */
    private static double mark(double[] b, int axis, int side) { return (b[axis] + b[axis + 3]) / 2 + side * .4 * (b[axis + 3] - b[axis]); }

    /** Whether somebody who walked here can work the soil at {@code p}, from over it. */
    boolean tends(BlockPos p, double reach) { return sees(p, reach, List.of(new double[] {.5, .999, .5}), true); }

    private boolean sees(BlockPos p, double reach, List<double[]> marks, boolean over) {
        int x = p.getX() - west, y = p.getY() - low, z = p.getZ() - north, far = (int) Math.ceil(reach) + 1;
        for (int r = 0; r <= far; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            for (double[] eye : looks().getOrDefault(column(x + dx, z + dz), List.of())) {
                if (Math.abs(eye[1] - y) > reach + 1 || over && eye[1] < y + 1.1) continue;
                for (double[] m : marks) if (meets(eye, new double[] {x + m[0], y + m[1], z + m[2]}, reach) == at(x, y, z)) return true;
            }
        }
        return false;
    }

    // ---- The body ----

    /** Lays the ship out in a box of cells that leaves {@code margin} round it. */
    private void lay(int margin) {
        int[] least = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, most = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (BlockPos p : cells.keySet()) {
            int[] c = {p.getX(), p.getY(), p.getZ()};
            for (int a = 0; a < 3; a++) { least[a] = Math.min(least[a], c[a]); most[a] = Math.max(most[a], c[a]); }
        }
        west = least[0] - margin; low = Math.min(least[1], 0) - 3; north = least[2] - margin;
        wide = most[0] - west + margin + 1; high = most[1] - low + 4; deep = most[2] - north + margin + 1;
        body = new double[wide * high * deep][][];
        look = new double[wide * high * deep][][];
        rung = new boolean[wide * high * deep];
        cells.forEach((p, text) -> {
            int at = at(p.getX() - west, p.getY() - low, p.getZ() - north);
            Shape shape = shape(text);
            body[at] = shape.body; look[at] = shape.look; rung[at] = climbs(text);
        });
    }

    /** Lays out a ramp's treads, down to the ground or as far as they go. */
    private void lower(BlockPos ramp, Direction way) {
        for (int i = 1; i <= treads(ramp); i++) {
            BlockPos p = ramp.relative(way, i).below(i / 2);
            double y = i % 2 == 1 ? 0 : .5;
            body[at(p.getX() - west, p.getY() - low, p.getZ() - north)] = new double[][] {{0, y, 0, 1, y + .5, 1}};
        }
    }

    private static int treads(BlockPos ramp) { return Math.min(TREADS, 2 * (ramp.getY() - GROUND) + 1); }

    private void begin(BlockPos helm) {
        for (int i = -ACROSS; i < 2 * ACROSS; i++) for (int j = -ACROSS; j < 2 * ACROSS; j++) {
            double x = helm.getX() - west + (double) i / ACROSS, z = helm.getZ() - north + (double) j / ACROSS, y = helm.getY() - low;
            for (double top : floors(x, z, y - .6, y + .1)) if (free(x, z, top, top + TALL)) go(x, top, z);
        }
    }

    /** One step on from a place, every way there is. */
    private void step(long key) {
        double x = (double) (key >> 40) / ACROSS, z = (double) (key >> 20 & 0xfffff) / ACROSS, y = (double) (key & 0xfffff) / UP;
        boolean held = holds(x, y, z);
        if (held && free(x, z, y + PULL, y + PULL + TALL)) go(x, y + PULL, z);
        if ((held || rung(x, y - HAIR, z)) && free(x, z, y - PULL, y - PULL + TALL)) go(x, y - PULL, z);
        if (!held && floors(x, z, y, y).length > 0) for (double up = PULL; up < JUMP; up += PULL) if (rung(x, y + up, z)) {
            if (free(x, z, y, y + up + TALL)) go(x, y + up, z);
            break;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            double u = x + (double) d.getStepX() / ACROSS, v = z + (double) d.getStepZ() / ACROSS;
            if (u < 1 || v < 1 || u > wide - 1 || v > deep - 1) continue;
            if (free(u, v, y, y + TALL)) {
                if (holds(u, y, v) || rung(u, y - HAIR, v)) go(u, y, v);
                double[] tops = floors(u, v, y - JUMP, y);
                if (tops.length > 0) go(u, tops[tops.length - 1], v);
            } else for (double top : floors(u, v, y + .01, y + JUMP)) if (free(x, z, y, top + TALL) && free(u, v, top, top + TALL)) { go(u, top, v); break; }
        }
    }

    private void go(double x, double y, double z) {
        long key = Math.round(x * ACROSS) << 40 | Math.round(z * ACROSS) << 20 | Math.round(y * UP);
        if (y >= 1 && stood.add(key)) next.enqueue(key);
    }

    /** A climber holds on by the feet, and to a launched ship's rungs by the middle too (ShipCollision.onClimbable). */
    private boolean holds(double x, double y, double z) { return rung(x, y, z) || !docked && rung(x, y + TALL / 2, z); }
    private boolean rung(double x, double y, double z) { return rung[at((int) x, (int) y, (int) z)]; }
    private int at(int x, int y, int z) { return x + wide * (z + deep * y); }

    /** Whether a body in the middle of {@code x}, {@code z} meets nothing between two heights. */
    private boolean free(double x, double z, double lo, double hi) {
        for (int a = (int) (x - HALF + HAIR); a <= (int) (x + HALF - HAIR); a++) for (int c = (int) (z - HALF + HAIR); c <= (int) (z + HALF - HAIR); c++)
            for (int b = (int) lo - 1; b <= (int) (hi - HAIR) && b < high; b++) {
                double[][] boxes = body[at(a, b, c)];
                if (boxes != null) for (double[] s : boxes) if (under(s, a, c, x, z) && b + s[1] < hi - HAIR && b + s[4] > lo + HAIR) return false;
            }
        return true;
    }

    /** The tops under a body between two heights, lowest first. */
    private double[] floors(double x, double z, double lo, double hi) {
        double[] out = new double[16];
        int n = 0;
        for (int a = (int) (x - HALF + HAIR); a <= (int) (x + HALF - HAIR); a++) for (int c = (int) (z - HALF + HAIR); c <= (int) (z + HALF - HAIR); c++)
            for (int b = Math.max(0, (int) lo - 2); b <= (int) (hi + HAIR) && b < high; b++) {
                double[][] boxes = body[at(a, b, c)];
                if (boxes != null) for (double[] s : boxes) if (under(s, a, c, x, z) && b + s[4] >= lo - HAIR && b + s[4] <= hi + HAIR) {
                    if (n == out.length) out = Arrays.copyOf(out, 2 * n);
                    out[n++] = b + s[4];
                }
            }
        out = Arrays.copyOf(out, n);
        Arrays.sort(out);
        return out;
    }
    private static boolean under(double[] s, int a, int c, double x, double z) { return a + s[0] < x + HALF - HAIR && a + s[3] > x - HALF + HAIR && c + s[2] < z + HALF - HAIR && c + s[5] > z - HALF + HAIR; }

    // ---- The eyes ----

    private static long column(int x, int z) { return (long) x << 32 | z; }
    private Map<Long, List<double[]>> looks() {
        if (eyes != null) return eyes;
        Map<Long, Map<Long, double[]>> by = new HashMap<>();
        for (long key : stood) {
            int i = (int) (key >> 40), j = (int) (key >> 20 & 0xfffff), y = (int) (key & 0xfffff);
            long quarter = (long) y << 2 | i % ACROSS / (ACROSS / 2) << 1 | j % ACROSS / (ACROSS / 2);
            by.computeIfAbsent(column(i / ACROSS, j / ACROSS), k -> new HashMap<>()).putIfAbsent(quarter, new double[] {(double) i / ACROSS, (double) y / UP + EYE, (double) j / ACROSS});
        }
        eyes = new HashMap<>();
        by.forEach((k, places) -> eyes.put(k, List.copyOf(places.values())));
        return eyes;
    }

    /** The cell of the first block a look from one point to another meets, or -1: cell by cell along the line, and exact at corners. */
    private int meets(double[] from, double[] to, double reach) {
        double[] way = {to[0] - from[0], to[1] - from[1], to[2] - from[2]}, side = new double[3], each = new double[3];
        if (Math.sqrt(way[0] * way[0] + way[1] * way[1] + way[2] * way[2]) > reach) return -1;
        int[] cell = new int[3];
        for (int a = 0; a < 3; a++) {
            if (way[a] == 0) way[a] = 1e-12;
            cell[a] = (int) from[a];
            each[a] = Math.abs(1 / way[a]);
            side[a] = (way[a] > 0 ? cell[a] + 1 - from[a] : from[a] - cell[a]) * each[a];
        }
        while (true) {
            int at = at(cell[0], cell[1], cell[2]);
            if (look[at] != null) for (double[] box : look[at]) {
                double in = 0, out = 1.02;
                for (int a = 0; a < 3; a++) {
                    double p = (cell[a] + box[a] - from[a]) / way[a], q = (cell[a] + box[a + 3] - from[a]) / way[a];
                    in = Math.max(in, Math.min(p, q)); out = Math.min(out, Math.max(p, q));
                }
                if (in <= out) return at;
            }
            int a = side[0] < side[1] ? (side[0] < side[2] ? 0 : 2) : side[1] < side[2] ? 1 : 2;
            if (side[a] > 1.02) return -1;
            cell[a] += way[a] > 0 ? 1 : -1;
            side[a] += each[a];
        }
    }

    // ---- The shapes ----

    private record Shape(double[][] body, double[][] look) {}
    private static final Map<String, Shape> SHAPES = new ConcurrentHashMap<>();
    private static final double[][] CUBE = {{0, 0, 0, 1, 1, 1}}, NONE = {};

    private static Shape shape(String text) { return SHAPES.computeIfAbsent(text, CrewWalk::read); }

    private static Shape read(String text) {
        if (!text.startsWith("minecraft:")) {
            String like = text.replace("skydock:timber_railing", "minecraft:oak_fence").replace("skydock:canopy_glass_slab", "minecraft:oak_slab").replace("skydock:canopy_glass_stairs", "minecraft:oak_stairs");
            if (like.equals(text)) { double[][] own = skydock(text); return new Shape(own, own); }
            text = like;
        }
        BlockState state = PatternJson.state(text);
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock) return new Shape(NONE, NONE);
        return new Shape(boxes(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)), boxes(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)));
    }
    private static double[][] boxes(VoxelShape shape) { return shape.toAabbs().stream().map(b -> new double[] {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ}).toArray(double[][]::new); }

    /** Skydock's own blocks, which no test registers, as their classes shape them. Landing skids and engine bodies count as whole cubes: a little more than they fill, so a way found past them is clear in the game too. */
    private static double[][] skydock(String text) {
        Direction way = facing(text);
        return switch (text.replaceFirst("\\[.*", "").substring("skydock:".length())) {
            case "helm" -> boxes(1, 0, 1, 15, 20, 15);
            case "seat" -> boxes(2, 0, 2, 14, 8, 14);
            case "engine_telegraph" -> boxes(3, 0, 3, 13, 16, 13);
            case "ships_bell" -> boxes(2, 0, 2, 14, 16, 14);
            case "chart_table" -> boxes(0, 0, 0, 16, 14, 16);
            case "aether_cannon" -> boxes(1, 0, 1, 15, 12, 15);
            case "searchlight" -> boxes(1, 0, 1, 15, 15, 15);
            case "smokestack" -> "false".equals(PatternAudit.property(text, "up")) ? boxes(3.4, 0, 3.4, 12.6, 12, 12.6, 1, 12, 1, 15, 16, 15) : boxes(3.4, 0, 3.4, 12.6, 16, 12.6);
            case "brass_lantern" -> boxes(5, 0, 5, 11, 13, 11);
            case "speed_pennant" -> boxes(5, 0, 5, 11, 1, 11, 6.5, 0, 6.5, 9.5, 16, 9.5);
            case "canvas_awning" -> turned(way, boxes(0, 13, 0, 16, 16, 16, 1, 0, 13, 3, 13, 15, 13, 0, 13, 15, 13, 15));
            case "signal_flag" -> turned(way, boxes(7, 0, 7, 9, 16, 9, 8, 7, 8, 16, 15, 9));
            case "instrument_panel" -> turned(way, boxes(1, 1, 12, 15, 15, 16));
            case "nameplate" -> turned(way, boxes(1, 4, 15, 15, 12, 16));
            case "rope_net", "rope_ladder" -> turned(way, boxes(0, 0, 13, 16, 16, 16));
            case "rudder_fin" -> turned(way, boxes(6, 0, 0, 10, 16, 16));
            case "running_light" -> way == Direction.UP ? boxes(5, 0, 5, 11, 7, 11) : way == Direction.DOWN ? boxes(5, 9, 5, 11, 16, 11) : turned(way, boxes(5, 5, 9, 11, 11, 16));
            case "brass_conduit" -> pipe(text, 5, 6);
            case "steam_pipe", "aether_conduit" -> pipe(text, 5, 5);
            case "exhaust_trunk" -> pipe(text, 3, 3);
            default -> CUBE;
        };
    }
    /** Boxes given in sixteenths, six to a box. */
    private static double[][] boxes(double... at) {
        double[][] out = new double[at.length / 6][6];
        for (int i = 0; i < at.length; i++) out[i / 6][i % 6] = at[i] / 16;
        return out;
    }
    /** What is shaped facing north, facing another way. */
    private static double[][] turned(Direction way, double[][] north) {
        double[][] out = north;
        for (Direction d = Direction.NORTH; d != way && way.getAxis().isHorizontal(); d = d.getClockWise())
            out = Arrays.stream(out).map(b -> new double[] {1 - b[5], b[1], b[0], 1 - b[2], b[4], b[3]}).toArray(double[][]::new);
        return out;
    }
    /** A pipe's core, {@code in} from the sides of its cell, with an arm, {@code arm} from them, wherever it joins on. */
    private static double[][] pipe(String text, double in, double arm) {
        List<double[]> out = new ArrayList<>(List.of(boxes(in, in, in, 16 - in, 16 - in, 16 - in)));
        for (Direction d : Direction.values()) {
            if (!"true".equals(PatternAudit.property(text, d.getSerializedName()))) continue;
            double[] b = {arm, arm, arm, 16 - arm, 16 - arm, 16 - arm};
            int axis = d.getAxis().ordinal();
            boolean far = d.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            b[axis] = far ? 16 - in : 0; b[axis + 3] = far ? 16 : in;
            out.addAll(List.of(boxes(b)));
        }
        return out.toArray(double[][]::new);
    }

    static boolean climbs(String text) {
        return text.startsWith("skydock:rope_ladder") || text.startsWith("skydock:rope_net") || text.startsWith("minecraft:ladder") || text.startsWith("minecraft:vine");
    }
    private static Direction facing(String text) {
        Direction d = Direction.byName(String.valueOf(PatternAudit.property(text, "facing")));
        return d == null ? Direction.NORTH : d;
    }
}
