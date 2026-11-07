package dev.skydock.part;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** The shipped files make an aether envelope: 1,500 kg of lift for 2 kg, tagged as an envelope and never as a lift cell. */
class AetherEnvelopeTest {
    @Test void theShippedFilesGiveTheEnvelope1500KgOfLiftFor2Kg() throws IOException {
        JsonObject rules = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/skydock_mass/default.json"))).getAsJsonObject();
        assertEquals(2, rules.getAsJsonObject("blocks").get("skydock:aether_envelope").getAsDouble());
        assertEquals(1500, rules.getAsJsonObject("lift").get("skydock:aether_envelope").getAsDouble());
        assertTrue(Files.readString(Path.of("src/main/resources/data/skydock/tags/block/envelopes.json")).contains("\"skydock:aether_envelope\""));
        assertFalse(Files.readString(Path.of("src/main/resources/data/skydock/tags/block/lift_cells.json")).contains("aether_envelope"), "an envelope must not merge with lift cells");
    }
}
