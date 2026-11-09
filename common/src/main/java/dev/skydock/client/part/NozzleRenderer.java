package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.NozzlePlumes;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.engine.NozzleBlock;
import dev.skydock.ship.Ship;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A jet's glow, and an aether conduit's glass: drawn full-bright while the ship is POWERED and the cell is on one of its duct networks
 * ({@link NozzlePlumes#jets}), brighter with output. A client cannot tell which network burned, so every network is live while POWERED,
 * as the engines aboard glow ship-wide. In the world nothing burns, so neither ever glows there.
 */
public final class NozzleRenderer implements ShipPartRenderer {
    /** What the renderer draws: a jet's era glow, turned to its facing, or the aether conduit's glass sleeve. */
    private final boolean conduit;
    /** The frame's brightness, read by {@link #shade}; render thread only. */
    private float level;
    private final PieceQuads.Shade shade = (x, y, z) -> level;

    private NozzleRenderer(boolean conduit) { this.conduit = conduit; }
    /** The renderer for the three jets. */
    public static NozzleRenderer jets() { return new NozzleRenderer(false); }
    /** The renderer for the aether conduit. */
    public static NozzleRenderer conduit() { return new NozzleRenderer(true); }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        Ship ship = context.ship();
        if (ship == null || !context.powered()) return;
        NozzlePlumes.Jets jets = NozzlePlumes.jets(ship);
        BlockPos cell = context.cell();
        level = (float) brightness(context.output());
        if (conduit) {
            if (!jets.conduits().contains(cell)) return;
            PieceQuads.draw(SkydockBlocks.AETHER_CONDUIT_GLOW.get().defaultBlockState(), poses, buffers, EngineRenderer.FULL_BRIGHT, shade);
            return;
        }
        if (!jets.cells().contains(cell) || !(context.state().getBlock() instanceof NozzleBlock nozzle)) return;
        BlockState glow = NozzleBlock.glow(nozzle.era).defaultBlockState();
        poses.pushPose();
        faceFrame(poses, context.state().getValue(NozzleBlock.FACING));
        PieceQuads.draw(glow, poses, buffers, EngineRenderer.FULL_BRIGHT, shade);
        poses.popPose();
    }

    /** Unpowered, or off every live network, the cell draws nothing; the jets are cached per hull revision. */
    @Override public boolean idleAboard(Ship ship, BlockPos cell) {
        if (!ship.powered) return true;
        NozzlePlumes.Jets jets = NozzlePlumes.jets(ship);
        return !(conduit ? jets.conduits() : jets.cells()).contains(cell);
    }

    /** The glow's brightness at {@code output}: a quarter while idling POWERED, full at full output either way. */
    static double brightness(double output) { return .25 + .75 * Math.min(1, Math.abs(output)); }

    /**
     * Turns a north-authored piece to a jet's {@code facing} as its blockstate turns the model: horizontals as
     * {@link ShipPartRenderers#faceNorthFrame}; up ({@code x = 270}) and down ({@code x = 90}) about the cell centre.
     */
    static void faceFrame(PoseStack poses, Direction facing) {
        switch (facing) {
            case UP, DOWN -> {
                poses.translate(.5, .5, .5);
                poses.mulPose(Axis.XP.rotationDegrees(facing == Direction.UP ? 90 : -90));
                poses.translate(-.5, -.5, -.5);
            }
            default -> ShipPartRenderers.faceNorthFrame(poses, facing);
        }
    }
}
