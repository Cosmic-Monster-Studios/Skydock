package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skydock.gun.AetherShot;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** An aether shot: a short violet streak trailing back along its flight, drawn at full brightness, with a paler core. */
public final class AetherShotRenderer extends EntityRenderer<AetherShot> {
    static final float LENGTH = .75f, WIDTH = .14f, CORE = .05f;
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
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Vec3 tail = d.scale(-LENGTH);
        for (Vec3 across : new Vec3[]{side, up}) {
            ribbon(out, pose, tail, across.scale(WIDTH), 0.55f, 0.25f, 1f, .55f);
            ribbon(out, pose, tail, across.scale(CORE), 0.85f, 0.75f, 1f, .9f);
        }
        poses.popPose();
        super.render(shot, yaw, partialTick, poses, buffers, light);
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
