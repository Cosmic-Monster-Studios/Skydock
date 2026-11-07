package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The shipped mass file's lift entries go through {@link MassTable} the way a datapack's would. */
class ShippedMassFileLiftTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @AfterEach void restoreDefaults() { new MassTable().apply(Map.of(), null, InactiveProfiler.INSTANCE); }

    /** Skydock's own blocks are not registered in a unit test, so the envelope's entry is loaded under a vanilla block's id. */
    @Test void theShippedFileGivesTheEnvelope1500KgOfLiftWithoutMakingItALiftCell() throws IOException {
        JsonObject shipped = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/skydock_mass/default.json"))).getAsJsonObject();
        JsonElement envelopeLift = shipped.getAsJsonObject("lift").get("skydock:aether_envelope");
        JsonObject lift = new JsonObject();
        lift.add("minecraft:pink_wool", envelopeLift);
        JsonObject rules = new JsonObject();
        rules.add("lift_per_cell", shipped.get("lift_per_cell"));
        rules.add("lift", lift);
        new MassTable().apply(Map.of(Skydock.id("shipped"), rules), null, InactiveProfiler.INSTANCE);
        assertEquals(1500, MassTable.liftOf(net.minecraft.resources.ResourceLocation.withDefaultNamespace("pink_wool"), false, false));
        assertEquals(0, MassTable.liftOf(net.minecraft.resources.ResourceLocation.withDefaultNamespace("white_wool"), false, false));
    }
}
