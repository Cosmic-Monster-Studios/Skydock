package dev.skydock.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** Shared checks that a part or a moving piece ships every resource it needs; paths are relative to {@code common/}. */
final class PartFiles {
    private PartFiles() {}
    static final Path RESOURCES = Path.of("src/main/resources");

    static JsonObject json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(RESOURCES.resolve(path))).getAsJsonObject();
    }
    static boolean exists(String path) { return Files.exists(RESOURCES.resolve(path)); }
    static Set<String> values(String path) throws IOException {
        Set<String> out = new HashSet<>();
        for (var v : json(path).getAsJsonArray("values")) out.add(v.getAsString());
        return out;
    }

    /** A block with blockstate variants, models, a self-drop loot table, a recipe, a mining tool, one tag, a mass and a name. */
    static void assertPart(String id, Set<String> variants, String tool, String tag, double mass) throws IOException {
        assertPart(id, variants, tool, tag, mass, 1);
    }
    /** As above, for a recipe that makes {@code count} of the part. */
    static void assertPart(String id, Set<String> variants, String tool, String tag, double mass, int count) throws IOException {
        assertEquals(variants, json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants").keySet(), id + " variants");
        assertTrue(exists("assets/skydock/models/block/" + id + ".json"), id + " block model");
        assertTrue(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
        assertDrops(id, tool, count);
        assertEquals(Set.of("skydock:" + id), values("data/skydock/tags/block/" + tag + ".json"), id + " tag");
        assertEquals(mass, json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks").get("skydock:" + id).getAsDouble(), id + " mass");
        assertTrue(json("assets/skydock/lang/en_us.json").has("block.skydock." + id), id + " lang");
    }

    /**
     * A block whose blockstate lists variants and names its own models, with no single {@code <id>} block model: every model a variant
     * names exists, and the block has an item model, a self-drop, a recipe making {@code count}, a mining tool and a name. A {@code mass}
     * of null means a decoration, which is in the decorations tag and has no mass entry; otherwise it has that mass entry and is not one.
     */
    static void assertVariantBlock(String id, Set<String> variants, String tool, int count, Double mass) throws IOException {
        JsonObject states = json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants");
        assertEquals(variants, states.keySet(), id + " variants");
        for (var variant : states.entrySet()) {
            String model = variant.getValue().getAsJsonObject().get("model").getAsString();
            assertTrue(model.startsWith("skydock:block/"), id + " model " + model);
            assertTrue(exists("assets/skydock/models/" + model.substring("skydock:".length()) + ".json"), id + " model " + model);
        }
        assertTrue(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
        assertDrops(id, tool, count);
        assertTrue(json("assets/skydock/lang/en_us.json").has("block.skydock." + id), id + " lang");
        JsonObject masses = json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks");
        boolean decoration = values("data/skydock/tags/block/decorations.json").contains("skydock:" + id);
        if (mass == null) {
            assertTrue(decoration, id + " in decorations");
            assertFalse(masses.has("skydock:" + id), id + " has no mass entry");
        } else {
            assertFalse(decoration, id + " is structural");
            assertEquals(mass, masses.get("skydock:" + id).getAsDouble(), id + " mass");
        }
    }

    /**
     * A decoration with a Java-owned multipart blockstate: every model the blockstate names exists, and the block has an item model,
     * a self-drop, a recipe making {@code count}, a mining tool, a place in the decorations tag, a name and no mass entry.
     */
    static void assertMultipartDecoration(String id, String tool, int count) throws IOException {
        JsonArray multipart = json("assets/skydock/blockstates/" + id + ".json").getAsJsonArray("multipart");
        assertNotNull(multipart, id + " multipart blockstate");
        for (var part : multipart) {
            String model = part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString();
            assertTrue(model.startsWith("skydock:block/"), id + " model " + model);
            assertTrue(exists("assets/skydock/models/" + model.substring("skydock:".length()) + ".json"), id + " model " + model);
        }
        assertTrue(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
        assertDrops(id, tool, count);
        assertTrue(values("data/skydock/tags/block/decorations.json").contains("skydock:" + id), id + " in decorations");
        assertFalse(json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks").has("skydock:" + id), id + " has no mass entry");
        assertTrue(json("assets/skydock/lang/en_us.json").has("block.skydock." + id), id + " lang");
    }

    /**
     * A plain world block with one blockstate variant on its own block model: an item model, a self-drop, a recipe making {@code count},
     * a mining tool and a name, with no mass entry and no place in the decorations tag.
     */
    static void assertWorldBlock(String id, String tool, int count) throws IOException {
        JsonObject states = json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants");
        assertEquals(Set.of(""), states.keySet(), id + " variants");
        assertEquals("skydock:block/" + id, states.getAsJsonObject("").get("model").getAsString(), id + " model");
        assertTrue(exists("assets/skydock/models/block/" + id + ".json"), id + " block model");
        assertTrue(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
        assertDrops(id, tool, count);
        assertFalse(json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks").has("skydock:" + id), id + " has no mass entry");
        assertFalse(values("data/skydock/tags/block/decorations.json").contains("skydock:" + id), id + " is not a decoration");
        assertTrue(json("assets/skydock/lang/en_us.json").has("block.skydock." + id), id + " lang");
    }

    /** A self-drop that survives explosions, a recipe making {@code count}, and the one mining tool. */
    private static void assertDrops(String id, String tool, int count) throws IOException {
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
        assertEquals(count, result.get("count").getAsInt(), id + " recipe count");
        String other = tool.equals("axe") ? "pickaxe" : "axe";
        assertTrue(values("data/minecraft/tags/block/mineable/" + tool + ".json").contains("skydock:" + id), id + " in " + tool);
        assertFalse(values("data/minecraft/tags/block/mineable/" + other + ".json").contains("skydock:" + id), id + " in " + other);
    }

    /** A moving piece: one blockstate variant, a block model and a name, and no loot table, recipe or item model. */
    static void assertPiece(String id) throws IOException {
        assertEquals(Set.of(""), json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants").keySet(), id + " variants");
        assertTrue(exists("assets/skydock/models/block/" + id + ".json"), id + " block model");
        assertTrue(json("assets/skydock/lang/en_us.json").has("block.skydock." + id), id + " lang");
        assertFalse(exists("data/skydock/loot_table/blocks/" + id + ".json"), id + " loot");
        assertFalse(exists("data/skydock/recipe/" + id + ".json"), id + " recipe");
        assertFalse(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
    }

    /** Every texture of the block model is a parent reference or lives in the v2 palette. */
    static void assertV2Palette(String id) throws IOException {
        JsonObject textures = json("assets/skydock/models/block/" + id + ".json").getAsJsonObject("textures");
        for (var e : textures.entrySet()) {
            String value = e.getValue().getAsString();
            assertTrue(value.startsWith("#") || value.startsWith("skydock:block/palette_v2/"), id + " texture " + e.getKey() + " = " + value);
        }
    }
}
