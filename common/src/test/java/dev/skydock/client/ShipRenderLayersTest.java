package dev.skydock.client;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** The render-layer map: every part that draws a glass or cutout face is listed, and every row names a shipped block. */
class ShipRenderLayersTest {
    /** Skydock parts whose models need the cutout layer; later parts append their ids. */
    static final List<String> CUTOUT_PARTS = List.of("instrument_panel", "speed_pennant",
            "steam_engine_small", "steam_engine_medium", "turbine_engine_medium", "turbine_engine_large", "aether_engine_large",
            "steam_engine_controls", "turbine_engine_controls", "aether_engine_breech", "aether_crystal_cluster",
            "brass_porthole", "canopy_glass", "canopy_glass_slab", "canopy_glass_stairs",
            "searchlight", "searchlight_lens", "running_light", "rope_net", "rope_ladder");

    @Test void theRenderLayerMapCoversEveryCutoutPart() {
        for (String id : CUTOUT_PARTS) assertEquals(ShipRenderLayers.Layer.CUTOUT, ShipRenderLayers.table().get(id), id);
    }
    /** The glow pieces are opaque, so they stay solid. */
    @Test void runningLightGlowsAreSolid() {
        for (String id : java.util.List.of("running_light_glow", "running_light_glow_red", "running_light_glow_green")) assertNull(ShipRenderLayers.table().get(id), id);
    }
    @Test void everyRowNamesAShippedBlock() {
        for (String id : ShipRenderLayers.table().keySet()) assertTrue(Files.exists(Path.of("src/main/resources/assets/skydock/blockstates/" + id + ".json")), id);
    }
}
