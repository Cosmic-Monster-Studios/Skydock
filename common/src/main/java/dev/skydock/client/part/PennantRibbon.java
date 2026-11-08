package dev.skydock.client.part;

import dev.skydock.client.EffectMath;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/**
 * The speed pennant's streamer cloth as one ribbon through its joints. Consecutive quads share their joint vertices exactly, so no
 * seam can open between segments, however sharply the streamer bends.
 * <p>
 * At each joint the cloth spans a quarter block, centred on the joint: the old segment model's y 6-10 px. Its height is the world's up
 * made square to the streamer's direction there (the mean of the unit steps either side), so the cloth never rolls. The last segment
 * ends in a swallowtail: its final quarter splits into an upper and a lower prong, each 3/8 of the height (model y 8.5-10 and 6-7.5).
 * The forked segment's body is a fan from its bottom start corner to the four points of the fork line, so every vertex on the fork
 * line is shared by the body and the prongs and nothing meets a quad edge mid-way.
 * <p>
 * Quads are wound so their front faces the cloth's side to the left of the streamer seen from above ({@code direction × up}), and
 * each vertex carries {@code s}, its place along its segment (0 at the segment's first joint, 1 at the next), and {@code h}, its place
 * across the height (0 at the bottom edge, 1 at the top). Built on the render thread into arrays kept between frames.
 */
final class PennantRibbon {
    /** Half the cloth's height in blocks: model y 6-10 px about the joint line at 8. */
    static final double HALF_HEIGHT = 2 / 16.0;
    /** Where along the last segment the fork starts, and how much of the height each prong takes. */
    static final float FORK = .75f, PRONG = .375f;
    /** Floats per vertex (x, y, z, s, h) and per quad. */
    static final int FLOATS = 5, QUAD = 4 * FLOATS;
    /** Joints the ribbon holds, and quads: one per plain segment and four for the forked one. */
    static final int MAX_JOINTS = EffectMath.PENNANT_SEGMENTS + 1, MAX_QUADS = EffectMath.PENNANT_SEGMENTS - 1 + 4;

    /** The last build's quads, {@link #QUAD} floats each. */
    final float[] quads = new float[MAX_QUADS * QUAD];
    private final double[] edges = new double[MAX_JOINTS * 6];
    private int count;

    /**
     * Writes each joint's bottom and top edge vertex into {@code out}, six values per joint (bottom x, y, z, then top x, y, z). Where
     * the streamer runs straight up or down the height keeps the previous joint's.
     */
    static void edges(List<Vec3> joints, double[] out) {
        double ux = 0, uy = 0, uz = 1;
        for (int i = 0, n = joints.size(); i < n; i++) {
            Vec3 joint = joints.get(i);
            double tx = 0, ty = 0, tz = 0;
            if (i > 0) { Vec3 d = joint.subtract(joints.get(i - 1)); double l = d.length(); if (l > 1e-9) { tx += d.x / l; ty += d.y / l; tz += d.z / l; } }
            if (i + 1 < n) { Vec3 d = joints.get(i + 1).subtract(joint); double l = d.length(); if (l > 1e-9) { tx += d.x / l; ty += d.y / l; tz += d.z / l; } }
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl > 1e-9) {
                tx /= tl; ty /= tl; tz /= tl;
                // The world's up less its share along the streamer.
                double px = -ty * tx, py = 1 - ty * ty, pz = -ty * tz, pl = Math.sqrt(px * px + py * py + pz * pz);
                if (pl > 1e-6) { ux = px / pl; uy = py / pl; uz = pz / pl; }
            }
            int at = i * 6;
            out[at] = joint.x - HALF_HEIGHT * ux; out[at + 1] = joint.y - HALF_HEIGHT * uy; out[at + 2] = joint.z - HALF_HEIGHT * uz;
            out[at + 3] = joint.x + HALF_HEIGHT * ux; out[at + 4] = joint.y + HALF_HEIGHT * uy; out[at + 5] = joint.z + HALF_HEIGHT * uz;
        }
    }

    /** Rebuilds the ribbon through {@code joints} (the finial first, at most {@link #MAX_JOINTS}) and returns its quad count. */
    int build(List<Vec3> joints) {
        int n = joints.size();
        if (n > MAX_JOINTS) throw new IllegalArgumentException("a pennant has at most " + MAX_JOINTS + " joints, not " + n);
        count = 0;
        if (n < 2) return 0;
        edges(joints, edges);
        for (int i = 0; i + 2 < n; i++) {
            begin(); point(i, 0, 0); point(i, 1, 0); point(i, 1, 1); point(i, 0, 1);
        }
        int last = n - 2;
        float low = PRONG, high = 1 - PRONG;
        // The body: a fan from the bottom start corner round the fork line to the top start corner.
        begin(); point(last, 0, 0); point(last, FORK, 0); point(last, FORK, low); point(last, FORK, high);
        begin(); point(last, 0, 0); point(last, FORK, high); point(last, FORK, 1); point(last, 0, 1);
        // The prongs, upper then lower.
        begin(); point(last, FORK, high); point(last, 1, high); point(last, 1, 1); point(last, FORK, 1);
        begin(); point(last, FORK, 0); point(last, 1, 0); point(last, 1, low); point(last, FORK, low);
        return count;
    }

    private int write;
    private void begin() { write = count++ * QUAD; }
    /**
     * Appends the point at {@code s} along segment {@code segment} and {@code h} across its height: bilinear between the segment's two
     * joint edges, weighted as {@code a(1 - t) + bt} so that a corner is its joint's edge vertex exactly.
     */
    private void point(int segment, float s, float h) {
        int a = segment * 6, b = a + 6;
        for (int k = 0; k < 3; k++) {
            double start = edges[a + k] * (1 - h) + edges[a + 3 + k] * h, end = edges[b + k] * (1 - h) + edges[b + 3 + k] * h;
            quads[write + k] = (float) (start * (1 - s) + end * s);
        }
        quads[write + 3] = s; quads[write + 4] = h;
        write += FLOATS;
    }
}
