package dev.skydock.data;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static dev.skydock.data.PartFiles.*;
import static org.junit.jupiter.api.Assertions.*;

/** The deck fittings ship every resource they need. */
class DeckPartFilesTest {
    static final Set<String> FACINGS = Set.of("facing=north", "facing=east", "facing=south", "facing=west");

    @Test void aNameplateIsADecorationThatFacesItsWall() throws IOException {
        assertVariantBlock("nameplate", FACINGS, "pickaxe", 1, null);
        JsonObject variants = json("assets/skydock/blockstates/nameplate.json").getAsJsonObject("variants");
        List<String> facings = List.of("north", "east", "south", "west");
        for (int i = 0; i < 4; i++) {
            JsonObject v = variants.getAsJsonObject("facing=" + facings.get(i));
            assertEquals("skydock:block/nameplate", v.get("model").getAsString());
            assertEquals(90 * i, v.has("y") ? v.get("y").getAsInt() : 0, facings.get(i) + " turns the plate");
        }
        assertEquals("skydock:block/nameplate", json("assets/skydock/models/item/nameplate.json").get("parent").getAsString());
    }
    @Test void theNameplatesTexturesAllExist() throws IOException { assertTexturesExist("nameplate"); }
    @Test void aNameplateIsCraftedFromCopperAndASign() throws IOException {
        JsonObject recipe = json("data/skydock/recipe/nameplate.json");
        assertEquals("misc", recipe.get("category").getAsString());
        assertEquals("minecraft:copper_ingot", recipe.getAsJsonObject("key").getAsJsonObject("C").get("item").getAsString());
        assertEquals("minecraft:signs", recipe.getAsJsonObject("key").getAsJsonObject("S").get("tag").getAsString());
    }
    /** Two shaped recipes with one grid would shadow each other. */
    @Test void noTwoShapedRecipesShareAGrid() throws IOException {
        Map<String, String> grids = new HashMap<>();
        try (Stream<Path> files = Files.list(RESOURCES.resolve("data/skydock/recipe"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                JsonObject recipe = json("data/skydock/recipe/" + file.getFileName());
                if (!recipe.get("type").getAsString().equals("minecraft:crafting_shaped")) continue;
                String grid = recipe.get("pattern") + " " + recipe.get("key");
                String other = grids.put(grid, file.getFileName().toString());
                assertNull(other, file.getFileName() + " shares its grid with " + other);
            }
        }
    }

    /** Every texture a block model names, other than a reference, is a shipped PNG. */
    static void assertTexturesExist(String model) throws IOException {
        for (var e : json("assets/skydock/models/block/" + model + ".json").getAsJsonObject("textures").entrySet()) {
            String value = e.getValue().getAsString();
            if (value.startsWith("#")) continue;
            assertTrue(value.startsWith("skydock:block/"), model + " texture " + value);
            assertTrue(exists("assets/skydock/textures/" + value.substring("skydock:".length()) + ".png"), model + " texture " + value);
        }
    }
}
