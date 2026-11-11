package dev.skydock.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.race.RaceGeometry;
import net.minecraft.core.Direction;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The baked ring: it skips only the quads the GPU would cull anyway, drops the one-pixel details far off, and tints like the model renderer. */
class RingMeshTest {
    /** A detail range that keeps every detail quad. */
    static final float ALL = Float.POSITIVE_INFINITY;

    /** A box face's four corners anticlockwise seen from outside, as the block model baker winds them, with the outward normal. */
    static void face(RingMesh.Recorder out, PoseStack.Pose pose, float[] from, float[] to, int axis, int sign, float grey) {
        int a = (axis + 1) % 3, b = (axis + 2) % 3;
        // (a, b, axis) is right-handed, so a, then b, turns anticlockwise about +axis; reverse the turn for the -axis face.
        float[][] turn = sign > 0 ? new float[][]{{0, 0}, {1, 0}, {1, 1}, {0, 1}} : new float[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        float[] normal = new float[3]; normal[axis] = sign;
        for (float[] t : turn) {
            float[] p = new float[3];
            p[axis] = sign > 0 ? to[axis] : from[axis];
            p[a] = t[0] == 0 ? from[a] : to[a];
            p[b] = t[1] == 0 ? from[b] : to[b];
            out.addVertex(pose, p[0], p[1], p[2]).setColor(grey, grey, grey, 1).setUv(t[0], t[1]).setNormal(pose, normal[0], normal[1], normal[2]);
        }
    }

    static void cube(RingMesh.Recorder out, PoseStack.Pose pose, float[] from, float[] to, float grey) {
        for (int axis = 0; axis < 3; axis++) for (int sign = -1; sign <= 1; sign += 2) face(out, pose, from, to, axis, sign, grey);
    }

    static RingMesh unitCube() {
        RingMesh.Recorder white = new RingMesh.Recorder(), black = new RingMesh.Recorder();
        PoseStack.Pose pose = new PoseStack().last();
        cube(white, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1);
        cube(black, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 0);
        return RingMesh.of(white, black);
    }

    @Test void theUpFaceAsTheBakerWindsItFacesUp() {
        // FaceInfo.UP: (minX, maxY, minZ), (minX, maxY, maxZ), (maxX, maxY, maxZ), (maxX, maxY, minZ).
        float[] plane = RingMesh.plane(new float[]{0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, 0);
        assertArrayEquals(new float[]{0, 1, 0, -1}, plane, 1e-6f);
    }

    @Test void fromOutsideOnlyTheFacesTowardTheEyeAreDrawn() {
        RingMesh cube = unitCube();
        assertEquals(6, cube.quads);
        assertEquals(1, drawnCount(cube, 5, .5f, .5f, ALL), "one face seen straight on");
        assertEquals(3, drawnCount(cube, 4, 5, 6, ALL), "three faces seen from a corner");
        assertEquals(2, drawnCount(cube, 5, .5f, 5, ALL), "two faces seen across an edge");
    }

    /** No quad the GPU would draw is skipped: every quad whose front is toward the eye is drawn, wherever the eye is. */
    @Test void aQuadFacingTheEyeIsNeverSkipped() {
        RingMesh cube = unitCube();
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            float x = random.nextFloat() * 20 - 10, y = random.nextFloat() * 20 - 10, z = random.nextFloat() * 20 - 10;
            boolean[] faces = {x < 0, x > 1, y < 0, y > 1, z < 0, z > 1};
            // The recording order: -x, +x, -y, +y, -z, +z.
            for (int q = 0; q < 6; q++) if (faces[q]) assertTrue(cube.drawn(q, x, y, z, ALL), "face " + q + " from " + x + "," + y + "," + z);
            for (int q = 0; q < 6; q++) if (!faces[q] && distanceOutside(q, x, y, z) > 1e-3) assertFalse(cube.drawn(q, x, y, z, ALL));
        }
    }

    private static float distanceOutside(int q, float x, float y, float z) {
        float c = q < 2 ? x : q < 4 ? y : z;
        return q % 2 == 0 ? c : 1 - c;
    }

    @Test void aQuadWoundAgainstItsNormalIsAlwaysDrawn() {
        RingMesh.Recorder white = new RingMesh.Recorder(), black = new RingMesh.Recorder();
        for (RingMesh.Recorder r : new RingMesh.Recorder[]{white, black}) {
            // Anticlockwise about +y, but its normal says -y.
            float[][] corners = {{0, 0, 0}, {0, 0, 1}, {1, 0, 1}, {1, 0, 0}};
            for (float[] c : corners) r.addVertex(c[0], c[1], c[2]).setNormal(0, -1, 0);
        }
        RingMesh mesh = RingMesh.of(white, black);
        assertTrue(mesh.drawn(0, .5f, 5, .5f, ALL));
        assertTrue(mesh.drawn(0, .5f, -5, .5f, ALL));
    }

    @Test void onePixelDetailsAreLeftOutOnlyFarOff() {
        RingMesh.Recorder white = new RingMesh.Recorder(), black = new RingMesh.Recorder();
        PoseStack.Pose pose = new PoseStack().last();
        for (RingMesh.Recorder r : new RingMesh.Recorder[]{white, black}) {
            cube(r, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1);
            cube(r, pose, new float[]{2, 0, 0}, new float[]{2 + 1 / 16f, 1 / 16f, 1 / 64f}, 1);
        }
        RingMesh mesh = RingMesh.of(white, black);
        for (int q = 0; q < 12; q++) assertEquals(q >= 6, mesh.detail(q), "quad " + q);
        assertEquals(6, drawnCount(mesh, 20, 20, 20, ALL));
        assertEquals(3, drawnCount(mesh, 20, 20, 20, 0));
    }

    /** A tinted face takes the tint, an untinted one stays white, as the block model renderer colours them. */
    @Test void theTintAppliesOnlyToTintedFaces() {
        RingMesh.Recorder white = new RingMesh.Recorder(), black = new RingMesh.Recorder();
        PoseStack.Pose pose = new PoseStack().last();
        // The first face is tinted (grey follows the tint), the second is not (always white).
        face(white, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1, 1, 1);
        face(black, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1, 1, 0);
        face(white, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1, 1, 1);
        face(black, pose, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1, 1, 1);
        RingMesh mesh = RingMesh.of(white, black);
        RingMesh.Recorder out = new RingMesh.Recorder();
        PoseStack moved = new PoseStack(); moved.translate(10, 20, 30);
        assertEquals(2, mesh.emit(out, moved.last(), 1, .5f, 0, 0, 0, .5f, 5, .5f, ALL));
        assertEquals(8, out.count);
        assertArrayEquals(new float[]{1, 127 / 255f, 0}, out.colour(0), 1e-6f);
        assertArrayEquals(new float[]{1, 1, 1}, out.colour(4), 1e-6f);
        assertArrayEquals(new float[]{10, 21, 30}, out.position(0), 1e-6f);
        assertArrayEquals(new float[]{0, 1, 0}, out.normal(0), 1e-6f);
        assertArrayEquals(new float[]{0, 0}, out.uv(0), 1e-6f);
    }

    /** The hand-written transform matches the pose's own: positions through the matrix, normals through the normal matrix, unit length. */
    @Test void emitTransformsLikeThePose() {
        RingMesh.Recorder source = new RingMesh.Recorder(), black = new RingMesh.Recorder();
        PoseStack.Pose identity = new PoseStack().last();
        cube(source, identity, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 1);
        cube(black, identity, new float[]{0, 0, 0}, new float[]{1, 1, 1}, 0);
        RingMesh cube = RingMesh.of(source, black);
        PoseStack poses = new PoseStack();
        poses.translate(3, -2, 7); poses.mulPose(new Quaternionf().rotateXYZ(.3f, 1.2f, -.7f)); poses.scale(2, 1, .5f);
        PoseStack.Pose pose = poses.last();
        RingMesh.Recorder out = new RingMesh.Recorder();
        float ex = 4, ey = 5, ez = 6;
        int quads = cube.emit(out, pose, .2f, .4f, .6f, 0, 0, ex, ey, ez, ALL);
        assertEquals(3, quads);
        int written = 0;
        for (int q = 0; q < cube.quads; q++) {
            if (!cube.drawn(q, ex, ey, ez, ALL)) continue;
            for (int k = 0; k < 4; k++, written++) {
                float[] p = source.position(q * 4 + k), n = source.normal(q * 4 + k);
                Vector3f position = pose.pose().transformPosition(p[0], p[1], p[2], new Vector3f());
                Vector3f normal = pose.normal().transform(n[0], n[1], n[2], new Vector3f()).normalize();
                assertArrayEquals(new float[]{position.x, position.y, position.z}, out.position(written), 1e-5f);
                assertArrayEquals(new float[]{normal.x, normal.y, normal.z}, out.normal(written), 1e-5f);
                assertArrayEquals(source.uv(q * 4 + k), out.uv(written), 1e-6f);
                assertArrayEquals(new float[]{51 / 255f, 102 / 255f, 153 / 255f}, out.colour(written), 1e-6f);
            }
        }
        assertEquals(written, out.count);
    }

    /** Drawing a ring allocates nothing per vertex (the pose's default methods would make two vectors a vertex). */
    @Test void emitAllocatesNothing() throws IOException {
        RingMesh ring = segmentRing(16, Direction.EAST);
        PoseStack.Pose pose = new PoseStack().last();
        int[] sink = new int[1];
        com.mojang.blaze3d.vertex.VertexConsumer discard = new com.mojang.blaze3d.vertex.VertexConsumer() {
            @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { sink[0]++; return this; }
            @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { return this; }
            @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { return this; }
            @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { return this; }
            @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { return this; }
            @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { return this; }
        };
        for (int i = 0; i < 200; i++) ring.emit(discard, pose, 1, .5f, .25f, 0, 0, 30, 10, 5, ALL);
        var threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId(), before = threads.getThreadAllocatedBytes(thread);
        for (int i = 0; i < 100; i++) ring.emit(discard, pose, 1, .5f, .25f, 0, 0, 30, 10, 5, ALL);
        long allocated = threads.getThreadAllocatedBytes(thread) - before;
        assertTrue(sink[0] > 100_000);
        // 100 draws of about 1,700 quads; one vector per vertex would be over 10 MB.
        assertTrue(allocated < 64 * 1024, allocated + " bytes allocated");
    }

    /** The detail cutoff is measured from each pin, so a radius 16 ring whose centre is 49 blocks off keeps the pins on its near side. */
    @Test void theNearSideOfALargeRingKeepsItsPins() throws IOException {
        RingMesh ring = segmentRing(16, Direction.NORTH);
        // Centre (.5, 17.5, .5); the eye is 49 blocks off in the ring's plane, about 33 blocks from its nearest segments.
        float ex = 49.5f, ey = 17.5f, ez = .5f, range = GateRenderer.DETAIL_RANGE * GateRenderer.DETAIL_RANGE;
        int near = 0, far = 0;
        for (int q = 0; q < ring.quads; q++) {
            if (!ring.detail(q) || !ring.drawn(q, ex, ey, ez, ALL)) continue;
            if (ring.drawn(q, ex, ey, ez, range)) near++; else far++;
        }
        assertTrue(near > 0, "the near pins stay");
        assertTrue(far > 0, "the far pins go");
    }

    @Test void theEyeIsFoundFromTheBlockEntityPose() {
        PoseStack poses = new PoseStack();
        poses.translate(100 - 90.5, 64 - 70, 200 - 210.25);
        assertEquals(new Vector3f(-9.5f, 6, 10.25f).distance(GateRenderer.eyeIn(poses.last().pose())), 0, 1e-4);
        // With the view's rotation in the pose as well, the eye is in the same place.
        Matrix4f viewed = new Matrix4f().rotateX(.4f).rotateY(1.1f).mul(poses.last().pose());
        assertEquals(0, new Vector3f(-9.5f, 6, 10.25f).distance(GateRenderer.eyeIn(viewed)), 1e-4);
    }

    @Test void everyRadiusAndFacingHasItsOwnMesh() {
        Set<Integer> keys = new HashSet<>();
        for (int radius = RaceGeometry.MIN_RADIUS; radius <= RaceGeometry.MAX_RADIUS; radius++)
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                int key = GateRenderer.meshKey(radius, facing);
                assertTrue(key >= 0 && key < (RaceGeometry.MAX_RADIUS + 1) * 4);
                assertTrue(keys.add(key));
            }
    }

