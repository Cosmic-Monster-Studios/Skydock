package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.PartBlockEntity;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.ClientPartEvents;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.network.PartNetwork;
import dev.skydock.part.ShipsBell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * Draws the ship's bell under the static bracket of its block model, swinging for {@link ShipsBell#SWING_TICKS} after it rings: aboard
 * from the ship's part event, in the world from the block event its block entity remembers. It rocks toward and away from the side it
 * faces, about the yoke pin.
 */
public final class ShipsBellRenderer implements ShipPartRenderer {
    /** The yoke pin in blocks, matching {@code assets-source/blockbench/parts-deck.mjs}. */
    static final double PIVOT_X = .5, PIVOT_Y = 14 / 16.0, PIVOT_Z = .5;

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        double angle = ShipsBell.swing(context.time() - started(context));
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        if (angle != 0) {
            poses.translate(PIVOT_X, PIVOT_Y, PIVOT_Z); poses.mulPose(Axis.XP.rotationDegrees((float) angle)); poses.translate(-PIVOT_X, -PIVOT_Y, -PIVOT_Z);
        }
        PieceBuffers.draw(context, SkydockBlocks.SHIPS_BELL_SWING.get().defaultBlockState(), poses, buffers);
        poses.popPose();
    }
    /** When the bell last rang, in client game ticks; {@link Long#MIN_VALUE} when it has not. */
    private static long started(PartContext context) {
        if (context.ship() != null) return ClientPartEvents.started(context.ship().id, context.cell(), PartNetwork.BELL);
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(context.cell()) instanceof PartBlockEntity be && be.eventId == PartNetwork.BELL ? be.eventTime : Long.MIN_VALUE;
    }
    @Override public int range() { return RANGE_MOVING; }
}
