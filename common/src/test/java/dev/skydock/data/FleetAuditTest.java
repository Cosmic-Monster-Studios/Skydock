package dev.skydock.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.ship.HullStats;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What every ship the mod ships has in common: it is driven as the roster says, builds and flies, and is a place a crew can live and work in. */
class FleetAuditTest {
    private static final Path PATTERNS = Path.of("src/main/resources/data/skydock/skydock_patterns");
    /** The ships that keep no home's garden: the racer and the pirates have none, and the Monitor grows a bed of greens for her crew. */
    private static final Set<String> BARE = Set.of("dragonfly", "ironclad_monitor", "pirate_magpie", "pirate_black_kestrel", "pirate_grim_albatross", "pirate_leviathan");

    static Collection<String> fleet() { return FleetRules.ROSTER.keySet(); }
    static List<String> twins() { return fleet().stream().filter(id -> id.endsWith("_steam")).toList(); }
    static List<String> homes() { return fleet().stream().filter(id -> !BARE.contains(id.replace("_steam", ""))).toList(); }

    /** What a look over a ship found: the rules it breaks, and its garden beds. */
    private record Look(List<String> problems, int beds) {}
    private static final Map<String, Look> LOOKS = new ConcurrentHashMap<>();

    /** Looks over every ship once, side by side, since a walk through one of the giants takes seconds. */
    @BeforeAll static void lookOver() {
        fleet().parallelStream().forEach(id -> {
            FleetRules.Fleet ship = FleetRules.look(id, read(id));
            LOOKS.put(id, new Look(ship.problems, ship.plots.size()));
        });
    }

    private static JsonObject read(String id) {
        try {
            return JsonParser.parseString(Files.readString(PATTERNS.resolve(id + ".json"))).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test void theRosterNamesEveryShippedFile() throws IOException {
        try (Stream<Path> files = Files.list(PATTERNS)) {
            assertEquals(new TreeSet<>(fleet()), files.map(f -> f.getFileName().toString().replace(".json", "")).collect(Collectors.toCollection(TreeSet::new)));
        }
    }

    @ParameterizedTest @MethodSource("fleet") void everyShipKeepsTheFleetsRules(String id) { assertEquals(List.of(), LOOKS.get(id).problems()); }

    /** Beds to till and somewhere to put the harvest, more of both the bigger the ship. */
    @ParameterizedTest @MethodSource("homes") void everyHomeHasAGardenAndStores(String id) {
        int tier = PatternAudit.audit(id).tier().ordinal();
        int beds = LOOKS.get(id).beds(), stores = PatternAudit.count(id, "minecraft:barrel") + PatternAudit.count(id, "minecraft:chest");
        assertTrue(beds >= List.of(2, 6, 10, 24).get(tier), id + " has " + beds + " garden beds");
        assertTrue(stores >= List.of(2, 6, 12, 24).get(tier), id + " has " + stores + " barrels and chests");
    }

    /** A turbine design is hidden in a pack with no fuel oil, so it has a steam twin that is shown there instead. */
    @Test void everyTurbineDesignHasASteamTwin() {
        for (String id : fleet()) if (PatternAudit.count(id, "skydock:turbine_engine_controls") > 0) {
            assertTrue(fleet().contains(id + "_steam"), id + " has no steam twin");
            assertEquals(id, PatternAudit.steamTwinOf(id + "_steam"));
        }
    }

    /** A steam twin is its original with other engines: the same box, guns and livery, most blocks in the same places, and no oil aboard. */
    @ParameterizedTest @MethodSource("twins") void aSteamTwinIsItsOriginalOnSteam(String id) {
        String original = id.replace("_steam", "");
        assertEquals(original, PatternAudit.steamTwinOf(id));
        PatternAudit.Audit a = PatternAudit.audit(id), o = PatternAudit.audit(original);
        assertEquals(List.of(o.tier(), o.unlock(), o.width(), o.height(), o.length()), List.of(a.tier(), a.unlock(), a.width(), a.height(), a.length()), id + " keeps its original's box");
        PatternAudit.assertNear(a.cells(), o.cells(), id + " cells"); PatternAudit.assertNear(a.mass(), o.mass(), id + " mass"); PatternAudit.assertNear(a.lift(), o.lift(), id + " lift");
        assertEquals(0, PatternAudit.count(id, "skydock:turbine_engine_controls") + PatternAudit.count(id, "skydock:oil_tank"), id + " burns no oil");
        for (HullStats.Part part : List.of(HullStats.Part.CANNON, HullStats.Part.STABILISER, HullStats.Part.RUDDER)) assertEquals(o.parts().get(part), a.parts().get(part), id + " " + part);
        Map<BlockPos, String> theirs = PatternAudit.cells(original), ours = PatternAudit.cells(id);
        long same = theirs.entrySet().stream().filter(e -> e.getValue().equals(ours.get(e.getKey()))).count();
        assertTrue(same >= .7 * theirs.size(), id + " shares " + same + " of its original's " + theirs.size() + " blocks");
        if (o.unlock() != ShipPattern.Unlock.NONE) {   // a shop twin or a prize is never listed in the free catalog; it shows through its original's unlock
            assertFalse(PatternAudit.visible(id, false)); assertFalse(PatternAudit.visible(id, true));
            return;
        }
        assertFalse(PatternAudit.visible(original, false), original + " is hidden without fuel oil"); assertTrue(PatternAudit.visible(original, true));
        assertTrue(PatternAudit.visible(id, false), id + " is shown without fuel oil"); assertFalse(PatternAudit.visible(id, true));
    }

    @Test void everyTierKeepsAFreeDesignWithOrWithoutFuelOil() {
        for (DockTier tier : DockTier.values()) for (boolean oil : List.of(true, false))
            assertTrue(fleet().stream().anyMatch(id -> PatternAudit.audit(id).tier() == tier && PatternAudit.visible(id, oil)), tier + (oil ? " with" : " without") + " fuel oil");
    }
}
