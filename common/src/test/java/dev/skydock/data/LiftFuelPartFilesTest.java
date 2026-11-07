package dev.skydock.data;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The lift and fuel parts ship every resource a block needs. */
class LiftFuelPartFilesTest {
    private static final Set<String> FACINGS = Set.of("facing=north", "facing=east", "facing=south", "facing=west");

    @Test void theEnvelopeShipsItsResources() throws IOException {
        PartFiles.assertPart("aether_envelope", Set.of(""), "axe", "envelopes", 2);
        assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/silk.png"), "silk texture");
        PartFiles.assertV2Palette("aether_envelope");
        assertEquals("skydock:block/palette_v2/silk",
                PartFiles.json("assets/skydock/models/block/aether_envelope.json").getAsJsonObject("textures").get("particle").getAsString());
    }

    @Test void theBunkerShipsItsResources() throws IOException {
        PartFiles.assertPart("fuel_bunker", FACINGS, "pickaxe", "fuel_bunkers", 60);
        PartFiles.assertPiece("fuel_bunker_needle");
        PartFiles.assertV2Palette("fuel_bunker");
        PartFiles.assertV2Palette("fuel_bunker_needle");
        for (String name : new String[] {"bunker_iron", "bunker_soot", "bunker_brass", "bunker_dial", "bunker_plate"})
            assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/" + name + ".png"), name + " texture");
    }

    @Test void anEnvelopeIsNotALiftCell() throws IOException {
        assertFalse(PartFiles.values("data/skydock/tags/block/lift_cells.json").contains("skydock:aether_envelope"), "an envelope must not merge with lift cells");
    }
}
