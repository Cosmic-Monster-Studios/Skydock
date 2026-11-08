package dev.skydock.client;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** The render-layer map: every part that draws a glass or cutout face is listed, and every row names a shipped block. */
class ShipRenderLayersTest {
    /** Skydock parts whose models need the cutout layer; later parts append their ids. */
    static final List<String> CUTOUT_PARTS = List.of("instrument_panel", "speed_pennant", "speed_pennant_segment", "speed_pennant_tip");

    @Test void theRenderLayerMapCoversEveryCutoutPart() {
        for (String id : CUTOUT_PARTS) assertEquals(ShipRenderLayers.Layer.CUTOUT, ShipRenderLayers.table().get(id), id);
    }
    @Test void everyRowNamesAShippedBlock() {
        for (String id : ShipRenderLayers.table().keySet()) assertTrue(Files.exists(Path.of("src/main/resources/assets/skydock/blockstates/" + id + ".json")), id);
    }
}
