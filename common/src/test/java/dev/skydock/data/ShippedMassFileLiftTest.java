package dev.skydock.data;

import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import com.google.gson.JsonElement;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The whole shipped mass file goes through {@link MassTable} the way a datapack's would. */
class ShippedMassFileLiftTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @AfterEach void restoreDefaults() {
        MassTable.knownBlock = BuiltInRegistries.BLOCK::containsKey;
        MassTable.apply(Map.of(), () -> null);
    }

    @Test void theShippedFileGivesTheEnvelope1500KgOfLiftAndLeavesLiftCellsAlone() throws IOException {
        // Skydock's own blocks are not registered in a unit test, so accept their ids; the file is otherwise validated as in the game.
        MassTable.knownBlock = id -> id.getNamespace().equals("skydock") || BuiltInRegistries.BLOCK.containsKey(id);
        var shipped = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/skydock_mass/default.json")));
        new MassTable().apply(Map.of(Skydock.id("default"), shipped), null, InactiveProfiler.INSTANCE);
        assertEquals(1500, MassTable.liftOf(Skydock.id("aether_envelope"), false, false));
        assertEquals(1000, MassTable.liftOf(Skydock.id("lift_cell"), true, false));
        assertEquals(0, MassTable.liftOf(Skydock.id("helm"), false, false));
        assertEquals(1000, MassTable.liftPerCell());
        assertEquals(128, MassTable.blocksPerCell());
    }

    private static JsonElement shipped() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/skydock_mass/default.json")));
    }
    private static void widen() { MassTable.knownBlock = id -> id.getNamespace().equals("skydock") || BuiltInRegistries.BLOCK.containsKey(id); }

    @Test void aRejectedDefaultOverrideFallsBackToTheShippedRules() throws IOException {
        widen();
        var bad = JsonParser.parseString("{\"blocks\":{\"nosuch:block\":5}}");
        MassTable.apply(Map.of(Skydock.id("default"), bad), () -> { try { return shipped(); } catch (IOException e) { throw new RuntimeException(e); } });
        assertEquals(1500, MassTable.liftOf(Skydock.id("aether_envelope"), false, false));
        assertEquals(1000, MassTable.liftPerCell());
    }

    @Test void aValidDefaultOverrideIsUsedAsGiven() {
        widen();
        var mine = JsonParser.parseString("{\"lift\":{\"skydock:aether_envelope\":42}}");
        MassTable.apply(Map.of(Skydock.id("default"), mine), () -> { throw new AssertionError("fallback must not be read"); });
        assertEquals(42, MassTable.liftOf(Skydock.id("aether_envelope"), false, false));
    }

    @Test void aSeparatelyNamedInvalidFileIsSkippedAndTheShippedRulesStay() throws IOException {
        widen();
        var bad = JsonParser.parseString("{\"lift\":{\"nosuch:block\":5}}");
        MassTable.apply(Map.of(Skydock.id("default"), shipped(), Skydock.id("zzz_extra"), bad), () -> null);
        assertEquals(1500, MassTable.liftOf(Skydock.id("aether_envelope"), false, false));
    }

    @Test void theBundledFileOnTheClasspathIsTheShippedFile() throws IOException {
        widen();
        MassTable.apply(Map.of(), MassTable::bundledDefault);
        assertEquals(1500, MassTable.liftOf(Skydock.id("aether_envelope"), false, false));
    }
}
