package dev.skydock.race;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.OptionalDouble;

/** Pure ring geometry: where a gate's hoop hangs and when a moving point passes through it forwards. */
public final class RaceGeometry {
    public static final int MIN_RADIUS = 3, MAX_RADIUS = 16, DEFAULT_RADIUS = 6;
    private RaceGeometry() {}
    /** The ring is centred radius + 1 blocks above the middle of its block. */
    public static Vec3 centre(BlockPos gate, int radius) { return Vec3.atCenterOf(gate).add(0, radius + 1, 0); }
    /** The unit vector of a horizontal facing; passing in the facing direction means moving along it. */
    public static Vec3 normal(Direction facing) { return new Vec3(facing.getStepX(), 0, facing.getStepZ()); }
    /** The fraction of the step at which the path goes from behind the ring's plane to on or ahead of it inside the hoop, if it does. */
    public static OptionalDouble crossing(Vec3 previous, Vec3 next, Vec3 centre, Vec3 normal, double radius) {
        double s0 = previous.subtract(centre).dot(normal), s1 = next.subtract(centre).dot(normal);
        if (!(s0 < 0 && s1 >= 0)) return OptionalDouble.empty();
        double t = -s0 / (s1 - s0);
        Vec3 at = previous.add(next.subtract(previous).scale(t));
        return at.distanceToSqr(centre) <= radius * radius ? OptionalDouble.of(t) : OptionalDouble.empty();
    }
    /** The block united with the ring's disc (a half block thick), inflated by half a block, for the renderer's culling box. */
    public static AABB ringBox(BlockPos gate, int radius, Direction facing) {
        Vec3 c = centre(gate, radius), n = normal(facing);
        double rx = Math.abs(n.x) > 0 ? .5 : radius, rz = Math.abs(n.z) > 0 ? .5 : radius;
        AABB disc = new AABB(c.x - rx, c.y - radius, c.z - rz, c.x + rx, c.y + radius, c.z + rz);
        return new AABB(gate).minmax(disc).inflate(.5);
    }
    /** Brass segments drawn per ring: one per 1.5 blocks of circumference, 12 to 64. */
    public static int segments(int radius) { return Mth.clamp((int) Math.round(2 * Math.PI * radius / 1.5), 12, 64); }
}
