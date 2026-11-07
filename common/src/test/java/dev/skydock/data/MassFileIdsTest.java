package dev.skydock.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Every Skydock id the shipped mass file names is a real block with a blockstate and a lang name. */
class MassFileIdsTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test void everySkydockIdInTheMassFileIsARealBlock() throws IOException {
        JsonObject mass = JsonParser.parseString(Files.readString(RESOURCES.resolve("data/skydock/skydock_mass/default.json"))).getAsJsonObject();
        JsonObject lang = JsonParser.parseString(Files.readString(RESOURCES.resolve("assets/skydock/lang/en_us.json"))).getAsJsonObject();
        assertTrue(mass.has("lift") && mass.get("lift").isJsonObject(), "the mass file has a lift object");
        List<String> ids = new ArrayList<>();
        for (String section : List.of("blocks", "lift")) for (String key : mass.getAsJsonObject(section).keySet())
            if (key.startsWith("skydock:")) ids.add(key.substring("skydock:".length()));
        assertFalse(ids.isEmpty(), "the mass file names at least one Skydock block");
        for (String path : ids) {
            assertTrue(Files.exists(RESOURCES.resolve("assets/skydock/blockstates/" + path + ".json")), "blockstate for skydock:" + path);
            assertTrue(lang.has("block.skydock." + path), "lang name for skydock:" + path);
        }
    }
}
