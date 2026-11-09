package dev.skydock.ship;

import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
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
import java.util.function.ToDoubleFunction;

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
    /** The helm's guide searches at most this many surface cells, plus the hull's extreme cells, for the one nearest a post. */
    public static final int CELL_SAMPLES = 256;

    /** How a ship decelerates while coasting, in blocks/tick lost per tick; a post glide needs this much run to stop. */
    private static final double COAST_DECELERATION = .03;

    /** The glide's cruising and final speeds in blocks/tick (1.5 and .3 blocks/second), its turn rate cap in degrees/tick, and a landing's sink rate in blocks/tick. */
    public static final double MAX_SPEED = 1.5 / 20, FINAL_SPEED = .3 / 20, TURN = 1, DESCENT = 1.0 / 20;
    /** The steady vertical gain of ShipPhysics' vertical line: a climb input c settles at c x authority x STEADY blocks/tick. */
    private static final double STEADY = .25 / (1 - .9 * .75);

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

    /**
     * What the glide controller knows of a hull: its inertia, burning thrust T (at least 1), turn rate, fins, the side jets it can slide
     * on, the off-centre side jets it can turn on and the lift jets its engines reach, buoyancy, and whether its engines burned last tick.
     */
    public record Craft(double inertia, double thrust, double turnRate, int fins, int sideNozzles, int turnSide, int liftNozzles, double buoyancy, boolean powered) {
        public static Craft of(Ship ship) {
            HullStats.Classifier tags = HullStats.Classifier.TAGS;
            return of(ship, ship.driveNetworks(), ship.fittedNozzles(), ship.handling().fins(),
                    p -> EngineControllerBlock.design(ship.state(p)) == null, p -> tags.thrust(ship.state(p)));
        }
        /**
         * As {@link #of(Ship)}, over the given networks and the jets they reach; {@code direct} picks the old engines, which push directly,
         * and {@code engineThrust} gives every engine's thrust. The jets the engines reach, not the live ones, are used: a ship at rest
         * burned nothing last tick, yet a landing glide must plan its slide. Server and client build the same networks.
         */
        static Craft of(Ship ship, DriveNetworks nets, NozzleState reach, int fins, Predicate<BlockPos> direct, ToDoubleFunction<BlockPos> engineThrust) {
            double length = Math.max(ship.hullBounds().getXsize(), ship.hullBounds().getZsize());
            return new Craft(FlightDynamics.inertia(ship.mass), Math.max(1, thrust(ship.enginePositions(), direct, engineThrust, nets)),
                    FlightDynamics.turnRate(ship.mass, length), fins, reach.slideSide(), reach.turnSide(), reach.lift(),
                    ship.mass <= 0 ? 0 : (ship.lift - ship.mass) / ship.mass, ship.powered);
        }
        /** Full-ahead thrust as physics drives it with every engine burning: old engines directly, the rest capped by their network's aft jets. */
        static double thrust(List<BlockPos> engines, Predicate<BlockPos> direct, ToDoubleFunction<BlockPos> engineThrust, DriveNetworks nets) {
            double sum = 0;
            for (BlockPos p : engines) if (direct.test(p)) sum += engineThrust.applyAsDouble(p);
            return sum + nets.forwardThrust(engineThrust);
        }
    }
    /** The pilot inputs a glide sets for one tick. */
    public record Command(float throttle, float steering, float climb, float slide) {}

    /** The glide's speed {@code distance} blocks from its target, in blocks/tick: {@link #MAX_SPEED} far out, easing to {@link #FINAL_SPEED} at one block and to 0 inside the last quarter. */
    static double speedFor(double distance) {
        if (distance <= .25) return FINAL_SPEED * distance / .25;
        if (distance <= 1) return FINAL_SPEED;
        return Math.min(MAX_SPEED, FINAL_SPEED + .02 * (distance - 1));
    }

    /**
     * The inputs that fly the ship toward {@code target} this tick. A berth or post glide runs along the target's axis at
     * {@link #speedFor} (capped at {@link #FINAL_SPEED} once {@code holding}), slowed while the heading is off, and steers onto the axis
     * (side nozzles slide onto it instead); a landing stops, then sinks at {@link #DESCENT} ({@link #landingClimb}).
     */
    public static Command command(Target target, ShipPose pose, Vec3 velocity, double yawVelocity, Craft craft, boolean holding) {
        ShipPose to = target.pose();
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), pose.yaw()), right = ShipPose.rotate(new Vec3(1, 0, 0), pose.yaw());
        double forwardSpeed = velocity.x * forward.x + velocity.z * forward.z, lateralSpeed = velocity.x * right.x + velocity.z * right.z;
        double horizontalSpeed = velocity.horizontalDistance();
        double u, heading, slide = 0, climb;
        if (target.kind() == Kind.LANDING) {
            u = 0;
            heading = to.yaw();
            if (craft.sideNozzles() > 0) slide = Math.clamp(-20 * lateralSpeed, -1, 1);
            climb = horizontalSpeed * 20 >= 1 ? FlightDynamics.holdClimb(pose.y(), pose.y(), velocity.y) : landingClimb(craft, pose.y() <= to.y());
        } else {
            double s = along(to, pose), c = cross(to, pose), dir = s >= 0 ? 1 : -1;
            double speed = holding ? Math.min(speedFor(Math.abs(s)), FINAL_SPEED) : speedFor(Math.abs(s));
            u = dir * speed * Math.clamp(1 - Math.abs(Mth.wrapDegrees(to.yaw() - pose.yaw())) / 45, .25, 1);
            if (craft.sideNozzles() > 0) {
                heading = to.yaw();
                slide = Math.clamp(-.5 * c - 20 * lateralSpeed, -1, 1);
            } else {
                double gain = target.kind() == Kind.BERTH ? 4 : 15, limit = target.kind() == Kind.BERTH ? 8 : 30;
                heading = to.yaw() - dir * Math.clamp(gain * c, -limit, limit);
            }
            climb = FlightDynamics.holdClimb(to.y(), pose.y(), velocity.y);
        }
        double throttle = Math.clamp((.03 * u + .2 * (u - forwardSpeed)) / FlightDynamics.ACCELERATION * craft.inertia() / craft.thrust(), -1, 1);
        double turn = Math.clamp(.1 * Mth.wrapDegrees(heading - pose.yaw()) - .5 * yawVelocity, -TURN, TURN);
        double steering = Math.clamp(turn / (craft.turnRate() * Handling.turnFactor(craft.fins(), Handling.airflow(horizontalSpeed), craft.turnSide())), -1, 1);
        return new Command((float) throttle, towardZero(steering), (float) climb, (float) slide);
    }
    /**
     * The climb a landing sends once stopped: a ship that holds itself up (buoyant, or hovering on its lift jets, which fly it as
     * neutral) sinks at {@link #DESCENT}; a heavy one that cannot hover sinks on its own, and nothing is sent once {@code down} on the
     * ground, so no trim jet burns at touchdown.
     */
    static double landingClimb(Craft craft, boolean down) {
        if (down) return 0;
        // The glide holds the ship, so its fitted lift jets hover it whenever they could.
        boolean hovers = Vectoring.hoverWanted(craft.buoyancy(), craft.liftNozzles(), true);
        double buoyancy = hovers ? 0 : craft.buoyancy();
        if (buoyancy < 0) return 0;
        return Math.clamp(-DESCENT / (STEADY * Handling.climbAuthority(buoyancy, craft.liftNozzles(), hovers || craft.powered())), -1, 0);
    }
    /** The float nearest {@code v} that is no larger in size, so a steering input never turns faster than the {@link #TURN} it was sized for. */
    private static float towardZero(double v) {
        float f = (float) v;
        return Math.abs(f) > Math.abs(v) ? Math.nextAfter(f, 0.0) : f;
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
     * The first of the berth, the post and the ground that admits the ship. If none does, the nearer candidate's reason: the berth
     * when it is within {@link #GHOST_RANGE} horizontally, and the post (looked for within {@link #POST_RANGE}), compared by how far
     * the hull is from each one's target, horizontally, the berth on a tie; else the ground's when the ship has skids, else nothing to glide to.
     */
    public static Choice choose(ShipPose pose, Vec3 velocity, Optional<ShipPose> berth, Optional<ShipPose> post, double postRise,
                                boolean skids, boolean landed, OptionalDouble drop, boolean slides) {
        Choice toBerth = berth.map(b -> berth(pose, velocity, b, slides)).orElse(null);
        if (toBerth != null && toBerth.admitted()) return toBerth;
        Choice toPost = post.map(p -> post(pose, velocity, p, postRise, slides)).orElse(null);
        if (toPost != null && toPost.admitted()) return toPost;
        Choice toGround = landing(pose, velocity, skids, landed, drop);
        if (toGround.admitted()) return toGround;
        double berthDistance = berth.map(b -> Math.hypot(b.x() - pose.x(), b.z() - pose.z())).orElse(Double.MAX_VALUE);
        if (berthDistance > GHOST_RANGE) toBerth = null;
        double postDistance = post.map(p -> Math.hypot(p.x() - pose.x(), p.z() - pose.z())).orElse(Double.MAX_VALUE);
        if (toBerth != null && (toPost == null || berthDistance <= postDistance)) return toBerth;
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
    public static Vec3 nearestCell(Ship ship, Vec3 point) { return nearestOf(surfaceCells(ship), ship.pose, point); }

    /** The pivot-relative centres of the hull's surface cells, each once, in surface order. */
    public static List<Vec3> surfaceCells(Ship ship) {
        Vec3 center = ship.center();
        List<Vec3> cells = new ArrayList<>();
        BlockPos last = null;
        for (Ship.Surface surface : ship.surfaceCollisionBoxes()) {
            BlockPos cell = surface.cell();
            if (cell.equals(last)) continue;
            last = cell;
            cells.add(new Vec3(cell.getX() + .5 - center.x, cell.getY() + .5, cell.getZ() + .5 - center.z));
        }
        return cells;
    }

    /**
     * At most {@code max} of {@code cells}, strided evenly, plus the first cell with the least and with the greatest x, y and z, so the
     * hull's ends are always among them; all of {@code cells} when there are no more than {@code max}.
     */
    public static List<Vec3> sampleCells(List<Vec3> cells, int max) {
        if (cells.size() <= max) return List.copyOf(cells);
        int stride = Mth.ceil(cells.size() / (double) max);
        int[] extremes = new int[6];
        for (int i = 1; i < cells.size(); i++) {
            Vec3 c = cells.get(i);
            if (c.x < cells.get(extremes[0]).x) extremes[0] = i;
            if (c.x > cells.get(extremes[1]).x) extremes[1] = i;
            if (c.y < cells.get(extremes[2]).y) extremes[2] = i;
            if (c.y > cells.get(extremes[3]).y) extremes[3] = i;
            if (c.z < cells.get(extremes[4]).z) extremes[4] = i;
            if (c.z > cells.get(extremes[5]).z) extremes[5] = i;
        }
        TreeSet<Integer> picked = new TreeSet<>();
        for (int i = 0; i < cells.size(); i += stride) picked.add(i);
        for (int i : extremes) picked.add(i);
        List<Vec3> sample = new ArrayList<>(picked.size());
        for (int i : picked) sample.add(cells.get(i));
        return sample;
    }

    /** The one of the pivot-relative {@code cells} nearest {@code point} in 3D at {@code pose}, the first on a tie; the pivot when there are none. */
    public static Vec3 nearestOf(List<Vec3> cells, ShipPose pose, Vec3 point) {
        Vec3 best = Vec3.ZERO;
        double bestDistance = Double.MAX_VALUE;
        for (Vec3 local : cells) {
            double distance = pose.toWorld(local).distanceToSqr(point);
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
