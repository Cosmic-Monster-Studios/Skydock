package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.part.BoardingRampBlock;
import dev.skydock.part.RampGeometry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Draws a deployed boarding ramp's treads stepping down the way it faces; a stowed ramp, and any ramp in the world, is the hatch alone. */
public final class BoardingRampRenderer implements ShipPartRenderer {
    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        if (context.ship() == null) return;
        int extension = context.state().getValue(BoardingRampBlock.EXTENSION);
        if (extension == 0) return;
        Direction facing = context.state().getValue(BoardingRampBlock.FACING);
        BlockState tread = SkydockBlocks.BOARDING_RAMP_TREAD.get().defaultBlockState();
        for (AABB box : RampGeometry.treads(facing, extension)) {
            poses.pushPose();
            poses.translate(box.minX, box.minY, box.minZ);
            // The tread is authored running north.
            ShipPartRenderers.faceNorthFrame(poses, facing);
            PieceBuffers.draw(context, tread, poses, buffers);
            poses.popPose();
        }
    }
    @Override public double reach(BlockState state) { return state.getValue(BoardingRampBlock.EXTENSION) > 0 ? RampGeometry.MAX : 0; }
}
