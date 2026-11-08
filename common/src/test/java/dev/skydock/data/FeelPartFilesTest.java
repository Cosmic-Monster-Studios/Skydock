package dev.skydock.data;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The flight-feel parts ship every resource a block needs. */
class FeelPartFilesTest {
    @Test void theConduitShipsItsResources() throws IOException {
        PartFiles.assertMultipartDecoration("brass_conduit", "pickaxe", 6);
        PartFiles.assertPiece("brass_conduit_glow");
        for (String model : new String[] {"brass_conduit_core", "brass_conduit_arm", "brass_conduit_inventory", "brass_conduit_glow"})
            PartFiles.assertV2Palette(model);
        assertEquals("skydock:block/brass_conduit_inventory", PartFiles.json("assets/skydock/models/item/brass_conduit.json").get("parent").getAsString());
        for (String name : new String[] {"conduit_brass", "conduit_glass", "conduit_glow"})
            assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/" + name + ".png"), name + " texture");
    }

    @Test void theSmokestackAndPennantShipTheirResources() throws IOException {
        PartFiles.assertVariantBlock("smokestack", Set.of("up=true", "up=false"), "pickaxe", 2, 20.0);
        PartFiles.assertVariantBlock("speed_pennant", Set.of("facing=north", "facing=east", "facing=south", "facing=west"), "axe", 2, null);
        PartFiles.assertPiece("speed_pennant_segment");
        PartFiles.assertPiece("speed_pennant_tip");
        for (String model : new String[] {"smokestack_segment", "smokestack_top", "speed_pennant", "speed_pennant_segment", "speed_pennant_tip"})
            PartFiles.assertV2Palette(model);
        assertEquals("skydock:block/smokestack_top", PartFiles.json("assets/skydock/models/item/smokestack.json").get("parent").getAsString());
        for (String name : new String[] {"stack_iron", "stack_mouth", "pennant_cloth"})
            assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/" + name + ".png"), name + " texture");
    }

    @Test void everyFaceOfTheGlowSleeveIsTinted() throws IOException {
        var elements = PartFiles.json("assets/skydock/models/block/brass_conduit_glow.json").getAsJsonArray("elements");
        assertFalse(elements.isEmpty(), "the glow has elements");
        for (var element : elements) for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
            JsonObject f = face.getValue().getAsJsonObject();
            assertTrue(f.has("tintindex") && f.get("tintindex").getAsInt() == 0, "glow face " + face.getKey() + " is tinted");
        }
    }
}
