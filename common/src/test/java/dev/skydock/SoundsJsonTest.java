package dev.skydock;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps SkydockSounds, sounds.json, the sound files and the subtitles in en_us.json in step. */
class SoundsJsonTest {
    private static final Pattern SOUND = Pattern.compile("\\bsound\\(\"([a-z0-9_.]+)\"\\)");
    private static final Path ASSETS = Path.of("src/main/resources/assets/skydock");
    private static final Path SOUNDS = ASSETS.resolve("sounds");
    private static final List<String> ENGINE_LOOPS = List.of("engine.steam.fire", "engine.steam.governor", "engine.turbine.run_medium",
            "engine.turbine.run_large", "engine.turbine.lp_whine", "engine.turbine.oil_burner", "engine.aether.hum");
    private static final List<String> ENGINE_EVENTS = List.of("engine.steam.chuff", "engine.steam.rod_clank", "engine.steam.fire", "engine.steam.governor",
            "engine.steam.whistle", "engine.steam.whistle_deep", "engine.steam.safety_valve", "engine.steam.coal_shovel", "engine.steam.furnace_door",
            "engine.turbine.run_medium", "engine.turbine.run_large", "engine.turbine.lp_whine", "engine.turbine.oil_burner", "engine.turbine.spool_up",
            "engine.turbine.spool_down", "engine.turbine.valve_wheel", "engine.turbine.refuel", "engine.aether.hum", "engine.aether.chime",
            "engine.aether.breech_lock", "engine.aether.cartridge", "engine.aether.charge_up", "engine.aether.discharge", "engine.formed",
            "engine.out_of_fuel", "engine.duct_leak", "engine.telegraph_bell");

    private static Set<String> registered() throws IOException {
        Set<String> ids = new TreeSet<>();
        Matcher matcher = SOUND.matcher(Files.readString(Path.of("src/main/java/dev/skydock/block/SkydockSounds.java")));
        while (matcher.find()) ids.add(matcher.group(1));
        return ids;
    }

    private static JsonObject sounds() throws IOException { return JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject(); }

    private static JsonObject lang() throws IOException { return JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject(); }

    @Test void everyRegisteredSoundHasAnEntryAndNoEntryIsUnregistered() throws IOException {
        Set<String> ids = registered();
        assertTrue(ids.containsAll(ENGINE_EVENTS), "registered: " + ids);
        assertTrue(ids.containsAll(List.of("wind_loop", "envelope_pop")), "registered: " + ids);
        assertEquals(ids, sounds().keySet(), "SkydockSounds and sounds.json must list the same ids");
    }

    @Test void everyEntryHasItsOwnSubtitleInEnUs() throws IOException {
        JsonObject lang = lang();
        for (var entry : sounds().entrySet()) {
            String subtitle = entry.getValue().getAsJsonObject().get("subtitle").getAsString();
            assertEquals("subtitles.skydock." + entry.getKey(), subtitle);
            assertTrue(lang.has(subtitle), "missing lang key " + subtitle);
        }
    }

    @Test void everyEntryNamesANamespacedSoundFileAndOursExist() throws IOException {
        Set<String> used = new TreeSet<>();
        for (var entry : sounds().entrySet()) {
            JsonArray files = entry.getValue().getAsJsonObject().getAsJsonArray("sounds");
            assertFalse(files.isEmpty(), entry.getKey());
            for (JsonElement file : files) {
                String name = file.isJsonObject() ? file.getAsJsonObject().get("name").getAsString() : file.getAsString();
                assertTrue(name.matches("[a-z0-9_.-]+:[a-z0-9_/.-]+"), entry.getKey() + ": " + name);
                if (name.startsWith("skydock:")) {
                    assertTrue(Files.isRegularFile(SOUNDS.resolve(name.substring(8) + ".ogg")), entry.getKey() + ": no file for " + name);
                    used.add(name.substring(8));
                }
            }
        }
        try (var files = Files.walk(SOUNDS)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".ogg")).toList())
                assertTrue(used.contains(SOUNDS.relativize(file).toString().replace(".ogg", "")), "unused sound file " + file);
        }
    }

    @Test void engineLoopsCarryTheirRangeAndNeverStream() throws IOException {
        for (String id : ENGINE_LOOPS)
            for (JsonElement file : sounds().getAsJsonObject(id).getAsJsonArray("sounds")) {
                JsonObject o = file.getAsJsonObject();
                assertEquals(id.equals("engine.steam.governor") ? 24 : 48, o.get("attenuation_distance").getAsInt(), id);
                assertFalse(o.has("stream") && o.get("stream").getAsBoolean(), id + " must not stream (deviation 7)");
            }
    }

    /** Beyond the draft: the chime is heard from 48 blocks like the hum it accompanies (review finding F19). */
    @Test void theAetherChimeCarriesFortyEightBlocks() throws IOException {
        for (JsonElement file : sounds().getAsJsonObject("engine.aether.chime").getAsJsonArray("sounds"))
            assertEquals(48, file.getAsJsonObject().get("attenuation_distance").getAsInt());
    }

    @Test void theTelegraphBellFadesAtTwentyFourBlocksAtVolumeOneAndAHalf() throws IOException {
        for (JsonElement file : sounds().getAsJsonObject("engine.telegraph_bell").getAsJsonArray("sounds"))
            assertEquals(16, file.getAsJsonObject().get("attenuation_distance").getAsInt(), "16 x volume 1.5 = 24 (deviation 8)");
    }
}
