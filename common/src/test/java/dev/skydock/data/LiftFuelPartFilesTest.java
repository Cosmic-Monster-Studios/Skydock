package dev.skydock.data;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The lift and fuel parts ship every resource a block needs. */
class LiftFuelPartFilesTest {
    @Test void theEnvelopeShipsItsResources() throws IOException {
        PartFiles.assertPart("aether_envelope", Set.of(""), "axe", "envelopes", 2);
        assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/silk.png"), "silk texture");
        PartFiles.assertV2Palette("aether_envelope");
        assertEquals("skydock:block/palette_v2/silk",
                PartFiles.json("assets/skydock/models/block/aether_envelope.json").getAsJsonObject("textures").get("particle").getAsString());
    }

    @Test void anEnvelopeIsNotALiftCell() throws IOException {
        assertFalse(PartFiles.values("data/skydock/tags/block/lift_cells.json").contains("skydock:aether_envelope"), "an envelope must not merge with lift cells");
    }
}
