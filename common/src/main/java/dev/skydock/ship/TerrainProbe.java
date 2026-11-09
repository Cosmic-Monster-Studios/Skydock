package dev.skydock.ship;

import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Looks at the ground beyond the bow: four surface heights along the heading, the altitude that clears the highest of them, and
 * whether the ship can make that climb in time at its speed or must slow down for it.
 */
public final class TerrainProbe {
    private TerrainProbe() {}

    /** How far beyond the bow each probe lies, in blocks. */
    public static final int[] AHEAD = {10, 20, 30, 40};
    /** Blocks of air kept between the keel and the ground. */
    public static final int CLEARANCE = 10;
    /** The height of a column whose chunk is not loaded. */
    public static final int UNKNOWN = Integer.MIN_VALUE;

    /** One probe: the column it read, its distance beyond the bow and the first free Y there ({@link #UNKNOWN} when unloaded). */
    public record Probe(double x, double z, int distance, int height) {}

    /** The pivot altitude to fly: the waypoint's, or higher so the keel clears every known height ahead by {@link #CLEARANCE}. */
    public static double target(double waypointY, double hullBottomOffset, int[] heightsAhead) {
        double target = waypointY;
        for (int h : heightsAhead) if (h != UNKNOWN) target = Math.max(target, h + CLEARANCE - hullBottomOffset);
        return target;
    }

    /** Whether the ship must slow: it needs to climb and, at this speed, covers the distance before its climb rate gets it there. */
    public static boolean mustSlow(double climbNeeded, double climbRateBpt, double distance, double speedBpt) {
        return climbNeeded > 0 && speedBpt > 1e-3 && climbNeeded > climbRateBpt * distance / speedBpt;
    }

    /**
     * The steady climb of a full climb hold, in blocks per tick: the vertical target {@link Vectoring#vertical} gives at full climb
     * (a hovering heavy ship climbs as a neutral one), reached through {@code vy' = .75 vy + .25 vertical} under the .9 drag, so
     * {@code .25 / (1 - .9 × .75)} of it; 0 for a ship that can only sink.
     */
    public static double climbRate(double buoyancy, int liveLiftNozzles, boolean powered) {
        double vertical = Vectoring.vertical(buoyancy, 1, new NozzleState(0, 0, 0, 0, liveLiftNozzles, 0), powered);
        return .25 / .325 * Math.max(0, vertical);
    }

    /** The four probes at {@code (x, z) + forward × (bowDistance + AHEAD[i])}, each reading {@code heightAt} at its block column. */
    public static List<Probe> probe(double x, double z, double yaw, double bowDistance, IntBinaryOperator heightAt) {
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), yaw);
        List<Probe> probes = new ArrayList<>(AHEAD.length);
        for (int ahead : AHEAD) {
            double px = x + forward.x * (bowDistance + ahead), pz = z + forward.z * (bowDistance + ahead);
            probes.add(new Probe(px, pz, ahead, heightAt.applyAsInt(Mth.floor(px), Mth.floor(pz))));
        }
        return probes;
    }

    /** The probes ahead of a ship's bow, reading only loaded chunks: the first free Y above each column's top block. */
    public static List<Probe> probe(ServerLevel level, Ship ship) {
        return probe(ship.pose.x(), ship.pose.z(), ship.pose.yaw(), -ship.hullBounds().minZ, (bx, bz) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
            return chunk == null ? UNKNOWN : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, bx & 15, bz & 15) + 1;
        });
    }
}
