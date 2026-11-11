package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.race.GateBlockEntity;
import dev.skydock.race.Medals;
import dev.skydock.race.RaceGeometry;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.Arrays;

/**
 * Draws a gate's ring: brass segments lit in the channel colour within 96 blocks (baked once per radius and facing, their pins and studs
 * left out beyond 48), a thin glow band out to 256, pulsing chevrons through
 * the next gate of the viewer's run and dimmed passed gates; a start gate within 32 blocks also shows its course and record on the board.
 */
public final class GateRenderer implements BlockEntityRenderer<GateBlockEntity> {
    static final int VIEW_DISTANCE = 256, SEGMENT_RANGE = 96, PLINTH_RANGE = 32;
    /** Beyond this the segments' one-pixel pins and studs are under a screen pixel, so they are left out. */
    static final int DETAIL_RANGE = 48;
    static final double PASSED = .35, OTHER = .7;
    /** The segment model's length along the ring, in blocks. */
    static final float SEGMENT_LENGTH = 1.5f;
    /** The glow band's inner and outer radius below the ring's centre line: just inside the segments' inner lip, 2.5 px wide. */
    static final float GLOW_INNER = .36f, GLOW_OUTER = .2f;
    /** The scoreboard face (model px, facing +z before turning with FACING): x 2.25..13.75, y 8.75..14.75 on z 6.55. */
    static final float FACE_WIDTH = 11.5f / 16, FACE_Z = 6.55f / 16 + .01f, NAME_Y = 13.25f / 16, RECORD_Y = 10.25f / 16, MAX_TEXT_SCALE = 1 / 96f;
    private static final int NAME_COLOUR = 0xFFE7D6AA, RECORD_COLOUR = 0xFFC69852;

    private final BlockRenderDispatcher blocks;
    private final BlockEntityRenderDispatcher dispatcher;
    private final Font font;
    /**
     * Each ring's segments baked once per radius and facing ({@link #meshKey}). The game makes new block entity renderers on a resource
     * reload, which drops this cache with the old atlas; a different segment model empties it too.
     */
    private final RingMesh[] meshes = new RingMesh[(RaceGeometry.MAX_RADIUS + 1) * 4];
    private BakedModel meshModel;

