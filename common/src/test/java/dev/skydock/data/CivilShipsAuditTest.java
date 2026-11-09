package dev.skydock.data;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static dev.skydock.data.ShipPattern.Unlock.NONE;
import static dev.skydock.data.ShipPattern.Unlock.NPC;
import static dev.skydock.data.ShipPattern.Unlock.PRIZE;
import static dev.skydock.data.ShipPattern.Unlock.SHOP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every shipped pattern file passes the audit: what the game reads of it, its stats, its placement in the dock and its attachments. */
class CivilShipsAuditTest {
    private static final Path PATTERNS = Path.of("src/main/resources/data/skydock/skydock_patterns");

    private static List<String> shipped() throws IOException {
        try (Stream<Path> files = Files.list(PATTERNS)) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.replace(".json", "")).sorted().toList();
        }
    }

    @Test void freightersPassTheAuditWithEightPods() {
        for (String id : List.of("brig_freighter", "cruiser_freighter", "dreadnought_freighter"))
            PatternAudit.assertValid(PatternAudit.audit(id), 8 * 40, SHOP);
    }

    /** Registry §6.14: the availability the spec gives every shipped pattern, including those later plans ship. */
    static final Map<String, ShipPattern.Unlock> AVAILABILITY = Map.ofEntries(
            Map.entry("lantern_moth", NONE), Map.entry("gull_courier", NONE), Map.entry("prospector", NONE), Map.entry("zephyr_yacht", NONE),
            Map.entry("lifeline_tender", NONE), Map.entry("horizon_surveyor", NONE), Map.entry("nomad_ark", NONE), Map.entry("celestial_liner", NONE),
            Map.entry("zephyr_yacht_steam", NONE), Map.entry("lifeline_tender_steam", NONE), Map.entry("horizon_surveyor_steam", NONE),
            Map.entry("brig_freighter", SHOP), Map.entry("cruiser_freighter", SHOP), Map.entry("dreadnought_freighter", SHOP),
            Map.entry("ironclad_monitor", SHOP), Map.entry("bastion", SHOP), Map.entry("dragonfly", PRIZE), Map.entry("corsair", PRIZE),
            Map.entry("pirate_magpie", NPC), Map.entry("pirate_black_kestrel", NPC), Map.entry("pirate_grim_albatross", NPC), Map.entry("pirate_leviathan", NPC));

    @Test void everyShippedPatternPassesTheAudit() throws IOException {
        List<String> ids = shipped();
        assertTrue(ids.contains("cruiser_freighter_steam"), "the shipped steam twin is audited: " + ids);
        for (String id : ids) {
            PatternAudit.Audit a = PatternAudit.audit(id);
            PatternAudit.assertValid(a, 0, AVAILABILITY.getOrDefault(id, a.unlock()));   // one helm, an engine, a clamp, lift, support and availability
        }
    }

    /** Design §6 and §10: shipped hulls fly on formed engines only. */
    @Test void noShippedDesignUsesAnOldEngine() throws IOException {
        for (String id : shipped()) {
            assertEquals(0, PatternAudit.count(id, "#skydock:engines"), id + " carries an old single-block engine");
            assertFalse(PatternAudit.engines(id).isEmpty(), id + " has no formed engine");
        }
    }

    /** R7, C53: a turbine design is hidden in a pack with no fuel oil, so it needs a steam twin that is shown there instead. */
    @Test void everyTurbineDesignHasASteamTwin() throws IOException {
        for (String id : shipped()) {
            if (PatternAudit.count(id, "skydock:turbine_engine_controls") == 0) continue;
            assertTrue(Files.exists(PATTERNS.resolve(id + "_steam.json")), id + " has no steam twin");
            assertEquals(id, PatternAudit.steamTwinOf(id + "_steam"));
        }
    }
}
