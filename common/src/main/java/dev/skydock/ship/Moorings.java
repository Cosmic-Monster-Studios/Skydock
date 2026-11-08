package dev.skydock.ship;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.part.MooringPostBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Where a ship may moor, and mooring and unmooring it. */
public final class Moorings {
    private Moorings() {}
    /** Within this many blocks of the reserved berth a clamp holds. */
    public static final double BERTH_RANGE = 5;
    /** A clamp holds with a hull cell within this many blocks of a Mooring Post, below {@link #POST_SPEED_BPS}. */
    public static final double POST_RANGE = 4, POST_SPEED_BPS = 1.6;
    public static final int RAMP_HOLD_TICKS = 60;
    public enum Unmoor { NOW, HELD, REFUSED }

    /** At the berth, resting on skids, or beside a post while slow. NaN anywhere refuses that path. */
    static boolean canMoor(double berthDistanceSq, boolean landed, double postDistance, double speedBps) {
        return berthDistanceSq <= BERTH_RANGE * BERTH_RANGE || landed || postDistance <= POST_RANGE && speedBps < POST_SPEED_BPS;
    }
    public static boolean canMoor(ServerLevel level, Ship ship) {
        if (ship.landed) ship.landed = Touchdown.stillLanded(ShipPhysics.skidClearances(level, ship, ship.pose));
        ShipPose berth = Ship.berthPose(ship.berthFrame(), BlockPos.ZERO, ship.center());
        double berthSq = new Vec3(berth.x(), berth.y(), berth.z()).distanceToSqr(new Vec3(ship.pose.x(), ship.pose.y(), ship.pose.z()));
        AABB hull = ship.hullWorldBounds(), reach = hull.inflate(POST_RANGE);
        double post = Double.POSITIVE_INFINITY;
        List<BlockPos> near = new ArrayList<>();
        for (BlockPos p : posts(level, hull, POST_RANGE)) if (reach.contains(Vec3.atCenterOf(p))) near.add(p);
        if (!near.isEmpty()) {
            List<Vec3> cells = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> e : ship.blocks.entrySet())
                if (!e.getValue().isAir()) cells.add(ship.blockToWorld(Vec3.atCenterOf(e.getKey())));
            for (BlockPos p : near) post = Math.min(post, postDistance(cells, Vec3.atCenterOf(p)));
        }
        return canMoor(berthSq, ship.landed, post, ship.velocity.length() * 20);
    }
    /** The distance from {@code post} to the nearest cell centre; infinite with no cells. */
    static double postDistance(Collection<Vec3> cellCentres, Vec3 post) {
        double best = Double.POSITIVE_INFINITY;
        for (Vec3 c : cellCentres) best = Math.min(best, c.distanceToSqr(post));
        return Math.sqrt(best);
    }
    public static boolean hasClamp(Ship ship) {
        for (BlockState state : ship.blocks.values()) if (state.is(SkydockBlocks.CLAMP.get())) return true;
        return false;
    }
    /** Secures the ship: stopped, out of cruise, telegraph at STOP. */
    public static void moor(MinecraftServer server, Ship ship) {
        ship.moored = true; ship.velocity = Vec3.ZERO; ship.yawVelocity = 0; ship.cruise = false; ship.telegraph = Telegraph.STOP;
        onMoored(server, ship);
    }
    /** An empty ramp casts off now; an occupied one holds for {@link #RAMP_HOLD_TICKS} from {@code since}, then refuses. A clock that ran backwards refuses. */
    static Unmoor holdOutcome(long since, long now, boolean occupied) {
        if (!occupied) return Unmoor.NOW;
        long held = now - since;
        return held >= 0 && held < RAMP_HOLD_TICKS ? Unmoor.HELD : Unmoor.REFUSED;
    }
    public static Unmoor requestUnmoor(MinecraftServer server, Ship ship, ServerPlayer requester) { return requestUnmoor(server, ship, requester, false); }
    /**
     * Casts the ship off at once, unless someone stands on one of its boarding ramps: then the moorings hold for up to
     * {@link #RAMP_HOLD_TICKS} while it clears, and {@link Ramps#tick} casts off or refuses. {@code helm}: the requester is taking the helm.
     */
    public static Unmoor requestUnmoor(MinecraftServer server, Ship ship, ServerPlayer requester, boolean helm) {
        if (!ship.moored) return Unmoor.NOW;
        if (Ramps.holding(ship)) {
            Ramps.join(ship.id, requester == null ? null : requester.getUUID(), helm);
            if (requester != null) ShipManager.tell(requester, "message.skydock.ramp_held");
            return Unmoor.HELD;
        }
        ServerLevel level = server.getLevel(ship.dimension);
        if (level != null && Ramps.occupied(level, ship)) { Ramps.startHold(server, ship, requester, helm); return Unmoor.HELD; }
        unmoor(server, ship);
        return Unmoor.NOW;
    }
    /** Casts the ship off now. */
    static void unmoor(MinecraftServer server, Ship ship) {
        ship.moored = false;
        onUnmoored(server, ship);
    }
    /** Ends any autopilot and lowers the boarding ramps wherever the ship moors; a pending hold is dropped first. */
    public static void onMoored(MinecraftServer server, Ship ship) { Autopilot.end(server, ship, null); Ramps.cancelHold(ship); Ramps.lower(server, ship); }
    /** Stows the boarding ramps as the ship casts off; a pending hold is dropped first. */
    public static void onUnmoored(MinecraftServer server, Ship ship) { Ramps.cancelHold(ship); Ramps.retract(server, ship); }

    /** Every Mooring Post in the loaded chunks within {@code radiusChunks} of {@code centre} (a square); works on either side. */
    public static List<BlockPos> posts(Level level, ChunkPos centre, int radiusChunks) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = centre.x - radiusChunks; x <= centre.x + radiusChunks; x++) for (int z = centre.z - radiusChunks; z <= centre.z + radiusChunks; z++) {
            var chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk != null) chunk.getBlockEntities().forEach((p, entity) -> { if (entity instanceof MooringPostBlockEntity) out.add(p); });
        }
        return out;
    }
    /** The posts in the chunks that could hold one within {@code range} of either end of {@code box}. */
    private static List<BlockPos> posts(Level level, AABB box, double range) {
        return posts(level, new ChunkPos(BlockPos.containing(box.getCenter())), Mth.ceil((Math.max(box.getXsize(), box.getZsize()) / 2 + range) / 16));
    }
    /** The post whose centre is closest to {@code hullWorld}, within {@code range} inclusive. */
    public static Optional<BlockPos> nearestPost(Level level, AABB hullWorld, double range) {
        return nearest(posts(level, hullWorld, range), hullWorld, range);
    }
    /** The pure choice: the least box distance within range, ties to the lowest, then western, then northern post. */
    static Optional<BlockPos> nearest(Collection<BlockPos> posts, AABB box, double range) {
        return posts.stream().filter(p -> box.distanceToSqr(Vec3.atCenterOf(p)) <= range * range)
                .min(Comparator.<BlockPos>comparingDouble(p -> box.distanceToSqr(Vec3.atCenterOf(p)))
                        .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
    }
}
