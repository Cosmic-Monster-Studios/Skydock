package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Axis;
import dev.skydock.ship.HullStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The free scouts, brigs and cruisers each carry what makes them the ship they are; {@link FleetAuditTest} holds what they share. */
class CivilShipsAuditTest {
    /** The middle of a ship's box across the dock, which its odd width puts in the middle of a cell. */
    static int centre(String id) { PatternAudit.Audit a = PatternAudit.audit(id); return (a.tier().width - a.width()) / 2 + a.width() / 2; }

    /** The livery: every listed plating color appears, and no plate has any other color but brass, every yard's trim. */
    static void assertLivery(String id, String... colours) {
        int total = PatternAudit.count(id, "skydock:riveted_plating"), listed = List.of(colours).contains("brass") ? 0 : PatternAudit.count(id, "skydock:riveted_plating[color=brass]");
        assertTrue(total > 0, id + " has no riveted plating");
        for (String colour : colours) {
            int n = PatternAudit.count(id, "skydock:riveted_plating[color=" + colour + "]");
            assertTrue(n > 0, id + " has no " + colour + " plating");
            listed += n;
        }
        assertEquals(total, listed, id + " has plating outside its livery " + List.of(colours));
    }

    /** A skid ship: it stands on its skids, with only rope ladders beside them, and every ramp is low enough to reach flat ground once landed, 12 blocks out and 6 down. */
    static void assertLandsOnSkids(String id) {
        List<BlockPos> bottom = PatternAudit.cells(id).entrySet().stream()
                .filter(e -> e.getKey().getY() == 0 && !e.getValue().startsWith("skydock:rope_ladder")).map(Map.Entry::getKey).toList();
        assertFalse(bottom.isEmpty(), id + " has no lowest layer");
        assertEquals(new HashSet<>(bottom), new HashSet<>(PatternAudit.find(id, "#skydock:skids").stream().filter(p -> p.getY() == 0).toList()),
                id + " lowest layer is skids and rope ladders only");
        for (BlockPos r : PatternAudit.find(id, "skydock:boarding_ramp")) assertTrue(r.getY() <= 6, id + " ramp at " + r + " reaches flat ground");
    }

