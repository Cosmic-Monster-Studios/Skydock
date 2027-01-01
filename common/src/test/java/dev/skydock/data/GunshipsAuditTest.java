package dev.skydock.data;

import dev.skydock.client.EffectMath;
import dev.skydock.engine.EngineDesign;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shop gunships, the Ironclad Monitor and the Bastion, and their steam twins: armor, batteries, drives and funnels. */
class GunshipsAuditTest {
    private static final String MONITOR = "ironclad_monitor", BASTION = "bastion";

    /** FLANK speed with every engine at full thrust (all under their jets' capacity) and the best engine's limit. */
    private static double flankSpeed(PatternAudit.Audit a, double thrust, double bestLimit) {
        return Math.min(bestLimit * 20 * Telegraph.FLANK_SPEED, 8 * thrust * Telegraph.FLANK_THRUST / FlightDynamics.inertia(a.mass()));
    }

    /** What may stand at the edge of an armored row besides a plate: the fittings that belong on a hull's side, a postern's door, and the brass round a gun port. */
    private static final List<String> FITTINGS = List.of("#skydock:cannons", "#skydock:nozzles", "#skydock:stabilisers", "#skydock:rudders",
            "skydock:searchlight", "skydock:mooring_clamp", "skydock:rope_ladder", "minecraft:dark_oak_door", "skydock:riveted_plating[color=brass]");

    /** Every row from the keel to just under the gun deck ends in armor plate (or a fitting) on both sides, decorations aside. */
    private static void assertArmouredSides(String id) {
        int deck = PatternAudit.find(id, "skydock:aether_cannon").stream().mapToInt(BlockPos::getY).min().orElseThrow() - 3;
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> decorations = new HashSet<>(PatternAudit.find(id, "#skydock:decorations"));
        Set<BlockPos> allowed = new HashSet<>(PatternAudit.find(id, "skydock:armour_plate"));
        for (String fitting : FITTINGS) allowed.addAll(PatternAudit.find(id, fitting));
        for (int y = 0; y <= deck; y++) {
            for (int z = 3; z < 3 + PatternAudit.audit(id).length(); z++) {
                final int yy = y, zz = z;
                List<BlockPos> row = cells.keySet().stream().filter(p -> p.getY() == yy && p.getZ() == zz && !decorations.contains(p)).toList();
                if (row.isEmpty()) continue;
                BlockPos port = row.stream().min((a, b) -> Integer.compare(a.getX(), b.getX())).orElseThrow();
                BlockPos starboard = row.stream().max((a, b) -> Integer.compare(a.getX(), b.getX())).orElseThrow();
                assertTrue(allowed.contains(port), id + ": the port side at y " + y + ", z " + z + " is " + cells.get(port) + ", not armour");
                assertTrue(allowed.contains(starboard), id + ": the starboard side at y " + y + ", z " + z + " is " + cells.get(starboard) + ", not armour");
            }
        }
    }

    @Test void ironcladMonitorMatchesItsDesign() {
        for (String id : List.of(MONITOR, MONITOR + "_steam")) {
            PatternAudit.Audit a = PatternAudit.audit(id);
            assertEquals(2, PatternAudit.count(id, "skydock:aether_cannon[facing=west]"), "two to port");
            assertEquals(2, PatternAudit.count(id, "skydock:aether_cannon[facing=east]"), "two to starboard");
            assertEquals(2, a.parts().get(HullStats.Part.STABILISER));
            assertTrue(a.parts().get(HullStats.Part.ARMOUR) >= 650, "full side armour");
            assertArmouredSides(id);
            assertTrue(PatternAudit.count(id, "skydock:riveted_plating[color=black]") > 0, "gunmetal and black");
            List<BlockPos> brass = PatternAudit.find(id, "skydock:riveted_plating[color=brass]");
            for (BlockPos g : PatternAudit.find(id, "skydock:aether_cannon"))
                assertTrue(brass.stream().filter(b -> b.getX() == g.getX() && Math.abs(b.getZ() - g.getZ()) <= 2 && Math.abs(b.getY() - g.getY()) <= 2).count() >= 8, "a brass frame round the gun port at " + g);
            assertEquals(2, PatternAudit.count(id, "skydock:searchlight"));
        }
    }

