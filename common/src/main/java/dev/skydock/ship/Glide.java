package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.TreeSet;
import java.util.function.Predicate;

/**
 * Pure glide maths: the three targets a docking glide can fly to (the ship's own berth, a mooring post, the ground under the skids),
 * the region of approach each one admits, and the ground clearance a landing glide descends through. Yaw follows {@link ShipPose}.
 */
public final class Glide {
    /** A berth glide starts within this many blocks of the berth, in 3D. */
    public static final double BERTH_RANGE = 12;
    /** A berth glide starts within this many degrees of the berth's heading. */
    public static final double BERTH_YAW = 45;
    /** Without side nozzles, a berth glide starts within this many blocks of the berth's centre line. */
    public static final double SIDEWAYS = 2;
    /** Mooring posts are looked for within this many blocks. */
    public static final double POST_RANGE = 24;
    /** Without side nozzles, a post glide starts within this many degrees of the line from the bow or stern to the post. */
    public static final double POST_LINE = 10;
    /** A post glide stops the nearest hull cell this many blocks short of the post, horizontally. */
    public static final double POST_GAP = 1.5;
    /** A post glide starts with the post's centre within this many blocks above or below the nearest hull cell's centre. */
    public static final double POST_RISE = 3;
    /** Ground is looked for this many blocks under the skids. */
    public static final double LANDING_RANGE = 24;
    /** Within this many blocks, horizontally, the berth's ghost shows and the berth explains a refusal. */
    public static final double GHOST_RANGE = 48;
    /** A glide has arrived within this many blocks of its target, horizontally... */
    public static final double ARRIVE = .5;
    /** ...and this many degrees of its heading (the post law's residual heading is at most 15 x {@link #ARRIVE} = 7.5 degrees). */
    public static final double ARRIVE_YAW = 8;
    /** A glide starts below this speed, in blocks/tick (4 blocks/second). */
    public static final double ENTRY_SPEED = .2;
    /** A glide gives up after this many ticks (2 minutes). */
    public static final int TIMEOUT = 2400;
    /** A second press redocks only this many ticks into the berth hold. */
    public static final int REDOCK_DELAY = 10;
    /** Presses closer together than this many ticks count as one. */
    public static final int PRESS_GAP = 4;
    /** At most this many skid cells are sampled for the drop to the ground. */
    public static final int SKID_SAMPLES = 64;

    /** How a ship decelerates while coasting, in blocks/tick lost per tick; a post glide needs this much run to stop. */
    private static final double COAST_DECELERATION = .03;

    private Glide() {}

    public enum Kind { BERTH, POST, LANDING }
    /** Where a glide flies to; for {@link Kind#LANDING} the pose the ship rests at on the ground. */
    public record Target(Kind kind, ShipPose pose) {}
    /** An admitted target, or the lang key of the reason none applies with its number ({@code detail} is null when there is none). */
    public record Choice(Target target, String refusal, String detail) {
        static Choice of(Target target) { return new Choice(target, null, null); }
        static Choice refused(String key, String detail) { return new Choice(null, key, detail); }
        public boolean admitted() { return target != null; }
    }

    /** What a glide key press does while a glide runs. */
    public enum Press { CANCEL, IGNORE, REDOCK }
    /** During a berth hold that began at {@code holdSince} (negative before the hold), a press redocks once {@link #REDOCK_DELAY} ticks have passed; any other press cancels. */
    public static Press press(Kind kind, long holdSince, long now) {
        if (kind != Kind.BERTH || holdSince < 0) return Press.CANCEL;
        return now - holdSince < REDOCK_DELAY ? Press.IGNORE : Press.REDOCK;
    }

    /** The berth admits a ship within {@link #BERTH_RANGE} in 3D, {@link #BERTH_YAW} of its heading, below entry speed, and within {@link #SIDEWAYS} of its axis unless it slides. */
    public static Choice berth(ShipPose pose, Vec3 velocity, ShipPose berth, boolean slides) {
        double distance = Math.sqrt(square(berth.x() - pose.x()) + square(berth.y() - pose.y()) + square(berth.z() - pose.z()));
        if (distance > BERTH_RANGE) return Choice.refused("message.skydock.glide_berth_far", format("%.0f", distance));
        double yawError = Math.abs(Mth.wrapDegrees(berth.yaw() - pose.yaw()));
        if (yawError > BERTH_YAW) return Choice.refused("message.skydock.glide_berth_yaw", format("%.0f", yawError));
        if (velocity.length() >= ENTRY_SPEED) return Choice.refused("message.skydock.glide_too_fast", null);
        double offset = Math.abs(cross(berth, pose));
        if (offset >= SIDEWAYS && !slides) return Choice.refused("message.skydock.glide_berth_offset", format("%.1f", offset));
        return Choice.of(new Target(Kind.BERTH, berth));
    }

