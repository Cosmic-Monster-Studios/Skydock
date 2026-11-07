package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.ClientShipState;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Spins the stabiliser's gyro while the ship burns fuel and lets it coast to a stop without; it rests in the world. */
public final class StabiliserRenderer implements ShipPartRenderer {
    /** Spin speed in revolutions per second when fuelled, and the rate it changes in revolutions per second per second. */
    static final double GYRO = 2, COAST = 3;

    static double gyroTarget(boolean fuelled) { return fuelled ? GYRO : 0; }

    private final Map<UUID, Map<BlockPos, Spin>> spins = ClientShipState.map();

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        double angle = context.ship() == null ? 0
                : spins.computeIfAbsent(context.ship().id, k -> new HashMap<>()).computeIfAbsent(context.cell(), k -> new Spin()).advance(context.time(), gyroTarget(context.fuelled()), COAST);
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        poses.translate(.5, 0, .5); poses.mulPose(Axis.YP.rotationDegrees((float) angle)); poses.translate(-.5, 0, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(SkydockBlocks.STABILISER_GYRO.get().defaultBlockState(), poses, buffers, context.light(), OverlayTexture.NO_OVERLAY);
        poses.popPose();
    }
}
