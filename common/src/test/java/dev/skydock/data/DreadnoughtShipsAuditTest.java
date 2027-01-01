package dev.skydock.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.ship.HullStats;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The free dreadnoughts each carry what makes them the ship they are; {@link FleetAuditTest} holds what they share with the fleet. */
class DreadnoughtShipsAuditTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final String ARK = "nomad_ark";
    private static final String LINER = "celestial_liner";

    /** The blocks ShipPartRenderers.init gives a part renderer, less the three engine controllers (counted through ENGINE_PIECES). */
    static final List<String> ANIMATED = List.of("rudder_fin", "stabiliser", "fuel_bunker", "engine_telegraph", "instrument_panel", "searchlight",
            "boarding_ramp", "running_light", "nameplate", "speed_pennant", "ships_bell", "brass_conduit", "steam_jet", "exhaust_jet", "aether_jet",
            "aether_conduit", "aether_cannon").stream().map(id -> "skydock:" + id).toList();
    /** Draws per formed engine. */
    static final int ENGINE_PIECES = 4;

    /** One mooring clamp in the first third of the core and one in the last. */
    private static void assertForeAndAftClamps(String id) {
        List<BlockPos> clamps = PatternAudit.find(id, "skydock:mooring_clamp");
        int length = PatternAudit.audit(id).length();
        assertEquals(2, clamps.size(), id + " mooring clamps");
        assertEquals(1, clamps.stream().filter(c -> c.getZ() - 3 < length / 3.0).count(), id + " has a clamp at the bow");
        assertEquals(1, clamps.stream().filter(c -> c.getZ() - 3 >= length - length / 3.0).count(), id + " has a clamp at the stern");
    }

    private static String idOf(String text) { return text.contains("[") ? text.substring(0, text.indexOf('[')) : text; }

    /** Each listed colour of {@code block} is aboard, and every one of its cells has one of them. */
    private static void assertColours(String id, String block, String... colours) {
        int listed = 0;
        for (String colour : colours) {
            int n = PatternAudit.count(id, block + "[color=" + colour + "]");
            assertTrue(n > 0, id + " has no " + colour + " " + block);
            listed += n;
        }
        assertEquals(PatternAudit.count(id, block), listed, id + " has " + block + " outside " + List.of(colours));
    }

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
    }

    // ---- The Nomad Ark ----

    @Test void nomadArkFliesOnEnvelopesAndLiftCells() {
        PatternAudit.Audit a = PatternAudit.audit(ARK);
        int envelopes = a.parts().getOrDefault(HullStats.Part.ENVELOPE, 0);
        assertTrue(envelopes > 0 && a.liftSources() > envelopes, "a band of Aether Envelopes plus lift-cell balloons");
        assertForeAndAftClamps(ARK);
    }

    @Test void nomadArkCarriesItsForgesBedsPensRampsAndConduits() {
        assertTrue(PatternAudit.count(ARK, "minecraft:blast_furnace") >= 2);
        assertTrue(PatternAudit.count(ARK, "minecraft:smithing_table") >= 1);
        assertTrue(PatternAudit.count(ARK, "minecraft:anvil") >= 2);
        assertTrue(PatternAudit.count(ARK, "#minecraft:beds[part=head]") >= 6, "six whole beds");
        List<BlockPos> gates = PatternAudit.find(ARK, "#minecraft:fence_gates");
        assertTrue(gates.size() >= 2, "two animal pens");
        Map<BlockPos, String> cells = PatternAudit.cells(ARK);
        for (BlockPos gate : gates) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(gate), "facing"));
            for (Direction side : List.of(facing.getClockWise(), facing.getCounterClockWise())) assertTrue(cells.containsKey(gate.relative(side)), "the pen is closed beside the gate at " + gate);
        }
        assertEquals(1, PatternAudit.count(ARK, "skydock:boarding_ramp[facing=west]"), "a port ramp");
        assertEquals(1, PatternAudit.count(ARK, "skydock:boarding_ramp[facing=east]"), "a starboard ramp");
        Set<BlockPos> conduits = Set.copyOf(PatternAudit.find(ARK, "skydock:brass_conduit"));
        assertTrue(conduits.size() >= 16);
        Set<BlockPos> engine = new HashSet<>(PatternAudit.find(ARK, "skydock:aether_engine_large"));
        engine.addAll(PatternAudit.find(ARK, "skydock:aether_engine_breech"));
        assertTrue(conduits.stream().anyMatch(c -> Arrays.stream(Direction.values()).anyMatch(d -> engine.contains(c.relative(d)))), "the brass conduit run reaches the aether drive");
    }

    @Test void theArkFarmsInTerraces() throws IOException {
        List<BlockPos> plots = FleetRules.look(ARK, JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/skydock_patterns/nomad_ark.json"))).getAsJsonObject()).plots;
        assertTrue(plots.size() >= 128, "fields of at least 128 plots, not " + plots.size());
        assertTrue(plots.stream().mapToInt(BlockPos::getY).distinct().count() >= 3, "fields in three terraces");
    }

    @Test void arkDescriptionWarnsThatAnimalsStopTheWarpAnchor() throws IOException {
        assertEquals("Nomad Ark", lang().get("pattern.skydock.nomad_ark.name").getAsString());
        assertTrue(lang().get("pattern.skydock.nomad_ark.description").getAsString().contains("Warp Anchor"), "README: anyone aboard, animals included, stops a warp");
    }

    // ---- The Celestial Liner ----

    @Test void celestialLinerCarriesItsPromenadeBallroomAndFittings() {
        int canopy = Stream.of("", "_slab", "_stairs").mapToInt(s -> PatternAudit.count(LINER, "skydock:canopy_glass" + s)).sum();
        assertTrue(canopy >= 200, "a long canopy-glass promenade");
        assertTrue(PatternAudit.count(LINER, "skydock:brass_porthole") >= 40, "rows of portholes");
        assertTrue(PatternAudit.count(LINER, "skydock:seat") >= 30, "ballroom seats");
        Set<BlockPos> stacks = Set.copyOf(PatternAudit.find(LINER, "skydock:smokestack"));
        assertTrue(stacks.stream().filter(p -> !stacks.contains(p.above())).count() >= 3, "three smokestacks");
        assertEquals(1, PatternAudit.count(LINER, "skydock:ships_bell"));
        assertTrue(PatternAudit.count(LINER, "skydock:nameplate") >= 1);
        assertColours(LINER, "skydock:running_light", "red", "green", "white");
        CivilShipsAuditTest.assertLivery(LINER, "white", "teal");
        assertForeAndAftClamps(LINER);
    }

    /** Translucent blocks are sorted again as the ship turns, so the biggest ship aloft has none: its glass is all cutout canopy. */
    @Test void linerCarriesNothingTranslucent() {
        for (String text : PatternAudit.cells(LINER).values()) {
            String block = idOf(text);
            if (block.contains("glass")) assertTrue(block.startsWith("skydock:canopy_glass"), text + ": the Liner's glass is all cutout canopy");
            assertFalse(Set.of("minecraft:ice", "minecraft:slime_block", "minecraft:honey_block").contains(block), text + " is translucent");
        }
    }

    @Test void linerIsNamedAndDescribed() throws IOException {
        assertEquals("Celestial Liner", lang().get("pattern.skydock.celestial_liner.name").getAsString());
        assertTrue(lang().has("pattern.skydock.celestial_liner.description"));
    }
}
