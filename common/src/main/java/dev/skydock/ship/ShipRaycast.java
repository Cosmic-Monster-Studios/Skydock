package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Predicate;

/**
 * A ray against the hulls in the air. Each hull is walked cell by cell along the ray in its own cell frame, so the cost grows with
 * the ray's length rather than with the box the ray spans. Every walked cell and its 26 neighbours are tried with the block's outline
 * shape, as the hull pick does; deployed boarding-ramp treads stop the ray too.
 */
public final class ShipRaycast {
    /** {@code cell} is the hull cell struck (for a tread, the cell holding it), {@code location} the world point, {@code distance} from the ray's start. */
    public record Hit(Ship ship, BlockPos cell, Vec3 location, Direction face, double distance) {}

    /** Past this distance beyond the nearest hit no shape can lie nearer: a cell centre is under one block from its cell's faces, and a shape reaches at most one block past its cell. */
    private static final double STOP_MARGIN = 7;
    private static final double NUDGE = 1e-7;

    private ShipRaycast() {}

    /** The nearest hull hit on the world segment over the level's ships that pass {@code filter}; client and server levels alike. */
    public static Optional<Hit> clip(Level level, Vec3 from, Vec3 to, Predicate<Ship> filter) {
        return clip(ShipManager.ships(level), from, to, filter);
    }

    static Optional<Hit> clip(Collection<Ship> ships, Vec3 from, Vec3 to, Predicate<Ship> filter) {
        AABB segment = new AABB(from, to);
        Hit best = null;
        for (Ship ship : ships) {
            if (!filter.test(ship) || !ship.collisionWorldBounds().inflate(1).intersects(segment)) continue;
            Optional<Hit> hit = clipShip(ship, from, to);
            if (hit.isPresent() && (best == null || hit.get().distance() < best.distance())) best = hit.get();
        }
        return Optional.ofNullable(best);
    }

    /** One ship, world-space segment. */
    static Optional<Hit> clipShip(Ship ship, Vec3 from, Vec3 to) { return clipShip(ship, from, to, ship.rampBoxes()); }

    /** One ship, world-space segment, with {@code treads} (pivot-relative, as {@link Ship#rampBoxes()} gives them) as its deployed ramps. */
    static Optional<Hit> clipShip(Ship ship, Vec3 from, Vec3 to, List<AABB> treads) {
        Vec3 a = ship.worldToBlock(from), b = ship.worldToBlock(to), center = ship.center();
        AABB bounds = ship.hullBounds().move(center).inflate(1);
        ShipBlockView view = new ShipBlockView(ship);
        Set<BlockPos> tried = new HashSet<>();
        BlockHitResult[] best = { null };
        BlockPos[] bestCell = { null };
        double[] bestDistance = { Double.MAX_VALUE };
        walk(a, b, bounds, cell -> {
            if (best[0] != null && a.distanceTo(Vec3.atCenterOf(cell)) > bestDistance[0] + STOP_MARGIN) return true;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos n = cell.offset(dx, dy, dz);
                if (!tried.add(n)) continue;
                BlockState state = ship.state(n);
                if (state.isAir()) continue;
                BlockHitResult hit = state.getShape(view, n).clip(a, b, n);
                if (hit == null) continue;
                double d = a.distanceTo(hit.getLocation());
                if (d < bestDistance[0]) { bestDistance[0] = d; best[0] = hit; bestCell[0] = n; }
            }
            return false;
        });
        for (AABB tread : treads) {
            AABB local = tread.move(center.x, 0, center.z);
            BlockHitResult hit = AABB.clip(List.of(local), a, b, BlockPos.ZERO);
            if (hit == null) continue;
            double d = a.distanceTo(hit.getLocation());
            if (d < bestDistance[0]) { bestDistance[0] = d; best[0] = hit; bestCell[0] = BlockPos.containing(local.getCenter()); }
        }
        if (best[0] == null) return Optional.empty();
        Vec3 world = ship.blockToWorld(best[0].getLocation());
        return Optional.of(new Hit(ship, bestCell[0], world, best[0].getDirection(), from.distanceTo(world)));
    }

    /**
     * Visits, in order, every cell the segment crosses inside {@code bounds}, all in the cell frame, until {@code visit} returns true.
     * The cell passed is a mutable position; callers keep it with {@code immutable()}.
     */
    static void walk(Vec3 localFrom, Vec3 localTo, AABB bounds, Predicate<BlockPos> visit) {
        double[] from = { localFrom.x, localFrom.y, localFrom.z };
        double[] d = { localTo.x - localFrom.x, localTo.y - localFrom.y, localTo.z - localFrom.z };
        double[] min = { bounds.minX, bounds.minY, bounds.minZ }, max = { bounds.maxX, bounds.maxY, bounds.maxZ };
        double t0 = 0, t1 = 1;
        for (int i = 0; i < 3; i++) {
            if (d[i] == 0) {
                if (from[i] < min[i] || from[i] > max[i]) return;
                continue;
            }
            double ta = (min[i] - from[i]) / d[i], tb = (max[i] - from[i]) / d[i];
            if (ta > tb) { double s = ta; ta = tb; tb = s; }
            t0 = Math.max(t0, ta); t1 = Math.min(t1, tb);
        }
        if (t0 > t1) return;
        double length = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        if (length == 0) { visit.test(BlockPos.containing(localFrom).mutable()); return; }
        double nudge = NUDGE / length, mid = (t0 + t1) / 2;
        double ts = Math.min(t0 + nudge, mid), te = Math.max(t1 - nudge, mid);
        int[] cell = new int[3], end = new int[3], step = new int[3];
        double[] tMax = new double[3], tDelta = new double[3];
        for (int i = 0; i < 3; i++) {
            cell[i] = (int) Math.floor(from[i] + ts * d[i]);
            end[i] = (int) Math.floor(from[i] + te * d[i]);
            step[i] = (int) Math.signum(d[i]);
            if (d[i] == 0) { tMax[i] = Double.POSITIVE_INFINITY; tDelta[i] = Double.POSITIVE_INFINITY; continue; }
            tDelta[i] = 1 / Math.abs(d[i]);
            tMax[i] = (cell[i] + (d[i] > 0 ? 1 : 0) - from[i]) / d[i];
        }
        int steps = Math.abs(end[0] - cell[0]) + Math.abs(end[1] - cell[1]) + Math.abs(end[2] - cell[2]) + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int n = 0; n < steps; n++) {
            if (visit.test(pos.set(cell[0], cell[1], cell[2]))) return;
            if (cell[0] == end[0] && cell[1] == end[1] && cell[2] == end[2]) return;
            int axis = tMax[0] <= tMax[1] && tMax[0] <= tMax[2] ? 0 : tMax[1] <= tMax[2] ? 1 : 2;
            cell[axis] += step[axis];
            tMax[axis] += tDelta[axis];
        }
    }
}
