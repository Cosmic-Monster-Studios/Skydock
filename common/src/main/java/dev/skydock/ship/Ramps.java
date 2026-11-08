package dev.skydock.ship;

import dev.skydock.part.BoardingRampBlock;
import dev.skydock.part.RampGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Lowering a ship's boarding ramps when it moors and retracting them when it casts off, and who stands on them. */
public final class Ramps {
    private Ramps() {}
    /** The ship's own frame: hull and tread boxes compared here meet exactly as built, whatever the ship's yaw. */
    private static final ShipPose LOCAL = new ShipPose(0, 0, 0, 0);
    private static final double SKIN = 1e-3;
    private static final Comparator<BlockPos> ORDER = Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ);

    /**
     * Runs every stowed ramp out as far as its gangway is clear and its end rests on something, in one batch (one revision bump).
     * Ramps go out lowest first, then west to east, then north to south, and a later gangway stops before an earlier one.
     */
    public static void lower(MinecraftServer server, Ship ship) {
        ServerLevel level = server.getLevel(ship.dimension); if (level == null) return;
        List<BlockPos> stowed = new ArrayList<>();
        for (var entry : ship.blocks.entrySet())
            if (entry.getValue().getBlock() instanceof BoardingRampBlock && entry.getValue().getValue(BoardingRampBlock.EXTENSION) == 0) stowed.add(entry.getKey());
        if (stowed.isEmpty()) return;
        stowed.sort(ORDER);
        ShipPose.Transform transform = ship.transform();
        Vec3 center = ship.center();
        // Treads already down on this ship, and those accepted so far in this batch, pivot-relative.
        List<AABB> taken = new ArrayList<>(ship.rampBoxes());
        Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
        for (BlockPos cell : stowed) {
            BlockState state = ship.blocks.get(cell);
            Direction facing = state.getValue(BoardingRampBlock.FACING);
            Vec3 offset = new Vec3(cell.getX() - center.x, cell.getY(), cell.getZ() - center.z);
            int n = RampGeometry.extension(
                    i -> treadClear(level, ship, RampGeometry.tread(facing, i).move(offset).deflate(SKIN), taken),
                    i -> grounded(level, transform.toWorld(RampGeometry.below(facing, i).expandTowards(0, -SKIN, 0).move(offset)))
                            || grounded(level, transform.toWorld(RampGeometry.beyond(facing, i).deflate(SKIN).move(offset))),
                    RampGeometry.MAX);
            if (n <= 0) continue;
            changes.put(cell, state.setValue(BoardingRampBlock.EXTENSION, n));
            for (AABB t : RampGeometry.treads(facing, n)) taken.add(t.move(offset));
        }
        if (!changes.isEmpty()) ShipEdits.setStates(server, ship, changes);
    }
    /** Stows every ramp that is down, in one batch. */
    public static void retract(MinecraftServer server, Ship ship) {
        Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
        for (var entry : ship.blocks.entrySet()) {
            BlockState state = entry.getValue();
            if (state.getBlock() instanceof BoardingRampBlock && state.getValue(BoardingRampBlock.EXTENSION) > 0)
                changes.put(entry.getKey(), state.setValue(BoardingRampBlock.EXTENSION, 0));
        }
        if (!changes.isEmpty()) ShipEdits.setStates(server, ship, changes);
    }
    /** Whether any living, non-spectator entity stands on (or is mid-hop over) one of the ship's deployed treads. */
    public static boolean standing(Level level, Ship ship) {
        List<AABB> treads = ship.rampBoxes(); if (treads.isEmpty()) return false;
        ShipPose.Transform transform = ship.transform();
        AABB area = null;
        for (AABB t : treads) { AABB w = transform.toWorld(t); area = area == null ? w : area.minmax(w); }
        return !level.getEntities((Entity) null, area.expandTowards(0, ShipCollision.ATTACHMENT_HEIGHT, 0),
                e -> e instanceof LivingEntity living && living.isAlive() && !living.isSpectator() && onRamp(ship, e.getBoundingBox())).isEmpty();
    }
    public static boolean occupied(ServerLevel level, Ship ship) { return standing(level, ship); }
    /** Whether {@code entity} stands on, or within the attachment height above, one of the ship's deployed treads. */
    static boolean onRamp(Ship ship, AABB entity) {
        List<AABB> treads = ship.rampBoxes(); if (treads.isEmpty()) return false;
        ShipPose.Transform transform = ship.transform();
        List<AABB> world = new ArrayList<>(treads.size());
        for (AABB t : treads) world.add(transform.toWorld(t));
        return RampGeometry.standsOn(entity, world);
    }
    /** Whether an entity in a tread's way stops the gangway there: a creature or a vehicle (boat, minecart), never a spectator; items, orbs, arrows and hanging things do not. */
    static boolean blocksTread(Class<?> type, boolean spectator) {
        return !spectator && (LivingEntity.class.isAssignableFrom(type) || VehicleEntity.class.isAssignableFrom(type));
    }

    /** A tread, pivot-relative and already shrunk by the skin, is clear of this hull, of {@code taken} treads, of terrain, other ships and entities. */
    private static boolean treadClear(ServerLevel level, Ship ship, AABB local, List<AABB> taken) {
        for (AABB t : taken) if (t.intersects(local)) return false;
        if (!ShipCollision.hullShapes(ship, LOCAL, local).isEmpty()) return false;
        AABB world = ship.transform().toWorld(local);
        if (level.getBlockCollisions(null, world).iterator().hasNext()) return false;
        for (Ship other : ShipManager.ships(level))
            if (other != ship && other.collisionWorldBounds().intersects(world) && !ShipCollision.shapes(other, other.pose, world).isEmpty()) return false;
        return level.getEntities((Entity) null, world, e -> blocksTread(e.getClass(), e.isSpectator())).isEmpty();
    }
    private static boolean grounded(ServerLevel level, AABB world) { return level.getBlockCollisions(null, world).iterator().hasNext(); }
}
