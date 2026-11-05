package dev.skydock.client;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/** Where a hull block draws: its chunk layer, whether it bakes into the static mesh, and whether a part renderer animates it. */
public final class ShipRenderLayers {
    private ShipRenderLayers() {}

    public record Classified(RenderType layer, boolean inStaticMesh, boolean hasPartRenderer) {}

    public static Classified classify(BlockState state) {
        RenderType layer = ItemBlockRenderTypes.getChunkRenderType(state);
        return new Classified(layer, state.getRenderShape() == RenderShape.MODEL && layer != RenderType.translucent(), ShipPartRenderers.get(state) != null);
    }
}
