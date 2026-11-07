package dev.skydock.client.part;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipRenderLayers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Moving pieces aboard a ship, each baked once into a static vertex buffer and drawn with its part's own matrix.
 * <p>
 * A piece is tessellated the way the hull mesh tessellates its blocks: the block model renderer, the piece's chunk layer, full sky
 * light, the given block light and the level's face shading. So a piece takes the same light and shade as the cage around it. A bake
 * is kept per piece state and packed light; aboard, the light is the mesh's own light for the cell, so a piece has at most sixteen.
 * <p>
 * The ship renderer opens a batch before each ship's part pass and flushes it before that ship's buffered layers end: the render state and shader are set up once per chunk
 * layer, then each piece is one draw. Outside a batch (in the world) and for translucent pieces, pieces draw through {@link PieceQuads}.
 * Buffers are freed by {@link #clear}, on resource reload and world change, and when the level changes. Render thread only.
 */
public final class PieceBuffers {
    /** One bake: its chunk layer and its buffer, or a null buffer when the piece has no faces. */
    private record Baked(RenderType layer, VertexBuffer buffer) {}

    private static final Map<BlockState, Map<Integer, Baked>> BAKED = new IdentityHashMap<>();
    private static final Batch<Baked> BATCH = new Batch<>();
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static ClientLevel bakedFor;
    private static boolean open;
    private PieceBuffers() {}

    /** Draws {@code piece} in the current pose: batched when a ship batch is open and the context is aboard, otherwise as quads. */
    public static void draw(PartContext context, BlockState piece, PoseStack poses, MultiBufferSource buffers) {
        if (open && context.ship() != null) {
            Baked baked = baked(piece, context.light());
            if (baked.layer != RenderType.translucent()) {
                if (baked.buffer != null) BATCH.add(baked, poses.last().pose());
                return;
            }
        }
        PieceQuads.draw(piece, poses, buffers, context.light());
    }
    /** Starts collecting aboard pieces for this frame. */
    public static void begin() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != bakedFor) { clear(); bakedFor = mc.level; }
        BATCH.reset(); open = true;
    }
    /** Draws every collected piece: {@code view} is the camera's rotation, which the collected camera-relative poses lack. */
    public static void flush(Matrix4f view, Matrix4f projection) {
        open = false;
        if (BATCH.size() == 0) return;
        List<RenderType> layers = new ArrayList<>(2);
        for (int i = 0; i < BATCH.size(); i++) if (!layers.contains(BATCH.value(i).layer)) layers.add(BATCH.value(i).layer);
        for (RenderType layer : layers) {
            layer.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            if (shader != null) {
                // What drawWithShader does per draw, done once: then each piece only changes its model-view matrix.
                shader.setDefaultUniforms(VertexFormat.Mode.QUADS, MODEL_VIEW.set(view), projection, Minecraft.getInstance().getWindow());
                if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0.0f, 0.0f, 0.0f);
                shader.apply();
                for (int i = 0; i < BATCH.size(); i++) {
                    Baked baked = BATCH.value(i);
                    if (baked.layer != layer) continue;
                    if (shader.MODEL_VIEW_MATRIX != null) { shader.MODEL_VIEW_MATRIX.set(MODEL_VIEW.set(view).mul(BATCH.pose(i))); shader.MODEL_VIEW_MATRIX.upload(); }
                    baked.buffer.bind(); baked.buffer.draw();
                }
                VertexBuffer.unbind();
                shader.clear();
            }
            layer.clearRenderState();
        }
        BATCH.reset();
    }
    /** Frees every bake; the next draw of each piece bakes it again. */
    public static void clear() {
        BAKED.values().forEach(byLight -> byLight.values().forEach(baked -> { if (baked.buffer != null) baked.buffer.close(); }));
        BAKED.clear(); BATCH.reset(); bakedFor = null;
    }

    private static Baked baked(BlockState piece, int light) {
        return BAKED.computeIfAbsent(piece, k -> new HashMap<>()).computeIfAbsent(light, k -> bake(piece, light));
    }
    private static Baked bake(BlockState piece, int light) {
        Minecraft mc = Minecraft.getInstance();
        RenderType layer = ShipRenderLayers.classify(piece).layer();
        if (layer == RenderType.translucent()) return new Baked(layer, null);
        ByteBufferBuilder bytes = new ByteBufferBuilder(16 * 1024);
        try {
            BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            mc.getBlockRenderer().getModelRenderer().tesselateBlock(new PieceView(piece, light, mc.level), mc.getBlockRenderer().getBlockModel(piece), piece,
                    BlockPos.ZERO, new PoseStack(), buffer, true, RandomSource.create(), 42, OverlayTexture.NO_OVERLAY);
            try (MeshData data = buffer.build()) {
                if (data == null) return new Baked(layer, null);
                VertexBuffer vertex = new VertexBuffer(VertexBuffer.Usage.STATIC);
                try { vertex.bind(); vertex.upload(data); VertexBuffer.unbind(); }
                catch (RuntimeException ex) { vertex.close(); throw ex; }
                return new Baked(layer, vertex);
            }
        } finally { bytes.close(); }
    }

    /** Collected draws: a value and a copy of its pose per entry, with the matrices kept between frames. */
    static final class Batch<T> {
        private final List<T> values = new ArrayList<>();
        private final List<Matrix4f> poses = new ArrayList<>();
        void add(T value, Matrix4f pose) {
            int i = values.size();
            values.add(value);
            if (i == poses.size()) poses.add(new Matrix4f(pose)); else poses.get(i).set(pose);
        }
        int size() { return values.size(); }
        T value(int i) { return values.get(i); }
        Matrix4f pose(int i) { return poses.get(i); }
        void reset() { values.clear(); }
    }

    /** A lone piece at the origin as the hull mesher sees a hull block: full sky light, the given block light, the level's face shading. */
    private static final class PieceView implements BlockAndTintGetter {
        private static final LevelLightEngine NO_LIGHT = new LevelLightEngine(new LightChunkGetter() {
            @Override public LightChunk getChunkForLighting(int x, int z) { return null; }
            @Override public BlockGetter getLevel() { return EmptyBlockGetter.INSTANCE; }
        }, false, false);
        private final BlockState piece;
        private final int block, sky;
        private final float[] shades = new float[12];

        PieceView(BlockState piece, int light, ClientLevel level) {
            this.piece = piece; block = LightTexture.block(light); sky = LightTexture.sky(light);
            for (Direction direction : Direction.values()) {
                shades[direction.ordinal() * 2] = level == null ? 1 : level.getShade(direction, false);
                shades[direction.ordinal() * 2 + 1] = level == null ? 1 : level.getShade(direction, true);
            }
        }
        @Override public BlockState getBlockState(BlockPos p) { return p.equals(BlockPos.ZERO) ? piece : Blocks.AIR.defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
        @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
        @Override public int getHeight() { return 1; }
        @Override public int getMinBuildHeight() { return 0; }
        @Override public float getShade(Direction direction, boolean shade) { return shades[direction.ordinal() * 2 + (shade ? 1 : 0)]; }
        @Override public LevelLightEngine getLightEngine() { return NO_LIGHT; }
        /** Pieces take no biome tint. */
        @Override public int getBlockTint(BlockPos p, ColorResolver resolver) { return 0xFFFFFF; }
        @Override public int getBrightness(LightLayer layer, BlockPos p) { return layer == LightLayer.SKY ? sky : block; }
    }
}
