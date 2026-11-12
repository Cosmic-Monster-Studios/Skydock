package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skydock.gun.AetherShot;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * An aether shot: a violet streak trailing back along its flight, drawn at full brightness over a plain violet body, with a paler
 * core and a flare at its head. The streak and flare widen with distance from the camera, so a far shot still shows.
 */
public final class AetherShotRenderer extends EntityRenderer<AetherShot> {
    static final float LENGTH = 3f, WIDTH = .16f, CORE = .06f, GROWTH = .012f, FLARE = 2f, SLENDER = 5f, BODY = .7f;
    /** The flare is a disc of this many wedges, enough to read as round. */
    private static final int FLARE_SIDES = 16;
    public AetherShotRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius = 0; }

    @Override public void render(AetherShot shot, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
        Vec3 flight = shot.getDeltaMovement();
        if (flight.lengthSqr() < 1e-8) return;
        Vec3 d = flight.normalize();
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(d).normalize();
        poses.pushPose();
        poses.translate(0, shot.getBbHeight() / 2, 0);
        Matrix4f pose = poses.last().pose();
        Camera camera = entityRenderDispatcher.camera;
        double distance = camera.getPosition().distanceTo(shot.getPosition(partialTick));
        float width = width(WIDTH, distance), core = width(CORE, distance);
        Vec3 tail = d.scale(-length(width));
        Vec3[] acrosses = {side, up};
        // A plain violet body under the glow: the glow alone adds to what is behind it, and against a day sky that comes out white.
        VertexConsumer body = buffers.getBuffer(RenderType.debugQuads());
        for (Vec3 across : acrosses) ribbon(body, pose, tail, across.scale(width * BODY), 0.4f, 0.12f, 0.8f, .7f);
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        for (Vec3 across : acrosses) {
            ribbon(out, pose, tail, across.scale(width), 0.55f, 0.25f, 1f, .55f);
            ribbon(out, pose, tail, across.scale(core), 0.85f, 0.75f, 1f, .9f);
        }
        flare(out, pose, new Vec3(camera.getLeftVector()).scale(width * FLARE), new Vec3(camera.getUpVector()).scale(width * FLARE));
        poses.popPose();
        super.render(shot, yaw, partialTick, poses, buffers, light);
    }

    /** A half-width at {@code distance} blocks from the camera: {@code near} up close, growing with distance. */
    static float width(float near, double distance) { return near * (1 + GROWTH / WIDTH * (float) Math.max(0, distance)); }

    /** The streak's length for a half-width of {@code width}: as authored up close, and never stubbier than {@link #SLENDER} half-widths. */
    static float length(float width) { return Math.max(LENGTH, SLENDER * width); }

    /** A glow facing the camera at the head (the origin): bright in the middle, fading to nothing at a rim {@code right} wide and {@code up} tall, drawn both ways round. */
    private static void flare(VertexConsumer out, Matrix4f pose, Vec3 right, Vec3 up) {
        Vec3[] rim = new Vec3[FLARE_SIDES];
        for (int i = 0; i < FLARE_SIDES; i++) {
            double turn = 2 * Math.PI * i / FLARE_SIDES;
            rim[i] = right.scale(Math.cos(turn)).add(up.scale(Math.sin(turn)));
        }
        for (int i = 0; i < FLARE_SIDES; i++) {
            Vec3 from = rim[i], to = rim[(i + 1) % FLARE_SIDES];
            vertex(out, pose, Vec3.ZERO, 0.85f, 0.75f, 1f, .8f);
            vertex(out, pose, Vec3.ZERO, 0.85f, 0.75f, 1f, .8f);
            vertex(out, pose, from, 0.55f, 0.25f, 1f, 0);
            vertex(out, pose, to, 0.55f, 0.25f, 1f, 0);
            vertex(out, pose, to, 0.55f, 0.25f, 1f, 0);
            vertex(out, pose, from, 0.55f, 0.25f, 1f, 0);
            vertex(out, pose, Vec3.ZERO, 0.85f, 0.75f, 1f, .8f);
            vertex(out, pose, Vec3.ZERO, 0.85f, 0.75f, 1f, .8f);
        }
    }

    /** One quad from the head (the origin) back to {@code tail}, {@code half} to each side, drawn both ways round. */
    private static void ribbon(VertexConsumer out, Matrix4f pose, Vec3 tail, Vec3 half, float r, float g, float b, float a) {
        Vec3[] corners = {half, half.reverse(), tail.subtract(half), tail.add(half)};
        for (int i = 0; i < 4; i++) vertex(out, pose, corners[i], r, g, b, i < 2 ? a : 0);
        for (int i = 3; i >= 0; i--) vertex(out, pose, corners[i], r, g, b, i < 2 ? a : 0);
    }
    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 at, float r, float g, float b, float a) {
        out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(r, g, b, a).setLight(LightTexture.FULL_BRIGHT);
    }

    @SuppressWarnings("deprecation")
    @Override public ResourceLocation getTextureLocation(AetherShot shot) { return TextureAtlas.LOCATION_BLOCKS; }
}
