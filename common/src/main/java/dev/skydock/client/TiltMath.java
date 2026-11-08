package dev.skydock.client;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayDeque;

/**
 * The drawn lean of a flying hull: it banks into turns and lifts or dips its bow as it climbs or descends. Speeds are in
 * blocks a tick, yaw rates in degrees a tick and angles in degrees. The lean is never simulated; collision, picking and
 * carry use the untilted pose, so the combined angle is capped where nothing within {@link #REACH} moves a quarter block.
 */
public final class TiltMath {
    /** The most the hull leans in any direction: 6.62 blocks of reach move under a quarter block. */
    public static final double MAX_COMBINED = 2.1;
    /** Full bank at 1.8 degrees a tick of turn and .2 blocks a tick of speed. */
    public static final double BANK = 3.0;
    /** Full pitch at .16 blocks a tick of climb or descent. */
    public static final double PITCH = 2.5;
    /** Seconds the eased lean takes to cover 63 % of the way to its target. */
    public static final double TIME_CONSTANT = .4;
    /** A viewer who is not aboard sees the full lean from this far from the hull bounds, and none within {@link #FADE_NEAR}. */
    public static final double FADE_FAR = 16, FADE_NEAR = 8;
    /** Eye height plus block reach: the farthest a player aboard can see or touch the deck from the feet pivot. */
    public static final double REACH = 6.62;
    /** A pose step faster than this, in blocks a tick, is a warp (a summon or a motion snap), not flight. */
    static final double SNAP = 2;
    private static final double FULL_TURN = 1.8, FULL_SPEED = .2, FULL_CLIMB = .16;
    private TiltMath() {}

    /** Positive into a right turn (a rising yaw), which lowers the starboard (+X) side. */
    public static double bank(double yawRate, double horizontalSpeed, double leanScale) {
        return Math.clamp(yawRate / FULL_TURN, -1, 1) * BANK * Math.min(1, horizontalSpeed / FULL_SPEED) * leanScale;
    }
    /** Positive while climbing, which raises the bow (−Z). */
    public static double pitch(double verticalSpeed, double leanScale) {
        return Math.clamp(verticalSpeed / FULL_CLIMB, -1, 1) * PITCH * leanScale;
    }
    /** Scales both angles down together, keeping their direction, so their combined angle is at most {@link #MAX_COMBINED}. */
    public static double[] cap(double bank, double pitch) {
        double combined = Math.hypot(bank, pitch);
        if (combined <= MAX_COMBINED) return new double[]{bank, pitch};
        double k = MAX_COMBINED / combined;
        return new double[]{bank * k, pitch * k};
    }
    /** Hulls that turn slowly lean less, down to half; stabilisers at full authority halve it again. */
    public static double leanScale(double turnRate, double authority) {
        return Math.clamp(turnRate / FULL_TURN, .5, 1) * (1 - .5 * Math.clamp(authority, 0, 1));
    }
    /** 0 within {@link #FADE_NEAR} of the hull bounds, 1 from {@link #FADE_FAR}. */
    public static double fade(double eyeToHull) {
        return Math.clamp((eyeToHull - FADE_NEAR) / (FADE_FAR - FADE_NEAR), 0, 1);
    }
    /** Frame-rate independent approach to {@code target}; a negative step counts as none. */
    public static double ease(double current, double target, double seconds) {
        return ShipCameraFraming.ease(current, target, Math.max(0, seconds), 1 / TIME_CONSTANT);
    }
    /** An eased angle under this many degrees has come to rest; easing alone never reaches exactly 0. */
    static final double REST = 1e-4;
    /** {@code angle}, or exactly 0 once it is under {@link #REST}, so a settled ship stops turning its hull and riders. */
    static double settle(double angle) { return Math.abs(angle) < REST ? 0 : angle; }

    /** The capped lean a hull heads for: none when resting, or when its displayed pose stepped like a warp. */
    static double[] target(double yawRate, double horizontalSpeed, double verticalSpeed, double leanScale, boolean resting) {
        if (resting || horizontalSpeed > SNAP || Math.abs(verticalSpeed) > SNAP) return new double[]{0, 0};
        return cap(bank(yawRate, horizontalSpeed, leanScale), pitch(verticalSpeed, leanScale));
    }
    /** Not eased: aboard the pivot is under the viewer's feet, so the full lean shows; otherwise it fades in from 8 to 16 blocks. */
    static double viewerScale(boolean aboard, double eyeToHull) { return aboard ? 1 : fade(eyeToHull); }
    /** View Bobbing off turns the lean off; Distortion Effects scales it. */
    static double accessibility(boolean bobView, double screenEffectScale) { return bobView ? Math.clamp(screenEffectScale, 0, 1) : 0; }
    /** Hull-frame pivot: the viewer's feet aboard, otherwise the centre of the hull bounds. */
    static Vec3 pivot(boolean aboard, Vec3 localFeet, AABB hull) { return aboard ? localFeet : hull.getCenter(); }
    /** The hull-frame rotation for a lean: one turn of the combined angle, so a capped lean turns exactly that far. */
    static Quaternionf rotation(double bank, double pitch) {
        double angle = Math.hypot(bank, pitch);
        if (angle == 0) return new Quaternionf();
        // Pitch turns about +X (a climb lifts the −Z bow); bank about −Z (a right turn lowers +X).
        return new Quaternionf().rotationAxis((float) Math.toRadians(angle), (float) (pitch / angle), 0, (float) (-bank / angle));
    }
    /**
     * Whether a dispatcher call draws the entity where the level renderer does: the camera-relative offset is the entity lerped
     * from its old position minus the camera. A GUI preview draws at the origin and fails this.
     */
    static boolean worldCall(double x, double y, double z, Vec3 entityAt, Vec3 camera) {
        double dx = x - (entityAt.x - camera.x), dy = y - (entityAt.y - camera.y), dz = z - (entityAt.z - camera.z);
        return dx * dx + dy * dy + dz * dz <= 1e-6;
    }
    /** How far a hull leaning {@link #MAX_COMBINED} about its centre can move: half its diagonal times the sine of the cap. */
    static double sweep(AABB hull) {
        return .5 * Math.sqrt(hull.getXsize() * hull.getXsize() + hull.getYsize() * hull.getYsize() + hull.getZsize() * hull.getZsize())
                * Math.sin(Math.toRadians(MAX_COMBINED));
    }
    /**
     * How far the culling box grows for a lean about any pivot in the hull box: aboard, the pivot is the viewer's feet, which
     * may be at one corner, so the far corner can move the whole diagonal times the sine of the cap, twice {@link #sweep}.
     */
    static double cullSweep(AABB hull) { return 2 * sweep(hull); }

    /** Remembers, per nested entity render, whether its start pushed a pose, so its end pops only what was pushed. */
    static final class RiderStack {
        private final ArrayDeque<Boolean> pushed = new ArrayDeque<>();
        void begin(boolean pushed) { this.pushed.push(pushed); }
        boolean end() { return !pushed.isEmpty() && pushed.pop(); }
        int depth() { return pushed.size(); }
    }
}
