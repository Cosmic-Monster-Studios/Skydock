package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skydock.client.ShipRenderLayers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.FastColor;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Draws a moving piece from quads looked up once per block state, as {@code renderSingleBlock} would draw it: the same quads in the
 * same order, the same tint and the same entity sheet for its chunk layer. Cleared when client resources reload.
 * <p>
 * Each vertex is written with the values {@code VertexConsumer.putBulkData} writes (baked light raised to the given light, baked
 * normals where the quad has them), read straight from the quad's data: {@code putBulkData} opens a native memory stack per quad,
 * which at a few hundred pieces cost more than the rest of the frame's ship drawing.
 */
public final class PieceQuads {
    /** The quads of one piece, its sheet, and the tint its tinted faces take. */
    private record Baked(RenderType sheet, BakedQuad[] quads, float red, float green, float blue) {}

    /** A bake per block state, kept until cleared. */
    static final class Cache<V> {
        private final Map<BlockState, V> values = new IdentityHashMap<>();
        V get(BlockState state, Function<BlockState, V> bake) { return values.computeIfAbsent(state, bake); }
        void clear() { values.clear(); }
        int size() { return values.size(); }
    }

    private static final Cache<Baked> CACHE = new Cache<>();
    /** Ints per vertex in a baked quad (position, colour, uv, light, normal), and an untinted face's colour. */
    private static final int STRIDE = 8, WHITE = 0xFFFFFFFF;
    /** Scratch vectors; pieces are only drawn on the render thread. */
    private static final Vector3f POSITION = new Vector3f(), NORMAL = new Vector3f();
    private PieceQuads() {}

    /** Draws {@code state}'s model in the current pose with the given light and no overlay. */
    public static void draw(BlockState state, PoseStack poses, MultiBufferSource buffers, int light) {
        Baked baked = CACHE.get(state, PieceQuads::bake);
        if (baked.quads.length == 0) return;
        VertexConsumer consumer = buffers.getBuffer(baked.sheet);
        PoseStack.Pose pose = poses.last();
        int tint = FastColor.ARGB32.color(255, (int) (baked.red * 255), (int) (baked.green * 255), (int) (baked.blue * 255));
        for (BakedQuad quad : baked.quads) emit(consumer, pose, quad, quad.isTinted() ? tint : WHITE, light, OverlayTexture.NO_OVERLAY);
    }
    /** A brightness 0..1 for a vertex at a position in the piece model's own block units. */
    @FunctionalInterface public interface Shade { float at(float x, float y, float z); }

    /** Draws {@code state}'s model as {@link #draw} does, each vertex's colour scaled by {@code shade} at its model position: a glow's flicker or pulse. */
    public static void draw(BlockState state, PoseStack poses, MultiBufferSource buffers, int light, Shade shade) {
        Baked baked = CACHE.get(state, PieceQuads::bake);
        if (baked.quads.length == 0) return;
        VertexConsumer consumer = buffers.getBuffer(baked.sheet);
        PoseStack.Pose pose = poses.last();
        for (BakedQuad quad : baked.quads) {
            float r = quad.isTinted() ? baked.red : 1, g = quad.isTinted() ? baked.green : 1, b = quad.isTinted() ? baked.blue : 1;
            int[] data = quad.getVertices();
            Vec3i face = quad.getDirection().getNormal();
            Vector3f normal = pose.transformNormal(face.getX(), face.getY(), face.getZ(), NORMAL);
            Matrix4f matrix = pose.pose();
            for (int v = 0, end = data.length / STRIDE * STRIDE; v < end; v += STRIDE) {
                float x = Float.intBitsToFloat(data[v]), y = Float.intBitsToFloat(data[v + 1]), z = Float.intBitsToFloat(data[v + 2]);
                float s = Math.clamp(shade.at(x, y, z), 0, 1);
                Vector3f at = matrix.transformPosition(x, y, z, POSITION);
                int packedNormal = data[v + 7];
                byte nx = (byte) packedNormal, ny = (byte) (packedNormal >> 8), nz = (byte) (packedNormal >> 16);
                if (nx != 0 || ny != 0 || nz != 0) normal.set(nx / 127f, ny / 127f, nz / 127f).mul(pose.normal());
                consumer.addVertex(at.x(), at.y(), at.z(), FastColor.ARGB32.color(255, (int) (r * s * 255), (int) (g * s * 255), (int) (b * s * 255)),
                        Float.intBitsToFloat(data[v + 4]), Float.intBitsToFloat(data[v + 5]), OverlayTexture.NO_OVERLAY, light, normal.x(), normal.y(), normal.z());
            }
        }
    }
    /** One quad's four vertices, as {@code putBulkData} with full brightness and opaque alpha writes them. */
    static void emit(VertexConsumer consumer, PoseStack.Pose pose, BakedQuad quad, int color, int light, int overlay) {
        int[] data = quad.getVertices();
        Vec3i face = quad.getDirection().getNormal();
        Vector3f normal = pose.transformNormal(face.getX(), face.getY(), face.getZ(), NORMAL);
        Matrix4f matrix = pose.pose();
        for (int v = 0, end = data.length / STRIDE * STRIDE; v < end; v += STRIDE) {
            Vector3f at = matrix.transformPosition(Float.intBitsToFloat(data[v]), Float.intBitsToFloat(data[v + 1]), Float.intBitsToFloat(data[v + 2]), POSITION);
            int baked = data[v + 6];
            int lit = Math.max(light & 0xFFFF, baked & 0xFFFF) | Math.max(light >> 16 & 0xFFFF, baked >>> 16) << 16;
            int packedNormal = data[v + 7];
            byte nx = (byte) packedNormal, ny = (byte) (packedNormal >> 8), nz = (byte) (packedNormal >> 16);
            if (nx != 0 || ny != 0 || nz != 0) normal.set(nx / 127f, ny / 127f, nz / 127f).mul(pose.normal());
            consumer.addVertex(at.x(), at.y(), at.z(), color, Float.intBitsToFloat(data[v + 4]), Float.intBitsToFloat(data[v + 5]), overlay, lit, normal.x(), normal.y(), normal.z());
        }
    }
    /** Forgets every bake; the next draw of each piece looks its model up again. */
    public static void clear() { CACHE.clear(); }

    private static Baked bake(BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        RandomSource random = RandomSource.create();
        List<BakedQuad> quads = new ArrayList<>();
        // The order and seed the block model renderer uses: each side, then the unculled faces, reseeded with 42 before each.
        for (Direction side : Direction.values()) { random.setSeed(42); quads.addAll(model.getQuads(state, side, random)); }
        random.setSeed(42); quads.addAll(model.getQuads(state, null, random));
        int color = mc.getBlockColors().getColor(state, null, null, 0);
        return new Baked(sheet(ShipRenderLayers.classify(state).layer()), quads.toArray(BakedQuad[]::new),
                (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f);
    }
    /** The entity sheet a single block of this chunk layer draws into. */
    private static RenderType sheet(RenderType layer) {
        if (layer == RenderType.translucent() || layer == RenderType.tripwire())
            return Minecraft.useShaderTransparency() ? Sheets.translucentItemSheet() : Sheets.translucentCullBlockSheet();
        return Sheets.cutoutBlockSheet();
    }
}
