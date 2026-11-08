package dev.skydock.engine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.block.Era;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every body cell and facing, and every controller state, has a model that exists. */
class BodyStatesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/skydock");
    private static final List<String> FACINGS = List.of("north", "east", "south", "west");
    /** Slices are authored facing south; the controller's own model faces north. */
    private static final Map<String, Integer> SLICE_Y = Map.of("south", 0, "west", 90, "north", 180, "east", 270);
    private static final Map<String, Integer> OWN_Y = Map.of("north", 0, "east", 90, "south", 180, "west", 270);
    private static final Map<Era, String> CONTROLLERS = Map.of(Era.STEAM, "steam_engine_controls", Era.TURBINE, "turbine_engine_controls", Era.AETHER, "aether_engine_breech");

    private static JsonObject variants(String block) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve("blockstates/" + block + ".json"))).getAsJsonObject().getAsJsonObject("variants");
    }

    private static void modelExists(String model) {
        assertTrue(model.startsWith("skydock:block/"), model);
        assertTrue(Files.isRegularFile(ASSETS.resolve("models/block/" + model.substring("skydock:block/".length()) + ".json")), model + " is missing");
    }

    private static int y(JsonObject variant) {
        return variant.has("y") ? variant.get("y").getAsInt() : 0;
    }

    @Test void everyCellAndFacingHasAModel() throws IOException {
        for (EngineDesign d : EngineDesign.ALL) {
            JsonObject variants = variants(d.id());
            assertEquals(d.cells() * 4, variants.size(), d.id());
            for (int n = 0; n < d.cells(); n++) for (String facing : FACINGS) {
                JsonObject v = variants.getAsJsonObject("cell=" + n + ",facing=" + facing);
                assertTrue(v != null, d.id() + " cell " + n + " " + facing);
                assertEquals("skydock:block/" + d.id() + "/cell_" + n, v.get("model").getAsString());
                assertEquals(SLICE_Y.get(facing), y(v), d.id() + " " + facing);
                modelExists(v.get("model").getAsString());
            }
        }
    }

    @Test void controllersHaveAFormedModelPerDesign() throws IOException {
        for (Era era : Era.values()) {
            String block = CONTROLLERS.get(era);
            JsonObject variants = variants(block);
            assertEquals(4 * 3 * 2, variants.size(), block);
            for (String facing : FACINGS) for (int formed = 0; formed <= 2; formed++) for (boolean lit : new boolean[] {false, true}) {
                JsonObject v = variants.getAsJsonObject("facing=" + facing + ",formed=" + formed + ",lit=" + lit);
                assertTrue(v != null, block + " " + facing + " " + formed + " " + lit);
                EngineDesign design = EngineDesign.forController(era, formed);
                if (design == null) {
                    assertEquals("skydock:block/" + block, v.get("model").getAsString());
                    assertEquals(OWN_Y.get(facing), y(v), block + " " + facing);
                } else {
                    assertEquals("skydock:block/" + design.id() + "/cell_" + EngineShape.of(design).controller().index(), v.get("model").getAsString());
                    assertEquals(SLICE_Y.get(facing), y(v), block + " " + facing);
                }
                modelExists(v.get("model").getAsString());
            }
        }
    }

    @Test void everyPieceInTheIndexHasAStateAndAModel() throws IOException {
        JsonObject index = JsonParser.parseString(Files.readString(Path.of("src/main/resources/skydock/engines/index.json"))).getAsJsonObject();
        assertEquals(EngineDesign.ALL.size(), index.getAsJsonArray("engines").size());
        for (var e : index.getAsJsonArray("engines")) {
            String id = e.getAsJsonObject().get("id").getAsString();
            assertTrue(EngineDesign.byId(id).isPresent(), id);
            for (var p : e.getAsJsonObject().getAsJsonArray("pieces")) {
                String piece = id + "_" + p.getAsString();
                modelExists(variants(piece).getAsJsonObject("").get("model").getAsString());
            }
        }
    }
}
