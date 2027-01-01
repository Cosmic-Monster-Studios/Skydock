package dev.skydock.ship;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** When a stop on landing skids is a touchdown rather than a crash, and how a landed ship moves and stays landed. */
public final class Touchdown {
    /** Landing limits in blocks per second; {@link #LANDED_SPEED_CAP} is in blocks per tick; {@link #PROBE} is how far below a skid ground still holds it. */
    public static final double MAX_VERTICAL_BPS = 5, MAX_HORIZONTAL_BPS = 2, LANDED_SPEED_CAP = .1, PROBE = .25;
    private Touchdown() {}

    /** Nothing touches but what {@code gear} lets touch, no other ship is struck, and both speeds are within the limits; no contact at all is not a touchdown. */
    public static boolean touchdown(List<BlockState> contacts, Predicate<BlockState> gear, double verticalBps, double horizontalBps, boolean touchesShip) {
        if (contacts.isEmpty() || touchesShip) return false;
        if (!(verticalBps <= MAX_VERTICAL_BPS && horizontalBps <= MAX_HORIZONTAL_BPS)) return false;
        for (BlockState state : contacts) if (!gear.test(state)) return false;
        return true;
    }
    /** A touchdown with ground under a skid; a runner that only grazes a wall in mid-air lands on nothing. */
    public static boolean landsOn(boolean touchdown, List<Double> clearanceBelowSkids) { return touchdown && stillLanded(clearanceBelowSkids); }
    /** Whether any skid has ground within {@link #PROBE} below it. */
    public static boolean stillLanded(List<Double> clearanceBelowSkids) {
        for (double clearance : clearanceBelowSkids) if (clearance <= PROBE) return true;
        return false;
    }
    /** Whether a ship just set down at a new spot rests on its skids; a hull without skids is never probed and is not landed. */
    public static boolean restsOnSkids(boolean hasSkids, Supplier<List<Double>> clearanceBelowSkids) { return hasSkids && stillLanded(clearanceBelowSkids.get()); }
    /** The gap from the skid's sole down to the highest top among the boxes below; infinite over nothing. */
    public static double clearance(AABB skid, Iterable<AABB> below) {
        double top = Double.NEGATIVE_INFINITY;
        for (AABB box : below) top = Math.max(top, box.maxY);
        return top == Double.NEGATIVE_INFINITY ? Double.POSITIVE_INFINITY : skid.minY - top;
    }
    /** A landed ship skims at no more than {@link #LANDED_SPEED_CAP}. */
    public static double speedLimit(double limit, boolean landed) { return landed ? Math.min(limit, LANDED_SPEED_CAP) : limit; }
    /** A landed ship with no lift to spare cannot drive; in the air thrust is unchanged. */
    public static boolean thrustAllowed(boolean landed, double buoyancy) { return !landed || buoyancy >= 0; }
    /** Whether a landed ship moves or turns this tick, so its skids must be probed. */
    public static boolean probes(boolean landed, Vec3 velocity, double turn) {
        return landed && (velocity.lengthSqr() > 1e-8 || Math.abs(turn) > 1e-6);
    }
}
