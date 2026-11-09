package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.PartContext;
import dev.skydock.client.SearchlightBeams;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.part.LightColor;
import dev.skydock.part.RunningLightBlock;
import dev.skydock.part.RunningLights;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A running light's glow: while it is dark at the light (night, or sky light of 7 or less there) and in the on part of the shared
 * blink, the glow piece in the light's colour is drawn full-bright over the dome, turned to the light's facing, and a halo is offered
 * to {@link SearchlightBeams}. Otherwise the block model's unlit lens shows and, aboard, the light spends no draw slot.
 */
public final class RunningLightRenderer implements ShipPartRenderer {
    /** The dome centre in the up-facing model, in blocks: the middle of the dome's y 5-7 px. */
    private static final float DOME_X = .5f, DOME_Y = .375f, DOME_Z = .5f;

    @Override public int range() { return RANGE_LIGHT; }

    @Override public boolean idleAboard(Ship ship, BlockPos cell) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return true;
        long time = level.getGameTime();
        // The blink is the cheap test, so a light in its off half-second never asks the level for light.
        return !RunningLights.lit(time) || idle(time, ShipPartRenderers.skyLight(ship, cell), ShipPartRenderers.night(level, 0));
    }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        if (idle(context.gameTime(), ShipPartRenderers.skyLight(context), context.night())) return;
        BlockState state = context.state();
        Direction facing = state.getValue(RunningLightBlock.FACING);
        LightColor colour = state.getValue(RunningLightBlock.COLOR);
        poses.pushPose();
        poses.translate(.5, .5, .5);
        poses.mulPose(facing.getRotation());   // the up-facing model onto the facing, the axis the blockstate's x/y rotations give
        poses.translate(-.5, -.5, -.5);
        PieceQuads.draw(glow(colour).defaultBlockState(), poses, buffers, EngineRenderer.FULL_BRIGHT);
        Vector3f dome = context.ship() == null ? null : poses.last().pose().transformPosition(new Vector3f(DOME_X, DOME_Y, DOME_Z));
        poses.popPose();
        // Aboard, poses is relative to the camera and carries the hull's interpolated pose. A world light starts from its block, since
        // a second pass (a shader's shadow pass) may hand it another pose.
        Vec3 at = dome == null ? domeCentre(context.cell(), facing)
                : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().add(dome.x, dome.y, dome.z);
        SearchlightBeams.offerHalo(context.ship(), context.cell(), at, rgb(colour));
    }

    /** Whether a light draws nothing: off in the blink, or not dark at it. */
    static boolean idle(long gameTime, int skyLight, float night) {
        return !(RunningLights.lit(gameTime) && RunningLights.dark(skyLight, night));
    }
    /** A world light's dome centre: two pixels back from the cell centre, toward the face it hangs on. */
    static Vec3 domeCentre(BlockPos pos, Direction facing) {
        Vector3f offset = facing.getRotation().transform(new Vector3f(DOME_X - .5f, DOME_Y - .5f, DOME_Z - .5f));
        return Vec3.atCenterOf(pos).add(offset.x, offset.y, offset.z);
    }
    /** The halo's colour. */
    static int rgb(LightColor colour) {
        return switch (colour) { case RED -> 0xFF5A46; case GREEN -> 0x4FE08A; case WHITE -> 0xFFF2D8; };
    }
    private static net.minecraft.world.level.block.Block glow(LightColor colour) {
        return switch (colour) {
            case RED -> SkydockBlocks.RUNNING_LIGHT_GLOW_RED.get();
            case GREEN -> SkydockBlocks.RUNNING_LIGHT_GLOW_GREEN.get();
            case WHITE -> SkydockBlocks.RUNNING_LIGHT_GLOW.get();
        };
    }
}
