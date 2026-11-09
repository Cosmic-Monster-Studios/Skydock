package dev.skydock.client;

import dev.architectury.registry.client.rendering.RenderTypeRegistry;
import dev.skydock.Skydock;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import java.util.IdentityHashMap;
import java.util.Map;

/** Where a hull block draws: its chunk layer, whether it bakes into the static mesh, and whether a part renderer animates it. */
public final class ShipRenderLayers {
    private ShipRenderLayers() {}

    /** The chunk layers a Skydock block can ask for. */
    public enum Layer { SOLID, CUTOUT, CUTOUT_MIPPED, TRANSLUCENT }

    /** The layer of each Skydock block that is not drawn solid, by block id; later parts add their rows here. */
    static final Map<String, Layer> TABLE = Map.ofEntries(Map.entry("instrument_panel", Layer.CUTOUT), Map.entry("speed_pennant", Layer.CUTOUT),
            Map.entry("steam_engine_small", Layer.CUTOUT), Map.entry("steam_engine_medium", Layer.CUTOUT),
            Map.entry("turbine_engine_medium", Layer.CUTOUT), Map.entry("turbine_engine_large", Layer.CUTOUT),
            Map.entry("aether_engine_large", Layer.CUTOUT), Map.entry("steam_engine_controls", Layer.CUTOUT),
            Map.entry("turbine_engine_controls", Layer.CUTOUT), Map.entry("aether_engine_breech", Layer.CUTOUT),
            Map.entry("aether_crystal_cluster", Layer.CUTOUT), Map.entry("brass_porthole", Layer.CUTOUT),
            Map.entry("canopy_glass", Layer.CUTOUT), Map.entry("canopy_glass_slab", Layer.CUTOUT), Map.entry("canopy_glass_stairs", Layer.CUTOUT),
            Map.entry("searchlight", Layer.CUTOUT), Map.entry("searchlight_lens", Layer.CUTOUT),
            Map.entry("running_light", Layer.CUTOUT), Map.entry("rope_net", Layer.CUTOUT), Map.entry("rope_ladder", Layer.CUTOUT));
    private static final Map<Block, Layer> LAYERS = new IdentityHashMap<>();

    public record Classified(RenderType layer, boolean inStaticMesh, boolean hasPartRenderer) {}

    public static Map<String, Layer> table() { return TABLE; }
    /** Resolved per call: a render type is only valid once the client is up, so it is never held in a static field. */
    static RenderType renderType(Layer layer) {
        return switch (layer) {
            case SOLID -> RenderType.solid();
            case CUTOUT -> RenderType.cutout();
            case CUTOUT_MIPPED -> RenderType.cutoutMipped();
            case TRANSLUCENT -> RenderType.translucent();
        };
    }
    /** Registers each row's block with the world's chunk renderer and remembers it for the hull mesher; ids that name no block are skipped. */
    public static void install() {
        LAYERS.clear();
        TABLE.forEach((id, layer) -> BuiltInRegistries.BLOCK.getOptional(Skydock.id(id)).ifPresent(block -> {
            LAYERS.put(block, layer);
            RenderTypeRegistry.register(renderType(layer), block);
        }));
    }
    public static Classified classify(BlockState state) {
        Layer mapped = LAYERS.get(state.getBlock());
        RenderType layer = mapped != null ? renderType(mapped) : ItemBlockRenderTypes.getChunkRenderType(state);
        return new Classified(layer, state.getRenderShape() == RenderShape.MODEL && layer != RenderType.translucent(), ShipPartRenderers.get(state) != null);
    }
}