    /**
     * A post admits a ship below entry speed, within {@link #POST_RISE} of its height ({@code rise} is the post centre's y minus the
     * nearest cell centre's world y), with run enough to coast to a stop, and with the bow or stern within {@link #POST_LINE} of the
     * line to the target unless it slides.
     */
    public static Choice post(ShipPose pose, Vec3 velocity, ShipPose target, double rise, boolean slides) {
        double speed = velocity.length();
        if (speed >= ENTRY_SPEED) return Choice.refused("message.skydock.glide_too_fast", null);
        if (Math.abs(rise) > POST_RISE) return Choice.refused("message.skydock.glide_post_height", format("%.1f", Math.abs(rise)));
        double run = Math.hypot(target.x() - pose.x(), target.z() - pose.z());
        if (run < speed / COAST_DECELERATION) return Choice.refused("message.skydock.glide_post_stop", null);
        if (run > ARRIVE && !slides) {
            double angle = Math.toDegrees(Math.atan2(Math.abs(cross(target, pose)), Math.abs(along(target, pose))));
            if (angle > POST_LINE) return Choice.refused("message.skydock.glide_post_line", format("%.0f", angle));
        }
        return Choice.of(new Target(Kind.POST, target));
    }

    /** The ground admits a ship with skids, not already landed, with dry ground {@code drop} blocks under its skids, below entry speed; the target is the pose at rest there. */
    public static Choice landing(ShipPose pose, Vec3 velocity, boolean skids, boolean landed, OptionalDouble drop) {
        if (!skids || landed || drop.isEmpty()) return Choice.refused("message.skydock.glide_landing_ground", null);
        if (velocity.length() >= ENTRY_SPEED) return Choice.refused("message.skydock.glide_too_fast", null);
        return Choice.of(new Target(Kind.LANDING, new ShipPose(pose.x(), pose.y() - drop.getAsDouble(), pose.z(), pose.yaw())));
    }

    /**
     * The first of the berth, the post and the ground that admits the ship. If none does: the berth's reason when it is within
     * {@link #GHOST_RANGE} horizontally, else the post's when there is one, else the ground's when the ship has skids, else nothing to glide to.
     */
    public static Choice choose(ShipPose pose, Vec3 velocity, Optional<ShipPose> berth, Optional<ShipPose> post, double postRise,
                                boolean skids, boolean landed, OptionalDouble drop, boolean slides) {
        Choice toBerth = berth.map(b -> berth(pose, velocity, b, slides)).orElse(null);
        if (toBerth != null && toBerth.admitted()) return toBerth;
        Choice toPost = post.map(p -> post(pose, velocity, p, postRise, slides)).orElse(null);
        if (toPost != null && toPost.admitted()) return toPost;
        Choice toGround = landing(pose, velocity, skids, landed, drop);
        if (toGround.admitted()) return toGround;
        if (toBerth != null && Math.hypot(berth.get().x() - pose.x(), berth.get().z() - pose.z()) <= GHOST_RANGE) return toBerth;
        if (toPost != null) return toPost;
        if (skids) return toGround;
        return Choice.refused("message.skydock.glide_no_target", null);
    }

    /**
     * The pose that leaves the hull cell at pivot-relative {@code cellOffset} {@link #POST_GAP} short of {@code post}, horizontally,
     * with the yaw snapped to 15 degrees and the height kept. The cell moves straight toward the post; one right over the post backs off along the bow.
     */
    public static ShipPose postTarget(ShipPose pose, Vec3 cellOffset, Vec3 post) {
        double yaw = Navigation.snapHeading(pose.yaw());
        Vec3 cell = new ShipPose(pose.x(), pose.y(), pose.z(), yaw).toWorld(cellOffset);
        double dx = post.x - cell.x, dz = post.z - cell.z, distance = Math.hypot(dx, dz);
        Vec3 toward = distance < 1e-6 ? ShipPose.rotate(new Vec3(0, 0, -1), yaw) : new Vec3(dx / distance, 0, dz / distance);
        double move = distance - POST_GAP;
        return new ShipPose(pose.x() + move * toward.x, pose.y(), pose.z() + move * toward.z, yaw);
    }

