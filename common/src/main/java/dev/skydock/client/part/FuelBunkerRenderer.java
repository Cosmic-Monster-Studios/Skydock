package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.GaugeCluster;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Turns the fuel bunker's gauge needle to the ship's fuel time against twenty minutes; it never reads the bunker's own fill. */
public final class FuelBunkerRenderer implements ShipPartRenderer {
    /** The gauge centre, in blocks on the bunker's north face, matching {@code assets-source/blockbench/parts-lift-fuel.mjs}. */
    static final double GAUGE_X = 8 / 16.0, GAUGE_Y = 9 / 16.0;

    /** Degrees the needle turns from straight up (half), clockwise as seen from in front: -135 empty, 135 at twenty minutes or more. */
    public static float needleDegrees(int endurance) { return InstrumentPanelRenderer.sweep(GaugeCluster.fuelFraction(endurance)); }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        int endurance = context.ship() == null ? 0 : context.ship().endurance;
        BlockState needle = SkydockBlocks.FUEL_BUNKER_NEEDLE.get().defaultBlockState();
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        // The needle piece is authored in place on the north face, pointing up from the gauge centre. In this north frame the viewer
        // stands at -Z looking +Z, so +X is on their left and a positive turn about +Z carries up toward -X, their right: clockwise.
        poses.translate(GAUGE_X, GAUGE_Y, 0); poses.mulPose(Axis.ZP.rotationDegrees(needleDegrees(endurance))); poses.translate(-GAUGE_X, -GAUGE_Y, 0);
        PieceBuffers.draw(context, needle, poses, buffers);
        poses.popPose();
    }
    @Override public int range() { return RANGE_TEXT; }
}
