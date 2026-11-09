package dev.skydock.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.block.Era;
import dev.skydock.engine.EngineShape.Role;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every engine tile ships with its labPBR normal and specular maps, and only the lit tiles carry emission; every engine block ships
 * its states, models, drops, recipe, tags, mass and name.
 */
class EngineFilesTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path DIR = RESOURCES.resolve("assets/skydock/textures/block/engine");
    private static final List<String> PARTS = List.of("boiler_plating", "steam_cylinder", "steam_outlet", "turbine_casing",
            "turbine_rotor_housing", "exhaust_outlet", "aether_frame", "aether_resonator", "aether_outlet");
    private static final List<String> CONTROLLERS = List.of("steam_engine_controls", "turbine_engine_controls", "aether_engine_breech");
    private static final Set<String> CASINGS = Set.of("boiler_plating", "turbine_casing", "aether_frame");
    /** The shaped recipes: pattern rows, then each key letter's item. */
    private static final Map<String, List<String>> PATTERNS = Map.ofEntries(
            Map.entry("boiler_plating", List.of("III", "ICI", "III")),
            Map.entry("steam_cylinder", List.of("ICI", "PFP", "ICI")),
            Map.entry("steam_outlet", List.of("IBI", "B B", "IBI")),
            Map.entry("steam_engine_controls", List.of("IGI", "RFR", "ICI")),
            Map.entry("turbine_casing", List.of("III", "IKI", "III")),
            Map.entry("turbine_rotor_housing", List.of("GIG", "IBI", "GIG")),
            Map.entry("exhaust_outlet", List.of("IBI", "BXB", "IBI")),
            Map.entry("turbine_engine_controls", List.of(" R ", "DXD", " R ")),
            Map.entry("aether_frame", List.of("GAG", "A A", "GAG")),
            Map.entry("aether_resonator", List.of("GAG", "ACA", "GAG")),
            Map.entry("aether_outlet", List.of("GEG", "E E", "GEG")),
            Map.entry("aether_engine_breech", List.of("NCN", "EXE", "NCN")));
    private static final Map<String, Map<String, String>> KEYS = Map.ofEntries(
            Map.entry("boiler_plating", Map.of("I", "minecraft:iron_ingot", "C", "minecraft:copper_ingot")),
            Map.entry("steam_cylinder", Map.of("I", "minecraft:iron_ingot", "C", "minecraft:copper_ingot", "P", "minecraft:piston", "F", "minecraft:furnace")),
            Map.entry("steam_outlet", Map.of("I", "minecraft:iron_ingot", "B", "minecraft:iron_bars")),
            Map.entry("steam_engine_controls", Map.of("I", "minecraft:iron_ingot", "G", "minecraft:gold_ingot", "R", "minecraft:redstone",
                    "F", "minecraft:furnace", "C", "minecraft:copper_ingot")),
            Map.entry("turbine_casing", Map.of("I", "minecraft:iron_ingot", "K", "minecraft:blackstone")),
            Map.entry("turbine_rotor_housing", Map.of("G", "minecraft:gold_ingot", "I", "minecraft:iron_ingot", "B", "minecraft:blast_furnace")),
            Map.entry("exhaust_outlet", Map.of("I", "minecraft:iron_ingot", "B", "minecraft:iron_bars", "X", "minecraft:blast_furnace")),
            Map.entry("turbine_engine_controls", Map.of("R", "minecraft:blaze_rod", "D", "minecraft:diamond", "X", "minecraft:blast_furnace")),
            Map.entry("aether_frame", Map.of("G", "minecraft:gold_ingot", "A", "minecraft:amethyst_shard")),
            Map.entry("aether_resonator", Map.of("G", "minecraft:gold_ingot", "A", "minecraft:amethyst_shard", "C", "skydock:aether_crystal")),
            Map.entry("aether_outlet", Map.of("G", "minecraft:gold_ingot", "E", "minecraft:end_rod")),
            Map.entry("aether_engine_breech", Map.of("N", "minecraft:netherite_ingot", "C", "skydock:aether_crystal", "E", "minecraft:ender_pearl",
                    "X", "minecraft:blast_furnace")));
    private static final Set<String> EMISSIVE = Set.of("fire", "glow", "violet_crystal");
    private static final List<String> APPROVED = List.of(
            "aether_glass_dim", "blued_lip", "brass", "brass_band", "brass_plate", "brass_worn", "budding_aether",
            "builder_plate", "coal", "cream", "cream_plate", "fire", "gauge", "gauge_small", "glass", "glow",
            "gunmetal", "gunmetal_grille", "gunmetal_plate", "hazard", "iron", "iron_plate", "iron_rivets",
            "iron_tread", "lagging_cream", "sight_amber", "spruce_beam", "spruce_planks", "teal", "teal_chipped",
            "teal_plate", "telegraph_dial", "trunk_flange", "violet_crystal");

    private static Set<String> tiles() throws IOException {
        Set<String> names = new TreeSet<>();
        if (!Files.isDirectory(DIR)) return names;
        try (Stream<Path> files = Files.list(DIR)) {
            files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".png") && !n.endsWith("_n.png") && !n.endsWith("_s.png"))
                    .forEach(n -> names.add(n.substring(0, n.length() - 4)));
        }
        return names;
    }

    private static BufferedImage image(String file) throws IOException {
        Path path = DIR.resolve(file);
        assertTrue(Files.isRegularFile(path), file + " is missing");
        return ImageIO.read(path.toFile());
    }

    private static int frametime(String file) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(DIR.resolve(file))).getAsJsonObject();
        return json.getAsJsonObject("animation").get("frametime").getAsInt();
    }

    @Test void everyTileHasItsLabPbrMaps() throws IOException {
        Set<String> names = tiles();
        assertTrue(names.containsAll(APPROVED), "missing tiles: " + APPROVED.stream().filter(n -> !names.contains(n)).toList());
        for (String name : names) {
            BufferedImage albedo = image(name + ".png");
            assertEquals(16, albedo.getWidth(), name);
            assertEquals(0, albedo.getHeight() % 16, name);
            for (String suffix : List.of("_n", "_s")) {
                BufferedImage map = image(name + suffix + ".png");
                assertEquals(albedo.getWidth(), map.getWidth(), name + suffix);
                assertEquals(albedo.getHeight(), map.getHeight(), name + suffix);
            }
            if (Files.exists(DIR.resolve(name + ".png.mcmeta"))) {
                int frametime = frametime(name + ".png.mcmeta");
                assertEquals(frametime, frametime(name + "_n.png.mcmeta"), name + "_n");
                assertEquals(frametime, frametime(name + "_s.png.mcmeta"), name + "_s");
            }
        }
    }

    @Test void everySpecularAlphaIsEmissionOrNone() throws IOException {
        for (String name : tiles()) {
            BufferedImage specular = image(name + "_s.png");
            int min = 255, max = 0;
            for (int y = 0; y < specular.getHeight(); y++) {
                for (int x = 0; x < specular.getWidth(); x++) {
                    int alpha = specular.getRGB(x, y) >>> 24;
                    min = Math.min(min, alpha);
                    max = Math.max(max, alpha);
                }
            }
            if (EMISSIVE.contains(name)) {
                assertTrue(min >= 1 && max <= 254, name + " emission " + min + ".." + max + " must be within 1-254");
            } else {
                assertEquals(0, max, name + " has no emission, so its specular alpha is 0");
            }
        }
    }

    private static JsonObject json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(RESOURCES.resolve(path))).getAsJsonObject();
    }

    private static boolean exists(String path) { return Files.isRegularFile(RESOURCES.resolve(path)); }

    private static Set<String> values(String tag) throws IOException {
        Set<String> out = new HashSet<>();
        for (JsonElement v : json(tag).getAsJsonArray("values")) out.add(v.getAsString());
        return out;
    }

    @Test void everyEngineBlockShipsItsResources() throws IOException {
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        JsonObject mass = json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks");
        Set<String> pickaxe = values("data/minecraft/tags/block/mineable/pickaxe.json");
        Set<String> parts = new HashSet<>(), controllers = new HashSet<>(), bodies = new HashSet<>();
        for (String id : PARTS) parts.add("skydock:" + id);
        for (String id : CONTROLLERS) controllers.add("skydock:" + id);
        for (EngineDesign d : EngineDesign.ALL) bodies.add("skydock:" + d.id());
        assertEquals(parts, values("data/skydock/tags/block/engine_parts.json"), "engine_parts");
        assertEquals(controllers, values("data/skydock/tags/block/engine_controllers.json"), "engine_controllers");
        assertEquals(bodies, values("data/skydock/tags/block/engine_bodies.json"), "engine_bodies");

        for (String id : concat(PARTS, CONTROLLERS)) {
            assertTrue(exists("assets/skydock/blockstates/" + id + ".json"), id + " blockstate");
            assertTrue(exists("assets/skydock/models/block/" + id + ".json"), id + " block model");
            assertTrue(exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
            JsonArray pools = json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools");
            assertEquals(1, pools.size(), id + " pools");
            JsonObject pool = pools.get(0).getAsJsonObject();
            assertEquals("minecraft:survives_explosion", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString(), id);
            assertEquals(1, pool.getAsJsonArray("entries").size(), id + " entries");
            assertEquals("skydock:" + id, pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString(), id + " drops itself");
            assertEquals("skydock:" + id, json("data/skydock/recipe/" + id + ".json").getAsJsonObject("result").get("id").getAsString(), id + " recipe");
            assertTrue(pickaxe.contains("skydock:" + id), id + " pickaxe");
            assertTrue(lang.has("block.skydock." + id), id + " lang");
        }
        for (String id : PARTS) assertFalse(mass.has("skydock:" + id), id + " weighs the default 10 kg");
        for (String id : CONTROLLERS) assertEquals(50, mass.get("skydock:" + id).getAsDouble(), id + " mass");

        for (EngineDesign d : EngineDesign.ALL) {
            String id = d.id();
            assertFalse(exists("assets/skydock/models/item/" + id + ".json"), id + " has no item");
            assertFalse(exists("data/skydock/recipe/" + id + ".json"), id + " has no recipe");
            assertEquals(0, json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools").size(), id + " drops from code");
            assertTrue(pickaxe.contains("skydock:" + id), id + " pickaxe");
            assertTrue(lang.has("block.skydock." + id), id + " lang");
            assertEquals(d.mass() / d.cells(), mass.get("skydock:" + id).getAsDouble(), .01, id + " mass per cell");
        }
        assertEquals("Large Aether Drive", lang.get("block.skydock.aether_engine_large").getAsString());
        assertEquals("Aether Drive", lang.get("block.skydock.engine_aether").getAsString(), "the old drive keeps its name");
    }

    @Test void everyRoleOfEveryEraHasItsPart() throws IOException {
        Set<String> parts = values("data/skydock/tags/block/engine_parts.json"), controllers = values("data/skydock/tags/block/engine_controllers.json");
        Set<String> seen = new HashSet<>();
        for (Era era : Era.values()) for (Role role : Role.values()) {
            String id = EnginePartBlock.idOf(era, role);
            assertTrue(seen.add(id), id + " serves one era and role");
            assertTrue((role == Role.CONTROLLER ? controllers : parts).contains("skydock:" + id), era + " " + role + " -> " + id);
        }
        assertEquals(List.of("boiler_plating", "steam_cylinder", "steam_outlet", "steam_engine_controls"),
                List.of(Role.values()).stream().map(r -> EnginePartBlock.idOf(Era.STEAM, r)).toList());
        assertEquals(List.of("turbine_casing", "turbine_rotor_housing", "exhaust_outlet", "turbine_engine_controls"),
                List.of(Role.values()).stream().map(r -> EnginePartBlock.idOf(Era.TURBINE, r)).toList());
        assertEquals(List.of("aether_frame", "aether_resonator", "aether_outlet", "aether_engine_breech"),
                List.of(Role.values()).stream().map(r -> EnginePartBlock.idOf(Era.AETHER, r)).toList());
    }

    @Test void everyPieceHasAName() throws IOException {
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        for (JsonElement e : json("skydock/engines/index.json").getAsJsonArray("engines")) {
            String id = e.getAsJsonObject().get("id").getAsString();
            for (JsonElement p : e.getAsJsonObject().getAsJsonArray("pieces"))
                assertTrue(lang.has("block.skydock." + id + "_" + p.getAsString()), id + "_" + p.getAsString() + " lang");
        }
    }

    @Test void casingRecipesMake8AndTheRestMake1() throws IOException {
        for (String id : concat(PARTS, CONTROLLERS)) {
            JsonObject recipe = json("data/skydock/recipe/" + id + ".json");
            assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString(), id);
            assertEquals("misc", recipe.get("category").getAsString(), id);
            assertEquals(CASINGS.contains(id) ? 8 : 1, recipe.getAsJsonObject("result").get("count").getAsInt(), id + " count");
            List<String> pattern = recipe.getAsJsonArray("pattern").asList().stream().map(JsonElement::getAsString).toList();
            assertEquals(PATTERNS.get(id), pattern, id + " pattern");
            JsonObject key = recipe.getAsJsonObject("key");
            assertEquals(KEYS.get(id).keySet(), key.keySet(), id + " key letters");
            KEYS.get(id).forEach((letter, item) -> assertEquals(item, key.getAsJsonObject(letter).get("item").getAsString(), id + " " + letter));
            assertEquals(id.startsWith("turbine_") || id.equals("exhaust_outlet"), recipe.has("neoforge:conditions"), id + " load condition");
        }
    }

    /** Turbine parts, the turbine controller and the Oil Tank are crafted only in a pack with fuel oil; nothing else is gated. */
    @Test void turbineRecipesNeedFuelOil() throws IOException {
        Set<String> gated = Set.of("turbine_casing", "turbine_rotor_housing", "exhaust_outlet", "turbine_engine_controls", "oil_tank");
        for (String id : concat(concat(PARTS, CONTROLLERS), List.of("oil_tank"))) {
            JsonObject recipe = json("data/skydock/recipe/" + id + ".json");
            if (!gated.contains(id)) { assertFalse(recipe.has("neoforge:conditions"), id); continue; }
            JsonArray conditions = recipe.getAsJsonArray("neoforge:conditions");
            assertEquals(1, conditions.size(), id);
            assertEquals("skydock:fuel_oil_available", conditions.get(0).getAsJsonObject().get("type").getAsString(), id);
        }
        for (Role role : Role.values()) assertTrue(gated.contains(EnginePartBlock.idOf(Era.TURBINE, role)), role + " of the turbine era");
    }

    @Test void theOilTankShipsItsResources() throws IOException {
        String id = "oil_tank";
        assertTrue(exists("assets/skydock/blockstates/" + id + ".json"), "blockstate");
        assertTrue(exists("assets/skydock/models/block/" + id + ".json"), "block model");
        assertTrue(exists("assets/skydock/models/item/" + id + ".json"), "item model");
        JsonObject pool = json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools").get(0).getAsJsonObject();
        assertEquals("minecraft:survives_explosion", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString());
        assertEquals("skydock:" + id, pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString(), "drops itself, not its oil");
        JsonObject recipe = json("data/skydock/recipe/" + id + ".json");
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals("misc", recipe.get("category").getAsString());
        assertEquals(List.of("IGI", "B B", "IGI"), recipe.getAsJsonArray("pattern").asList().stream().map(JsonElement::getAsString).toList());
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals(Set.of("I", "G", "B"), key.keySet());
        assertEquals("minecraft:iron_ingot", key.getAsJsonObject("I").get("item").getAsString());
        assertEquals("minecraft:glass", key.getAsJsonObject("G").get("item").getAsString());
        assertEquals("minecraft:bucket", key.getAsJsonObject("B").get("item").getAsString());
        assertEquals("skydock:" + id, recipe.getAsJsonObject("result").get("id").getAsString());
        assertEquals(1, recipe.getAsJsonObject("result").get("count").getAsInt());
        assertEquals(Set.of("skydock:oil_tank"), values("data/skydock/tags/block/oil_tanks.json"));
        assertTrue(values("data/minecraft/tags/block/mineable/pickaxe.json").contains("skydock:" + id), "pickaxe");
        assertEquals(600, json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks").get("skydock:" + id).getAsDouble(), "mass");
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        assertEquals("Oil Tank", lang.get("block.skydock.oil_tank").getAsString());
        assertEquals("Burns fuel oil (from other mods)", lang.get("tooltip.skydock.engine_burns_fuel_oil").getAsString());
        assertEquals("No fuel oil in this pack", lang.get("gui.skydock.engine_no_fuel_oil").getAsString());
    }

    /** The aether crystal, its cluster, budding aether and the Crystal Rack ship their states, models, drops, recipe, tags, mass and names. */
    @Test void theCrystalsShipTheirResources() throws IOException {
        // The cluster: six facings by three stages, turned as amethyst clusters are from the stage models that grow upward.
        JsonObject variants = json("assets/skydock/blockstates/aether_crystal_cluster.json").getAsJsonObject("variants");
        assertEquals(18, variants.size(), "facing x stage");
        Map<String, int[]> turns = Map.of("up", new int[] {0, 0}, "down", new int[] {180, 0}, "north", new int[] {90, 0},
                "east", new int[] {90, 90}, "south", new int[] {90, 180}, "west", new int[] {90, 270});
        for (Map.Entry<String, int[]> facing : turns.entrySet()) for (int stage = 0; stage < 3; stage++) {
            String key = "facing=" + facing.getKey() + ",stage=" + stage;
            JsonObject v = variants.getAsJsonObject(key);
            assertTrue(v != null, key);
            assertEquals("skydock:block/aether_crystal_cluster_" + stage, v.get("model").getAsString(), key);
            assertTrue(exists("assets/skydock/models/block/aether_crystal_cluster_" + stage + ".json"), key + " model");
            assertEquals(facing.getValue()[0], v.has("x") ? v.get("x").getAsInt() : 0, key + " x");
            assertEquals(facing.getValue()[1], v.has("y") ? v.get("y").getAsInt() : 0, key + " y");
        }
        assertFalse(exists("assets/skydock/models/item/aether_crystal_cluster.json"), "the cluster has no item");

        // Its drops: a large cluster only, 2-4 with Fortune to a cluster tool, else 1.
        JsonArray clusterPools = json("data/skydock/loot_table/blocks/aether_crystal_cluster.json").getAsJsonArray("pools");
        assertEquals(1, clusterPools.size());
        String loot = clusterPools.toString();
        assertTrue(loot.contains("\"stage\":\"2\""), "stage 2 only");
        assertTrue(loot.contains("#minecraft:cluster_max_harvestables"), "cluster tools");
        assertTrue(loot.contains("minecraft:apply_bonus") && loot.contains("minecraft:ore_drops") && loot.contains("minecraft:fortune"), "Fortune");
        assertTrue(loot.contains("\"min\":2.0") || loot.contains("\"min\":2"), "at least 2");
        assertTrue(loot.contains("\"max\":4.0") || loot.contains("\"max\":4"), "at most 4");
        assertTrue(loot.contains("skydock:aether_crystal"));

        // Budding aether: nothing, Silk Touch included; forbidden aboard.
        assertEquals(0, json("data/skydock/loot_table/blocks/budding_aether.json").getAsJsonArray("pools").size(), "budding aether drops nothing");
        assertTrue(values("data/skydock/tags/block/forbidden.json").contains("skydock:budding_aether"), "assembly refuses budding aether");
        assertFalse(exists("data/skydock/recipe/budding_aether.json"), "budding aether is never crafted");

        // The crystal item.
        JsonObject itemModel = json("assets/skydock/models/item/aether_crystal.json");
        assertEquals("minecraft:item/generated", itemModel.get("parent").getAsString());
        assertEquals("skydock:item/aether_crystal", itemModel.getAsJsonObject("textures").get("layer0").getAsString());
        BufferedImage icon = ImageIO.read(RESOURCES.resolve("assets/skydock/textures/item/aether_crystal.png").toFile());
        assertEquals(16, icon.getWidth());
        assertEquals(16, icon.getHeight());
        assertEquals("4504acdc2140880398d0a9f1542b2e3813e203c73e21f3e8f7f1bcfb01713437",
                java.util.HexFormat.of().formatHex(sha256(RESOURCES.resolve("assets/skydock/textures/item/aether_crystal.png"))), "the approved sprite, byte for byte");

        // The Crystal Rack.
        String id = "crystal_rack";
        assertTrue(exists("assets/skydock/blockstates/" + id + ".json"), "blockstate");
        assertTrue(exists("assets/skydock/models/item/" + id + ".json"), "item model");
        JsonObject pool = json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools").get(0).getAsJsonObject();
        assertEquals("skydock:" + id, pool.getAsJsonArray("entries").get(0).getAsJsonObject().get("name").getAsString(), "drops itself");
        JsonObject recipe = json("data/skydock/recipe/" + id + ".json");
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals(List.of("GBG", "B B", "GBG"), recipe.getAsJsonArray("pattern").asList().stream().map(JsonElement::getAsString).toList());
        assertEquals("minecraft:gold_ingot", recipe.getAsJsonObject("key").getAsJsonObject("G").get("item").getAsString());
        assertEquals("minecraft:iron_bars", recipe.getAsJsonObject("key").getAsJsonObject("B").get("item").getAsString());
        assertEquals("skydock:" + id, recipe.getAsJsonObject("result").get("id").getAsString());
        assertEquals(1, recipe.getAsJsonObject("result").get("count").getAsInt());
        assertFalse(recipe.has("neoforge:conditions"), "not gated");
        assertEquals(Set.of("skydock:crystal_rack"), values("data/skydock/tags/block/crystal_racks.json"));
        assertEquals(80, json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks").get("skydock:" + id).getAsDouble(), "mass");

        Set<String> pickaxe = values("data/minecraft/tags/block/mineable/pickaxe.json");
        for (String block : List.of("crystal_rack", "aether_crystal_cluster", "budding_aether")) assertTrue(pickaxe.contains("skydock:" + block), block + " pickaxe");

        // World generation: the aether outcrop's configured and placed features.
        assertEquals("skydock:aether_outcrop", json("data/skydock/worldgen/configured_feature/aether_outcrop.json").get("type").getAsString());
        JsonObject placed = json("data/skydock/worldgen/placed_feature/aether_outcrop.json");
        assertEquals("skydock:aether_outcrop", placed.get("feature").getAsString());
        List<String> placement = placed.getAsJsonArray("placement").asList().stream().map(e -> e.getAsJsonObject().get("type").getAsString()).toList();
        assertEquals(List.of("minecraft:rarity_filter", "minecraft:in_square", "minecraft:heightmap", "minecraft:biome"), placement);
        assertEquals(64, placed.getAsJsonArray("placement").get(0).getAsJsonObject().get("chance").getAsInt());
        assertEquals("WORLD_SURFACE_WG", placed.getAsJsonArray("placement").get(2).getAsJsonObject().get("heightmap").getAsString());
        JsonObject modifier = json("data/skydock/neoforge/biome_modifier/aether_outcrop.json");
        assertEquals("neoforge:add_features", modifier.get("type").getAsString());
        assertEquals("#minecraft:is_overworld", modifier.get("biomes").getAsString());
        assertEquals("skydock:aether_outcrop", modifier.get("features").getAsString());
        assertEquals("underground_decoration", modifier.get("step").getAsString());

        JsonObject lang = json("assets/skydock/lang/en_us.json");
        assertEquals("Aether Crystal", lang.get("item.skydock.aether_crystal").getAsString());
        assertEquals("Aether Crystal Cluster", lang.get("block.skydock.aether_crystal_cluster").getAsString());
        assertEquals("Budding Aether", lang.get("block.skydock.budding_aether").getAsString());
        assertEquals("Crystal Rack", lang.get("block.skydock.crystal_rack").getAsString());
        assertEquals("Aether crystal growth (1 in N per random tick)", lang.get("gamerule.skydockAetherGrowth").getAsString());
        assertTrue(lang.has("gamerule.skydockAetherGrowth.description"));
        assertTrue(lang.has("gui.skydock.crystal_rack_crystals"));
        assertTrue(lang.has("gui.skydock.crystal_rack_hint"));
    }

    /** The shipped oils: every table entry is an optional member of the tag, at the values the design sets. */
    @Test void theShippedFuelOilsMatchTheirTag() throws IOException {
        Map<String, Double> expected = Map.of("modern_industrialization:diesel", 50.0, "modern_industrialization:light_fuel", 38.0,
                "modern_industrialization:heavy_fuel", 30.0, "modern_industrialization:crude_oil", 15.0, "createaddition:bioethanol", 30.0);
        JsonObject fluids = json("data/skydock/skydock_fuel_oils/default.json").getAsJsonObject("fluids");
        assertEquals(expected.keySet(), fluids.keySet());
        expected.forEach((fluid, ticks) -> assertEquals(ticks, fluids.get(fluid).getAsDouble(), fluid));
        Set<String> tagged = new HashSet<>();
        for (JsonElement v : json("data/skydock/tags/fluid/fuel_oil.json").getAsJsonArray("values")) {
            JsonObject entry = v.getAsJsonObject();
            assertFalse(entry.get("required").getAsBoolean(), entry + " is optional");
            tagged.add(entry.get("id").getAsString());
        }
        assertEquals(expected.keySet(), tagged);
    }

    private static byte[] sha256(Path file) throws IOException {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> concat(List<String> a, List<String> b) {
        return java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }
}