    /**
     * The real segment model's boxes laid round a radius 6 ring as the renderer lays them: from where racers see a ring, at most about
     * half its quads face the eye, and beyond the detail range the pins and studs go too.
     */
    @Test void aRingSeenFromRaceDistancesDrawsAboutHalfItsQuads() throws IOException {
        RingMesh ring = segmentRing(6, Direction.NORTH);
        int all = ring.quads;
        assertEquals(RaceGeometry.segments(6) * 55, all);
        // The centre is (.5, 7.5, .5) in the block's frame; the ring faces north (-z).
        float[][] near = {{.5f, 7.5f, -20}, {.5f, 7.5f, 20}, {20, 12, -20}, {25, 7.5f, .5f}, {.5f, 30, -10}};
        for (float[] eye : near) {
            int drawn = drawnCount(ring, eye[0], eye[1], eye[2], ALL);
            assertTrue(drawn <= all * .62, drawn + " of " + all + " from " + eye[0] + "," + eye[1] + "," + eye[2]);
        }
        int far = drawnCount(ring, 40, 20, -50, GateRenderer.DETAIL_RANGE * GateRenderer.DETAIL_RANGE);
        assertTrue(far <= all * .35, far + " of " + all + " far off");
    }

    static RingMesh segmentRing(int radius, Direction facing) throws IOException {
        JsonObject model = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/skydock/models/block/ring_gate_segment.json"))).getAsJsonObject();
        RingMesh.Recorder white = new RingMesh.Recorder(), black = new RingMesh.Recorder();
        int n = RaceGeometry.segments(radius);
        float stretch = (float) (2 * Math.PI * radius / n / GateRenderer.SEGMENT_LENGTH);
        float ux = -facing.getStepZ(), uz = facing.getStepX(), nx = facing.getStepX(), nz = facing.getStepZ();
        float cx = .5f, cy = .5f + radius + 1, cz = .5f;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            PoseStack poses = new PoseStack();
            poses.translate(cx + radius * c * ux, cy + radius * s, cz + radius * c * uz);
            poses.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(-s * ux, c, -s * uz, c * ux, s, c * uz, nx, 0, nz)));
            poses.scale(stretch, 1, 1);
            poses.translate(-.5f, -.5f, -.5f);
            for (JsonElement element : model.getAsJsonArray("elements")) {
                JsonObject box = element.getAsJsonObject();
                float[] from = px(box.getAsJsonArray("from")), to = px(box.getAsJsonArray("to"));
                for (String name : box.getAsJsonObject("faces").keySet()) {
                    Direction side = Direction.byName(name);
                    int axis = side.getAxis().ordinal(), sign = side.getAxisDirection().getStep();
                    boolean tinted = box.getAsJsonObject("faces").getAsJsonObject(name).has("tintindex");
                    face(white, poses.last(), from, to, axis, sign, 1);
                    face(black, poses.last(), from, to, axis, sign, tinted ? 0 : 1);
                }
            }
        }
        return RingMesh.of(white, black);
    }

    private static float[] px(JsonArray xyz) { return new float[]{xyz.get(0).getAsFloat() / 16, xyz.get(1).getAsFloat() / 16, xyz.get(2).getAsFloat() / 16}; }

    static int drawnCount(RingMesh mesh, float x, float y, float z, float details) {
        int drawn = 0;
        for (int q = 0; q < mesh.quads; q++) if (mesh.drawn(q, x, y, z, details)) drawn++;
        return drawn;
    }
}
