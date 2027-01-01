package dev.skydock.ship;

import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import java.util.*;
import java.util.function.Predicate;

/**
 * Broad phase is the rotated occupied hull box; narrow phase samples nearby hull voxel shapes. Entities collide in each hull's
 * own frame, where its boxes keep their size at any heading; ship flight collision uses world boxes that enclose the turned cells.
 */
public final class ShipCollision {
    public static final double ATTACHMENT_HEIGHT = 2.5;
    /** The deepest an entity can have sunk into the top of a hull and still be set back on it: about four ticks of falling. */
    static final double EMBED_LIFT = .75;
    /**
     * How long after a hull first reaches a client an entity sunk into it is set back on top. That is the case the lift
     * exists for: a player who arrived before the hull did. Outside it, a turning hull's widening cell boxes never pop
     * anyone onto a slab, and the server, which always has the hull, never lifts at all.
     */
    public static final int LANDING_TICKS = 20;
    private static final double EPSILON = 1.0E-7;

    /** The hull's and its deployed boarding ramps' collision near {@code worldQuery}: what players and creatures collide with and stand on. */
    public static List<VoxelShape> shapes(Ship ship, ShipPose pose, AABB worldQuery) {
        List<AABB> treads = ship.rampBoxes();
        if (treads.isEmpty()) return hullShapes(ship, pose, worldQuery);
        ShipPose.Transform transform = pose == ship.pose ? ship.transform() : pose.transform();
        List<VoxelShape> ramp = rampShapes(treads, ship.collisionBounds(), transform, worldQuery);
        List<VoxelShape> hull = hullShapes(ship, pose, worldQuery);
        if (ramp.isEmpty()) return hull;
        if (hull.isEmpty()) return ramp;
        List<VoxelShape> result = new ArrayList<>(ramp);
        result.addAll(hull);
        return result;
    }
    /**
     * The world boxes of the treads (pivot-relative, as {@link Ship#rampBoxes()} gives them) that meet {@code worldQuery} under
     * {@code transform}; none unless the query meets {@code collisionBounds}, the hull box grown to hold them, at all.
     */
    static List<VoxelShape> rampShapes(List<AABB> rampBoxes, AABB collisionBounds, ShipPose.Transform transform, AABB worldQuery) {
        if (rampBoxes.isEmpty() || !transform.toWorld(collisionBounds).inflate(.05).intersects(worldQuery)) return List.of();
        List<VoxelShape> result = new ArrayList<>();
        for (AABB box : rampBoxes) {
            AABB world = transform.toWorld(box);
            if (world.intersects(worldQuery)) result.add(Shapes.create(world));
        }
        return result;
    }
    /**
     * The hull's own collision near {@code worldQuery}, without boarding-ramp treads: the narrow phase of ship flight
     * collision and crash damage (and of the client's collision look-ahead), since ramps are down only while moored.
     */
    public static List<VoxelShape> hullShapes(Ship ship, ShipPose pose, AABB worldQuery) {
        ShipPose.Transform transform = pose == ship.pose ? ship.transform() : pose.transform();
        AABB hull = pose == ship.pose ? ship.hullWorldBounds() : transform.toWorld(ship.hullBounds());
        if (!hull.inflate(.05).intersects(worldQuery)) return List.of();
        // A turned hull leaves most of the box around it empty: only the part of the query over the hull itself has cells to look at.
        AABB local = transform.toLocal(worldQuery).inflate(1);
        if (!local.intersects(ship.hullBounds())) return List.of();
        AABB cells = local.intersect(ship.hullBounds()).move(ship.center());
        List<VoxelShape> result = new ArrayList<>();
        ShipBlockView view = new ShipBlockView(ship);
        for (BlockPos p : BlockPos.betweenClosed(Mth.floor(cells.minX), Mth.floor(cells.minY), Mth.floor(cells.minZ), Mth.floor(cells.maxX), Mth.floor(cells.maxY), Mth.floor(cells.maxZ))) {
            BlockState state = ship.state(p); if (state.isAir()) continue;
            for (AABB box : state.getCollisionShape(view, p).toAabbs()) {
                AABB rotated = transform.toWorld(box.move(p.getX() - ship.center().x, p.getY(), p.getZ() - ship.center().z));
                if (rotated.intersects(worldQuery)) result.add(Shapes.create(rotated));
            }
        }
        return result;
    }
    /**
     * {@code box} as a hull at {@code transform} sees it, pivot-relative: the same size about the same centre, square to the hull's
     * axes. An entity's box does not turn with the hull, so a doorway one block wide stays one block wide at every heading.
     */
    static AABB localBox(ShipPose.Transform transform, AABB box) {
        double cx = (box.minX + box.maxX) / 2 - transform.x(), cz = (box.minZ + box.maxZ) / 2 - transform.z();
        double lx = transform.cos() * cx + transform.sin() * cz, lz = -transform.sin() * cx + transform.cos() * cz;
        boolean quarter = Math.abs(transform.sin()) > Math.abs(transform.cos());
        double hx = (quarter ? box.getZsize() : box.getXsize()) / 2, hz = (quarter ? box.getXsize() : box.getZsize()) / 2;
        return new AABB(lx - hx, box.minY - transform.y(), lz - hz, lx + hx, box.maxY - transform.y(), lz + hz);
    }
    /** The hull's and its deployed boarding ramps' collision meeting the pivot-relative {@code query}, unturned. */
    static List<VoxelShape> localShapes(Ship ship, AABB query) {
        if (!ship.collisionBounds().inflate(.05).intersects(query)) return List.of();
        List<VoxelShape> result = new ArrayList<>();
        for (AABB tread : ship.rampBoxes()) if (tread.intersects(query)) result.add(Shapes.create(tread));
        Vec3 center = ship.center();
        AABB cells = query.move(center.x, 0, center.z).inflate(1);
        ShipBlockView view = new ShipBlockView(ship);
        for (BlockPos p : BlockPos.betweenClosed(
                new BlockPos(Math.max(0, Mth.floor(cells.minX)), Math.max(0, Mth.floor(cells.minY)), Math.max(0, Mth.floor(cells.minZ))),
                new BlockPos(Math.min(ship.tier.width - 1, Mth.floor(cells.maxX)), Math.min(ship.tier.height - 1, Mth.floor(cells.maxY)), Math.min(ship.tier.length - 1, Mth.floor(cells.maxZ))))) {
            BlockState state = ship.state(p); if (state.isAir()) continue;
            for (AABB box : state.getCollisionShape(view, p).toAabbs()) {
                AABB local = box.move(p.getX() - center.x, p.getY(), p.getZ() - center.z);
                if (local.intersects(query)) result.add(Shapes.create(local));
            }
        }
        return result;
    }
    private static ShipPose.Transform transform(Ship ship, ShipPose pose) { return pose == ship.pose ? ship.transform() : pose.transform(); }
    public static boolean supported(Ship ship, ShipPose pose, AABB entity) {
        AABB feet = new AABB(entity.minX + .03, entity.minY - .08, entity.minZ + .03, entity.maxX - .03, entity.minY + .001, entity.maxZ - .03);
        return !localShapes(ship, localBox(transform(ship, pose), feet)).isEmpty();
    }
    /** Keeps an airborne entity in the ship frame only while real hull collision remains below its footprint. */
    public static boolean aboveHull(Ship ship, ShipPose pose, AABB entity) {
        AABB column = new AABB(entity.minX + .03, entity.minY - ATTACHMENT_HEIGHT, entity.minZ + .03,
                entity.maxX - .03, entity.minY + .08, entity.maxZ - .03);
        for (VoxelShape shape : localShapes(ship, localBox(transform(ship, pose), column))) {
            double top = shape.bounds().maxY + pose.y();
            if (top <= entity.minY + .08 && top >= entity.minY - ATTACHMENT_HEIGHT) return true;
        }
        return false;
    }
    /** Whether a {@code #minecraft:climbable} hull block holds the cell at {@code box}'s feet or at its body centre. */
    public static boolean onClimbable(Ship ship, ShipPose pose, AABB box) { return onClimbable(ship, pose, box, CLIMBABLE); }
    static boolean onClimbable(Ship ship, ShipPose pose, AABB box, Predicate<BlockState> climbable) {
        Vec3 centre = box.getCenter();
        return climbable.test(ship.state(cell(ship, pose, new Vec3(centre.x, box.minY, centre.z))))
                || climbable.test(ship.state(cell(ship, pose, centre)));
    }
    private static final Predicate<BlockState> CLIMBABLE = state -> state.is(BlockTags.CLIMBABLE);
    private static BlockPos cell(Ship ship, ShipPose pose, Vec3 point) { return BlockPos.containing(pose.toLocal(point).add(ship.center())); }
    /** Whether {@code entity} is on a climbable block of any hull: vanilla's ladder test, for blocks that move with a ship. */
    public static boolean climbable(LivingEntity entity) {
        if (entity.isSpectator()) return false;
        AABB box = entity.getBoundingBox();
        for (Ship ship : ShipManager.ships(entity.level()))
            if (ship.hullWorldBounds().intersects(box) && onClimbable(ship, ship.pose, box)) return true;
        return false;
    }
    /** Whether {@code entity} can climb at all, and so be held by a hull's ladders. */
    public static boolean climber(Entity entity) { return entity instanceof LivingEntity && !entity.isSpectator(); }
    /** Whether {@code box} joins the ship frame: standing on the hull, or, for a climber, on one of its climbable blocks. */
    public static boolean grabs(Ship ship, ShipPose pose, AABB box, boolean climber) {
        return supported(ship, pose, box) || climber && onClimbable(ship, pose, box);
    }
    /** Whether {@code box} stays in the ship frame: above the hull, or, for a climber, on one of its climbable blocks, even below the hull. */
    public static boolean holds(Ship ship, ShipPose pose, AABB box, boolean climber) { return holds(ship, pose, box, climber, CLIMBABLE); }
    static boolean holds(Ship ship, ShipPose pose, AABB box, boolean climber, Predicate<BlockState> climbable) {
        return aboveHull(ship, pose, box) || climber && onClimbable(ship, pose, box, climbable);
    }
    public static Vec3 collide(Entity entity, Vec3 requested) {
        // Ejected pods fall through hulls and land only on terrain.
        if (entity.noPhysics || entity.isSpectator() || requested.lengthSqr() == 0 || entity instanceof dev.skydock.cargo.PodEntity
                || entity instanceof dev.skydock.gun.AetherShot) return requested;
        AABB box = entity.getBoundingBox();
        double reach = entity.maxUpStep() + .05;
        // Reaching EMBED_LIFT above the box finds any ceiling over a lifted box; the step-up needs no more than before.
        AABB area = box.expandTowards(requested).inflate(reach).expandTowards(0, EMBED_LIFT, 0);
        List<Frame> frames = new ArrayList<>();
        for (Ship ship : ShipManager.ships(entity.level())) {
            if (!ship.collisionWorldBounds().inflate(.05).intersects(area)) continue;
            ShipPose.Transform transform = ship.transform();
            AABB query = localBox(transform, box).expandTowards(toLocal(transform, requested)).inflate(reach).expandTowards(0, EMBED_LIFT, 0);
            List<VoxelShape> hull = localShapes(ship, query);
            if (!hull.isEmpty()) frames.add(new Frame(transform, hull, ship.landingTicks > 0));
        }
        if (frames.isEmpty()) return requested;
        List<VoxelShape> terrain = new ArrayList<>();
        for (VoxelShape shape : entity.level().getBlockCollisions(entity, area)) terrain.add(shape);
        return resolveFrames(box, requested, frames, terrain, entity.maxUpStep(), entity.onGround());
    }
    /** One hull near an entity: its pose, its pivot-relative shapes, and whether it is still in its {@link #LANDING_TICKS}. */
    record Frame(ShipPose.Transform transform, List<VoxelShape> shapes, boolean landing) {}
    private static Vec3 toLocal(ShipPose.Transform t, Vec3 v) { return new Vec3(t.cos() * v.x + t.sin() * v.z, v.y, -t.sin() * v.x + t.cos() * v.z); }
    /**
     * The motion every hull in {@code frames} and the {@code terrain} allow {@code box}. Each hull resolves the motion in its own
     * frame, then terrain clips what is left. A clip can turn a slide along one wall into another, so a motion that terrain or one
     * of several hulls changed is looked at once more, and one that changes a second time keeps only its vertical part.
     */
    static Vec3 resolveFrames(AABB box, Vec3 requested, List<Frame> frames, List<VoxelShape> terrain, double maxUpStep, boolean onGround) {
        Vec3 motion = requested;
        for (int pass = 0; pass < 3; pass++) {
            if (pass == 2) motion = new Vec3(0, motion.y, 0);
            Vec3 asked = motion;
            for (Frame frame : frames) motion = inFrame(box, motion, frame, maxUpStep, onGround);
            boolean settled = frames.size() < 2 || same(motion, asked);
            Vec3 clipped = terrain.isEmpty() ? motion : resolve(box, motion, terrain);
            if (settled && same(clipped, motion)) return clipped;
            motion = clipped;
        }
        return motion;
    }
    /** {@code motion} as {@code frame}'s hull allows it; a motion the hull leaves alone comes back exactly as given. */
    private static Vec3 inFrame(AABB box, Vec3 motion, Frame frame, double maxUpStep, boolean onGround) {
        ShipPose.Transform t = frame.transform();
        Vec3 local = toLocal(t, motion);
        Vec3 result = resolveMotion(localBox(t, box), local, frame.shapes(), frame.landing() ? frame.shapes() : List.of(), maxUpStep, onGround);
        return same(result, local) ? motion : new Vec3(t.cos() * result.x - t.sin() * result.z, result.y, t.sin() * result.x + t.cos() * result.z);
    }
    /**
     * The motion one frame allows {@code box}, given every shape near it and the shapes of hulls
     * still in their {@link #LANDING_TICKS}. A hull that reached this client a few ticks late (after a long teleport)
     * finds the entity already sunk into its deck, where collision alone would let it fall on through; it is first set
     * back on the deck's top. The lift counts toward the motion asked for, so a move that already climbs out (the server
     * replaying the client's lifted move) is not raised twice.
     */
    static Vec3 resolveMotion(AABB box, Vec3 requested, List<VoxelShape> shapes, List<VoxelShape> landing, double maxUpStep, boolean onGround) {
        double lift = landing.isEmpty() ? 0 : embeddedLift(box, landing, shapes, EMBED_LIFT);
        box = box.move(0, lift, 0);
        Vec3 motion = requested.subtract(0, lift, 0);
        Vec3 result = resolve(box, motion, shapes);
        boolean wall = result.x != motion.x || result.z != motion.z;
        if (wall && maxUpStep > 0 && (onGround || motion.y < 0 && result.y != motion.y)) {
            Vec3 step = resolve(box, new Vec3(motion.x, maxUpStep, motion.z), shapes);
            if (step.horizontalDistanceSqr() > result.horizontalDistanceSqr()) {
                Vec3 down = resolve(box.move(step), new Vec3(0, motion.y - step.y, 0), shapes);
                result = step.add(down);
            }
        }
        return lift == 0 ? result : result.add(0, lift, 0);
    }
    /**
     * How far to raise {@code box} so that it stands on the hull it has sunk into: the depth of the highest hull top inside
     * the box. Zero unless every hull box it overlaps tops out no more than {@code maxLift} above its bottom, so nobody is
     * carried up through a thick hull or out of a wall, and unless the raised box is clear of {@code obstacles} (hull and
     * terrain), so nobody is lifted into a ceiling.
     */
    static double embeddedLift(AABB box, List<VoxelShape> hull, List<VoxelShape> obstacles, double maxLift) {
        double lift = 0;
        for (VoxelShape shape : hull) for (AABB part : shape.toAabbs()) {
            if (!overlaps(part, box)) continue;
            double depth = part.maxY - box.minY;
            if (depth > maxLift) return 0;
            lift = Math.max(lift, depth);
        }
        if (lift <= EPSILON) return 0;
        AABB raised = box.move(0, lift, 0);
        for (VoxelShape shape : obstacles) for (AABB part : shape.toAabbs()) if (overlaps(part, raised)) return 0;
        return lift;
    }
    /** Whether two motions differ by no more than the hair's breadth a collision drops, which a turn into a hull's frame and back gives an exact stride. */
    private static boolean same(Vec3 a, Vec3 b) { return Math.abs(a.x - b.x) <= EPSILON && Math.abs(a.y - b.y) <= EPSILON && Math.abs(a.z - b.z) <= EPSILON; }
    private static boolean overlaps(AABB a, AABB b) {
        return a.minX < b.maxX - EPSILON && a.maxX > b.minX + EPSILON && a.minY < b.maxY - EPSILON && a.maxY > b.minY + EPSILON
                && a.minZ < b.maxZ - EPSILON && a.maxZ > b.minZ + EPSILON;
    }
    private static Vec3 resolve(AABB box, Vec3 motion, List<VoxelShape> shapes) {
        double y = Shapes.collide(Direction.Axis.Y, box, shapes, motion.y); box = box.move(0, y, 0);
        double x, z;
        if (Math.abs(motion.x) < Math.abs(motion.z)) {
            z = Shapes.collide(Direction.Axis.Z, box, shapes, motion.z); box = box.move(0, 0, z);
            x = Shapes.collide(Direction.Axis.X, box, shapes, motion.x);
        } else {
            x = Shapes.collide(Direction.Axis.X, box, shapes, motion.x); box = box.move(x, 0, 0);
            z = Shapes.collide(Direction.Axis.Z, box, shapes, motion.z);
        }
        return new Vec3(x, y, z);
    }
    public static Vec3 sneak(Entity entity, Vec3 input) {
        Ship support = ShipManager.ships(entity.level()).stream().filter(s -> supported(s, s.pose, entity.getBoundingBox())).findFirst().orElse(null);
        if (support == null) return null;
        double x = input.x, z = input.z;
        while (x != 0 && !supported(support, support.pose, entity.getBoundingBox().move(x, 0, 0))) x = shrink(x);
        while (z != 0 && !supported(support, support.pose, entity.getBoundingBox().move(0, 0, z))) z = shrink(z);
        while (x != 0 && z != 0 && !supported(support, support.pose, entity.getBoundingBox().move(x, 0, z))) { x = shrink(x); z = shrink(z); }
        return new Vec3(x, input.y, z);
    }
    private static double shrink(double v) { return Math.abs(v) < .05 ? 0 : v - Math.copySign(.05, v); }
}
