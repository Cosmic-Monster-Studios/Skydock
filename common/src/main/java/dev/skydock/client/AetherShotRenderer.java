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
import java.util.HashMap;
import java.util.Map;

/**
 * An aether shot: a violet dart tapering back along its flight, under a streak and a paler core drawn at full brightness, with a
 * flare at its head. All of it faces the camera and widens with distance from it, so a far shot still shows.
 */
public final class AetherShotRenderer extends EntityRenderer<AetherShot> {
    static final float LENGTH = 3f, WIDTH = .16f, CORE = .06f, GROWTH = .012f, FLARE = 2f, SLENDER = 5f, BODY = .7f;
    /** The glow sits this share of the streak's half-width nearer the camera than the body, so the two never share a depth. */
    static final float LIFT = .5f;
    /** The glow is drawn twice a frame, each time at this share of its strength. */
    static final float SHARE = .5f;
    /** The flare is a disc of this many wedges, enough to read as round. */
    private static final int FLARE_SIDES = 16;
    /** This frame's glows by shot, kept until the translucent pass; a shot drawn twice in a frame (a shader's shadow pass) keeps one. */
    private static final Map<Integer, Glow> GLOWS = new HashMap<>();
    private record Glow(Vec3 head, Vec3 tail, Vec3 across, Vec3 lift, double distance) {}
    public AetherShotRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius = 0; }

    @Override public void render(AetherShot shot, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
        Vec3 flight = shot.getDeltaMovement();
        if (flight.lengthSqr() < 1e-8) return;
        Vec3 d = flight.normalize();
        Camera camera = entityRenderDispatcher.camera;
        Vec3 head = shot.getPosition(partialTick).add(0, shot.getBbHeight() / 2, 0), toCamera = camera.getPosition().subtract(head);
        double distance = toCamera.length();
        float width = width(WIDTH, distance);
        Vec3 tail = d.scale(-length(width)), across = across(d, toCamera);
        // A plain violet body under the glow: the glow alone adds to what is behind it, and against a day sky that comes out white.
        // It tapers instead of fading, since it writes depth and a faded part would hide the clouds behind it.
        poses.pushPose();
        poses.translate(0, shot.getBbHeight() / 2, 0);
        VertexConsumer body = buffers.getBuffer(RenderType.debugQuads());
        Vec3 half = across.scale(width * BODY);
        for (Vec3 corner : new Vec3[]{half, half.reverse(), tail, tail}) vertex(body, poses.last().pose(), corner, 0.4f, 0.12f, 0.8f, .7f);
        poses.popPose();
        GLOWS.put(shot.getId(), new Glow(head, tail, across, distance < 1e-6 ? Vec3.ZERO : toCamera.scale(width * LIFT / distance), distance));
        super.render(shot, yaw, partialTick, poses, buffers, light);
    }

    public static void init() { TranslucentPass.register((poses, buffers, camera, partialTick) -> drawGlows(poses, buffers, camera, true)); }

    /**
     * The streak, core and flare of every shot drawn this frame, at {@link #SHARE} of their strength. They write no depth, so they
     * leave clouds whole behind them. They are drawn twice, after the ships so a hull behind a shot does not paint over them: once
     * before translucent terrain, which shows through glass and water in front of a shot, and once after ({@code last}), which shows
     * over glass and water behind it. {@code poses} is an identity stack moved by minus the camera position.
     */
    static void drawGlows(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, boolean last) {
        if (GLOWS.isEmpty()) return;
        Vec3 eye = camera.getPosition(), right = new Vec3(camera.getLeftVector()), up = new Vec3(camera.getUpVector());
        poses.translate(eye.x, eye.y, eye.z);
        VertexConsumer out = buffers.getBuffer(RenderType.dragonRays());
        for (Glow glow : GLOWS.values()) {
            float width = width(WIDTH, glow.distance()), core = width(CORE, glow.distance());
            Vec3 at = glow.head().subtract(eye);
            poses.pushPose();
            poses.translate(at.x, at.y, at.z);
            Matrix4f pose = poses.last().pose();
            ribbon(out, pose, glow.lift(), glow.tail(), glow.across().scale(width), 0.55f, 0.25f, 1f, .55f * SHARE);
            ribbon(out, pose, glow.lift(), glow.tail(), glow.across().scale(core), 0.85f, 0.75f, 1f, .9f * SHARE);
            flare(out, pose, glow.lift(), right.scale(width * FLARE), up.scale(width * FLARE));
            poses.popPose();
        }
        buffers.endBatch(RenderType.dragonRays());
        if (last) GLOWS.clear();
    }

    /** A half-width at {@code distance} blocks from the camera: {@code near} up close, growing with distance. */
    static float width(float near, double distance) { return near * (1 + GROWTH / WIDTH * (float) Math.max(0, distance)); }

    /** The streak's length for a half-width of {@code width}: as authored up close, and never stubbier than {@link #SLENDER} half-widths. */
    static float length(float width) { return Math.max(LENGTH, SLENDER * width); }

    /** The unit vector a streak flying along {@code d} widens along so it faces a camera {@code toCamera} away; any perpendicular when the flight points at the camera. */
    static Vec3 across(Vec3 d, Vec3 toCamera) {
        Vec3 across = d.cross(toCamera);
        if (across.lengthSqr() < 1e-8) across = d.cross(new Vec3(0, 1, 0));
        if (across.lengthSqr() < 1e-8) across = new Vec3(1, 0, 0);
        return across.normalize();
    }

    /** A glow facing the camera round {@code center}: bright in the middle, fading to nothing at a rim {@code right} wide and {@code up} tall. */
    private static void flare(VertexConsumer out, Matrix4f pose, Vec3 center, Vec3 right, Vec3 up) {
        Vec3 previous = center.add(right);
        for (int i = 1; i <= FLARE_SIDES; i++) {
            double turn = 2 * Math.PI * i / FLARE_SIDES;
            Vec3 rim = center.add(right.scale(Math.cos(turn))).add(up.scale(Math.sin(turn)));
            triangle(out, pose, center, .8f * SHARE, previous, 0, rim, 0, 0.85f, 0.75f, 1f);
            previous = rim;
        }
    }

    /** A strip from {@code head} back along {@code tail}, {@code half} to each side, fading from {@code a} at the head to nothing. */
    private static void ribbon(VertexConsumer out, Matrix4f pose, Vec3 head, Vec3 tail, Vec3 half, float r, float g, float b, float a) {
        Vec3 end = head.add(tail);
        triangle(out, pose, head.add(half), a, head.subtract(half), a, end.subtract(half), 0, r, g, b);
        triangle(out, pose, head.add(half), a, end.subtract(half), 0, end.add(half), 0, r, g, b);
    }

    /** One triangle emitted in both windings, since the render type culls back faces. */
    private static void triangle(VertexConsumer out, Matrix4f pose, Vec3 a, float alphaA, Vec3 b, float alphaB, Vec3 c, float alphaC, float red, float green, float blue) {
        vertex(out, pose, a, red, green, blue, alphaA); vertex(out, pose, b, red, green, blue, alphaB); vertex(out, pose, c, red, green, blue, alphaC);
        vertex(out, pose, a, red, green, blue, alphaA); vertex(out, pose, c, red, green, blue, alphaC); vertex(out, pose, b, red, green, blue, alphaB);
    }
    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 at, float r, float g, float b, float a) {
        out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(r, g, b, a).setLight(LightTexture.FULL_BRIGHT);
    }

    @SuppressWarnings("deprecation")
    @Override public ResourceLocation getTextureLocation(AetherShot shot) { return TextureAtlas.LOCATION_BLOCKS; }
}
