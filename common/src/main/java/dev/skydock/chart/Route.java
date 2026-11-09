package dev.skydock.chart;

import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import java.util.List;

/** Pure rules for a plotted route: how many waypoints, when a leg ends, which altitudes and speeds are allowed. */
public final class Route {
    public static final int MAX_WAYPOINTS = 12, ARRIVAL = 16;
    /** Indexed by {@code step - Telegraph.SLOW}. */
    public static final List<String> SPEED_KEYS = List.of("gui.skydock.chart_speed_slow", "gui.skydock.chart_speed_half", "gui.skydock.chart_speed_full");

    private Route() {}

    public static int clampAltitude(int y, int minBuild, int maxBuild, int hullHeight) {
        int lo = minBuild + hullHeight, hi = maxBuild - hullHeight;
        if (lo > hi) return Math.floorDiv(minBuild + maxBuild, 2);
        return Math.clamp(y, lo, hi);
    }

    /** The first waypoint from {@code max(0, leg)} whose centre is more than {@link #ARRIVAL} blocks away horizontally, else the waypoint count. */
    public static int nextLeg(List<BlockPos> waypoints, int leg, double x, double z) {
        for (int i = Math.max(0, leg); i < waypoints.size(); i++) {
            double dx = waypoints.get(i).getX() + .5 - x, dz = waypoints.get(i).getZ() + .5 - z;
            if (dx * dx + dz * dz > (double) ARRIVAL * ARRIVAL) return i;
        }
        return waypoints.size();
    }

    public static int legAfterRemove(int leg, int removed) { return removed < leg ? leg - 1 : leg; }

    public static int clampSpeed(int step) { return Math.clamp(step, Telegraph.SLOW, Telegraph.FULL); }
}
