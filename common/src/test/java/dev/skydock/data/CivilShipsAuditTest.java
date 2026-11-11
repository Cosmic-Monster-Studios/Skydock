package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Axis;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.stream.Collectors;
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
            Map.entry("cruiser_freighter_steam", SHOP), Map.entry("ironclad_monitor_steam", SHOP), Map.entry("bastion_steam", SHOP),
            Map.entry("ironclad_monitor", SHOP), Map.entry("bastion", SHOP), Map.entry("dragonfly", PRIZE), Map.entry("dragonfly_steam", PRIZE), Map.entry("corsair", PRIZE),
            Map.entry("pirate_magpie", NPC), Map.entry("pirate_black_kestrel", NPC), Map.entry("pirate_grim_albatross", NPC), Map.entry("pirate_leviathan", NPC),
            Map.entry("pirate_grim_albatross_steam", NPC));

    @Test void everyShippedPatternPassesTheAudit() throws IOException {
        List<String> ids = shipped();
        assertTrue(ids.contains("cruiser_freighter_steam"), "the shipped steam twin is audited: " + ids);
        for (String id : ids) {
            PatternAudit.Audit a = PatternAudit.audit(id);
            assertTrue(AVAILABILITY.containsKey(id), id + " has no availability in AVAILABILITY");
            PatternAudit.assertValid(a, 0, AVAILABILITY.get(id));   // one helm, an engine, a clamp, lift, support and availability
        }
    }

    /** Design §6 and §10: shipped hulls fly on formed engines only (OldEnginesRetiredTest checks that none names an old engine). */
    @Test void everyShippedDesignFliesOnAFormedEngine() throws IOException {
        for (String id : shipped()) assertFalse(PatternAudit.engines(id).isEmpty(), id + " has no formed engine");
    }

    /** Design §10: a formed engine's smoke rises clear of the hull, so a roof never swallows its stack. */
    @Test void everyShippedEnginesSmokeShows() throws IOException {
        for (String id : shipped()) assertSmokeShows(id);
    }

    /** R7, C53: a turbine design is hidden in a pack with no fuel oil, so it needs a steam twin that is shown there instead. */
    @Test void everyTurbineDesignHasASteamTwin() throws IOException {
        for (String id : shipped()) {
            if (PatternAudit.count(id, "skydock:turbine_engine_controls") == 0) continue;
            assertTrue(Files.exists(PATTERNS.resolve(id + "_steam.json")), id + " has no steam twin");
            assertEquals(id, PatternAudit.steamTwinOf(id + "_steam"));
        }
    }

    // ---- The revised ship table and its helpers ----

    /** One row of the revised ship table: free, every engine one design with its controls to the bow and outlets aft, jets aft / side / lift. */
    static PatternAudit.Audit assertTable(String id, DockTier tier, int width, int height, int length, int cells, double mass, double lift,
                                          String design, int engines, int aft, int side, int liftJets, double speed, double podsKg) {
        PatternAudit.Audit a = PatternAudit.audit(id);
        PatternAudit.assertValid(a, podsKg, ShipPattern.Unlock.NONE);
        assertEquals(tier, a.tier(), id);
        assertEquals(List.of(width, height, length), List.of(a.width(), a.height(), a.length()), id + " core box");
        PatternAudit.assertNear(a.cells(), cells, id + " cells"); PatternAudit.assertNear(a.mass(), mass, id + " mass"); PatternAudit.assertNear(a.lift(), lift, id + " lift");
        assertEquals(engines, a.engines(), id);
        List<PatternAudit.Engine> formed = PatternAudit.engines(id);
        assertEquals(Collections.nCopies(engines, design), formed.stream().map(e -> e.design().id()).toList(), id + " engines");
        assertTrue(formed.stream().allMatch(e -> e.facing() == Direction.NORTH), id + " controls face the bow, outlets aft");
        Map<NozzleJob, Integer> jets = PatternAudit.nozzles(id);
        assertEquals(List.of(aft, side, liftJets), List.of(jets.get(NozzleJob.MAIN), jets.get(NozzleJob.SIDE), jets.get(NozzleJob.LIFT)), id + " jets aft / side / lift");
        PatternAudit.assertNear(PatternAudit.topSpeed(id), speed, id + " speed");
        return a;
    }

    /** A steam twin (R7): its original's tier, box and unlock, steam mediums only, all its thrust through the aft jets, shown only without fuel oil. */
    static PatternAudit.Audit assertTwin(String original, int engines, int aft, int side, int liftJets) {
        String id = original + "_steam";
        PatternAudit.Audit a = PatternAudit.audit(id), o = PatternAudit.audit(original);
        PatternAudit.assertValid(a, 0, o.unlock());
        assertEquals(original, PatternAudit.steamTwinOf(id));
        assertEquals(List.of(o.tier(), o.width(), o.height(), o.length()), List.of(a.tier(), a.width(), a.height(), a.length()), id + " keeps its original's box");
        PatternAudit.assertNear(a.cells(), o.cells(), id + " cells"); PatternAudit.assertNear(a.mass(), o.mass(), id + " mass"); PatternAudit.assertNear(a.lift(), o.lift(), id + " lift");
        assertEquals(Collections.nCopies(engines, "steam_engine_medium"), PatternAudit.engines(id).stream().map(e -> e.design().id()).toList(), id + " engines");
        assertTrue(PatternAudit.engines(id).stream().allMatch(e -> e.facing() == Direction.NORTH), id + " controls face the bow");
        Map<NozzleJob, Integer> jets = PatternAudit.nozzles(id);
        assertEquals(List.of(aft, side, liftJets), List.of(jets.get(NozzleJob.MAIN), jets.get(NozzleJob.SIDE), jets.get(NozzleJob.LIFT)), id + " jets aft / side / lift");
        assertEquals(3.5 * engines, PatternAudit.thrust(id), 1e-9, id + " jets pass the engines' whole thrust");
        assertEquals(10.0, PatternAudit.topSpeed(id), 1e-9, id + " flies at the steam medium's limit");
        if (o.unlock() == ShipPattern.Unlock.NONE) {   // the free catalog's fuel gate
            assertFalse(PatternAudit.visible(original, false), original + " is hidden without fuel oil"); assertTrue(PatternAudit.visible(original, true));
            assertTrue(PatternAudit.visible(id, false), id + " is shown without fuel oil"); assertFalse(PatternAudit.visible(id, true));
        } else {   // a shop twin is never listed in the free catalog; it shows through its original's shop entry
            assertFalse(PatternAudit.visible(id, false), id + " is not a free design"); assertFalse(PatternAudit.visible(id, true));
        }
        return a;
    }

    /** The livery: every listed plating colour appears, and no plate has any other colour. */
    static void assertLivery(String id, String... colours) {
        int total = PatternAudit.count(id, "skydock:riveted_plating"), listed = 0;
        assertTrue(total > 0, id + " has no riveted plating");
        for (String colour : colours) {
            int n = PatternAudit.count(id, "skydock:riveted_plating[color=" + colour + "]");
            assertTrue(n > 0, id + " has no " + colour + " plating");
            listed += n;
        }
        assertEquals(total, listed, id + " has plating outside its livery " + List.of(colours));
    }

    /** A skid ship: its lowest layer is skids only, and every ramp is low enough to reach flat ground once landed (P11: 12 out, 6 down). */
    static void assertLandsOnSkids(String id) {
        List<BlockPos> bottom = PatternAudit.cells(id).keySet().stream().filter(p -> p.getY() == 0).toList();
        assertFalse(bottom.isEmpty(), id + " has no lowest layer");
        assertEquals(new HashSet<>(bottom), new HashSet<>(PatternAudit.find(id, "#skydock:skids").stream().filter(p -> p.getY() == 0).toList()),
                id + " lowest layer is skids only");
        for (BlockPos r : PatternAudit.find(id, "skydock:boarding_ramp")) assertTrue(r.getY() <= 6, id + " ramp at " + r + " reaches flat ground");
    }

    /** The cells of {@code blockState} whose z, from the core's front at z 3, satisfies {@code inRange} (Decisions: north frame). */
    private static List<BlockPos> inZ(String id, String blockState, DoublePredicate inRange) {
        return PatternAudit.find(id, blockState).stream().filter(p -> inRange.test(p.getZ() - 3)).toList();
    }

    /** At the bow: the front quarter of the core. */
    static List<BlockPos> bow(String id, String blockState) { double l = PatternAudit.audit(id).length(); return inZ(id, blockState, z -> z < l / 4); }
    /** At the stern: the last quarter of the core. */
    static List<BlockPos> stern(String id, String blockState) { double l = PatternAudit.audit(id).length(); return inZ(id, blockState, z -> z >= l - l / 4); }
    /** Fore: the front half of the core. */
    static List<BlockPos> fore(String id, String blockState) { double l = PatternAudit.audit(id).length(); return inZ(id, blockState, z -> z < l / 2); }
    /** Aft: the back half of the core. */
    static List<BlockPos> aft(String id, String blockState) { double l = PatternAudit.audit(id).length(); return inZ(id, blockState, z -> z >= l / 2); }

    /** Side jets come in port and starboard pairs: the live SIDE jets split evenly between blowing east and blowing west. */
    static void assertSideJetsPaired(String id) {
        int side = PatternAudit.nozzles(id).get(NozzleJob.SIDE);
        int east = PatternAudit.count(id, "#skydock:nozzles[facing=east]"), west = PatternAudit.count(id, "#skydock:nozzles[facing=west]");
        assertTrue(side > 0 && side % 2 == 0, id + " has " + side + " live side jets");
        assertEquals(List.of(side / 2, side / 2), List.of(east, west), id + " side jets east / west");
    }

    /**
     * Every searchlight can be switched on: a crew member standing aboard sees one of its faces, open to the air, within reach. Any open
     * cell over a floor block counts as a place to stand, a roof or an outer ledge included, whether or not the crew can walk there.
     */
    static void assertSearchlightsReachable(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        for (BlockPos light : PatternAudit.find(id, "skydock:searchlight"))
            assertTrue(reachable(cells, light), id + ": nobody aboard can reach the searchlight at " + light + " to switch it on");
    }

    private static final double REACH = 4.5;

    /** Air, or a carpet a player stands in. */
    private static boolean open(Map<BlockPos, String> cells, BlockPos p) {
        String text = cells.get(p);
        return text == null || text.startsWith("minecraft:") && text.contains("_carpet");
    }

    /** A full block a player can stand on. */
    private static boolean floor(String text) {
        if (text == null) return false;
        String id = text.contains("[") ? text.substring(0, text.indexOf('[')) : text;
        return id.endsWith("_planks") || id.endsWith("_log") || Set.of("skydock:riveted_plating", "skydock:canopy_glass", "skydock:brass_porthole",
                "skydock:lift_cell", "skydock:armour_plate").contains(id);
    }

    private static boolean reachable(Map<BlockPos, String> cells, BlockPos light) {
        Vec3 centre = Vec3.atCenterOf(light);
        for (Direction d : Direction.values()) {
            if (!open(cells, light.relative(d))) continue;
            Vec3 face = centre.add(Vec3.atLowerCornerOf(d.getNormal()).scale(.5));
            for (BlockPos s : BlockPos.betweenClosed(light.offset(-5, -6, -5), light.offset(5, 5, 5))) {
                if (!open(cells, s) || !open(cells, s.above()) || !floor(cells.get(s.below()))) continue;
                Vec3 eye = new Vec3(s.getX() + .5, s.getY() + 1.62, s.getZ() + .5);
                if (eye.distanceTo(face) <= REACH && clear(cells, eye, face, light)) return true;
            }
        }
        return false;
    }

    /** Nothing but air and carpets between the eye and the face. */
    private static boolean clear(Map<BlockPos, String> cells, Vec3 eye, Vec3 face, BlockPos light) {
        for (int i = 1; i < 64; i++) {
            BlockPos q = BlockPos.containing(eye.lerp(face, i / 64.0));
            if (!q.equals(light) && !open(cells, q)) return false;
        }
        return true;
    }

    /** Every instrument panel is mounted on a wall: the cell its back rests against holds a full block. */
    static void assertPanelsMounted(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        for (BlockPos panel : PatternAudit.find(id, "skydock:instrument_panel")) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(panel), "facing"));
            BlockPos wall = panel.relative(facing.getOpposite());
            assertTrue(floor(cells.get(wall)), id + ": the instrument panel at " + panel + " has no wall behind it at " + wall);
        }
    }

    /**
     * Every formed engine's smoke shows: the cell each smoke emitter puffs from, where the engine renderer places it, and every cell above
     * it are empty, so no roof or deck swallows the smoke.
     */
    static void assertSmokeShows(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        for (PatternAudit.Engine e : PatternAudit.engines(id))
            for (BlockPos at : smokeCells(e))
                assertTrue(cells.keySet().stream().noneMatch(q -> q.getX() == at.getX() && q.getZ() == at.getZ() && q.getY() >= at.getY()),
                        id + ": the " + e.design().id() + " at " + e.controller() + " puffs its smoke at " + at + " under the hull");
    }

    /** The cells a formed engine's smoke emitters puff from: each point turned to the facing about the controller cell, as EngineRenderer does. */
    static List<BlockPos> smokeCells(PatternAudit.Engine e) {
        Path file = Path.of("src/main/resources/assets/skydock/skydock_emitters/" + e.design().id() + ".json");
        JsonObject json;
        try { json = JsonParser.parseString(Files.readString(file)).getAsJsonObject(); }
        catch (IOException ex) { throw new UncheckedIOException(ex); }
        List<BlockPos> out = new ArrayList<>();
        for (JsonElement el : json.getAsJsonArray("emitters")) {
            JsonObject m = el.getAsJsonObject();
            if (!m.get("kind").getAsString().equals("smoke")) continue;
            var at = m.getAsJsonArray("at");
            Vector3f v = new Vector3f(at.get(0).getAsFloat(), at.get(1).getAsFloat(), at.get(2).getAsFloat()).div(16).sub(.5f, 0, .5f);
            Axis.YP.rotationDegrees(-e.facing().toYRot()).transform(v).add(.5f, 0, .5f);
            out.add(BlockPos.containing(e.controller().getX() + v.x, e.controller().getY() + v.y, e.controller().getZ() + v.z));
        }
        return out;
    }

    /** The face-connected groups of {@code cells}, ordered by their lowest x. */
    static List<Set<BlockPos>> faceGroups(Collection<BlockPos> cells) {
        Set<BlockPos> left = new HashSet<>(cells);
        List<Set<BlockPos>> groups = new ArrayList<>();
        while (!left.isEmpty()) {
            BlockPos start = left.iterator().next();
            Set<BlockPos> group = new HashSet<>(List.of(start));
            left.remove(start);
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(group);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                for (Direction d : Direction.values()) if (left.remove(p.relative(d))) { group.add(p.relative(d)); queue.add(p.relative(d)); }
            }
            groups.add(group);
        }
        groups.sort(Comparator.comparingInt(g -> g.stream().mapToInt(BlockPos::getX).min().orElseThrow()));
        return groups;
    }

    /** The Chebyshev distance: the largest of the three axis distances, as the envelope pop radius measures it. */
    static int chebyshev(BlockPos a, BlockPos b) {
        return Math.max(Math.abs(a.getX() - b.getX()), Math.max(Math.abs(a.getY() - b.getY()), Math.abs(a.getZ() - b.getZ())));
    }

    // ---- The designs ----

    @Test void gullCourierLandsOnItsSkidsAndCarriesOnePod() {
        String id = "gull_courier";
        PatternAudit.Audit a = assertTable(id, DockTier.SCOUT, 9, 8, 17, 490, 7_100, 8_000, "steam_engine_small", 1, 1, 2, 0, 9.6, 40);
        assertEquals(4, a.parts().get(HullStats.Part.SKID)); assertLandsOnSkids(id);
        assertEquals(8, PatternAudit.count(id, "skydock:lift_cell"));
        assertEquals(1, a.parts().get(HullStats.Part.BUNKER)); assertSideJetsPaired(id);
        assertEquals(1, PatternAudit.count(id, "skydock:boarding_ramp")); assertEquals(1, stern(id, "skydock:boarding_ramp[facing=south]").size());
        assertEquals(1, a.clamps());
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst(), clamp = PatternAudit.find(id, "skydock:mooring_clamp").getFirst();
        assertTrue(helm.distManhattan(clamp) <= 2, "the clamp sits beside the helm, so the courier moors on its skids");
        Map<BlockPos, String> cells = PatternAudit.cells(id); Set<BlockPos> decorative = new HashSet<>(PatternAudit.find(id, "#skydock:decorations"));
        assertTrue(cells.keySet().stream().filter(deck -> !decorative.contains(deck)).map(BlockPos::above).anyMatch(p -> !cells.containsKey(p)
                && cells.keySet().stream().noneMatch(q -> q.getX() == p.getX() && q.getZ() == p.getZ() && q.getY() > p.getY())
                && Direction.Plane.HORIZONTAL.stream().allMatch(d -> cells.containsKey(p.relative(d)))
                && Direction.Plane.HORIZONTAL.stream().filter(d -> cells.get(p.relative(d)).startsWith("skydock:timber_railing")).count() >= 2),
                "an open railed deck cell for the pod");   // air on a hull cell, nothing above it, walled on four sides, at least two of them railings
        assertLivery(id, "white", "teal");
        assertSearchlightsReachable(id);
    }

    @Test void lanternMothFliesOnEnvelopeWingsAndLightsTheNight() {
        String id = "lantern_moth"; int centre = (32 - 15) / 2 + 15 / 2;
        PatternAudit.Audit a = assertTable(id, DockTier.SCOUT, 15, 11, 19, 820, 8_000, 12_000, "steam_engine_small", 1, 1, 0, 2, 9.6, 0);
        assertEquals(1, a.parts().get(HullStats.Part.BUNKER));
        assertEquals(8, a.parts().get(HullStats.Part.ENVELOPE));
        List<Set<BlockPos>> lobes = faceGroups(PatternAudit.find(id, "skydock:aether_envelope"));
        assertEquals(List.of(4, 4), lobes.stream().map(Set::size).toList(), "two lobes of four envelopes");
        assertTrue(lobes.get(0).stream().allMatch(p -> p.getX() < centre) && lobes.get(1).stream().allMatch(p -> p.getX() > centre), "one lobe each side");
        assertTrue(lobes.get(0).stream().allMatch(p -> lobes.get(1).stream().allMatch(q -> chebyshev(p, q) > 2)), "a pop in one lobe never reaches the other");
        List<BlockPos> liftJets = PatternAudit.find(id, "skydock:steam_jet[facing=down]");
        assertTrue(liftJets.stream().anyMatch(p -> p.getX() < centre) && liftJets.stream().anyMatch(p -> p.getX() > centre), "a lift jet under each lobe");
        assertEquals(2, PatternAudit.count(id, "skydock:searchlight[facing=north]")); assertEquals(2, PatternAudit.count(id, "skydock:searchlight"));
        List<BlockPos> bowLights = bow(id, "skydock:searchlight");
        assertTrue(PatternAudit.find(id, "skydock:searchlight").stream().anyMatch(belly -> belly.getY() == 0 && bowLights.stream().anyMatch(b -> !b.equals(belly))),
                "one searchlight at the bow and another on the belly, in the keel layer");
        for (String colour : List.of("red", "green", "white")) assertEquals(1, PatternAudit.count(id, "skydock:running_light[color=" + colour + "]"), colour);
        assertEquals(3, PatternAudit.count(id, "skydock:running_light"));
        BlockPos red = PatternAudit.find(id, "skydock:running_light[color=red]").getFirst(), green = PatternAudit.find(id, "skydock:running_light[color=green]").getFirst(),
                white = PatternAudit.find(id, "skydock:running_light[color=white]").getFirst();
        assertTrue(red.getX() < centre, "red to port"); assertTrue(green.getX() > centre, "green to starboard");
        assertTrue(white.getY() > Math.max(red.getY(), green.getY()), "the white masthead light is the highest");
        assertTrue(PatternAudit.count(id, "skydock:brass_lantern") >= 8, "lanterns along the rails");
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst();
        assertTrue(PatternAudit.find(id, "skydock:instrument_panel").stream().anyMatch(p -> p.distManhattan(helm) <= 3), "an instrument panel at the helm");
        assertPanelsMounted(id);
        Set<BlockPos> canvas = new HashSet<>(PatternAudit.find(id, "skydock:canvas_awning")), engine = new HashSet<>(PatternAudit.find(id, "skydock:steam_engine_small"));
        assertTrue(canvas.stream().allMatch(p -> canvas.contains(new BlockPos(2 * centre - p.getX(), p.getY(), p.getZ()))), "the canvas is symmetric port and starboard");
        assertTrue(canvas.stream().noneMatch(p -> engine.contains(p.below())), "no canvas rests on the engine, over its vents and stack");
        assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
        assertLivery(id, "blue");
        assertSearchlightsReachable(id);
    }

    @Test void zephyrYachtCarriesItsSaloonBellAndDragon() {
        String id = "zephyr_yacht";
        PatternAudit.Audit a = assertTable(id, DockTier.BRIG, 15, 13, 31, 1_830, 23_000, 30_000, "turbine_engine_medium", 1, 2, 2, 0, 11.0, 0);
        assertEquals(1, a.parts().get(HullStats.Part.OIL_TANK)); assertSideJetsPaired(id);
        for (String glass : List.of("skydock:canopy_glass", "skydock:canopy_glass_slab", "skydock:canopy_glass_stairs")) assertTrue(PatternAudit.count(id, glass) > 0, glass);
        assertEquals(12, PatternAudit.count(id, "skydock:brass_porthole"));
        assertEquals(1, PatternAudit.count(id, "#minecraft:beds[part=head]"));
        assertTrue(PatternAudit.count(id, "#minecraft:wool_carpets") > 0); assertTrue(PatternAudit.count(id, "minecraft:bookshelf") > 0);
        assertEquals(1, PatternAudit.count(id, "skydock:ships_bell")); assertEquals(1, fore(id, "skydock:ships_bell").size());
        assertEquals(1, PatternAudit.count(id, "skydock:nameplate")); assertEquals(1, stern(id, "skydock:nameplate").size());
        assertEquals(1, PatternAudit.count(id, "skydock:figurehead")); assertEquals(1, bow(id, "skydock:figurehead[design=dragon]").size());
        assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
        assertTrue(PatternAudit.count(id, "skydock:timber_railing") > 0, "brass rails are timber railings (Decisions)");
        assertLivery(id, "white", "teal");
        assertPanelsMounted(id);
    }

    @Test void zephyrYachtHasASteamTwinForPacksWithoutOil() {
        PatternAudit.Audit a = assertTwin("zephyr_yacht", 1, 2, 2, 0);
        assertEquals(1, a.parts().get(HullStats.Part.BUNKER)); assertEquals(0, a.parts().get(HullStats.Part.OIL_TANK));
        assertEquals(1, PatternAudit.count("zephyr_yacht_steam", "skydock:figurehead[design=dragon]")); assertLivery("zephyr_yacht_steam", "white", "teal");
    }

    @Test void prospectorLandsAtTheDigWithItsWorkshop() {
        String id = "prospector";
        PatternAudit.Audit a = assertTable(id, DockTier.BRIG, 19, 13, 27, 2_430, 30_400, 36_000, "steam_engine_medium", 1, 2, 0, 4, 10.0, 4 * 40);
        assertEquals(1, a.parts().get(HullStats.Part.BUNKER));
        assertTrue(PatternAudit.find(id, "skydock:steam_jet[facing=down]").stream().allMatch(p -> p.getY() >= 1), "lift jets clear of the skid layer");
        assertEquals(6, a.parts().get(HullStats.Part.SKID)); assertLandsOnSkids(id);
        assertEquals(0, a.parts().get(HullStats.Part.ENVELOPE), "lift-cell envelopes");
        assertEquals(2, PatternAudit.count(id, "skydock:boarding_ramp"));
        assertEquals(1, PatternAudit.count(id, "skydock:boarding_ramp[facing=west]"), "port ramp"); assertEquals(1, stern(id, "skydock:boarding_ramp[facing=south]").size());
        assertEquals(1, PatternAudit.count(id, "skydock:chart_table"));
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst();
        assertTrue(PatternAudit.find(id, "skydock:chart_table").getFirst().distManhattan(helm) <= 4, "the chart table is in the wheelhouse");
        assertEquals(8, PatternAudit.count(id, "minecraft:barrel")); assertEquals(4, PatternAudit.count(id, "minecraft:chest"));
        for (String station : List.of("minecraft:furnace", "minecraft:blast_furnace", "minecraft:crafting_table")) assertEquals(1, PatternAudit.count(id, station), station);
        Map<BlockPos, String> cells = PatternAudit.cells(id); List<BlockPos> stacks = PatternAudit.find(id, "skydock:smokestack");
        assertFalse(stacks.isEmpty());
        for (BlockPos s : stacks) if (!stacks.contains(s.above()))
            assertTrue(cells.keySet().stream().noneMatch(q -> q.getX() == s.getX() && q.getZ() == s.getZ() && q.getY() > s.getY()), "smokestack top " + s + " is open to the sky");
        assertEquals(2, a.clamps()); assertEquals(1, fore(id, "skydock:mooring_clamp").size()); assertEquals(1, aft(id, "skydock:mooring_clamp").size());
        assertLivery(id, "yellow", "black");
    }

    @Test void lifelineTenderHangsNetsThatCatchDriftingPods() {
        String id = "lifeline_tender";
        PatternAudit.Audit a = assertTable(id, DockTier.CRUISER, 21, 15, 37, 4_060, 52_500, 70_000, "turbine_engine_large", 1, 3, 2, 4, 11.6, 0);
        assertEquals(1, a.parts().get(HullStats.Part.OIL_TANK)); assertSideJetsPaired(id);
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        List<BlockPos> nets = PatternAudit.find(id, "skydock:rope_net"); int centre = (64 - 21) / 2 + 21 / 2, sternRow = 3 + 37 - 3;
        // only nets a drifting pod can reach: nothing of the hull outboard of them
        assertTrue(nets.stream().filter(p -> p.getX() < centre && !cells.containsKey(p.west())).count() >= 24, "port nets");
        assertTrue(nets.stream().filter(p -> p.getX() > centre && !cells.containsKey(p.east())).count() >= 24, "starboard nets");
        assertTrue(nets.stream().filter(p -> p.getZ() >= sternRow && !cells.containsKey(p.south()) && Math.abs(p.getX() - centre) <= 21 / 2 - 2).count() >= 9, "stern net");
        Set<BlockPos> white = new HashSet<>(PatternAudit.find(id, "skydock:riveted_plating[color=white]")), red = new HashSet<>(PatternAudit.find(id, "skydock:riveted_plating[color=red]"));
        assertTrue(white.stream().anyMatch(c -> {
            List<BlockPos> cross = List.of(c, c.above(), c.below(), c.north(), c.south());
            return white.containsAll(cross) && red.containsAll(List.of(c.above().north(), c.above().south(), c.below().north(), c.below().south()))
                    && (cross.stream().noneMatch(p -> cells.containsKey(p.west())) || cross.stream().noneMatch(p -> cells.containsKey(p.east())));
        }), "a white cross panel on red, on an outer side");
        assertEquals(3, PatternAudit.count(id, "skydock:searchlight"));
        assertTrue(PatternAudit.count(id, "skydock:running_light[color=red]") > 0); assertTrue(PatternAudit.count(id, "skydock:running_light[color=green]") > 0);
        assertEquals(2, PatternAudit.count(id, "skydock:boarding_ramp"));
        assertTrue(PatternAudit.find(id, "skydock:rope_ladder").stream().collect(Collectors.groupingBy(p -> p.getX() * 1000 + p.getZ(), Collectors.counting()))
                .values().stream().anyMatch(n -> n >= 4), "a rope-ladder well");
        assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
        assertLivery(id, "red", "white");
    }

    @Test void lifelineTenderHasASteamTwinForPacksWithoutOil() {
        PatternAudit.Audit a = assertTwin("lifeline_tender", 2, 4, 2, 4);
        assertEquals(1, a.parts().get(HullStats.Part.BUNKER));
        assertEquals(PatternAudit.count("lifeline_tender", "skydock:rope_net"), PatternAudit.count("lifeline_tender_steam", "skydock:rope_net"), "the same nets");
    }

    @Test void horizonSurveyorCarriesTwoOilTanksForLongRange() {
        String id = "horizon_surveyor";
        PatternAudit.Audit a = assertTable(id, DockTier.CRUISER, 21, 16, 41, 4_460, 58_500, 80_000, "turbine_engine_large", 1, 3, 2, 0, 11.6, 0);
        assertEquals(2, a.parts().get(HullStats.Part.OIL_TANK)); assertEquals(0, a.parts().get(HullStats.Part.BUNKER)); assertSideJetsPaired(id);
        assertEquals(1, PatternAudit.count(id, "skydock:chart_table")); assertTrue(PatternAudit.count(id, "skydock:instrument_panel") >= 2);
        assertTrue(PatternAudit.count(id, "skydock:canopy_glass") + PatternAudit.count(id, "skydock:canopy_glass_slab") + PatternAudit.count(id, "skydock:canopy_glass_stairs") > 0, "an observation canopy");
        assertEquals(4, PatternAudit.count(id, "#minecraft:beds[part=head]"), "four bunks");
        assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
        assertLivery(id, "teal", "brass");
    }

    @Test void horizonSurveyorSteamTwinFeedsThreeBunkersFromOneHopperLine() {
        String id = "horizon_surveyor_steam";
        PatternAudit.Audit a = assertTwin("horizon_surveyor", 2, 4, 2, 0);
        assertEquals(3, a.parts().get(HullStats.Part.BUNKER)); assertEquals(0, a.parts().get(HullStats.Part.OIL_TANK));
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> hoppers = new HashSet<>(PatternAudit.find(id, "minecraft:hopper")), bunkers = new HashSet<>(PatternAudit.find(id, "skydock:fuel_bunker"));
        Function<BlockPos, BlockPos> into = p -> p.relative(Direction.byName(Objects.requireNonNullElse(PatternAudit.property(cells.get(p), "facing"), "down")));
        assertTrue(hoppers.stream().map(into).collect(Collectors.toSet()).containsAll(bunkers), "a hopper points into every bunker");
        assertTrue(hoppers.stream().allMatch(p -> hoppers.contains(into.apply(p)) || bunkers.contains(into.apply(p))), "every hopper passes fuel along the line");
        assertEquals(1, hoppers.stream().filter(p -> hoppers.stream().noneMatch(q -> into.apply(q).equals(p)) && !hoppers.contains(p.above()) && !bunkers.contains(p.above())).count(),
                "one intake: the only hopper that no hopper feeds and no hopper or bunker sits above");
        assertEquals(4, PatternAudit.count(id, "#minecraft:beds[part=head]"), "the same four bunks");
        assertLivery(id, "teal", "brass");
    }

    /** R7: with or without fuel oil, every tier keeps a free design on the dock list. */
    @Test void everyTierKeepsAFreeDesignWithOrWithoutFuelOil() throws IOException {
        Map<DockTier, List<String>> ids = new EnumMap<>(DockTier.class);
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/data/skydock/skydock_patterns"))) {
            for (Path file : files.sorted().toList()) { String id = file.getFileName().toString().replace(".json", ""); ids.computeIfAbsent(PatternAudit.audit(id).tier(), t -> new ArrayList<>()).add(id); }
        }
        for (DockTier tier : List.of(DockTier.values()))
            for (boolean oil : List.of(true, false))
                assertTrue(ids.getOrDefault(tier, List.of()).stream().anyMatch(id -> PatternAudit.visible(id, oil)), tier + (oil ? " with" : " without") + " fuel oil");
    }
}