    @Test void bastionMatchesItsDesign() {
        for (String id : List.of(BASTION, BASTION + "_steam")) {
            PatternAudit.Audit a = PatternAudit.audit(id);
            for (String facing : List.of("north", "south", "west", "east"))
                assertEquals(3, PatternAudit.count(id, "skydock:aether_cannon[facing=" + facing + "]"), facing + " battery");
            assertEquals(4, a.parts().get(HullStats.Part.STABILISER)); assertEquals(2, a.parts().get(HullStats.Part.RUDDER));
            assertTrue(a.parts().get(HullStats.Part.ARMOUR) >= 2_000, "armour enough for a fortress");
            assertArmouredSides(id);
            assertEquals(4, PatternAudit.count(id, "skydock:searchlight")); assertEquals(2, PatternAudit.count(id, "skydock:nameplate"));
            assertEquals(1, PatternAudit.count(id, "skydock:figurehead[design=dragon]"));
            double middle = 3 + a.length() / 2.0;
            assertEquals(2, a.clamps()); assertEquals(1, PatternAudit.find(id, "skydock:mooring_clamp").stream().filter(p -> p.getZ() < middle).count(), "one clamp fore and one aft");
        }
        PatternAudit.assertNear(flankSpeed(PatternAudit.audit(BASTION), PatternAudit.thrust(BASTION), EngineDesign.byId("aether_engine_large").orElseThrow().maxSpeed()), 13.7, "flank speed");
    }

    @Test void drivesMatchTheEngineDesign() {
        // id, then aft / side jets per era, then fuel stores
        record Drive(String id, Map<String, Integer> aft, Map<String, Integer> side, int oilTanks, int racks, int bunkers) {}
        for (Drive d : List.of(
                new Drive(MONITOR, Map.of("exhaust_jet", 4), Map.of("exhaust_jet", 2), 1, 0, 0),
                new Drive(MONITOR + "_steam", Map.of("steam_jet", 6), Map.of("steam_jet", 2), 0, 0, 2),
                new Drive(BASTION, Map.of("aether_jet", 3, "exhaust_jet", 3), Map.of("aether_jet", 2, "exhaust_jet", 2), 1, 1, 0),
                new Drive(BASTION + "_steam", Map.of("aether_jet", 3, "steam_jet", 4), Map.of("aether_jet", 2, "steam_jet", 2), 0, 1, 2))) {
            PatternAudit.Audit a = PatternAudit.audit(d.id());
            d.aft().forEach((jet, n) -> assertEquals(n, PatternAudit.count(d.id(), "skydock:" + jet + "[facing=south]"), d.id() + ": aft " + jet));
            d.side().forEach((jet, n) -> assertEquals(n, PatternAudit.count(d.id(), "skydock:" + jet + "[facing=west]") + PatternAudit.count(d.id(), "skydock:" + jet + "[facing=east]"), d.id() + ": side " + jet));
            assertEquals(0, PatternAudit.count(d.id(), "#skydock:nozzles[facing=north]") + PatternAudit.count(d.id(), "#skydock:nozzles[facing=down]") + PatternAudit.count(d.id(), "#skydock:nozzles[facing=up]"), d.id() + ": no reverse, lift or trim jets");
            assertEquals(List.of(d.oilTanks(), d.racks(), d.bunkers()), List.of(a.parts().get(HullStats.Part.OIL_TANK), a.parts().get(HullStats.Part.CRYSTAL_RACK), a.parts().get(HullStats.Part.BUNKER)), d.id() + ": fuel stores");
        }
    }

    @Test void theTwinsKeepTheirArmour() {
        for (String id : List.of(MONITOR, BASTION))
            assertTrue(PatternAudit.audit(id + "_steam").parts().get(HullStats.Part.ARMOUR) >= PatternAudit.audit(id).parts().get(HullStats.Part.ARMOUR) * .95, id + " twin armour");
    }

    /** The Bastion's cannons fire from inside armored barbettes: a pier of armor two high stands between every two neighboring guns of a battery. */
    @Test void bastionBatteriesAreWalled() {
        for (String id : List.of(BASTION, BASTION + "_steam")) {
            Set<BlockPos> armour = new HashSet<>(PatternAudit.find(id, "skydock:armour_plate"));
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            List<BlockPos> guns = PatternAudit.find(id, "skydock:aether_cannon");
            for (BlockPos g : guns) {
                Direction along = Direction.byName(PatternAudit.property(cells.get(g), "facing")).getClockWise();
                int next = IntStream.rangeClosed(1, 8).filter(k -> guns.contains(g.relative(along, k))).findFirst().orElse(0);
                assertTrue(next == 0 || IntStream.range(1, next).anyMatch(j -> armour.contains(g.relative(along, j)) && armour.contains(g.relative(along, j).above())),
                        id + ": no armour pier between the cannons at " + g + " and " + g.relative(along, next));
            }
        }
    }

