package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;

/**
 * A ring's segments baked once into quads in the gate block's frame: positions, texture coordinates and normals as the block model
 * renderer wrote them, and each vertex's colour as {@code base + slope × tint}, so the channel colour is applied when it is drawn.
 * Each frame skips the quads that face away from the eye (the solid sheet culls them anyway) and, far off, the tiny detail quads.
 */
final class RingMesh {
    /** A detail quad is at most one model pixel on every edge (with a little slack for the segment's stretch). */
    static final float DETAIL_SIZE = 1.1f / 16;
    /** How far in front of a quad's plane the eye must be to draw it; edge-on quads are kept. */
    static final float FACING_SLACK = -1e-4f;

    final int quads;
    private final float[] positions, uvs, normals, base, slope;
    /** Per quad: the plane of its winding (nx, ny, nz, d) with the front where {@code n·p + d > 0}. */
    private final float[] planes;
    /** Per quad: whether its winding agrees with its normal, so a back-face test is safe; a quad that disagrees is always drawn. */
    private final boolean[] cullable, detail;

    private RingMesh(Recorder white, Recorder black) {
        int vertices = white.count;
        if (vertices != black.count || vertices % 4 != 0) throw new IllegalArgumentException("the two bakes differ or are not quads");
        quads = vertices / 4;
        positions = Arrays.copyOf(white.positions, vertices * 3);
        uvs = Arrays.copyOf(white.uvs, vertices * 2);
        normals = Arrays.copyOf(white.normals, vertices * 3);
        base = Arrays.copyOf(black.colours, vertices * 3);
        slope = new float[vertices * 3];
        for (int i = 0; i < slope.length; i++) slope[i] = white.colours[i] - black.colours[i];
        planes = new float[quads * 4];
        cullable = new boolean[quads];
        detail = new boolean[quads];
        for (int q = 0; q < quads; q++) {
            float[] plane = plane(positions, q * 4);
            System.arraycopy(plane, 0, planes, q * 4, 4);
            float nx = 0, ny = 0, nz = 0;
            for (int k = 0; k < 4; k++) { int v = (q * 4 + k) * 3; nx += normals[v]; ny += normals[v + 1]; nz += normals[v + 2]; }
            cullable[q] = plane[0] * nx + plane[1] * ny + plane[2] * nz > 0;
            detail[q] = maxEdge(positions, q * 4) <= DETAIL_SIZE;
        }
    }

    /**
     * The mesh from two recordings of the same draw: one with a white tint and one with a black tint. Their colours give each vertex's
     * untinted part (black) and how much of the tint it takes (white minus black), so tinted and untinted faces both come out right.
     */
    static RingMesh of(Recorder white, Recorder black) { return new RingMesh(white, black); }

