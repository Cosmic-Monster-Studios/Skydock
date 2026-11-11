package dev.skydock.race;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

/** Reads JSON under src/main/resources; the working directory is common/. */
class GateResourcesTest {
    static JsonObject json(String path) throws IOException { return JsonParser.parseString(Files.readString(Path.of("src/main/resources/" + path))).getAsJsonObject(); }
    static List<String> values(String tag) throws IOException { return json(tag).getAsJsonArray("values").asList().stream().map(JsonElement::getAsString).toList(); }
    static final List<String> GATES = List.of("skydock:start_gate", "skydock:ring_gate");

    @Test void gatesCannotFlyAboardShips() throws IOException { assertTrue(values("data/skydock/tags/block/forbidden.json").containsAll(GATES)); }

    @Test void gatesArePickaxeBlocksThatDropThemselves() throws IOException {
        assertTrue(values("data/minecraft/tags/block/mineable/pickaxe.json").containsAll(GATES));
        for (String id : List.of("start_gate", "ring_gate")) {
            JsonObject pool = json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools").get(0).getAsJsonObject();
            assertEquals("minecraft:survives_explosion", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString(), id);
            assertEquals("skydock:" + id, pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString(), id);
        }
    }

    @Test void gatesHaveRecipesModelsAndNames() throws IOException {
        JsonObject ring = json("data/skydock/recipe/ring_gate.json"), start = json("data/skydock/recipe/start_gate.json");
        assertEquals(Set.of("minecraft:copper_ingot", "minecraft:amethyst_shard", "minecraft:redstone"),
                ring.getAsJsonObject("key").asMap().values().stream().map(k -> k.getAsJsonObject().get("item").getAsString()).collect(Collectors.toSet()));
        assertEquals(List.of("skydock:ring_gate", "minecraft:lodestone", "#minecraft:signs"), start.getAsJsonArray("ingredients").asList().stream()
                .map(JsonElement::getAsJsonObject).map(i -> i.has("tag") ? "#" + i.get("tag").getAsString() : i.get("item").getAsString()).toList());
        assertEquals(List.of("skydock:ring_gate", 1, "skydock:start_gate", 1), List.of(ring.getAsJsonObject("result").get("id").getAsString(), ring.getAsJsonObject("result").get("count").getAsInt(),
                start.getAsJsonObject("result").get("id").getAsString(), start.getAsJsonObject("result").get("count").getAsInt()));
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        for (String id : List.of("start_gate", "ring_gate", "ring_gate_segment")) {
            assertTrue(Files.exists(Path.of("src/main/resources/assets/skydock/blockstates/" + id + ".json")), id);
            assertTrue(lang.has("block.skydock." + id), id);
        }
    }
}
