package dev.skydock;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each particle type needs a definition naming eight frames, and every frame must exist. */
class ParticleFilesTest {
    private static final Pattern PARTICLE = Pattern.compile("\\bregister\\(\"([a-z0-9_]+)\"");
    private static final Path ASSETS = Path.of("src/main/resources/assets/skydock");

    private static Set<String> registered() throws IOException {
        Set<String> ids = new TreeSet<>();
        Matcher matcher = PARTICLE.matcher(Files.readString(Path.of("src/main/java/dev/skydock/block/SkydockParticles.java")));
        while (matcher.find()) ids.add(matcher.group(1));
        return ids;
    }

    private static JsonObject json(Path path) throws IOException { return JsonParser.parseString(Files.readString(path)).getAsJsonObject(); }

    @Test void everyParticleTypeHasEightFramesOnDisk() throws IOException {
        Set<String> ids = registered();
        assertEquals(Set.of("steam_puff", "soot_puff", "aether_spark"), ids);
        for (String id : ids) {
            JsonArray textures = json(ASSETS.resolve("particles/" + id + ".json")).getAsJsonArray("textures");
            assertEquals(8, textures.size(), id);
            for (int i = 0; i < 8; i++) {
                assertEquals("skydock:" + id + "_" + i, textures.get(i).getAsString());
                assertTrue(Files.isRegularFile(ASSETS.resolve("textures/particle/" + id + "_" + i + ".png")), id + "_" + i);
            }
        }
    }
}
