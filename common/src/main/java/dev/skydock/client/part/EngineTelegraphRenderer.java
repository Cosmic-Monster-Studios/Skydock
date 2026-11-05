package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.GaugeCluster;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.ship.Telegraph;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Draws the engine telegraph's pointer and lever at the ship's telegraph step, over the static cabinet and dial of its block model. */
public final class EngineTelegraphRenderer implements ShipPartRenderer {
    /** Pivots in blocks, matching {@code assets-source/blockbench/parts-helm.mjs}: the pointer turns on the dial face, the lever on its pin. */
    static final double POINTER_X = .5, POINTER_Y = 11 / 16.0, LEVER_Y = 9.5 / 16, LEVER_Z = 11.5 / 16;

    /** Degrees the pointer turns from straight up, clockwise as the operator sees it: the centre of the step's sector on the HUD dial. */
    public static float dialAngle(int step) { return (float) (-90 + 180 * GaugeCluster.needle(Telegraph.power(step), step == Telegraph.FLANK)); }
    /** Degrees the lever tilts away from the operator: upright at STOP, back for ASTERN, 15 per step ahead. */
    public static float leverAngle(int step) { return step == Telegraph.ASTERN ? -30 : 15 * step; }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        var blocks = Minecraft.getInstance().getBlockRenderer();
        BlockState lever = SkydockBlocks.ENGINE_TELEGRAPH_LEVER.get().defaultBlockState(), pointer = SkydockBlocks.ENGINE_TELEGRAPH_POINTER.get().defaultBlockState();
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        poses.pushPose();
        poses.translate(0, LEVER_Y, LEVER_Z); poses.mulPose(Axis.XP.rotationDegrees(leverAngle(context.telegraph()))); poses.translate(0, -LEVER_Y, -LEVER_Z);
        blocks.renderSingleBlock(lever, poses, buffers, context.light(), OverlayTexture.NO_OVERLAY);
        poses.popPose();
        poses.translate(POINTER_X, POINTER_Y, 0); poses.mulPose(Axis.ZP.rotationDegrees(dialAngle(context.telegraph()))); poses.translate(-POINTER_X, -POINTER_Y, 0);
        blocks.renderSingleBlock(pointer, poses, buffers, context.light(), OverlayTexture.NO_OVERLAY);
        poses.popPose();
    }
    @Override public int range() { return RANGE_TEXT; }
}
