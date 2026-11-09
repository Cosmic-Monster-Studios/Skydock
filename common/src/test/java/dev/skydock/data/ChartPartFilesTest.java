package dev.skydock.data;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import static dev.skydock.data.PartFiles.*;
import static org.junit.jupiter.api.Assertions.*;

/** The chart table ships every resource it needs. */
class ChartPartFilesTest {
    static final Set<String> FACINGS = Set.of("facing=north", "facing=east", "facing=south", "facing=west");

    @Test void aChartTableIsAStructuralDeskThatFacesItsUser() throws IOException {
        assertVariantBlock("chart_table", FACINGS, "axe", 1, 30.0);
        JsonObject variants = json("assets/skydock/blockstates/chart_table.json").getAsJsonObject("variants");
        List<String> facings = List.of("north", "east", "south", "west");
        for (int i = 0; i < 4; i++) {
            JsonObject v = variants.getAsJsonObject("facing=" + facings.get(i));
            assertEquals("skydock:block/chart_table", v.get("model").getAsString());
            assertEquals(90 * i, v.has("y") ? v.get("y").getAsInt() : 0, facings.get(i) + " turns the table");
        }
        assertEquals("skydock:block/chart_table", json("assets/skydock/models/item/chart_table.json").get("parent").getAsString());
    }
    @Test void theChartTableIsDrawnInTheV2PaletteWithWoodParticles() throws IOException {
        assertV2Palette("chart_table");
        DeckPartFilesTest.assertTexturesExist("chart_table");
        assertEquals("skydock:block/palette_v2/wood", json("assets/skydock/models/block/chart_table.json").getAsJsonObject("textures").get("particle").getAsString());
    }
    @Test void aBrokenTableCarriesItsChartInTheDroppedItem() throws IOException {
        JsonObject entry = json("data/skydock/loot_table/blocks/chart_table.json").getAsJsonArray("pools").get(0).getAsJsonObject()
                .getAsJsonArray("entries").get(0).getAsJsonObject();
        JsonObject copy = entry.getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals("minecraft:copy_components", copy.get("function").getAsString());
        assertEquals("block_entity", copy.get("source").getAsString());
        assertTrue(copy.getAsJsonArray("include").asList().stream().anyMatch(e -> e.getAsString().equals("minecraft:custom_data")), "copies custom data");
    }
    @Test void aChartTableIsACartographyTableUnderACompassBetweenCopper() throws IOException {
        JsonObject recipe = json("data/skydock/recipe/chart_table.json");
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals("misc", recipe.get("category").getAsString());
        assertEquals(List.of(" M ", "CTC"), recipe.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals("minecraft:compass", key.getAsJsonObject("M").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", key.getAsJsonObject("C").get("item").getAsString());
        assertEquals("minecraft:cartography_table", key.getAsJsonObject("T").get("item").getAsString());
    }
}
