package dev.skydock.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skydock.block.Era;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EnginePartBlock;
import dev.skydock.engine.EngineShape.Role;
import dev.skydock.engine.Forming;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The build ghost: a see-through copy of each part an unformed engine still lacks, in the cell it goes in, with a red box around
 * each cell a foreign block must leave first. An empty-hand use on a controller shows it on the design the hammer and the engine
 * screen name ({@link Forming#nearest}) or hides it again; a sneak-use steps to the era's next size and shows it. It hides on its own
 * after a minute, beyond 32 blocks, or once the engine forms. Client only, with no payload: it reads the client's own level.
 * <p>
 * The parts are meshed once into one vertex buffer whenever the cells to show change (read at most every 10 ticks), and drawn with
 * two draw calls a frame however many cells there are: a depth-only pass, then the colour at {@link #ALPHA}, so only the front
 * surface shows. Faces that touch another ghost cell or an occluding block are left out of the mesh.
 */
public final class EngineGhost {
    /** Client ticks the ghost lasts after a use. */
    static final int LIFETIME = 60 * 20;
    /** Blocks from the controller beyond which the ghost hides. */
    static final int RANGE = 32;
    /** Client ticks between reads of the cells still missing. */
    static final int REFRESH = 10;
    static final float ALPHA = .45f;

    /** A cell the ghost draws a part in, with the faces it shows ({@link #bit} per direction). */
    private record Cell(BlockPos pos, Role role, int faces) {}

    private static ClientLevel level;
    private static BlockPos controller;
    private static EngineControllerBlock block;
    private static int design, age;
    private static List<Cell> cells = List.of();
    private static List<BlockPos> wrong = List.of();
    private static VertexBuffer mesh;
    private static boolean dirty;

    private EngineGhost() {}

    /**
     * An empty-hand use on the controller at {@code at}, from {@link EngineControllerBlock#clientGhost}. A plain use shows the ghost
     * on the nearest design, or hides it when it already shows for this controller; a sneak-use steps to the next design and shows it.
     */
    public static void use(BlockPos at, boolean sneaking) {
        ClientLevel now = Minecraft.getInstance().level;
        if (now == null) return;
        BlockState state = now.getBlockState(at);
        if (!(state.getBlock() instanceof EngineControllerBlock used) || state.getValue(EngineControllerBlock.FORMED) > 0) {
            hide();
            return;
        }
        List<EngineDesign> designs = EngineDesign.of(used.era());
        boolean same = controller != null && level == now && at.equals(controller) && block == used;
        if (same && !sneaking) {
            hide();
            return;
        }
        int current = same ? design : nearest(now, at, state, used, designs);
        int shown = sneaking ? nextDesign(current, designs.size()) : current;
        if (!same) hide();
        level = now;
        controller = at.immutable();
        block = used;
        design = shown;
        age = 0;
        refresh(state);
    }

    /** Hides the ghost when it has lasted a minute, the player is beyond {@link #RANGE}, or its controller formed or went; else rereads its cells every {@link #REFRESH} ticks. */
    public static void tick(Minecraft mc) {
        if (controller == null) return;
        if (mc.level != level || mc.player == null) {
            hide();
            return;
        }
        age++;
        BlockState state = level.getBlockState(controller);
        int formed = state.is(block) ? state.getValue(EngineControllerBlock.FORMED) : -1;
        if (formed < 0 || !keeps(age, mc.player.distanceToSqr(Vec3.atCenterOf(controller)), formed)) {
            hide();
            return;
        }
        if (recomputes(age)) refresh(state);
    }

    /** Draws the ghost in the translucent pass: the wrong cells' boxes into {@code buffers}, the parts from the cached mesh. */
    static void draw(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick) {
        if (controller == null || Minecraft.getInstance().level != level) return;
        if (!wrong.isEmpty()) {
            float r = (HudStatus.RED >> 16 & 0xFF) / 255f, g = (HudStatus.RED >> 8 & 0xFF) / 255f, b = (HudStatus.RED & 0xFF) / 255f;
            var lines = buffers.getBuffer(RenderType.lines());
            for (BlockPos p : wrong) LevelRenderer.renderLineBox(poses, lines, new AABB(p).inflate(.004), r, g, b, 1);
        }
        if (dirty) rebuild();
        if (mesh == null) return;
        Vec3 eye = camera.getPosition();
        Matrix4f view = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()))
                .translate((float) (controller.getX() - eye.x), (float) (controller.getY() - eye.y), (float) (controller.getZ() - eye.z));
        RenderType type = RenderType.translucent();
        type.setupRenderState();
        ShaderInstance shader = RenderSystem.getShader();
        if (shader != null) {
            if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0.0f, 0.0f, 0.0f);
            mesh.bind();
            // Depth first, then colour where the depth matches, so the parts' inner and hidden faces never show through.
            RenderSystem.colorMask(false, false, false, false);
            mesh.drawWithShader(view, RenderSystem.getProjectionMatrix(), shader);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(false);
            mesh.drawWithShader(view, RenderSystem.getProjectionMatrix(), shader);
            RenderSystem.depthMask(true);
            VertexBuffer.unbind();
        }
        type.clearRenderState();
    }

    /** Hides the ghost and frees its mesh. */
    public static void hide() {
        level = null;
        controller = null;
        block = null;
        cells = List.of();
        wrong = List.of();
        dirty = false;
        closeMesh();
    }

    /** Remeshes on the next frame, as after a resource reload moves the block atlas. */
    public static void invalidate() {
        if (controller != null) dirty = true;
    }

    /** The design a sneak-use steps to from {@code current} among an era's {@code designs}, wrapping to the smallest. */
    static int nextDesign(int current, int designs) {
        return designs <= 0 ? 0 : (current + 1) % designs;
    }

    /** Whether the ghost stays: shown under a minute ({@code age} in ticks), within {@link #RANGE} blocks, and its engine unformed. */
    static boolean keeps(int age, double distanceSqr, int formed) {
        return age < LIFETIME && distanceSqr <= (double) RANGE * RANGE && formed == 0;
    }

    /** Whether the ghost rereads its cells at this {@code age}. */
    static boolean recomputes(int age) {
        return age % REFRESH == 0;
    }

    /** The bit of {@link #faces} for {@code direction}. */
    static int bit(Direction direction) {
        return 1 << direction.ordinal();
    }

    /** The faces of the ghost cell {@code at} to draw: each one whose neighbour is not another ghost cell and that {@code open} says shows. */
    static int faces(BlockPos at, Set<BlockPos> ghosts, Predicate<Direction> open) {
        int faces = 0;
        for (Direction d : Direction.values()) if (!ghosts.contains(at.relative(d)) && open.test(d)) faces |= bit(d);
        return faces;
    }

    private static int nearest(ClientLevel level, BlockPos at, BlockState state, EngineControllerBlock used, List<EngineDesign> designs) {
        return Forming.nearest(loaded(level), at, state.getValue(EngineControllerBlock.FACING), used.era(),
                (s, role) -> EngineControllerBlockEntity.fits(s, role, used)).map(n -> designs.indexOf(n.design())).filter(i -> i >= 0).orElse(0);
    }

    /** Rereads the missing and wrong cells of the shown design; the mesh is rebuilt only when the cells to draw changed. */
    private static void refresh(BlockState state) {
        Era era = block.era();
        List<EngineDesign> designs = EngineDesign.of(era);
        if (designs.isEmpty()) {
            hide();
            return;
        }
        design = Math.floorMod(design, designs.size());
        List<Forming.Misfit> misfits = Forming.misfits(loaded(level), controller, state.getValue(EngineControllerBlock.FACING), designs.get(design),
                (s, role) -> EngineControllerBlockEntity.fits(s, role, block));
        Set<BlockPos> ghosts = new HashSet<>();
        List<BlockPos> foreign = new ArrayList<>();
        for (Forming.Misfit m : misfits) {
            if (m.wrong()) foreign.add(m.pos());
            else if (m.role() != Role.CONTROLLER) ghosts.add(m.pos());
        }
        Map<Role, BlockState> parts = parts(era);
        List<Cell> found = new ArrayList<>(ghosts.size());
        for (Forming.Misfit m : misfits) {
            if (!ghosts.contains(m.pos())) continue;
            BlockState part = parts.get(m.role());
            found.add(new Cell(m.pos(), m.role(), faces(m.pos(), ghosts, d -> Block.shouldRenderFace(part, level, m.pos(), d, m.pos().relative(d)))));
        }
        wrong = List.copyOf(foreign);
        if (!found.equals(cells)) {
            cells = List.copyOf(found);
            dirty = true;
        }
    }

    private static Map<Role, BlockState> parts(Era era) {
        Map<Role, BlockState> parts = new EnumMap<>(Role.class);
        for (Role r : List.of(Role.CASING, Role.WORKING, Role.OUTLET)) parts.put(r, EnginePartBlock.of(era, r));
        return parts;
    }

    /** Meshes every ghost cell's part model, relative to the controller, with its quads' alpha at {@link #ALPHA}. */
    private static void rebuild() {
        dirty = false;
        closeMesh();
        if (cells.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Map<Role, BlockState> parts = parts(block.era());
        Map<Role, BakedModel> models = new EnumMap<>(Role.class);
        parts.forEach((role, part) -> models.put(role, mc.getBlockRenderer().getBlockModel(part)));
        RandomSource random = RandomSource.create();
        PoseStack poses = new PoseStack();
        ByteBufferBuilder bytes = new ByteBufferBuilder(Math.clamp(cells.size() * 4096L, 16 * 1024, 4 * 1024 * 1024));
        try {
            BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            for (Cell c : cells) {
                BlockState part = parts.get(c.role());
                BakedModel model = models.get(c.role());
                poses.pushPose();
                poses.translate(c.pos().getX() - controller.getX(), c.pos().getY() - controller.getY(), c.pos().getZ() - controller.getZ());
                for (Direction d : Direction.values()) {
                    if ((c.faces() & bit(d)) == 0) continue;
                    random.setSeed(42L);
                    put(buffer, poses.last(), model.getQuads(part, d, random));
                }
                random.setSeed(42L);
                put(buffer, poses.last(), model.getQuads(part, null, random));
                poses.popPose();
            }
            try (MeshData data = buffer.build()) {
                if (data == null) return;
                VertexBuffer vertex = new VertexBuffer(VertexBuffer.Usage.STATIC);
                try { vertex.bind(); vertex.upload(data); VertexBuffer.unbind(); }
                catch (RuntimeException ex) { vertex.close(); throw ex; }
                mesh = vertex;
            }
        } finally { bytes.close(); }
    }

    /** As the block model renderer puts a quad, at full light, shaded by its face, with alpha {@link #ALPHA}. */
    private static void put(BufferBuilder buffer, PoseStack.Pose pose, List<BakedQuad> quads) {
        for (BakedQuad quad : quads) {
            float shade = level.getShade(quad.getDirection(), quad.isShade());
            buffer.putBulkData(pose, quad, shade, shade, shade, ALPHA, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }

    private static void closeMesh() {
        if (mesh != null) {
            mesh.close();
            mesh = null;
        }
    }

    /** The block at a position, or null while its chunk is not loaded, as the server's checks read it. */
    private static java.util.function.Function<BlockPos, BlockState> loaded(ClientLevel level) {
        return p -> level.isLoaded(p) ? level.getBlockState(p) : null;
    }
}
