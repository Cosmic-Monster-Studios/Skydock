package dev.skydock.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The four old engines still place, load, drop and show, but nothing crafts, sells in crates or lists them any more. */
class OldEnginesRetiredTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Set<String> OLD = Set.of("engine", "engine_reinforced", "engine_turbine", "engine_aether");
    private static final Set<String> OLD_IDS = Set.of("skydock:engine", "skydock:engine_reinforced", "skydock:engine_turbine", "skydock:engine_aether");

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static JsonElement json(Path file) {
        try { return JsonParser.parseString(Files.readString(file)); }
        catch (IOException e) { throw new AssertionError(file + " unreadable", e); }
    }

    private static List<Path> files(String dir) throws IOException {
        try (Stream<Path> walk = Files.walk(RESOURCES.resolve(dir))) { return walk.filter(p -> p.toString().endsWith(".json")).sorted().toList(); }
    }

    /** Every {@code "name"} of an item entry anywhere in a loot table, however deeply nested (alternatives, groups). */
    private static void itemNames(JsonElement element, List<String> out) {
        if (element.isJsonArray()) for (JsonElement e : element.getAsJsonArray()) itemNames(e, out);
        else if (element.isJsonObject()) {
            JsonObject o = element.getAsJsonObject();
            if (o.has("type") && "minecraft:item".equals(o.get("type").getAsString()) && o.has("name")) out.add(o.get("name").getAsString());
            for (var e : o.entrySet()) itemNames(e.getValue(), out);
        }
    }

    @Test void noRecipeMakesAnOldEngine() throws IOException {
        List<Path> recipes = files("data/skydock/recipe");
        assertFalse(recipes.isEmpty());
        for (Path recipe : recipes) {
            JsonObject result = json(recipe).getAsJsonObject().getAsJsonObject("result");
            if (result == null) continue;
            String id = result.has("id") ? result.get("id").getAsString() : result.get("item").getAsString();
            assertFalse(OLD_IDS.contains(id), recipe + " makes " + id);
        }
        for (String id : OLD) assertFalse(Files.exists(RESOURCES.resolve("data/skydock/recipe/" + id + ".json")), id + " recipe");
    }

    @Test void noCrateGivesAnOldEngine() throws IOException {
        List<Path> crates = files("data/skydock/loot_table/crate");
        assertEquals(5, crates.size(), "tin, copper, brass, gold and aether");
        for (Path crate : crates) {
            List<String> names = new ArrayList<>();
            itemNames(json(crate), names);
            assertFalse(names.isEmpty(), crate + " gives something");
            for (String name : names) assertFalse(OLD_IDS.contains(name), crate + " gives " + name);
        }
    }

    @Test void theCargoShopSellsNoOldEngine() {
        JsonArray entries = json(RESOURCES.resolve("data/skydock/cargo/shop.json")).getAsJsonObject().getAsJsonArray("entries");
        for (JsonElement e : entries) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("item")) assertFalse(OLD_IDS.contains(o.get("item").getAsString()), "the shop sells " + o);
        }
    }

    /** The built-ins and every shipped pattern file fly on multiblock engines: none names an old engine block. */
    @Test void noShippedPatternHoldsAnOldEngine() throws IOException {
        java.util.regex.Pattern old = java.util.regex.Pattern.compile("skydock:engine(_reinforced|_turbine|_aether)?(?![a-z_])");
        List<Path> patterns = files("data/skydock/skydock_patterns");
        assertEquals(4, patterns.size(), "the three freighters and the Cruiser freighter's steam twin");
        for (Path pattern : patterns) assertFalse(old.matcher(Files.readString(pattern)).find(), pattern + " holds an old engine");
        String builtIns = Files.readString(Path.of("src/main/java/dev/skydock/data/ShipPatterns.java"));
        assertFalse(java.util.regex.Pattern.compile("SkydockBlocks\\.ENGINE(_REINFORCED|_TURBINE|_AETHER)?\\b").matcher(builtIns).find(),
                "the built-in palette names an old engine block");
    }

    @Test void recipeViewersHideThem() {
        JsonObject tag = json(RESOURCES.resolve("data/c/tags/item/hidden_from_recipe_viewers.json")).getAsJsonObject();
        assertFalse(tag.get("replace").getAsBoolean(), "added to, never replacing, other mods' hidden items");
        Set<String> values = new HashSet<>();
        for (JsonElement v : tag.getAsJsonArray("values")) values.add(v.getAsString());
        assertEquals(OLD_IDS, values);
    }

    @Test void theTabSkipsExactlyTheRetiredIds() {
        assertEquals(OLD, SkydockBlocks.RETIRED);
        for (String id : OLD) assertFalse(SkydockBlocks.inTab(id), id + " left the tab");
        for (String id : List.of("steam_engine_controls", "boiler_plating", "helm", "fuel_bunker")) assertTrue(SkydockBlocks.inTab(id), id + " stays in the tab");
        Set<String> registered = new HashSet<>();
        for (var item : SkydockBlocks.ALL_ITEMS) registered.add(item.getId().getPath());
        assertTrue(registered.containsAll(OLD), "the old engines keep their items, so /give and old inventories still work");
    }

    @Test void oldEnginesStillHaveBlocksLootAndModels() {
        JsonObject lang = json(RESOURCES.resolve("assets/skydock/lang/en_us.json")).getAsJsonObject();
        for (String id : OLD) {
            assertTrue(Files.exists(RESOURCES.resolve("assets/skydock/blockstates/" + id + ".json")), id + " blockstate");
            assertTrue(Files.exists(RESOURCES.resolve("assets/skydock/models/block/" + id + ".json")), id + " block model");
            assertTrue(Files.exists(RESOURCES.resolve("assets/skydock/models/item/" + id + ".json")), id + " item model");
            assertTrue(Files.exists(RESOURCES.resolve("data/skydock/loot_table/blocks/" + id + ".json")), id + " loot table");
            assertTrue(lang.has("block.skydock." + id), id + " name");
        }
        JsonArray engines = json(RESOURCES.resolve("data/skydock/tags/block/engines.json")).getAsJsonObject().getAsJsonArray("values");
        Set<String> tagged = new HashSet<>();
        for (JsonElement v : engines) tagged.add(v.getAsString());
        assertEquals(OLD_IDS, tagged, "#skydock:engines still finds the old engines aboard, and the dock's old-engine hint keys on it");
        assertEquals("Old-style engine: still works, no longer crafted", lang.get("gui.skydock.dock_old_engine").getAsString());
    }
}
