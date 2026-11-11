package dev.skydock.harbour;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import static org.junit.jupiter.api.Assertions.*;

/** The harbour worldgen files carry every field their vanilla 1.21.1 counterparts carry, so the codecs decode them. */
class HarbourWorldgenJsonTest {
    private static JsonObject vanilla(String path) throws Exception {
        var in = HarbourWorldgenJsonTest.class.getResourceAsStream("/data/minecraft/" + path);
        assertNotNull(in, "vanilla " + path + " is not on the test classpath");
        try (var reader = new InputStreamReader(in)) { return JsonParser.parseReader(reader).getAsJsonObject(); }
    }
    private static JsonObject ours(String path) throws Exception { return JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock", path))).getAsJsonObject(); }
    private static void sameKeys(JsonObject vanilla, JsonObject ours, Set<String> optional, String what) {
        Set<String> missing = new TreeSet<>(vanilla.keySet()); missing.removeAll(ours.keySet()); missing.removeAll(optional);
        assertTrue(missing.isEmpty(), what + " is missing " + missing);
    }

    @Test void structureHasEveryVanillaFieldItsTypeReads() throws Exception {
        JsonObject o = ours("worldgen/structure/sky_harbour.json");
        sameKeys(vanilla("worldgen/structure/pillager_outpost.json"), o, Set.of("project_start_to_heightmap", "use_expansion_hack"), "sky_harbour structure");
        assertFalse(o.has("project_start_to_heightmap"), "its height is known before it generates");
        assertEquals("skydock:sky_harbour", o.get("type").getAsString()); assertEquals("none", o.get("terrain_adaptation").getAsString());
        assertEquals("#minecraft:is_overworld", o.get("biomes").getAsString());
        assertEquals(HarbourStructure.BOTTOM_Y, o.getAsJsonObject("start_height").get("absolute").getAsInt());
    }
    @Test void harboursSpreadAbout1300BlocksApart() throws Exception {
        JsonObject v = vanilla("worldgen/structure_set/pillager_outposts.json"), set = ours("worldgen/structure_set/sky_harbours.json"), p = set.getAsJsonObject("placement");
        sameKeys(v, set, Set.of(), "sky_harbours structure set");
        sameKeys(v.getAsJsonObject("placement"), p, Set.of("exclusion_zone", "frequency", "frequency_reduction_method"), "placement");
        sameKeys(v.getAsJsonArray("structures").get(0).getAsJsonObject(), set.getAsJsonArray("structures").get(0).getAsJsonObject(), Set.of(), "structure entry");
        assertEquals("minecraft:random_spread", p.get("type").getAsString());
        assertEquals(80, p.get("spacing").getAsInt()); assertEquals(48, p.get("separation").getAsInt()); assertEquals(20261104, p.get("salt").getAsInt());
        assertEquals("skydock:sky_harbour", set.getAsJsonArray("structures").get(0).getAsJsonObject().get("structure").getAsString());
    }
    @Test void templatePoolHasEveryVanillaField() throws Exception {
        JsonObject v = vanilla("worldgen/template_pool/pillager_outpost/base_plates.json"), o = ours("worldgen/template_pool/sky_harbour/start.json");
        sameKeys(v, o, Set.of(), "sky_harbour/start pool");
        JsonObject ve = v.getAsJsonArray("elements").get(0).getAsJsonObject(), oe = o.getAsJsonArray("elements").get(0).getAsJsonObject();
        sameKeys(ve, oe, Set.of(), "pool entry"); sameKeys(ve.getAsJsonObject("element"), oe.getAsJsonObject("element"), Set.of(), "pool element");
        assertEquals(1, o.getAsJsonArray("elements").size()); assertEquals("minecraft:empty", o.get("fallback").getAsString());
        assertEquals("skydock:sky_harbour/harbour", oe.getAsJsonObject("element").get("location").getAsString());
        assertEquals("rigid", oe.getAsJsonObject("element").get("projection").getAsString());
    }
}
