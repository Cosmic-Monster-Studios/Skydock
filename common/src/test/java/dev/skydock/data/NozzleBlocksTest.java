package dev.skydock.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.skydock.block.Era;
import dev.skydock.engine.DuctBlock;
import dev.skydock.engine.NozzleBlock;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The ducts, the jets and their glows ship every resource they need; the jets and the ducts' arms turn with their hull. */
class NozzleBlocksTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final List<String> DUCTS = List.of("steam_pipe", "exhaust_trunk", "aether_conduit");
    private static final List<String> JETS = List.of("steam_jet", "exhaust_jet", "aether_jet");
    private static final Map<String, Double> MASSES = Map.of("steam_pipe", 20.0, "exhaust_trunk", 30.0, "aether_conduit", 15.0,
            "steam_jet", 60.0, "exhaust_jet", 80.0, "aether_jet", 60.0);
    private static final Map<String, String> NAMES = Map.of("steam_pipe", "Steam Pipe", "exhaust_trunk", "Exhaust Trunk",
            "aether_conduit", "Aether Conduit", "steam_jet", "Steam Jet", "exhaust_jet", "Exhaust Jet", "aether_jet", "Aether Jet",
            "steam_jet_glow", "Steam Jet Glow", "exhaust_jet_glow", "Exhaust Jet Glow", "aether_jet_glow", "Aether Jet Glow",
            "aether_conduit_glow", "Aether Conduit Glow");
    /** The {x, y} turn of a north-authored model to face each side, as the blockstates give it. */
    private static final Map<String, int[]> TURNS = new LinkedHashMap<>();
    static {
        TURNS.put("north", new int[]{0, 0});
        TURNS.put("east", new int[]{0, 90});
        TURNS.put("south", new int[]{0, 180});
        TURNS.put("west", new int[]{0, 270});
        TURNS.put("up", new int[]{270, 0});
        TURNS.put("down", new int[]{90, 0});
    }

    private static int turn(JsonObject apply, String axis) { return apply.has(axis) ? apply.get(axis).getAsInt() : 0; }

    private static void assertName(String id) throws IOException {
        assertEquals(NAMES.get(id), PartFiles.json("assets/skydock/lang/en_us.json").get("block.skydock." + id).getAsString(), id + " name");
    }

    @Test void theDuctsShipTheirResources() throws IOException {
        for (String id : DUCTS) {
            JsonArray multipart = PartFiles.json("assets/skydock/blockstates/" + id + ".json").getAsJsonArray("multipart");
            assertNotNull(multipart, id + " is multipart");
            assertEquals(7, multipart.size(), id + " entries");
            JsonObject core = multipart.get(0).getAsJsonObject();
            assertFalse(core.has("when"), id + " core is unconditional");
            assertEquals("skydock:block/" + id + "_core", core.getAsJsonObject("apply").get("model").getAsString());
            Map<String, JsonObject> arms = new HashMap<>();
            for (int i = 1; i < 7; i++) {
                JsonObject entry = multipart.get(i).getAsJsonObject();
                JsonObject when = entry.getAsJsonObject("when");
                assertEquals(1, when.size(), id + " arm condition " + when);
                String side = when.keySet().iterator().next();
                assertEquals("true", when.get(side).getAsString(), id + " " + side);
                assertNull(arms.put(side, entry.getAsJsonObject("apply")), id + " has one " + side + " arm");
            }
            assertEquals(TURNS.keySet(), arms.keySet(), id + " arms");
            for (var turn : TURNS.entrySet()) {
                JsonObject apply = arms.get(turn.getKey());
                assertEquals("skydock:block/" + id + "_side", apply.get("model").getAsString(), id + " " + turn.getKey());
                assertEquals(turn.getValue()[0], turn(apply, "x"), id + " " + turn.getKey() + " x");
                assertEquals(turn.getValue()[1], turn(apply, "y"), id + " " + turn.getKey() + " y");
                assertTrue(apply.has("uvlock") && apply.get("uvlock").getAsBoolean(), id + " " + turn.getKey() + " uvlock");
            }
            for (String model : List.of(id + "_core", id + "_side"))
                assertTrue(PartFiles.exists("assets/skydock/models/block/" + model + ".json"), model);
            assertTrue(PartFiles.exists("assets/skydock/models/item/" + id + ".json"), id + " item model");
            PartFiles.assertDrops(id, "pickaxe", 6);
            assertEquals(MASSES.get(id), PartFiles.json("data/skydock/skydock_mass/default.json").getAsJsonObject("blocks").get("skydock:" + id).getAsDouble(), id + " mass");
            assertName(id);
        }
        assertEquals(Set.of("skydock:steam_pipe", "skydock:exhaust_trunk", "skydock:aether_conduit"), PartFiles.values("data/skydock/tags/block/ducts.json"));
    }

    @Test void theNozzlesShipTheirResources() throws IOException {
        Set<String> facings = new java.util.HashSet<>();
        for (String side : TURNS.keySet()) facings.add("facing=" + side);
        for (String id : JETS) {
            PartFiles.assertVariantBlock(id, facings, "pickaxe", 1, MASSES.get(id));
            JsonObject variants = PartFiles.json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants");
            for (var turn : TURNS.entrySet()) {
                JsonObject variant = variants.getAsJsonObject("facing=" + turn.getKey());
                assertEquals("skydock:block/" + id, variant.get("model").getAsString(), id + " " + turn.getKey());
                assertEquals(turn.getValue()[0], turn(variant, "x"), id + " " + turn.getKey() + " x");
                assertEquals(turn.getValue()[1], turn(variant, "y"), id + " " + turn.getKey() + " y");
            }
            assertName(id);
            PartFiles.assertPiece(id + "_glow");
            assertName(id + "_glow");
        }
        PartFiles.assertPiece("aether_conduit_glow");
        assertName("aether_conduit_glow");
        assertEquals(Set.of("skydock:steam_jet", "skydock:exhaust_jet", "skydock:aether_jet"), PartFiles.values("data/skydock/tags/block/nozzles.json"));
    }

    @Test void turbineDuctsAndJetsNeedFuelOil() throws IOException {
        for (String id : List.of("steam_pipe", "aether_conduit", "steam_jet", "aether_jet"))
            assertFalse(PartFiles.json("data/skydock/recipe/" + id + ".json").has("neoforge:conditions"), id + " needs nothing");
        for (String id : List.of("exhaust_trunk", "exhaust_jet")) {
            JsonArray conditions = PartFiles.json("data/skydock/recipe/" + id + ".json").getAsJsonArray("neoforge:conditions");
            assertNotNull(conditions, id + " conditions");
            assertEquals(1, conditions.size(), id);
            assertEquals("skydock:fuel_oil_available", conditions.get(0).getAsJsonObject().get("type").getAsString(), id);
        }
    }

    private record Recipe(String id, int count, List<String> pattern, Map<String, String> keys) {}

    @Test void recipes() throws IOException {
        List<Recipe> recipes = List.of(
                new Recipe("steam_pipe", 6, List.of("III", "WCW", "III"),
                        Map.of("I", "minecraft:iron_ingot", "W", "minecraft:white_wool", "C", "minecraft:copper_ingot")),
                new Recipe("exhaust_trunk", 6, List.of("III", "B B", "III"), Map.of("I", "minecraft:iron_ingot", "B", "minecraft:iron_bars")),
                new Recipe("aether_conduit", 6, List.of("CGC", "GAG", "CGC"),
                        Map.of("C", "minecraft:copper_ingot", "G", "minecraft:glass_pane", "A", "skydock:aether_crystal")),
                new Recipe("steam_jet", 1, List.of(" I ", "IPI", "I I"), Map.of("I", "minecraft:iron_ingot", "P", "skydock:steam_pipe")),
                new Recipe("exhaust_jet", 1, List.of(" I ", "ITI", "I I"), Map.of("I", "minecraft:iron_ingot", "T", "skydock:exhaust_trunk")),
                new Recipe("aether_jet", 1, List.of(" C ", "CAC", "CXC"),
                        Map.of("C", "minecraft:copper_ingot", "A", "skydock:aether_conduit", "X", "skydock:aether_crystal")));
        for (Recipe r : recipes) {
            JsonObject json = PartFiles.json("data/skydock/recipe/" + r.id + ".json");
            assertEquals("minecraft:crafting_shaped", json.get("type").getAsString(), r.id);
            assertEquals("misc", json.get("category").getAsString(), r.id);
            List<String> pattern = new java.util.ArrayList<>();
            for (var row : json.getAsJsonArray("pattern")) pattern.add(row.getAsString());
            assertEquals(r.pattern, pattern, r.id + " pattern");
            Map<String, String> keys = new HashMap<>();
            for (var key : json.getAsJsonObject("key").entrySet()) keys.put(key.getKey(), key.getValue().getAsJsonObject().get("item").getAsString());
            assertEquals(r.keys, keys, r.id + " keys");
            assertEquals("skydock:" + r.id, json.getAsJsonObject("result").get("id").getAsString(), r.id);
            assertEquals(r.count, json.getAsJsonObject("result").get("count").getAsInt(), r.id + " count");
        }
    }

    @Test void jetsPassThrustByEra() {
        assertEquals(2.0, NozzleBlock.capacity(Era.STEAM));
        assertEquals(3.0, NozzleBlock.capacity(Era.TURBINE));
        assertEquals(4.0, NozzleBlock.capacity(Era.AETHER));
    }

    /** Assembly, launch, redock and dock checks turn hull states: a jet turns with its hull, and a duct's arms with it, up and down staying. */
    @Test void rotateTurnsJetsAndArms() {
        assertEquals(Direction.EAST, NozzleBlock.turned(Direction.NORTH, Rotation.CLOCKWISE_90));
        assertEquals(Direction.WEST, NozzleBlock.turned(Direction.NORTH, Rotation.COUNTERCLOCKWISE_90));
        assertEquals(Direction.NORTH, NozzleBlock.turned(Direction.SOUTH, Rotation.CLOCKWISE_180));
        for (Rotation r : Rotation.values()) {
            assertEquals(Direction.UP, NozzleBlock.turned(Direction.UP, r));
            assertEquals(Direction.DOWN, NozzleBlock.turned(Direction.DOWN, r));
        }
        assertEquals(Direction.WEST, NozzleBlock.mirrored(Direction.EAST, Mirror.FRONT_BACK));
        assertEquals(Direction.SOUTH, NozzleBlock.mirrored(Direction.NORTH, Mirror.LEFT_RIGHT));
        assertEquals(Direction.UP, NozzleBlock.mirrored(Direction.UP, Mirror.FRONT_BACK));

        // Arms in order N, E, S, W, UP, DOWN.
        boolean[] northUp = {true, false, false, false, true, false};
        assertArrayEquals(new boolean[]{false, true, false, false, true, false}, DuctBlock.turned(northUp, Rotation.CLOCKWISE_90));
        assertArrayEquals(new boolean[]{false, false, true, false, true, false}, DuctBlock.turned(northUp, Rotation.CLOCKWISE_180));
        assertArrayEquals(new boolean[]{false, false, false, true, true, false}, DuctBlock.turned(northUp, Rotation.COUNTERCLOCKWISE_90));
        boolean[] eastDown = {false, true, false, false, false, true};
        assertArrayEquals(new boolean[]{false, false, false, true, false, true}, DuctBlock.mirrored(eastDown, Mirror.FRONT_BACK));
        assertArrayEquals(eastDown, DuctBlock.mirrored(eastDown, Mirror.LEFT_RIGHT));
    }
}
