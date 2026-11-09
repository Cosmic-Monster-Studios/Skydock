package dev.skydock.part;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where a searchlight points: the pilot's look, clamped to a cone about the lamp's facing, or the idle beam below the facing. Every
 * direction is a unit vector in the same frame as the facing (the ship's north frame aboard, the world's in the world).
 */
public final class SearchlightAim {
    /** Cone width and idle pitch in degrees; beam width in degrees, reach in blocks, lit beams drawn at once, beam samples a second. */
    public static final int CONE = 70, IDLE_PITCH = -20, BEAM = 12, RANGE = 64, MAX_DRAWN = 8, HZ = 10;
    private SearchlightAim() {}

    /** The beam with nobody aiming: along {@code facing}, turned {@link #IDLE_PITCH} degrees about the horizontal (down when negative). */
    public static Vec3 idle(Direction facing) {
        double r = Math.toRadians(IDLE_PITCH);
        return Vec3.atLowerCornerOf(facing.getNormal()).scale(Math.cos(r)).add(0, Math.sin(r), 0);
    }

    /**
     * The aim for a look: followed exactly inside the cone, held at the cone's edge outside it, and past 90 degrees from the facing
     * blended from that edge toward the idle beam, so a look straight behind gives the idle beam and the aim never jumps across the cone.
     */
    public static Vec3 aim(Direction facing, Vec3 look) {
        Vec3 f = Vec3.atLowerCornerOf(facing.getNormal());
        if (!Double.isFinite(look.x) || !Double.isFinite(look.y) || !Double.isFinite(look.z) || look.lengthSqr() < 1e-12) return idle(facing);
        Vec3 l = look.normalize();
        double max = Math.toRadians(CONE / 2.0), along = f.dot(l);
        if (along >= Math.cos(max)) return l;
        Vec3 side = l.subtract(f.scale(along));
        double t = Mth.clamp((Math.acos(Mth.clamp(along, -1, 1)) - Math.PI / 2) / (Math.PI / 2), 0, 1);
        if (t == 1 || side.lengthSqr() < 1e-12) return idle(facing);   // straight behind: no plane to turn in
        Vec3 edge = f.scale(Math.cos(max)).add(side.normalize().scale(Math.sin(max)));
        return edge.scale(1 - t).add(idle(facing).scale(t)).normalize();   // both inside the convex cone, never opposite
    }

    /** How far along a unit {@code direction} from the cell centre a ray starts so that it begins just outside the lamp's own cell. */
    public static double exit(Vec3 direction) {
        return .5 / Math.max(Math.abs(direction.x), Math.max(Math.abs(direction.y), Math.abs(direction.z))) + 1e-3;
    }
}