    /** The pivot-relative centre of the surface cell nearest {@code point} in 3D, at the ship's pose; the pivot itself for a hull with no surface. */
    public static Vec3 nearestCell(Ship ship, Vec3 point) {
        Vec3 center = ship.center(), best = Vec3.ZERO;
        double bestDistance = Double.MAX_VALUE;
        BlockPos last = null;
        for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
            BlockPos cell = surface.cell();
            if (cell.equals(last)) continue;
            last = cell;
            Vec3 local = new Vec3(cell.getX() + .5 - center.x, cell.getY() + .5, cell.getZ() + .5 - center.z);
            double distance = ship.pose.toWorld(local).distanceToSqr(point);
            if (distance < bestDistance) { bestDistance = distance; best = local; }
        }
        return best;
    }

    /**
     * Blocks from {@code bottom} down to the first solid top at or below it, scanning the column within {@code range}. Empty when no
     * ground lies within range, or when water (or any fluid) comes first: water is no ground.
     */
    public static OptionalDouble clearanceBelow(BlockGetter level, Vec3 bottom, double range) {
        Below below = surfaceBelow(level, bottom, range);
        return below == null || below.fluid() ? OptionalDouble.empty() : OptionalDouble.of(below.clearance());
    }

    /** What a column meets first under {@code bottom}: ground, or a fluid's surface, with the clearance down to it. */
    private record Below(double clearance, boolean fluid) {}
    /** The first solid top or fluid surface at most {@code range} under {@code bottom}, or null when there is neither. */
    private static Below surfaceBelow(BlockGetter level, Vec3 bottom, double range) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int x = Mth.floor(bottom.x), z = Mth.floor(bottom.z);
        for (int y = Mth.floor(bottom.y); y + 1 >= bottom.y - range; y--) {
            at.set(x, y, z);
            BlockState state = level.getBlockState(at);
            FluidState fluid = state.getFluidState();
            if (!fluid.isEmpty()) {
                double clearance = bottom.y - (y + fluid.getHeight(level, at));
                return clearance <= range ? new Below(clearance, true) : null;
            }
            VoxelShape shape = state.getCollisionShape(level, at);
            if (shape.isEmpty()) continue;
            double top = y + shape.max(Direction.Axis.Y);
            if (top > bottom.y) continue;
            double clearance = bottom.y - top;
            return clearance <= range ? new Below(clearance, false) : null;
        }
        return null;
    }

    /**
     * Pivot-relative sample points under the surface cells that pass {@code skid}: each cell's centre at the bottom of its collision
     * shape, at most {@link #SKID_SAMPLES} of them, strided evenly over the cells in order.
     */
    public static List<Vec3> skidPoints(Ship ship, Predicate<BlockState> skid) {
        TreeSet<BlockPos> cells = new TreeSet<>();
        for (Ship.Surface surface : ship.surfaceCollisionBoxes()) if (skid.test(ship.state(surface.cell()))) cells.add(surface.cell());
        int stride = Math.max(1, Mth.ceil(cells.size() / (double) SKID_SAMPLES));
        ShipBlockView view = new ShipBlockView(ship);
        Vec3 center = ship.center();
        List<Vec3> points = new ArrayList<>();
        int i = 0;
        for (BlockPos cell : cells) {
            if (i++ % stride != 0) continue;
            VoxelShape shape = ship.state(cell).getCollisionShape(view, cell);
            points.add(new Vec3(cell.getX() + .5 - center.x, cell.getY() + shape.min(Direction.Axis.Y), cell.getZ() + .5 - center.z));
        }
        return points;
    }

    /**
     * The shortest clearance under the skid points placed at {@code pose}: how far a landing glide descends. A skid whose column meets
     * a fluid first counts its clearance to the fluid's surface, and when that is the shortest (water is reached before ground under
     * any other skid) the result is empty, so no landing sinks a hull into water. Points with nothing in range are ignored; empty when
     * every point is.
     */
    public static OptionalDouble skidDrop(List<Vec3> points, ShipPose pose, BlockGetter level, double range) {
        Below nearest = null;
        for (Vec3 point : points) {
            Below below = surfaceBelow(level, pose.toWorld(point), range);
            if (below != null && (nearest == null || below.clearance() < nearest.clearance()
                    || below.clearance() == nearest.clearance() && below.fluid())) nearest = below;
        }
        return nearest == null || nearest.fluid() ? OptionalDouble.empty() : OptionalDouble.of(nearest.clearance());
    }

    /** Within {@link #ARRIVE} of the target horizontally and {@link #ARRIVE_YAW} of its heading. */
    public static boolean arrived(ShipPose target, ShipPose pose) {
        return Math.hypot(target.x() - pose.x(), target.z() - pose.z()) <= ARRIVE && Math.abs(Mth.wrapDegrees(target.yaw() - pose.yaw())) <= ARRIVE_YAW;
    }

    /** Blocks still to go along the target's heading: positive when the target lies ahead along it. */
    static double along(ShipPose target, ShipPose pose) {
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), target.yaw());
        return (target.x() - pose.x()) * forward.x + (target.z() - pose.z()) * forward.z;
    }

    /** The ship's offset to the right of the target's axis, in blocks. */
    static double cross(ShipPose target, ShipPose pose) {
        Vec3 right = ShipPose.rotate(new Vec3(1, 0, 0), target.yaw());
        return (pose.x() - target.x()) * right.x + (pose.z() - target.z()) * right.z;
    }

    private static double square(double v) { return v * v; }
    private static String format(String pattern, double value) { return String.format(Locale.ROOT, pattern, value); }
}