    /** The cells of {@code blockState} whose z, from the core's front at z 3, satisfies {@code inRange}. */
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
        assertTrue(PatternAudit.count(id, "#skydock:skids") >= 4); assertLandsOnSkids(id);
        assertEquals(1, stern(id, "skydock:boarding_ramp[facing=south]").size(), "the stern ramp");
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst();
        assertTrue(PatternAudit.find(id, "skydock:mooring_clamp").stream().anyMatch(c -> helm.distManhattan(c) <= 3), "a clamp beside the helm, so the courier moors on its skids");
        Map<BlockPos, String> cells = PatternAudit.cells(id); Set<BlockPos> decorative = new HashSet<>(PatternAudit.find(id, "#skydock:decorations"));
        assertTrue(cells.keySet().stream().filter(deck -> !decorative.contains(deck)).map(BlockPos::above).anyMatch(p -> !cells.containsKey(p)
                && cells.keySet().stream().noneMatch(q -> q.getX() == p.getX() && q.getZ() == p.getZ() && q.getY() > p.getY())
                && Direction.Plane.HORIZONTAL.stream().allMatch(d -> cells.containsKey(p.relative(d)))
                && Direction.Plane.HORIZONTAL.stream().filter(d -> cells.get(p.relative(d)).startsWith("skydock:timber_railing")).count() >= 2),
                "an open railed deck cell for the pod");   // air on a hull cell, nothing above it, walled on four sides, at least two of them railings
        assertLivery(id, "white", "teal", "black");
    }

    /**
     * The Gull Courier is many a crew's first ship: eight lift cells hold it up, it takes a third of the blocks of any other a new crew can build,
     * and none of them is deepslate, which many floating islands lack.
     */
    @Test void gullCourierIsCheapEnoughForAFirstShip() {
        String id = "gull_courier";
        Collection<String> cells = PatternAudit.cells(id).values();
        int items = cells.stream().mapToInt(s -> s.contains("type=double") ? 2 : 1).sum();   // a double slab costs two
        assertEquals(8, PatternAudit.count(id, "skydock:lift_cell"), "lift cells");
        assertTrue(items <= 450, items + " blocks to gather, decorations and all");
        assertEquals(List.of(), cells.stream().filter(s -> s.contains("deepslate")).distinct().toList(), "blocks from deep under the ground");
    }

    @Test void lanternMothFliesOnEnvelopeWingsAndLightsTheNight() {
        String id = "lantern_moth"; int centre = centre(id);
        List<Set<BlockPos>> lobes = faceGroups(PatternAudit.find(id, "skydock:aether_envelope"));
        assertEquals(2, lobes.size(), "two lobes of envelopes");
        assertEquals(lobes.get(0).size(), lobes.get(1).size(), "as many envelopes in each lobe");
        assertTrue(lobes.get(0).stream().allMatch(p -> p.getX() < centre) && lobes.get(1).stream().allMatch(p -> p.getX() > centre), "one lobe each side");
        assertTrue(lobes.get(0).stream().allMatch(p -> lobes.get(1).stream().allMatch(q -> chebyshev(p, q) > 2)), "a pop in one lobe never reaches the other");
        List<BlockPos> liftJets = PatternAudit.find(id, "skydock:steam_jet[facing=down]");
        assertTrue(liftJets.stream().anyMatch(p -> p.getX() < centre) && liftJets.stream().anyMatch(p -> p.getX() > centre), "a lift jet under each wing");
        assertTrue(bow(id, "skydock:searchlight[facing=north]").size() >= 2, "two searchlights for eyes");
        for (String colour : List.of("red", "green", "white")) assertTrue(PatternAudit.count(id, "skydock:running_light[color=" + colour + "]") > 0, colour);
        int red = PatternAudit.find(id, "skydock:running_light[color=red]").stream().mapToInt(BlockPos::getY).max().orElseThrow(),
                green = PatternAudit.find(id, "skydock:running_light[color=green]").stream().mapToInt(BlockPos::getY).max().orElseThrow();
        assertTrue(PatternAudit.find(id, "skydock:running_light[color=white]").stream().anyMatch(white -> white.getY() > Math.max(red, green)), "a white masthead light above the others");
        assertTrue(PatternAudit.count(id, "skydock:brass_lantern") >= 8, "lanterns along the rails");
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst();
        assertTrue(PatternAudit.find(id, "skydock:instrument_panel").stream().anyMatch(p -> p.distManhattan(helm) <= 3), "an instrument panel at the helm");
        assertFalse(fore(id, "skydock:mooring_clamp").isEmpty());
        assertLivery(id, "blue");
    }

    @Test void zephyrYachtCarriesItsSaloonBellAndDragon() {
        for (String id : List.of("zephyr_yacht", "zephyr_yacht_steam")) {
            for (String glass : List.of("skydock:canopy_glass", "skydock:canopy_glass_slab", "skydock:canopy_glass_stairs")) assertTrue(PatternAudit.count(id, glass) > 0, glass);
            assertTrue(PatternAudit.count(id, "skydock:brass_porthole") >= 12);
            assertTrue(PatternAudit.count(id, "#minecraft:beds[part=head]") >= 1);
            assertTrue(PatternAudit.count(id, "#minecraft:wool_carpets") > 0); assertTrue(PatternAudit.count(id, "minecraft:bookshelf") > 0);
            assertEquals(1, fore(id, "skydock:ships_bell").size(), "the bell stands forward");
            assertEquals(1, stern(id, "skydock:nameplate").size(), "her name is on the stern");
            assertEquals(1, bow(id, "skydock:figurehead[design=dragon]").size(), "a dragon at the bow");
            assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
            assertLivery(id, "white", "teal");
        }
    }

    @Test void prospectorLandsAtTheDigWithItsWorkshop() {
        String id = "prospector";
        assertTrue(PatternAudit.find(id, "skydock:steam_jet[facing=down]").stream().allMatch(p -> p.getY() >= 1), "lift jets clear of the skid layer");
        assertTrue(PatternAudit.count(id, "#skydock:skids") >= 6); assertLandsOnSkids(id);
        assertEquals(1, PatternAudit.count(id, "skydock:boarding_ramp[facing=west]"), "port ramp"); assertEquals(1, stern(id, "skydock:boarding_ramp[facing=south]").size(), "stern ramp");
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst();
        assertTrue(PatternAudit.find(id, "skydock:chart_table").stream().anyMatch(p -> p.distManhattan(helm) <= 4), "a chart table in the wheelhouse");
        assertTrue(PatternAudit.count(id, "minecraft:barrel") >= 8); assertTrue(PatternAudit.count(id, "minecraft:chest") >= 4);
        for (String station : List.of("minecraft:furnace", "minecraft:blast_furnace", "minecraft:crafting_table")) assertTrue(PatternAudit.count(id, station) >= 1, station);
        assertFalse(fore(id, "skydock:mooring_clamp").isEmpty()); assertFalse(aft(id, "skydock:mooring_clamp").isEmpty());
        assertLivery(id, "yellow", "black");
    }

    @Test void lifelineTenderHangsNetsThatCatchDriftingPods() {
        for (String id : List.of("lifeline_tender", "lifeline_tender_steam")) {
            Map<BlockPos, String> cells = PatternAudit.cells(id); PatternAudit.Audit a = PatternAudit.audit(id);
            List<BlockPos> nets = PatternAudit.find(id, "skydock:rope_net"); int centre = centre(id);
            // only nets a drifting pod can reach: nothing of the hull outboard of them
            assertTrue(nets.stream().filter(p -> p.getX() < centre && !cells.containsKey(p.west())).count() >= 24, "port nets");
            assertTrue(nets.stream().filter(p -> p.getX() > centre && !cells.containsKey(p.east())).count() >= 24, "starboard nets");
            assertTrue(nets.stream().filter(p -> p.getZ() >= a.length() * 3 / 4 && !cells.containsKey(p.south()) && Math.abs(p.getX() - centre) <= a.width() / 2 - 2).count() >= 9, "stern net");
            Set<BlockPos> white = new HashSet<>(PatternAudit.find(id, "skydock:riveted_plating[color=white]")), red = new HashSet<>(PatternAudit.find(id, "skydock:riveted_plating[color=red]"));
            for (Direction side : List.of(Direction.WEST, Direction.EAST)) assertTrue(white.stream().anyMatch(c -> {
                List<BlockPos> cross = List.of(c, c.above(), c.below(), c.north(), c.south());
                return white.containsAll(cross) && red.containsAll(List.of(c.above().north(), c.above().south(), c.below().north(), c.below().south())) && cross.stream().noneMatch(p -> cells.containsKey(p.relative(side)));
            }), "a white cross on red on the " + side + " side");
            assertTrue(PatternAudit.count(id, "skydock:searchlight") >= 3);
            assertTrue(PatternAudit.count(id, "skydock:running_light[color=red]") > 0); assertTrue(PatternAudit.count(id, "skydock:running_light[color=green]") > 0);
            assertEquals(2, PatternAudit.count(id, "skydock:boarding_ramp"));
            assertTrue(PatternAudit.find(id, "skydock:rope_ladder").stream().collect(Collectors.groupingBy(p -> p.getX() * 1000 + p.getZ(), Collectors.counting()))
                    .values().stream().anyMatch(n -> n >= 4), "a rope-ladder well");
            assertTrue(PatternAudit.count(id, "#minecraft:beds[part=head]") >= 4, "a sick bay");
            assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
            assertLivery(id, "red", "white");
        }
    }

    @Test void horizonSurveyorCarriesFuelForLongRangeAndAnObservatory() {
        for (String id : List.of("horizon_surveyor", "horizon_surveyor_steam")) {
            assertTrue(PatternAudit.count(id, "skydock:chart_table") >= 1); assertTrue(PatternAudit.count(id, "skydock:instrument_panel") >= 2);
            assertTrue(PatternAudit.count(id, "skydock:canopy_glass") + PatternAudit.count(id, "skydock:canopy_glass_slab") + PatternAudit.count(id, "skydock:canopy_glass_stairs") > 0, "an observation canopy");
            assertTrue(PatternAudit.count(id, "#minecraft:beds[part=head]") >= 4, "four bunks");
            assertFalse(bow(id, "skydock:mooring_clamp").isEmpty());
            assertLivery(id, "teal", "brass");
        }
        assertEquals(2, PatternAudit.audit("horizon_surveyor").parts().get(HullStats.Part.OIL_TANK));
    }

    @Test void horizonSurveyorSteamTwinFeedsThreeBunkersFromOneHopperLine() {
        String id = "horizon_surveyor_steam";
        assertEquals(3, PatternAudit.audit(id).parts().get(HullStats.Part.BUNKER));
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> hoppers = new HashSet<>(PatternAudit.find(id, "minecraft:hopper")), bunkers = new HashSet<>(PatternAudit.find(id, "skydock:fuel_bunker"));
        Function<BlockPos, BlockPos> into = p -> p.relative(Direction.byName(Objects.requireNonNullElse(PatternAudit.property(cells.get(p), "facing"), "down")));
        assertTrue(hoppers.stream().map(into).collect(Collectors.toSet()).containsAll(bunkers), "a hopper points into every bunker");
        assertTrue(hoppers.stream().allMatch(p -> hoppers.contains(into.apply(p)) || bunkers.contains(into.apply(p))), "every hopper passes fuel along the line");
        assertEquals(1, hoppers.stream().filter(p -> hoppers.stream().noneMatch(q -> into.apply(q).equals(p)) && !hoppers.contains(p.above()) && !bunkers.contains(p.above())).count(),
                "one intake: the only hopper that no hopper feeds and no hopper or bunker sits above");
    }
}