    public GateRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher(); dispatcher = context.getBlockEntityRenderDispatcher(); font = context.getFont();
    }

    /** The ring's colour: full for the next gate, 35% once passed, 70% otherwise; opaque. */
    static int tint(int rgb, boolean next, boolean passed) {
        double f = next ? 1 : passed ? PASSED : OTHER;
        return 0xFF000000 | scale(rgb >> 16, f) << 16 | scale(rgb >> 8, f) << 8 | scale(rgb, f);
    }

    private static int scale(int channel, double factor) { return (int) ((channel & 0xFF) * factor); }

    @Override public int getViewDistance() { return VIEW_DISTANCE; }

    /**
     * NeoForge culls a block entity renderer by {@code IBlockEntityRendererExtension.getRenderBoundingBox(T)}, a one-block box by default;
     * {@code common} cannot see that interface, so this declares its erased signature and the ring's box replaces it at runtime.
     */
    public AABB getRenderBoundingBox(BlockEntity be) {
        return be instanceof GateBlockEntity gate ? GateBlockEntity.renderBox(gate) : new AABB(be.getBlockPos());
    }

    /** A ring reaches 33 blocks up and 16 to each side, so it must draw even when its pylon's own section is out of view. */
    @Override public boolean shouldRenderOffScreen(GateBlockEntity gate) { return true; }

    @Override public void render(GateBlockEntity gate, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        Camera camera = dispatcher.camera;
        if (camera == null) return;
        BlockPos pos = gate.getBlockPos();
        int radius = gate.radius;
        Direction facing = gate.facing();
        boolean next = ClientRace.isNext(pos), passed = !next && ClientRace.isPassed(pos);
        int argb = tint(DyeColor.byId(gate.channel).getTextureDiffuseColor() & 0xFFFFFF, next, passed);
        Vec3 centre = RaceGeometry.centre(pos, radius), eye = camera.getPosition();
        Ring ring = new Ring(centre.subtract(Vec3.atLowerCornerOf(pos)), radius, facing);
        double distance = eye.distanceToSqr(centre);
        if (distance <= (double) SEGMENT_RANGE * SEGMENT_RANGE)
            drawSegments(poses, buffers, ring, argb, distance <= (double) DETAIL_RANGE * DETAIL_RANGE);
        float time = gate.getLevel() == null ? 0 : gate.getLevel().getGameTime() % 24000L + partialTick;
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        Matrix4f matrix = poses.last().pose();
        drawGlow(glow, matrix, ring, argb, next ? .9f : passed ? .35f : .6f);
        if (next) drawChevrons(glow, matrix, ring, argb, time);
        if (gate.start() && eye.distanceToSqr(Vec3.atCenterOf(pos)) <= (double) PLINTH_RANGE * PLINTH_RANGE) drawPlinth(gate, poses, buffers, facing);
    }

    /** The ring in the block's frame: centre, radius, the horizontal axis across the plane ({@code u}), and the facing normal ({@code n}). */
    private record Ring(Vec3 centre, int radius, Direction facing) {
        double ux() { return -facing.getStepZ(); }
        double uz() { return facing.getStepX(); }
        double nx() { return facing.getStepX(); }
        double nz() { return facing.getStepZ(); }
        int segments() { return RaceGeometry.segments(radius); }
    }

    /** The cache slot of a ring of this radius and horizontal facing. */
    static int meshKey(int radius, Direction facing) { return radius * 4 + facing.get2DDataValue(); }

    /**
     * Where the eye is in the frame of {@code pose}: block entity poses map into camera-relative space, whose origin is the eye whether or
     * not the view's rotation is in the pose too, so this holds however the block entity is placed.
     */
    static Vector3f eyeIn(Matrix4f pose) { return new Matrix4f(pose).invert().transformPosition(new Vector3f()); }

    /**
     * The ring's segments from its baked mesh, tinted; the quads facing away from the eye are skipped, and the detail quads too unless
     * {@code details}.
     */
    private void drawSegments(PoseStack poses, MultiBufferSource buffers, Ring ring, int argb, boolean details) {
        BlockState state = SkydockBlocks.RING_GATE_SEGMENT.get().defaultBlockState();
        BakedModel model = blocks.getBlockModel(state);
        if (model != meshModel) { Arrays.fill(meshes, null); meshModel = model; }
        int key = meshKey(ring.radius(), ring.facing());
        RingMesh mesh = meshes[key];
        if (mesh == null) {
            RingMesh.Recorder white = new RingMesh.Recorder(), black = new RingMesh.Recorder();
            bakeSegments(white, state, model, ring, 1);
            bakeSegments(black, state, model, ring, 0);
            mesh = meshes[key] = RingMesh.of(white, black);
        }
        float r = (argb >> 16 & 0xFF) / 255f, g = (argb >> 8 & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
        Vector3f eye = eyeIn(poses.last().pose());
        mesh.emit(buffers.getBuffer(Sheets.solidBlockSheet()), poses.last(), r, g, b, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, eye.x, eye.y, eye.z, details);
    }

    /**
     * One segment model per piece, framed +x along the ring, +y outward and +z along FACING, stretched so the copper collars meet, written
     * in the block's frame with a grey tint {@code tint}.
     */
    private void bakeSegments(VertexConsumer consumer, BlockState state, BakedModel model, Ring ring, float tint) {
        PoseStack poses = new PoseStack();
        int n = ring.segments();
        float stretch = (float) (2 * Math.PI * ring.radius() / n / SEGMENT_LENGTH);
        float ux = (float) ring.ux(), uz = (float) ring.uz(), nx = (float) ring.nx(), nz = (float) ring.nz();
        Quaternionf rotation = new Quaternionf();
        Matrix3f frame = new Matrix3f();
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            // Outward: c·u + s·up; along the ring: -s·u + c·up; (along, outward, normal) is right-handed for u = up × n.
            frame.set(-s * ux, c, -s * uz, c * ux, s, c * uz, nx, 0, nz);
            poses.pushPose();
            poses.translate(ring.centre().x + ring.radius() * c * ux, ring.centre().y + ring.radius() * s, ring.centre().z + ring.radius() * c * uz);
            poses.mulPose(rotation.setFromNormalized(frame));
            poses.scale(stretch, 1, 1);
            poses.translate(-.5f, -.5f, -.5f);
            blocks.getModelRenderer().renderModel(poses.last(), consumer, state, model, tint, tint, tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            poses.popPose();
        }
    }

    /** One quad's four corners as x, y, z triples, reused for every glow and chevron quad; gate rendering runs on the render thread only. */
    private static final float[] QUAD = new float[12];

    /** A thin band just inside the hoop, in the ring's plane, seen from both sides. */
    private static void drawGlow(VertexConsumer consumer, Matrix4f matrix, Ring ring, int argb, float alpha) {
        int n = ring.segments();
        float inner = ring.radius() - GLOW_INNER, outer = ring.radius() - GLOW_OUTER;
        double cx = ring.centre().x, cy = ring.centre().y, cz = ring.centre().z, ux = ring.ux(), uz = ring.uz();
        double c0 = 1, s0 = 0;
        for (int i = 0; i < n; i++) {
            double a1 = 2 * Math.PI * (i + 1) / n, c1 = Math.cos(a1), s1 = Math.sin(a1);
            corner(0, cx + inner * c0 * ux, cy + inner * s0, cz + inner * c0 * uz);
            corner(1, cx + outer * c0 * ux, cy + outer * s0, cz + outer * c0 * uz);
            corner(2, cx + outer * c1 * ux, cy + outer * s1, cz + outer * c1 * uz);
            corner(3, cx + inner * c1 * ux, cy + inner * s1, cz + inner * c1 * uz);
            quad(consumer, matrix, argb, alpha);
            c0 = c1; s0 = s1;
        }
    }

    /** Three flat chevrons inside the bottom of the ring and three under its top, pointing along FACING, pulsing forwards. */
    private static void drawChevrons(VertexConsumer consumer, Matrix4f matrix, Ring ring, int argb, float time) {
        float halfWidth = Math.min(.8f, ring.radius() * .2f), depth = .45f, thickness = .22f;
        double inset = ring.radius() - .7;
        for (int side = -1; side <= 1; side += 2) {
            double y = ring.centre().y + side * inset;
            for (int j = 0; j < 3; j++) {
                double along = -.9 + j * .7;
                float alpha = .3f + .6f * (.5f + .5f * (float) Math.sin(time * .3f - j * 1.3f));
                for (int arm = -1; arm <= 1; arm += 2) {
                    chevronCorner(0, ring, arm * halfWidth, along, y);
                    chevronCorner(1, ring, arm * halfWidth, along + thickness, y);
                    chevronCorner(2, ring, 0, along + depth + thickness, y);
                    chevronCorner(3, ring, 0, along + depth, y);
                    quad(consumer, matrix, argb, alpha);
                }
            }
        }
    }

    private static void chevronCorner(int corner, Ring ring, double across, double along, double y) {
        corner(corner, ring.centre().x + across * ring.ux() + along * ring.nx(), y, ring.centre().z + across * ring.uz() + along * ring.nz());
    }

    private static void corner(int corner, double x, double y, double z) {
        QUAD[corner * 3] = (float) x; QUAD[corner * 3 + 1] = (float) y; QUAD[corner * 3 + 2] = (float) z;
    }

    /** The quad in {@link #QUAD} drawn with both windings, since the lightning type culls back faces. */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, int argb, float alpha) {
        float r = (argb >> 16 & 0xFF) / 255f, g = (argb >> 8 & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
        for (int k = 0; k < 8; k++) {
            int c = (k < 4 ? k : 7 - k) * 3;
            consumer.addVertex(matrix, QUAD[c], QUAD[c + 1], QUAD[c + 2]).setColor(r, g, b, alpha);
        }
    }

    /** The course name and record on the start gate's scoreboard, which faces the way racers come from, scaled to its width. */
    private void drawPlinth(GateBlockEntity gate, PoseStack poses, MultiBufferSource buffers, Direction facing) {
        Direction face = facing.getOpposite();
        poses.pushPose();
        poses.translate(.5f, 0, .5f);
        poses.mulPose(Axis.YP.rotation((float) Math.atan2(face.getStepX(), face.getStepZ())));
        poses.translate(-.5f, 0, -.5f);
        String name = gate.courseName.isEmpty() ? I18n.get("message.skydock.race_unnamed") : gate.courseName;
        line(poses, buffers, I18n.get("gui.skydock.race_plinth_name", name), NAME_Y, NAME_COLOUR);
        if (gate.recordTime >= 0)
            line(poses, buffers, I18n.get("gui.skydock.race_plinth_record", Medals.time(gate.recordTime), gate.recordHolder), RECORD_Y, RECORD_COLOUR);
        poses.popPose();
    }

    private void line(PoseStack poses, MultiBufferSource buffers, String text, float y, int colour) {
        int width = font.width(text);
        if (width == 0) return;
        float s = Math.min(MAX_TEXT_SCALE, FACE_WIDTH / width);
        poses.pushPose();
        poses.translate(.5f, y, FACE_Z);
        poses.scale(s, -s, s);
        font.drawInBatch(text, -width / 2f, -font.lineHeight / 2f, colour, false, poses.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        poses.popPose();
    }
}