    /**
     * The plane through the quad starting at vertex {@code first}: its normal from the winding (Newell's method, so a slightly bent quad
     * still has one) pointing to the side from which the corners run anticlockwise, which OpenGL treats as the front.
     */
    static float[] plane(float[] positions, int first) {
        float nx = 0, ny = 0, nz = 0, cx = 0, cy = 0, cz = 0;
        for (int k = 0; k < 4; k++) {
            int a = (first + k) * 3, b = (first + (k + 1) % 4) * 3;
            float ax = positions[a], ay = positions[a + 1], az = positions[a + 2], bx = positions[b], by = positions[b + 1], bz = positions[b + 2];
            nx += (ay - by) * (az + bz); ny += (az - bz) * (ax + bx); nz += (ax - bx) * (ay + by);
            cx += ax; cy += ay; cz += az;
        }
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1e-12f) return new float[]{0, 0, 0, 1};
        nx /= length; ny /= length; nz /= length;
        return new float[]{nx, ny, nz, -(nx * cx + ny * cy + nz * cz) / 4};
    }

    private static float maxEdge(float[] positions, int first) {
        float most = 0;
        for (int k = 0; k < 4; k++) {
            int a = (first + k) * 3, b = (first + (k + 1) % 4) * 3;
            float dx = positions[a] - positions[b], dy = positions[a + 1] - positions[b + 1], dz = positions[a + 2] - positions[b + 2];
            most = Math.max(most, dx * dx + dy * dy + dz * dz);
        }
        return (float) Math.sqrt(most);
    }

    /** Whether quad {@code q} is drawn for an eye at (ex, ey, ez) in the mesh's frame, with or without the detail quads. */
    boolean drawn(int q, float ex, float ey, float ez, boolean details) {
        if (detail[q] && !details) return false;
        if (!cullable[q]) return true;
        int p = q * 4;
        return planes[p] * ex + planes[p + 1] * ey + planes[p + 2] * ez + planes[p + 3] >= FACING_SLACK;
    }

    boolean detail(int q) { return detail[q]; }

    /**
     * Writes the quads drawn for the eye to {@code out} through {@code pose}, tinted (r, g, b), opaque, with the given light and overlay.
     * Returns how many quads were written.
     */
    int emit(VertexConsumer out, PoseStack.Pose pose, float r, float g, float b, int light, int overlay, float ex, float ey, float ez, boolean details) {
        int written = 0;
        for (int q = 0; q < quads; q++) {
            if (!drawn(q, ex, ey, ez, details)) continue;
            written++;
            for (int v = q * 4, end = v + 4; v < end; v++) {
                int p = v * 3, t = v * 2;
                out.addVertex(pose, positions[p], positions[p + 1], positions[p + 2])
                        .setColor(base[p] + slope[p] * r, base[p + 1] + slope[p + 1] * g, base[p + 2] + slope[p + 2] * b, 1f)
                        .setUv(uvs[t], uvs[t + 1]).setOverlay(overlay).setLight(light)
                        .setNormal(pose, normals[p], normals[p + 1], normals[p + 2]);
            }
        }
        return written;
    }

    /** Records what a renderer writes: position, colour (0 to 1), texture coordinates and normal per vertex; light and overlay are dropped. */
    static final class Recorder implements VertexConsumer {
        int count;
        private float[] positions = new float[3 * 256], uvs = new float[2 * 256], normals = new float[3 * 256], colours = new float[3 * 256];

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            if (count * 3 + 3 > positions.length) {
                int size = positions.length / 3 * 2;
                positions = Arrays.copyOf(positions, size * 3); normals = Arrays.copyOf(normals, size * 3);
                colours = Arrays.copyOf(colours, size * 3); uvs = Arrays.copyOf(uvs, size * 2);
            }
            int p = count * 3;
            positions[p] = x; positions[p + 1] = y; positions[p + 2] = z;
            colours[p] = colours[p + 1] = colours[p + 2] = 1;
            count++;
            return this;
        }

        private int last() {
            if (count == 0) throw new IllegalStateException("no vertex yet");
            return count - 1;
        }

        @Override public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            int p = last() * 3;
            colours[p] = red / 255f; colours[p + 1] = green / 255f; colours[p + 2] = blue / 255f;
            return this;
        }

        @Override public VertexConsumer setUv(float u, float v) {
            int t = last() * 2;
            uvs[t] = u; uvs[t + 1] = v;
            return this;
        }

        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }

        @Override public VertexConsumer setNormal(float x, float y, float z) {
            int p = last() * 3;
            normals[p] = x; normals[p + 1] = y; normals[p + 2] = z;
            return this;
        }

        float[] position(int vertex) { return new float[]{positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2]}; }
        float[] colour(int vertex) { return new float[]{colours[vertex * 3], colours[vertex * 3 + 1], colours[vertex * 3 + 2]}; }
        float[] uv(int vertex) { return new float[]{uvs[vertex * 2], uvs[vertex * 2 + 1]}; }
        float[] normal(int vertex) { return new float[]{normals[vertex * 3], normals[vertex * 3 + 1], normals[vertex * 3 + 2]}; }
    }
}
