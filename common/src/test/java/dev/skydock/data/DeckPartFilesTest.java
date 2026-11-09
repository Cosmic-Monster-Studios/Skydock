package dev.skydock.data;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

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
    @Test void aShipsBellIsADecorationThatFacesItsRinger() throws IOException {
        assertVariantBlock("ships_bell", FACINGS, "pickaxe", 1, null);
        JsonObject variants = json("assets/skydock/blockstates/ships_bell.json").getAsJsonObject("variants");
        List<String> facings = List.of("north", "east", "south", "west");
        for (int i = 0; i < 4; i++) {
            JsonObject v = variants.getAsJsonObject("facing=" + facings.get(i));
            assertEquals("skydock:block/ships_bell_base", v.get("model").getAsString());
            assertEquals(90 * i, v.has("y") ? v.get("y").getAsInt() : 0, facings.get(i) + " turns the bracket");
        }
        assertEquals("skydock:block/ships_bell_inventory", json("assets/skydock/models/item/ships_bell.json").get("parent").getAsString());
        assertFalse(exists("assets/skydock/models/block/ships_bell.json"), "the bell has no single block model");
    }
    @Test void theBellItselfIsAPiece() throws IOException { assertPiece("ships_bell_swing"); }
    @Test void theShipsBellsTexturesAllExist() throws IOException {
        for (String model : List.of("ships_bell_base", "ships_bell_swing", "ships_bell_inventory")) assertTexturesExist(model);
    }
    @Test void aShipsBellIsCraftedFromCopperGoldAndAChain() throws IOException {
        JsonObject recipe = json("data/skydock/recipe/ships_bell.json");
        assertEquals("misc", recipe.get("category").getAsString());
        assertEquals(List.of(" H ", "CGC", " C "), recipe.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals("minecraft:chain", key.getAsJsonObject("H").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", key.getAsJsonObject("C").get("item").getAsString());
        assertEquals("minecraft:gold_ingot", key.getAsJsonObject("G").get("item").getAsString());
    }
    @Test void theBellRingsWithTheVanillaBellUntilItsOwnRecordingLands() throws IOException {
        JsonObject bell = json("assets/skydock/sounds.json").getAsJsonObject("ships_bell");
        JsonObject sound = bell.getAsJsonArray("sounds").get(0).getAsJsonObject();
        assertEquals("minecraft:block.bell.use", sound.get("name").getAsString());
        assertEquals("event", sound.get("type").getAsString());
    }
    @Test void aFigureheadIsADecorationWithThreeDesignsAndFourFacings() throws IOException {
        Set<String> keys = new java.util.TreeSet<>();
        for (String design : List.of("eagle", "dragon", "automaton")) for (String f : List.of("north", "east", "south", "west")) keys.add("design=" + design + ",facing=" + f);
        assertEquals(12, keys.size());
        assertVariantBlock("figurehead", keys, "pickaxe", 1, null);
        JsonObject variants = json("assets/skydock/blockstates/figurehead.json").getAsJsonObject("variants");
        List<String> facings = List.of("north", "east", "south", "west");
        for (String design : List.of("eagle", "dragon", "automaton")) for (int i = 0; i < 4; i++) {
            JsonObject v = variants.getAsJsonObject("design=" + design + ",facing=" + facings.get(i));
            assertEquals("skydock:block/figurehead_" + design, v.get("model").getAsString());
            assertEquals(90 * i, v.has("y") ? v.get("y").getAsInt() : 0, design + " " + facings.get(i) + " turns the figure");
        }
        assertEquals("skydock:block/figurehead_eagle", json("assets/skydock/models/item/figurehead.json").get("parent").getAsString());
        assertFalse(exists("assets/skydock/models/block/figurehead.json"), "the figurehead has no single block model");
    }
    @Test void theFigureheadsTexturesAllExistAndTheirParticlesAreSet() throws IOException {
        for (String design : List.of("eagle", "dragon", "automaton")) {
            assertTexturesExist("figurehead_" + design);
            assertTrue(json("assets/skydock/models/block/figurehead_" + design + ".json").getAsJsonObject("textures").has("particle"), design + " has a particle");
        }
    }
    @Test void aFigureheadIsCraftedFromGoldIronAndCopper() throws IOException {
        JsonObject recipe = json("data/skydock/recipe/figurehead.json");
        assertEquals("misc", recipe.get("category").getAsString());
        assertEquals(List.of(" G ", "CIC", " C "), recipe.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
        JsonObject key = recipe.getAsJsonObject("key");
        assertEquals("minecraft:gold_ingot", key.getAsJsonObject("G").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", key.getAsJsonObject("C").get("item").getAsString());
        assertEquals("minecraft:iron_ingot", key.getAsJsonObject("I").get("item").getAsString());
    }
    @Test void theFigureheadIsAmongTheDecorations() throws IOException {
        assertTrue(json("data/skydock/tags/block/decorations.json").getAsJsonArray("values").toString().contains("skydock:figurehead"));
    }
    @Test void rivetedPlatingIsStructuralInEightColoursOnPlainCubes() throws IOException {
        List<String> colours = List.of("brass", "white", "black", "red", "blue", "green", "yellow", "teal");
        Set<String> keys = new java.util.TreeSet<>();
        for (String c : colours) keys.add("color=" + c);
        assertVariantBlock("riveted_plating", keys, "pickaxe", 8, 15.0);
        JsonObject variants = json("assets/skydock/blockstates/riveted_plating.json").getAsJsonObject("variants");
        for (String c : colours) {
            assertEquals("skydock:block/riveted_plating_" + c, variants.getAsJsonObject("color=" + c).get("model").getAsString());
            JsonObject model = json("assets/skydock/models/block/riveted_plating_" + c + ".json");
            assertEquals("minecraft:block/cube_all", model.get("parent").getAsString());
            assertEquals("skydock:block/deck/plating_" + c, model.getAsJsonObject("textures").get("all").getAsString());
            assertTexturesExist("riveted_plating_" + c);
        }
        assertEquals("skydock:block/riveted_plating_brass", json("assets/skydock/models/item/riveted_plating.json").get("parent").getAsString());
        assertFalse(exists("assets/skydock/models/block/riveted_plating.json"), "the plating has no single block model");
    }
    @Test void rivetedPlatingIsCraftedFromIronAndCopperInARingWithAHole() throws IOException {
        JsonObject recipe = json("data/skydock/recipe/riveted_plating.json");
        assertEquals("building", recipe.get("category").getAsString());
        assertEquals(List.of("ICI", "I I", "ICI"), recipe.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
        assertEquals("minecraft:iron_ingot", recipe.getAsJsonObject("key").getAsJsonObject("I").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", recipe.getAsJsonObject("key").getAsJsonObject("C").get("item").getAsString());
        assertEquals(8, recipe.getAsJsonObject("result").get("count").getAsInt());
    }
    @Test void ropeNetsAndLaddersAreStructuralRiggingThatFacesItsWall() throws IOException {
        List<String> facings = List.of("north", "east", "south", "west");
        for (String id : List.of("rope_net", "rope_ladder")) {
            assertVariantBlock(id, FACINGS, "axe", id.equals("rope_net") ? 4 : 3, 3.0);
            JsonObject variants = json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants");
            for (int i = 0; i < 4; i++) {
                JsonObject v = variants.getAsJsonObject("facing=" + facings.get(i));
                assertEquals("skydock:block/" + id, v.get("model").getAsString());
                assertEquals(90 * i, v.has("y") ? v.get("y").getAsInt() : 0, id + " " + facings.get(i));
            }
            assertEquals("skydock:block/" + id, json("assets/skydock/models/item/" + id + ".json").get("parent").getAsString());
            assertTexturesExist(id);
            assertEquals("skydock:block/deck/cable", json("assets/skydock/models/block/" + id + ".json").getAsJsonObject("textures").get("particle").getAsString(), id + " particle");
        }
    }
    @Test void ropeRiggingIsClimbableAndOnlyNetsHoldPods() throws IOException {
        JsonObject climbable = json("data/minecraft/tags/block/climbable.json");
        assertFalse(climbable.get("replace").getAsBoolean(), "climbable adds to vanilla's tag");
        assertEquals(Set.of("skydock:rope_net", "skydock:rope_ladder"), values("data/minecraft/tags/block/climbable.json"));
        assertEquals(Set.of("skydock:rope_net"), values("data/skydock/tags/block/pod_nets.json"));
    }
    @Test void ropeRiggingIsCraftedFromStringCopperAndSticks() throws IOException {
        JsonObject net = json("data/skydock/recipe/rope_net.json");
        assertEquals("misc", net.get("category").getAsString());
        assertEquals(List.of(" S ", "SCS", " S "), net.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
        assertEquals("minecraft:string", net.getAsJsonObject("key").getAsJsonObject("S").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", net.getAsJsonObject("key").getAsJsonObject("C").get("item").getAsString());
        JsonObject ladder = json("data/skydock/recipe/rope_ladder.json");
        assertEquals("misc", ladder.get("category").getAsString());
        assertEquals(List.of("T T", "SCS", "T T"), ladder.getAsJsonArray("pattern").asList().stream().map(e -> e.getAsString()).toList());
        assertEquals("minecraft:stick", ladder.getAsJsonObject("key").getAsJsonObject("T").get("item").getAsString());
        assertEquals("minecraft:string", ladder.getAsJsonObject("key").getAsJsonObject("S").get("item").getAsString());
        assertEquals("minecraft:copper_ingot", ladder.getAsJsonObject("key").getAsJsonObject("C").get("item").getAsString());
    }
    /** Cutout drops texels under alpha 0.1 and draws the rest opaque, so the net is clear or opaque and every other deck tile is opaque. */
    @Test void theNetIsClearOrOpaqueAndEveryOtherDeckTileIsOpaque() throws IOException {
        Set<String> cutout = Set.of("rope_net.png");
        boolean netHasHoles = false;
        try (Stream<Path> files = Files.list(RESOURCES.resolve("assets/skydock/textures/block/deck"))) {
            for (Path png : files.filter(p -> p.toString().endsWith(".png")).sorted().toList()) {
                BufferedImage image = ImageIO.read(png.toFile());
                assertEquals(16, image.getWidth(), png + " width");
                assertEquals(16, image.getHeight(), png + " height");
                boolean clear = cutout.contains(png.getFileName().toString());
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int alpha = image.getRGB(x, y) >>> 24;
                    if (clear) assertTrue(alpha == 0 || alpha == 255, png.getFileName() + " (" + x + ", " + y + ") alpha " + alpha);
                    else assertEquals(255, alpha, png.getFileName() + " (" + x + ", " + y + ")");
                    if (clear && alpha == 0) netHasHoles = true;
                }
            }
        }
        assertTrue(exists("assets/skydock/textures/block/deck/rope_net.png"), "net texture");
        assertTrue(netHasHoles, "the net is a mesh with holes");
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
