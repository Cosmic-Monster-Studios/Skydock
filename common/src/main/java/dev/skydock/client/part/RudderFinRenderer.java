package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/** Swings the rudder fin's vane about its hinge with the ship's turn, over the static mount of its block model. */
public final class RudderFinRenderer implements ShipPartRenderer {
    /** Greatest swing in degrees, reached at {@code FULL_RATE} degrees of yaw per tick. */
    static final double MAX_DEFLECTION = 25, FULL_RATE = 1.8;

    /** Degrees the vane swings for a yaw rate in degrees per tick, proportional and capped; positive swings the trailing edge toward positive yaw. */
    static double deflection(double yawRateDegreesPerTick) {
        if (Double.isNaN(yawRateDegreesPerTick)) return 0;
        return Math.clamp(yawRateDegreesPerTick / FULL_RATE, -1, 1) * MAX_DEFLECTION;
    }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        double angle = context.ship() == null ? 0 : deflection(Mth.wrapDegrees(context.ship().pose.yaw() - context.ship().previousPose.yaw()));
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        // The hull is drawn turned by YP(-yaw), so a positive yaw sends the bow toward +x and the stern toward -x; the vane is authored
        // trailing toward +z, and YP(+a) carries +z toward +x, so +deflection puts the trailing edge on the side the bow turns to.
        poses.translate(.5, 0, .5); poses.mulPose(Axis.YP.rotationDegrees((float) angle)); poses.translate(-.5, 0, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(SkydockBlocks.RUDDER_FIN_VANE.get().defaultBlockState(), poses, buffers, context.light(), OverlayTexture.NO_OVERLAY);
        poses.popPose();
    }
}
