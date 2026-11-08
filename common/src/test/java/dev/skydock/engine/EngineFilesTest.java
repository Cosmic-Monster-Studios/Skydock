package dev.skydock.engine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every engine tile ships with its labPBR normal and specular maps, and only the lit tiles carry emission. */
class EngineFilesTest {
    private static final Path DIR = Path.of("src/main/resources/assets/skydock/textures/block/engine");
    private static final Set<String> EMISSIVE = Set.of("fire", "glow", "violet_crystal");
    private static final List<String> APPROVED = List.of(
            "brass", "brass_band", "brass_plate", "brass_worn", "budding_aether", "builder_plate", "coal", "cream",
            "cream_plate", "fire", "gauge", "gauge_small", "glass", "glow", "gunmetal", "gunmetal_grille",
            "gunmetal_plate", "hazard", "iron", "iron_plate", "iron_rivets", "iron_tread", "sight_amber",
            "spruce_beam", "spruce_planks", "teal", "teal_chipped", "teal_plate", "telegraph_dial", "violet_crystal");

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
}