    /** A steam twin's funnel: courses of plating above the deck, a mounting collar at the foot and a flared cap at the mouth. */
    private static final int FUNNEL = 7;

    /** The cell over each steam engine's stack that its smoke shows at (EffectMath.uptakeRise, as the engine renderer places it). */
    private static List<BlockPos> mouths(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        List<BlockPos> out = new java.util.ArrayList<>();
        for (PatternAudit.Engine e : PatternAudit.engines(id)) for (BlockPos smoke : CivilShipsAuditTest.smokeCells(e)) out.add(smoke.above(EffectMath.uptakeRise(cells::containsKey, smoke)));
        return out;
    }

    /**
     * Each uptake stands in its own smokestack: {@value #FUNNEL} courses of plating round the opening above the deck with the shaft open up
     * the middle, a brass band against black, and a flared cap whose lip reaches out a cell along every side at the mouth (its corners
     * open); a clear cell all round the stack below the lip and all round the lip (its far corners aside), so no two stacks (or a stack and
     * anything else) run together.
     */
    @Test void everyUptakeHasItsOwnFunnel() {
        for (String id : List.of(MONITOR + "_steam", BASTION + "_steam")) {
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            for (BlockPos mouth : mouths(id)) {
                BlockPos opening = mouth.below(FUNNEL + 1);
                Set<String> colours = new HashSet<>();
                for (int dy = 1; dy <= FUNNEL; dy++)
                    for (int dx = -3; dx <= 3; dx++)
                        for (int dz = -3; dz <= 3; dz++) {
                            BlockPos q = opening.offset(dx, dy, dz);
                            int ring = Math.max(Math.abs(dx), Math.abs(dz));
                            boolean lip = dy == FUNNEL && ring == 2 && Math.abs(dx) != Math.abs(dz) && Math.min(Math.abs(dx), Math.abs(dz)) <= 1;
                            if (ring == 1 || lip) {
                                assertTrue(cells.containsKey(q), id + ": the funnel over " + opening + " is open at " + q);
                                if (ring == 1) colours.add(PatternAudit.property(cells.get(q), "color"));
                            } else if (ring <= 2 || dy == FUNNEL && ring == 3 && Math.abs(dx) != Math.abs(dz))
                                assertFalse(cells.containsKey(q), id + ": " + (ring == 0 ? "the shaft" : "the deck round the funnel") + " over " + opening + " holds " + cells.get(q) + " at " + q);
                        }
                assertTrue(colours.contains("brass") && colours.contains("black"), id + ": the funnel over " + opening + " has no brass band on black: " + colours);
            }
        }
    }

    /**
     * Each funnel stands clear of the ship round it: its top is at least two blocks over the highest armour within six blocks of the uptake
     * and over the gun deck roof above any cannon crew, so it shows from broadside, with clear sky above its mouth.
     */
    @Test void everyFunnelTopsItsArmour() {
        for (String id : List.of(MONITOR + "_steam", BASTION + "_steam")) {
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            int roof = Integer.MIN_VALUE;
            for (BlockPos gun : PatternAudit.find(id, "skydock:aether_cannon")) {
                BlockPos crew = gun.relative(Direction.byName(PatternAudit.property(cells.get(gun), "facing")).getOpposite());
                for (int up = 1; up <= 6; up++) if (cells.containsKey(crew.above(up))) { roof = Math.max(roof, crew.getY() + up); break; }
            }
            for (BlockPos mouth : mouths(id)) {
                int line = roof;
                for (BlockPos a : PatternAudit.find(id, "skydock:armour_plate"))
                    if (Math.max(Math.abs(a.getX() - mouth.getX()), Math.abs(a.getZ() - mouth.getZ())) <= 6) line = Math.max(line, a.getY());
                assertTrue(mouth.getY() - 1 >= line + 2, id + ": the funnel at " + mouth + " tops out not two over the armour and roof at y " + line);
                for (int y = mouth.getY(); y <= mouth.getY() + 48; y++)
                    assertFalse(cells.containsKey(new BlockPos(mouth.getX(), y, mouth.getZ())), id + ": the sky over the funnel mouth at " + mouth + " is closed");
            }
        }
    }
}
