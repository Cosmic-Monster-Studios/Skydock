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
 * Looks at the ground beyond the bow: surface heights every {@link #SPACING} blocks along the heading, out as far as the ship needs
 * at its speed to stop or climb, the altitude that clears the highest of them, and how far the ship runs while it slows or climbs.
 */
public final class TerrainProbe {
    private TerrainProbe() {}

    /** Blocks between two probes along the heading; the first lies this far beyond the bow. */
    public static final int SPACING = 4;
    /** The nearest and farthest the probe reaches beyond the bow, in blocks. */
    public static final int MIN_REACH = 40, MAX_REACH = 96;
    /** Ticks between two looks ahead. */
    public static final int INTERVAL = 20;
    /** Blocks of air kept between the keel and the ground. */
    public static final int CLEARANCE = 10;
    /** Blocks of air the keel must have over a probe's ground by the time the bow reaches it. */
    public static final int MARGIN = 2;
    /** Ticks a full climb hold takes to reach its steady climb: the .12 climb ramp, then the .675 vertical blend. */
    public static final int CLIMB_LAG = 8;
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

    /** Ticks to climb {@code climb} blocks at {@code climbRateBpt}, the hold's take-up included; 0 for none, endless for a ship that cannot. */
    public static double climbTicks(double climb, double climbRateBpt) {
        if (climb <= 0) return 0;
        return climbRateBpt <= 0 ? Double.POSITIVE_INFINITY : climb / climbRateBpt + CLIMB_LAG;
    }

    /** Ticks the applied throttle takes to fall from {@code from} to {@code to}, {@link FlightDynamics#THROTTLE_RAMP} a tick. */
    public static int rampTicks(double from, double to) { return (int) Math.ceil(Math.max(0, from - to) / FlightDynamics.THROTTLE_RAMP - 1e-9); }

    /**
     * Blocks run in {@code ticks} ticks by a ship at {@code speed} whose telegraph has just come down to a step it settles at
     * {@code settle}: at speed while the throttle ramps down over {@code ramp} ticks, then closing on {@code settle} under the
     * {@link FlightDynamics#DRAG}. Holding the speed through the ramp and closing at the drag alone overstate the run, never under.
     */
    public static double run(double speed, double settle, int ramp, double ticks) {
        if (ticks <= ramp) return speed * ticks;
        double n = ticks - ramp, drag = FlightDynamics.DRAG;
        double held = settle == 0 ? 0 : settle * n;
        double decay = Double.isInfinite(n) ? 0 : Math.pow(drag, n);
        return speed * ramp + held + (speed - settle) * drag * (1 - decay) / (1 - drag);
    }

    /** Blocks a ship at {@code speed} runs once its telegraph goes to STOP with the throttle applied at {@code appliedThrottle}. */
    public static double stoppingDistance(double speed, double appliedThrottle) {
        return run(speed, 0, rampTicks(appliedThrottle, 0), Double.POSITIVE_INFINITY);
    }

    /**
     * How far beyond the bow to look: a second's run to the next look, the stopping distance, and the run while climbing
     * {@link #CLEARANCE} blocks, between {@link #MIN_REACH} and {@link #MAX_REACH}.
     */
    public static double reach(double speed, double appliedThrottle, double climbRateBpt) {
        double reach = speed * INTERVAL + stoppingDistance(speed, appliedThrottle) + speed * climbTicks(CLEARANCE, climbRateBpt);
        return Double.isNaN(reach) ? MAX_REACH : Math.clamp(reach, MIN_REACH, MAX_REACH);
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

    /** The probes at {@code (x, z) + forward × (bowDistance + d)}, {@code d} every {@link #SPACING} blocks out to {@code reach}, each reading {@code heightAt} at its block column. */
    public static List<Probe> probe(double x, double z, double yaw, double bowDistance, double reach, IntBinaryOperator heightAt) {
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), yaw);
        double limit = Math.min(reach, MAX_REACH);
        List<Probe> probes = new ArrayList<>();
        for (int ahead = SPACING; ahead <= limit; ahead += SPACING) {
            double px = x + forward.x * (bowDistance + ahead), pz = z + forward.z * (bowDistance + ahead);
            probes.add(new Probe(px, pz, ahead, heightAt.applyAsInt(Mth.floor(px), Mth.floor(pz))));
        }
        return probes;
    }

    /** The probes out to {@code reach} ahead of a ship's bow, reading only loaded chunks: the first free Y above each column's top block. */
    public static List<Probe> probe(ServerLevel level, Ship ship, double reach) {
        return probe(ship.pose.x(), ship.pose.z(), ship.pose.yaw(), -ship.hullBounds().minZ, reach, (bx, bz) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(bx >> 4, bz >> 4);
            return chunk == null ? UNKNOWN : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, bx & 15, bz & 15) + 1;
        });
    }
}
