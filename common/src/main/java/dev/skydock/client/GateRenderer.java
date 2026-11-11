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

/**
 * Draws a gate's ring: brass segments lit in the channel colour within 96 blocks, a thin glow band out to 256, pulsing chevrons through
 * the next gate of the viewer's run and dimmed passed gates; a start gate within 32 blocks also shows its course and record on the board.
 */
public final class GateRenderer implements BlockEntityRenderer<GateBlockEntity> {
    static final int VIEW_DISTANCE = 256, SEGMENT_RANGE = 96, PLINTH_RANGE = 32;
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
        if (eye.distanceToSqr(centre) <= (double) SEGMENT_RANGE * SEGMENT_RANGE) drawSegments(poses, buffers, ring, argb);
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

    /** One segment model per piece, framed +x along the ring, +y outward and +z along FACING, stretched so the copper collars meet. */
    private void drawSegments(PoseStack poses, MultiBufferSource buffers, Ring ring, int argb) {
        BlockState state = SkydockBlocks.RING_GATE_SEGMENT.get().defaultBlockState();
        BakedModel model = blocks.getBlockModel(state);
        VertexConsumer consumer = buffers.getBuffer(Sheets.solidBlockSheet());
        int n = ring.segments();
        float stretch = (float) (2 * Math.PI * ring.radius() / n / SEGMENT_LENGTH);
        float r = (argb >> 16 & 0xFF) / 255f, g = (argb >> 8 & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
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
            blocks.getModelRenderer().renderModel(poses.last(), consumer, state, model, r, g, b, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            poses.popPose();
        }
    }

    /** A thin band just inside the hoop, in the ring's plane, seen from both sides. */
    private static void drawGlow(VertexConsumer consumer, Matrix4f matrix, Ring ring, int argb, float alpha) {
        int n = ring.segments();
        float inner = ring.radius() - GLOW_INNER, outer = ring.radius() - GLOW_OUTER;
        for (int i = 0; i < n; i++) {
            double a0 = 2 * Math.PI * i / n, a1 = 2 * Math.PI * (i + 1) / n;
            float[] p0 = onRing(ring, inner, a0), p1 = onRing(ring, outer, a0), p2 = onRing(ring, outer, a1), p3 = onRing(ring, inner, a1);
            quad(consumer, matrix, p0, p1, p2, p3, argb, alpha);
        }
    }

    private static float[] onRing(Ring ring, float rho, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new float[]{(float) (ring.centre().x + rho * c * ring.ux()), (float) (ring.centre().y + rho * s), (float) (ring.centre().z + rho * c * ring.uz())};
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
                    float[] backOuter = chevronPoint(ring, arm * halfWidth, along, y), backInner = chevronPoint(ring, arm * halfWidth, along + thickness, y);
                    float[] tipInner = chevronPoint(ring, 0, along + depth + thickness, y), tip = chevronPoint(ring, 0, along + depth, y);
                    quad(consumer, matrix, backOuter, backInner, tipInner, tip, argb, alpha);
                }
            }
        }
    }

    private static float[] chevronPoint(Ring ring, double across, double along, double y) {
        return new float[]{(float) (ring.centre().x + across * ring.ux() + along * ring.nx()), (float) y, (float) (ring.centre().z + across * ring.uz() + along * ring.nz())};
    }

    /** A quad drawn with both windings, since the lightning type culls back faces. */
    private static void quad(VertexConsumer consumer, Matrix4f matrix, float[] a, float[] b, float[] c, float[] d, int argb, float alpha) {
        float r = (argb >> 16 & 0xFF) / 255f, g = (argb >> 8 & 0xFF) / 255f, bl = (argb & 0xFF) / 255f;
        float[][] order = {a, b, c, d, d, c, b, a};
        for (float[] p : order) consumer.addVertex(matrix, p[0], p[1], p[2]).setColor(r, g, bl, alpha);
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
