package dev.skydock.part;

import dev.skydock.ship.ShipCollision;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.IntPredicate;

/** The treads of a deployed boarding ramp, cell-relative: tread i (from 1) is the cell i blocks out, half a block lower per block. */
public final class RampGeometry {
    public static final int MAX = 12;
    public static final double RISE = .5;

    private RampGeometry() {}

    public record Ramp(BlockPos cell, Direction facing, int extension) {}

    public static AABB tread(Direction facing, int i) {
        double minY = 0.0 - RISE * (i - 1);
        return cell(facing, i, minY, minY + RISE);
    }

    public static List<AABB> treads(Direction facing, int extension) {
        List<AABB> result = new ArrayList<>(Math.max(0, extension));
        for (int i = 1; i <= extension; i++) result.add(tread(facing, i));
        return result;
    }

    /** Tread {@code i} moved down by {@link #RISE}: where ground supporting it would be. */
    public static AABB below(Direction facing, int i) {
        return tread(facing, i).move(0, -RISE, 0);
    }

    /** The cell past tread {@code i}, from the next tread's bottom to {@link #RISE} above this tread's top. */
    public static AABB beyond(Direction facing, int i) {
        return cell(facing, i + 1, tread(facing, i + 1).minY, tread(facing, i).maxY + RISE);
    }

    private static AABB cell(Direction facing, int out, double minY, double maxY) {
        double x = 0.0 + facing.getStepX() * out, z = 0.0 + facing.getStepZ() * out;
        return new AABB(x, minY, z, x + 1, maxY, z + 1);
    }

    /** How many treads to deploy: as far as they are clear, up to {@code max}, if the last is supported; otherwise none. */
    public static int extension(IntPredicate treadClear, IntPredicate endSupported, int max) {
        int n = 0;
        while (n < max && treadClear.test(n + 1)) n++;
        return n > 0 && endSupported.test(n) ? n : 0;
    }

    /** Every deployed tread, relative to the ship's pivot as hull boxes are. */
    public static List<AABB> boxes(Collection<Ramp> ramps, Vec3 center) {
        List<AABB> result = new ArrayList<>();
        for (Ramp ramp : ramps) {
            double dx = ramp.cell().getX() - center.x, dy = ramp.cell().getY(), dz = ramp.cell().getZ() - center.z;
            for (AABB t : treads(ramp.facing(), ramp.extension())) result.add(t.move(dx, dy, dz));
        }
        return result;
    }

    public static AABB bounds(AABB hull, List<AABB> boxes) {
        AABB result = hull;
        for (AABB box : boxes) result = result.minmax(box);
        return result;
    }

    /** As {@code ShipCollision.aboveHull} reads the hull: some tread top lies under the entity's feet, or just above them. */
    public static boolean standsOn(AABB entity, List<AABB> treads) {
        AABB footprint = new AABB(entity.minX + .03, Double.NEGATIVE_INFINITY, entity.minZ + .03,
                entity.maxX - .03, Double.POSITIVE_INFINITY, entity.maxZ - .03);
        for (AABB t : treads) {
            if (t.intersects(footprint) && t.maxY <= entity.minY + .08 && t.maxY >= entity.minY - ShipCollision.ATTACHMENT_HEIGHT) return true;
        }
        return false;
    }
}
