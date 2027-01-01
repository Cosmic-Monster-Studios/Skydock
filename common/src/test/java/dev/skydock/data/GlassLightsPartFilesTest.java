package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static dev.skydock.data.PartFiles.*;
import static org.junit.jupiter.api.Assertions.*;

/** The glass-and-lights blocks ship every resource they need; the glass textures are cutout-clean. */
class GlassLightsPartFilesTest {
    /** Vanilla's 40 stair variants: four facings, two halves, five shapes. */
    static Set<String> stairVariants() {
        Set<String> keys = new HashSet<>();
        for (String facing : List.of("north", "south", "west", "east")) for (String half : List.of("bottom", "top"))
            for (String shape : List.of("straight", "inner_left", "inner_right", "outer_left", "outer_right"))
                keys.add("facing=" + facing + ",half=" + half + ",shape=" + shape);
        return keys;
    }

    @Test void thePortholeIsAPlainHullBlock() throws IOException { assertWorldBlock("brass_porthole", "pickaxe", 4); }
    @Test void canopyGlassComesAsABlockASlabAndStairs() throws IOException {
        assertVariantBlock("canopy_glass", Set.of(""), "pickaxe", 4, 8.0);
        assertVariantBlock("canopy_glass_slab", Set.of("type=bottom", "type=top", "type=double"), "pickaxe", 6, 4.0);
        assertEquals(40, stairVariants().size());
        assertVariantBlock("canopy_glass_stairs", stairVariants(), "pickaxe", 4, 6.0);
    }
    /** Four facings, each lit or not. */
    static Set<String> searchlightVariants() {
        Set<String> keys = new HashSet<>();
        for (String facing : List.of("north", "east", "south", "west")) for (String lit : List.of("false", "true")) keys.add("facing=" + facing + ",lit=" + lit);
        return keys;
    }
    @Test void aSearchlightIsAPartWithATurningYokeHeadAndLens() throws IOException {
        assertVariantBlock("searchlight", searchlightVariants(), "pickaxe", 1, 30.0);
        assertTrue(exists("assets/skydock/models/block/searchlight_inventory.json"), "searchlight inventory model");
        assertEquals("skydock:block/searchlight_inventory", json("assets/skydock/models/item/searchlight.json").get("parent").getAsString());
        assertPiece("searchlight_yoke");
        assertPiece("searchlight_head");
        assertPiece("searchlight_lens");
    }
    @Test void aSearchlightHasABaseForEveryFacingLitOrNot() throws IOException {
        JsonObject variants = json("assets/skydock/blockstates/searchlight.json").getAsJsonObject("variants");
        assertEquals(8, variants.size());
        List<String> facings = List.of("north", "east", "south", "west");
        for (int i = 0; i < 4; i++) for (String lit : List.of("false", "true")) {
            String facing = facings.get(i);
            JsonObject v = variants.getAsJsonObject("facing=" + facing + ",lit=" + lit);
            assertNotNull(v, facing + " lit=" + lit);
            assertEquals("skydock:block/searchlight_base", v.get("model").getAsString());
            assertEquals(90 * i, v.has("y") ? v.get("y").getAsInt() : 0, facing + " turns its base");
        }
    }
    /** Every colour on every face. */
    static Set<String> runningLightVariants() {
        Set<String> keys = new HashSet<>();
        for (String colour : List.of("red", "green", "white")) for (String facing : List.of("down", "up", "north", "south", "west", "east"))
            keys.add("color=" + colour + ",facing=" + facing);
        return keys;
    }
    @Test void aRunningLightIsADecorationWithAGlowInEachColour() throws IOException {
        assertEquals(18, runningLightVariants().size());
        assertVariantBlock("running_light", runningLightVariants(), "pickaxe", 2, null);
        assertEquals("skydock:block/running_light_white", json("assets/skydock/models/item/running_light.json").get("parent").getAsString());
        assertPiece("running_light_glow");
        assertPiece("running_light_glow_red");
        assertPiece("running_light_glow_green");
    }
    @Test void aRunningLightHasAModelForEveryColourAndFacing() throws IOException {
        JsonObject variants = json("assets/skydock/blockstates/running_light.json").getAsJsonObject("variants");
        assertEquals(18, variants.size());
        for (String colour : List.of("red", "green", "white")) for (String facing : List.of("down", "up", "north", "south", "west", "east")) {
            JsonObject variant = variants.getAsJsonObject("color=" + colour + ",facing=" + facing);
            assertNotNull(variant, colour + " " + facing);
            assertEquals("skydock:block/running_light_" + colour, variant.get("model").getAsString());
        }
    }
    /** The coloured models are children of the imported white ones that swap only the lens or glow texture. */
    @Test void colouredRunningLightsSwapOnlyTheirLensOrGlow() throws IOException {
        for (String colour : List.of("red", "green")) {
            assertChild("running_light_" + colour, "running_light_white", "skydock:block/glass/lens_clear", "skydock:block/glass/lens_" + colour);
            assertChild("running_light_glow_" + colour, "running_light_glow", "skydock:block/glass/glow_white", "skydock:block/glass/glow_" + colour);
        }
    }
    /** The lens is a solid dome: a face that shows a clear corner of the round lens tile leaves the tile floating as a loose disc. */
    @Test void aRunningLightsGlassShowsNoClearTexel() throws IOException {
        for (String part : List.of("lens_clear", "lens_red", "lens_green", "glow_white", "glow_red", "glow_green")) {
            BufferedImage tile = ImageIO.read(RESOURCES.resolve("assets/skydock/textures/block/glass/" + part + ".png").toFile());
            boolean glow = part.startsWith("glow");
            int faces = 0;
            for (JsonObject box : glassBoxes(glow ? "running_light_glow" : "running_light_white", glow ? "skydock:block/glass/glow_white" : "skydock:block/glass/lens_clear"))
                for (var face : box.getAsJsonObject("faces").entrySet()) {
                    double[] uv = numbers(face.getValue().getAsJsonObject(), "uv");
                    String at = part + " " + box.get("name").getAsString() + " " + face.getKey();
                    for (int v = (int) Math.min(uv[1], uv[3]); v < Math.max(uv[1], uv[3]); v++) for (int u = (int) Math.min(uv[0], uv[2]); u < Math.max(uv[0], uv[2]); u++)
                        assertEquals(255, tile.getRGB(u, v) >>> 24, at + " shows the clear texel (" + u + ", " + v + ")");
                    faces++;
                }
            assertTrue(faces > 0, part + " is on a face");
        }
    }
    /** The glow is drawn over the lens, so it is the same dome a tenth of a pixel larger: none of the unlit glass shows through it. */
    @Test void aRunningLightsGlowCoversItsWholeLens() throws IOException {
        List<JsonObject> lens = glassBoxes("running_light_white", "skydock:block/glass/lens_clear"), glow = glassBoxes("running_light_glow", "skydock:block/glass/glow_white");
        assertTrue(lens.size() > 1, "the dome is stepped, not one flat box");
        assertEquals(lens.size(), glow.size(), "a glow box for every lens box");
        for (int i = 0; i < lens.size(); i++) for (int axis = 0; axis < 3; axis++) {
            assertEquals(numbers(lens.get(i), "from")[axis] - .1, numbers(glow.get(i), "from")[axis], 1e-6, "box " + i + " from " + axis);
            assertEquals(numbers(lens.get(i), "to")[axis] + .1, numbers(glow.get(i), "to")[axis], 1e-6, "box " + i + " to " + axis);
        }
    }
    /** The elements of a block model whose faces all show {@code texture}. */
    private static List<JsonObject> glassBoxes(String model, String texture) throws IOException {
        JsonObject json = json("assets/skydock/models/block/" + model + ".json");
        JsonObject textures = json.getAsJsonObject("textures");
        List<JsonObject> boxes = new java.util.ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("elements"))
            if (e.getAsJsonObject().getAsJsonObject("faces").entrySet().stream().allMatch(f -> textures.get(f.getValue().getAsJsonObject().get("texture").getAsString().substring(1)).getAsString().equals(texture)))
                boxes.add(e.getAsJsonObject());
        return boxes;
    }
    private static double[] numbers(JsonObject json, String key) {
        return json.getAsJsonArray(key).asList().stream().mapToDouble(JsonElement::getAsDouble).toArray();
    }
    private static void assertChild(String id, String parent, String from, String to) throws IOException {
        JsonObject child = json("assets/skydock/models/block/" + id + ".json");
        assertEquals("skydock:block/" + parent, child.get("parent").getAsString(), id + " parent");
        JsonObject textures = child.getAsJsonObject("textures");
        assertEquals(1, textures.size(), id + " overrides one texture");
        String key = textures.keySet().iterator().next();
        assertEquals(from, json("assets/skydock/models/block/" + parent + ".json").getAsJsonObject("textures").get(key).getAsString(), id + " key " + key);
        assertEquals(to, textures.get(key).getAsString(), id + " texture");
    }
    @Test void aDoubleCanopySlabDropsTwo() throws IOException {
        JsonObject pool = json("data/skydock/loot_table/blocks/canopy_glass_slab.json").getAsJsonArray("pools").get(0).getAsJsonObject();
        assertEquals("minecraft:survives_explosion", pool.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString());
        JsonObject setCount = pool.getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals("minecraft:set_count", setCount.get("function").getAsString());
        assertEquals(2.0, setCount.get("count").getAsDouble());
        assertFalse(setCount.get("add").getAsBoolean());
        JsonObject when = setCount.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("minecraft:block_state_property", when.get("condition").getAsString());
        assertEquals("skydock:canopy_glass_slab", when.get("block").getAsString());
        assertEquals("double", when.getAsJsonObject("properties").get("type").getAsString());
    }
    @Test void portholeFacesOnTheCellBoundaryCull() throws IOException {
        for (JsonElement e : json("assets/skydock/models/block/brass_porthole.json").getAsJsonArray("elements")) {
            JsonObject element = e.getAsJsonObject();
            if (element.has("rotation") && element.getAsJsonObject("rotation").get("angle").getAsDouble() != 0) continue;
            var from = element.getAsJsonArray("from");
            var to = element.getAsJsonArray("to");
            for (var face : element.getAsJsonObject("faces").entrySet()) {
                boolean boundary = switch (face.getKey()) {
                    case "west" -> from.get(0).getAsDouble() == 0; case "east" -> to.get(0).getAsDouble() == 16;
                    case "down" -> from.get(1).getAsDouble() == 0; case "up" -> to.get(1).getAsDouble() == 16;
                    case "north" -> from.get(2).getAsDouble() == 0; default -> to.get(2).getAsDouble() == 16;
                };
                if (boundary) assertEquals(face.getKey(), face.getValue().getAsJsonObject().get("cullface").getAsString(), element.get("name") + " " + face.getKey());
            }
        }
    }
    /** Cutout drops texels under alpha 0.1 and draws the rest opaque, so a part-alpha texel would show as a solid speck. */
    @Test void everyGlassTexelIsClearOrOpaque() throws IOException {
        Path glass = RESOURCES.resolve("assets/skydock/textures/block/glass");
        assertTrue(exists("assets/skydock/textures/block/glass/canopy.png"), "canopy texture");
        assertTrue(exists("assets/skydock/textures/block/glass/porthole.png"), "porthole texture");
        assertTrue(exists("assets/skydock/textures/block/glass/lens_white.png"), "searchlight lens texture");
        for (String name : List.of("lens_clear", "lens_red", "lens_green", "glow_white", "glow_red", "glow_green"))
            assertTrue(exists("assets/skydock/textures/block/glass/" + name + ".png"), name + " texture");
        try (Stream<Path> files = Files.list(glass)) {
            for (Path png : files.filter(p -> p.toString().endsWith(".png")).toList()) {
                BufferedImage image = ImageIO.read(png.toFile());
                assertEquals(16, image.getWidth(), png + " width");
                assertEquals(16, image.getHeight(), png + " height");
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int alpha = image.getRGB(x, y) >>> 24;
                    assertTrue(alpha == 0 || alpha == 255, png.getFileName() + " (" + x + ", " + y + ") alpha " + alpha);
                }
            }
        }
    }
}
