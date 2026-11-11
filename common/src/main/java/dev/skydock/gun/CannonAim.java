package dev.skydock.gun;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The pure rules of a deck cannon: where it can point, where to point it at a moving target, and when it may fire. */
public final class CannonAim {
    public static final double ARC_YAW = 45, PITCH_MIN = -20, PITCH_MAX = 35, SPEED = 4, RANGE = 128, FALLBACK = 64;
    public static final int RELOAD = 40, INPUT_GAP = 2;

    private CannonAim() {}

    /** Whether a look (Minecraft yaw in the ship's north frame, xRot pitch) lies inside the cannon's arc. */
    public static boolean inArc(Direction facing, float yaw, float pitch) {
        return Math.abs(Mth.wrapDegrees(yaw - facing.toYRot())) <= ARC_YAW && pitch >= -PITCH_MAX && pitch <= -PITCH_MIN;
    }

    /** The unit local direction of a look, held to the arc. */
    public static Vec3 aim(Direction facing, float yaw, float pitch) { return Vec3.directionFromRotation(holdPitch(pitch), holdYaw(facing, yaw)); }

    /** A look's yaw held to the arc either side of {@code facing}. */
    public static float holdYaw(Direction facing, float yaw) {
        double delta = Mth.clamp(Mth.wrapDegrees(yaw - facing.toYRot()), -ARC_YAW, ARC_YAW);
        return (float) (facing.toYRot() + delta);
    }
    /** A look's pitch held to the arc. */
    public static float holdPitch(float pitch) { return (float) Mth.clamp(pitch, -PITCH_MAX, -PITCH_MIN); }

    /**
     * The unit local direction from {@code muzzle} to {@code target}, the point the gunner looks at, held to the arc, so a bolt from a
     * muzzle below the eye still meets what sits on the crosshair. A target less than a block past the muzzle along the unit
     * {@code look} (or behind it) gives no useful line, so the shot keeps to the view.
     */
    public static Vec3 converge(Direction facing, Vec3 muzzle, Vec3 target, Vec3 look) {
        Vec3 v = target.subtract(muzzle);
        if (v.dot(look) < 1) v = look;
        return aim(facing, yawOf(v), pitchOf(v));
    }

    public static float yawOf(Vec3 v) { return (float) Math.toDegrees(Math.atan2(-v.x, v.z)); }

    public static float pitchOf(Vec3 v) { return (float) -Math.toDegrees(Math.atan2(v.y, Math.hypot(v.x, v.z))); }

    /** The point a shot at {@code speed} blocks per tick meets a target moving at {@code targetVelocity} (relative to the firing ship); the target itself when it cannot be caught. */
    public static Vec3 lead(Vec3 from, Vec3 target, Vec3 targetVelocity, double speed) {
        Vec3 d = target.subtract(from);
        double a = targetVelocity.lengthSqr() - speed * speed, b = 2 * d.dot(targetVelocity), c = d.lengthSqr();
        double t = -1;
        if (Math.abs(a) < 1e-9) {
            if (b < 0) t = -c / b;
        } else {
            double disc = b * b - 4 * a * c;
            if (disc >= 0) {
                double r = Math.sqrt(disc), t1 = (-b - r) / (2 * a), t2 = (-b + r) / (2 * a);
                double lo = Math.min(t1, t2), hi = Math.max(t1, t2);
                t = lo > 0 ? lo : hi;
            }
        }
        return t > 0 ? target.add(targetVelocity.scale(t)) : target;
    }

    public static boolean ready(long now, long last, int gap) { return now - last >= gap; }
}
