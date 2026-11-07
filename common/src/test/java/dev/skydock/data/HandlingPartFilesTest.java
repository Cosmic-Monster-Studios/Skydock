package dev.skydock.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The rudder fin and stabiliser ship every resource a block needs, and their moving pieces ship only a model and a name. */
class HandlingPartFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final List<String> PARTS = List.of("rudder_fin", "stabiliser");
    private static final List<String> PIECES = List.of("rudder_fin_vane", "stabiliser_gyro");

    private static JsonObject json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(RESOURCES.resolve(path))).getAsJsonObject();
    }
    private static boolean exists(String path) { return Files.exists(RESOURCES.resolve(path)); }
    private static Set<String> values(String path) throws IOException {
        Set<String> out = new java.util.HashSet<>();
        for (var v : json(path).getAsJsonArray("values")) out.add(v.getAsString());
        return out;
    }

    @Test void eachPartShipsItsResources() throws IOException {
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        JsonObject mass = json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks");
        Map<String, Integer> recipeCount = Map.of("rudder_fin", 2, "stabiliser", 1);
        Map<String, String> tags = Map.of("rudder_fin", "rudders", "stabiliser", "stabilisers");
        Map<String, Integer> masses = Map.of("rudder_fin", 15, "stabiliser", 40);
        for (String id : PARTS) {
            assertEquals(Set.of("facing=north", "facing=east", "facing=south", "facing=west"),
                    json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants").keySet(), id + " variants");
            assertTrue(exists("assets/skydock/models/block/" + id + ".json"), id + " block model");
            assertTrue(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
            JsonArray pools = json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools");
            assertEquals(1, pools.size(), id + " pools");
            JsonObject pool = pools.get(0).getAsJsonObject();
            assertEquals("minecraft:survives_explosion", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString());
            assertEquals(1, pool.getAsJsonArray("entries").size());
            JsonObject entry = pool.getAsJsonArray("entries").get(0).getAsJsonObject();
            assertEquals("minecraft:item", entry.get("type").getAsString());
            assertEquals("skydock:" + id, entry.get("name").getAsString());
            JsonObject result = json("data/skydock/recipe/" + id + ".json").getAsJsonObject("result");
            assertEquals("skydock:" + id, result.get("id").getAsString());
            assertEquals(recipeCount.get(id).intValue(), result.get("count").getAsInt(), id + " recipe count");
            boolean axe = id.equals("rudder_fin");
            assertEquals(axe, values("data/minecraft/tags/block/mineable/axe.json").contains("skydock:" + id), id + " in axe");
            assertEquals(!axe, values("data/minecraft/tags/block/mineable/pickaxe.json").contains("skydock:" + id), id + " in pickaxe");
            assertEquals(Set.of("skydock:" + id), values("data/skydock/tags/block/" + tags.get(id) + ".json"), id + " tag");
            assertEquals(masses.get(id).intValue(), mass.get("skydock:" + id).getAsInt(), id + " mass");
            assertTrue(lang.has("block.skydock." + id), id + " lang");
        }
    }

    @Test void piecesHaveAModelAndNameButNoLootOrRecipe() throws IOException {
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        for (String id : PIECES) {
            assertEquals(Set.of(""), json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants").keySet(), id + " variants");
            assertTrue(exists("assets/skydock/models/block/" + id + ".json"), id + " block model");
            assertTrue(lang.has("block.skydock." + id), id + " lang");
            assertFalse(exists("data/skydock/loot_table/blocks/" + id + ".json"), id + " loot");
            assertFalse(exists("data/skydock/recipe/" + id + ".json"), id + " recipe");
            assertFalse(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
        }
    }

    @Test void modelsUseTheV2Palette() throws IOException {
        for (String id : List.of("rudder_fin", "rudder_fin_vane", "stabiliser", "stabiliser_gyro")) {
            JsonObject textures = json("assets/skydock/models/block/" + id + ".json").getAsJsonObject("textures");
            for (var e : textures.entrySet()) {
                String value = e.getValue().getAsString();
                assertTrue(value.startsWith("#") || value.startsWith("skydock:block/palette_v2/"), id + " texture " + e.getKey() + " = " + value);
            }
        }
    }
}
