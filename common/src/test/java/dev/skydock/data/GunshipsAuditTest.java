package dev.skydock.data;

import dev.skydock.client.EffectMath;
import dev.skydock.engine.EngineDesign;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shop gunships, the Ironclad Monitor and the Bastion, and their steam twins: armour, batteries, drives and crew room at every gun. */
class GunshipsAuditTest {
    private static final String MONITOR = "ironclad_monitor", BASTION = "bastion";
    private static final List<String> ALL = List.of(MONITOR, MONITOR + "_steam", BASTION, BASTION + "_steam");

    /** Plan 10's north-frame ranges: a cell lies in the front {@code fraction} of the core when z < 3 + L × fraction (bow ¼, fore ½). */
    private static boolean within(String id, BlockPos p, double fraction) { return p.getZ() < 3 + PatternAudit.audit(id).length() * fraction; }

    /** FLANK speed with every engine at full thrust (all under their jets' capacity) and the best engine's limit. */
    private static double flankSpeed(PatternAudit.Audit a, double thrust, double bestLimit) {
        return Math.min(bestLimit * 20 * Telegraph.FLANK_SPEED, 8 * thrust * Telegraph.FLANK_THRUST / FlightDynamics.inertia(a.mass()));
    }

    /** What may stand at the edge of an armoured row besides a plate: the fittings that belong on a hull's side. */
    private static final List<String> FITTINGS = List.of("#skydock:cannons", "#skydock:nozzles", "#skydock:stabilisers", "#skydock:rudders",
            "skydock:searchlight", "skydock:mooring_clamp");

    /** Every row from the keel to the deck ends in armour plate (or a fitting) on both sides, decorations aside. */
    private static void assertArmouredSides(String id, int deck) {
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
        PatternAudit.Audit a = PatternAudit.audit(MONITOR);
        PatternAudit.assertValid(a, 0, ShipPattern.Unlock.SHOP);
        assertEquals(DockTier.CRUISER, a.tier());
        assertEquals(List.of(23, 16, 43), List.of(a.width(), a.height(), a.length()));
        PatternAudit.assertNear(a.cells(), 5_200, "cells"); PatternAudit.assertNear(a.mass(), 97_000, "mass"); PatternAudit.assertNear(a.lift(), 130_000, "lift");
        assertEquals(2, a.engines());
        assertEquals(1, PatternAudit.count(MONITOR, "skydock:turbine_engine_controls[formed=2]"), "one turbine large");
        assertEquals(1, PatternAudit.count(MONITOR, "skydock:turbine_engine_controls[formed=1]"), "one turbine medium");
        assertEquals(4, a.parts().get(HullStats.Part.CANNON));
        assertEquals(2, PatternAudit.count(MONITOR, "skydock:aether_cannon[facing=west]"), "two to port");
        assertEquals(2, PatternAudit.count(MONITOR, "skydock:aether_cannon[facing=east]"), "two to starboard");
        assertEquals(2, a.parts().get(HullStats.Part.STABILISER));
        assertTrue(a.parts().get(HullStats.Part.ARMOUR) >= 650, "full side armour");
        assertArmouredSides(MONITOR, 7);
        int black = PatternAudit.count(MONITOR, "skydock:riveted_plating[color=black]");
        List<BlockPos> brass = PatternAudit.find(MONITOR, "skydock:riveted_plating[color=brass]");
        assertTrue(black > 0); assertEquals(PatternAudit.count(MONITOR, "skydock:riveted_plating"), black + brass.size(), "gunmetal armour with black plating, brass only round the ports");
        List<BlockPos> guns = PatternAudit.find(MONITOR, "skydock:aether_cannon");
        for (BlockPos b : brass)
            assertTrue(guns.stream().anyMatch(g -> b.getX() == g.getX() && Math.abs(b.getZ() - g.getZ()) <= 2 && b.getY() - g.getY() >= -1 && b.getY() - g.getY() <= 2),
                    "the brass at " + b + " frames no gun port");
        assertEquals(4 * 14, brass.size(), "a brass frame all round each of the four gun ports, so the battery shows from outside");
        assertEquals(2, PatternAudit.count(MONITOR, "skydock:searchlight"));
        assertEquals(1, a.clamps()); assertTrue(within(MONITOR, PatternAudit.find(MONITOR, "skydock:mooring_clamp").getFirst(), .25), "the clamp at the bow");
        PatternAudit.assertNear(PatternAudit.topSpeed(MONITOR), 11.6, "speed");
        assertEquals(11.5, PatternAudit.thrust(MONITOR), 1e-9, "both turbines share one exhaust network");
    }

    @Test void bastionMatchesItsDesign() {
        PatternAudit.Audit a = PatternAudit.audit(BASTION);
        PatternAudit.assertValid(a, 0, ShipPattern.Unlock.SHOP);
        assertEquals(DockTier.DREADNOUGHT, a.tier());
        assertEquals(List.of(31, 22, 63), List.of(a.width(), a.height(), a.length()));
        PatternAudit.assertNear(a.cells(), 12_000, "cells"); PatternAudit.assertNear(a.mass(), 250_000, "mass"); PatternAudit.assertNear(a.lift(), 340_000, "lift");
        assertEquals(2, a.engines());
        assertEquals(1, PatternAudit.count(BASTION, "skydock:aether_engine_breech[formed=1]"), "one aether drive");
        assertEquals(1, PatternAudit.count(BASTION, "skydock:turbine_engine_controls[formed=2]"), "one turbine large");
        assertEquals(12, a.parts().get(HullStats.Part.CANNON));
        for (String facing : List.of("north", "south", "west", "east"))
            assertEquals(3, PatternAudit.count(BASTION, "skydock:aether_cannon[facing=" + facing + "]"), facing + " battery");
        assertEquals(4, a.parts().get(HullStats.Part.STABILISER)); assertEquals(2, a.parts().get(HullStats.Part.RUDDER));
        assertTrue(a.parts().get(HullStats.Part.ARMOUR) >= 2_000, "about 2,300 plates fit the mass target");
        assertArmouredSides(BASTION, 11);
        assertEquals(4, PatternAudit.count(BASTION, "skydock:searchlight")); assertEquals(2, PatternAudit.count(BASTION, "skydock:nameplate"));
        assertEquals(1, PatternAudit.count(BASTION, "skydock:figurehead[design=dragon]"));
        List<BlockPos> clamps = PatternAudit.find(BASTION, "skydock:mooring_clamp");
        assertEquals(2, clamps.size()); assertEquals(1, clamps.stream().filter(p -> within(BASTION, p, .5)).count(), "one clamp fore and one aft");
        PatternAudit.assertNear(PatternAudit.topSpeed(BASTION), 11.5, "speed");
        assertEquals(18.0, PatternAudit.thrust(BASTION), 1e-9, "the aether drive and the turbine at full thrust");
        PatternAudit.assertNear(flankSpeed(a, PatternAudit.thrust(BASTION), EngineDesign.byId("aether_engine_large").orElseThrow().maxSpeed()), 13.7, "flank speed");
    }

    @Test void drivesMatchTheEngineDesign() {
        // id, then aft / side jets per era, then fuel stores and thrust (design §7, R7)
        record Drive(String id, Map<String, Integer> aft, Map<String, Integer> side, int oilTanks, int racks, int bunkers, double thrust, double speed) {}
        for (Drive d : List.of(
                new Drive(MONITOR, Map.of("exhaust_jet", 4), Map.of("exhaust_jet", 2), 1, 0, 0, 11.5, 11.6),
                new Drive(MONITOR + "_steam", Map.of("steam_jet", 6), Map.of("steam_jet", 2), 0, 0, 2, 10.5, 10.0),
                new Drive(BASTION, Map.of("aether_jet", 3, "exhaust_jet", 3), Map.of("aether_jet", 2, "exhaust_jet", 2), 1, 1, 0, 18.0, 11.5),
                new Drive(BASTION + "_steam", Map.of("aether_jet", 3, "steam_jet", 4), Map.of("aether_jet", 2, "steam_jet", 2), 0, 1, 2, 18.0, 11.5))) {
            PatternAudit.Audit a = PatternAudit.audit(d.id());
            d.aft().forEach((jet, n) -> assertEquals(n, PatternAudit.count(d.id(), "skydock:" + jet + "[facing=south]"), d.id() + ": aft " + jet));
            d.side().forEach((jet, n) -> assertEquals(n, PatternAudit.count(d.id(), "skydock:" + jet + "[facing=west]") + PatternAudit.count(d.id(), "skydock:" + jet + "[facing=east]"), d.id() + ": side " + jet));
            assertEquals(0, PatternAudit.count(d.id(), "#skydock:nozzles[facing=north]") + PatternAudit.count(d.id(), "#skydock:nozzles[facing=down]") + PatternAudit.count(d.id(), "#skydock:nozzles[facing=up]"), d.id() + ": no reverse, lift or trim jets");
            CivilShipsAuditTest.assertSideJetsPaired(d.id());
            assertEquals(List.of(d.oilTanks(), d.racks(), d.bunkers()), List.of(a.parts().get(HullStats.Part.OIL_TANK), a.parts().get(HullStats.Part.CRYSTAL_RACK), a.parts().get(HullStats.Part.BUNKER)), d.id() + ": fuel stores");
            assertEquals(d.thrust(), PatternAudit.thrust(d.id()), 1e-9, d.id() + " thrust");
            PatternAudit.assertNear(PatternAudit.topSpeed(d.id()), d.speed(), d.id() + " speed");
        }
    }

    @Test void steamTwinsCopyTheirOriginals() {
        CivilShipsAuditTest.assertTwin(MONITOR, 3, 6, 2, 0);
        for (String id : List.of(MONITOR, BASTION)) {
            PatternAudit.Audit a = PatternAudit.audit(id), twin = PatternAudit.audit(id + "_steam");
            PatternAudit.assertValid(twin, 0, ShipPattern.Unlock.SHOP);
            assertEquals(List.of(a.tier(), a.width(), a.height(), a.length()), List.of(twin.tier(), twin.width(), twin.height(), twin.length()), id + " twin bounds");
            assertEquals(a.parts().get(HullStats.Part.CANNON), twin.parts().get(HullStats.Part.CANNON), id + " twin guns");
            assertTrue(twin.parts().get(HullStats.Part.ARMOUR) >= a.parts().get(HullStats.Part.ARMOUR) * .95, id + " twin armour");
            PatternAudit.assertNear(twin.mass(), a.mass(), id + " twin mass"); assertTrue(twin.lift() >= twin.mass(), id + " twin floats");
            assertEquals(0, PatternAudit.count(id + "_steam", "#skydock:engine_controllers[formed=0]"), "every twin engine is formed");
            assertEquals(0, PatternAudit.count(id + "_steam", "skydock:turbine_engine_controls") + PatternAudit.count(id + "_steam", "skydock:oil_tank"), id + " twin burns no oil");
            assertEquals(id, PatternAudit.steamTwinOf(id + "_steam"));
        }
        assertEquals(3, PatternAudit.count(MONITOR + "_steam", "skydock:steam_engine_controls[formed=2]"), "three steam mediums");
        assertEquals(2, PatternAudit.count(BASTION + "_steam", "skydock:steam_engine_controls[formed=2]"), "two steam mediums for the turbine");
        assertEquals(1, PatternAudit.count(BASTION + "_steam", "skydock:aether_engine_breech[formed=1]"), "the aether drive stays");
    }

    @Test void everyCannonCanBeManned() { for (String id : ALL) assertCannonsManned(id); }

    /** Every cannon of {@code id} has an open crew cell behind its breech (head room too) on a floor, and an open gun port before it. */
    static void assertCannonsManned(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> decorations = new HashSet<>(PatternAudit.find(id, "#skydock:decorations"));
        for (BlockPos gun : PatternAudit.find(id, "skydock:aether_cannon")) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(gun), "facing"));
            BlockPos crew = gun.relative(facing.getOpposite());
            assertFalse(cells.containsKey(crew) || cells.containsKey(crew.above()), id + ": cannon at " + gun + " has no room for its crew");
            assertTrue(cells.containsKey(crew.below()) && !decorations.contains(crew.below()), id + ": the crew of the cannon at " + gun + " has no floor");
            assertFalse(cells.containsKey(gun.relative(facing)), id + ": cannon at " + gun + " has no gun port");
        }
    }

    /** No gun faces into its own ship: level shots across the whole ±45° arc leave the hull from the muzzle without crossing a cell. */
    @Test void everyCannonsArcClearsItsHull() { for (String id : ALL) assertArcsClear(id); }

    static void assertArcsClear(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        for (BlockPos gun : PatternAudit.find(id, "skydock:aether_cannon")) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(gun), "facing"));
            Vec3 muzzle = Vec3.atCenterOf(gun).add(Vec3.atLowerCornerOf(facing.getNormal()).scale(.5));
            for (int yaw = -45; yaw <= 45; yaw += 5) {
                double angle = Math.toRadians(facing.toYRot() + yaw);
                Vec3 step = new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(.1);
                for (int i = 1; i <= 240; i++) {
                    BlockPos q = BlockPos.containing(muzzle.add(step.scale(i)));
                    assertFalse(!q.equals(gun) && cells.containsKey(q), id + ": the cannon at " + gun + " fires into " + cells.get(q) + " at " + q + " at " + yaw + "° off its bore");
                }
            }
        }
    }

    /**
     * Every gun port is two blocks high and wide enough for its gunner to see out: from the eye of a crew member standing behind the
     * breech (CrewStation: the cell's centre, eyes 1.62 above its floor), looks across the cannon's whole ±45° yaw arc, from 10° up to
     * 20° down, cross no block until they are past the gun's outer face, and level looks leave the ship altogether.
     */
    @Test void everyGunnerSeesOutOfThePort() { for (String id : ALL) assertGunnersSeeOut(id); }

    static void assertGunnersSeeOut(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        for (BlockPos gun : PatternAudit.find(id, "skydock:aether_cannon")) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(gun), "facing"));
            assertFalse(cells.containsKey(gun.above()), id + ": the port over the cannon at " + gun + " is closed at " + gun.above());
            assertFalse(cells.containsKey(gun.relative(facing).above()), id + ": the port of the cannon at " + gun + " is one block high outside");
            BlockPos crew = gun.relative(facing.getOpposite());
            Vec3 eye = new Vec3(crew.getX() + .5, crew.getY() + 1.62, crew.getZ() + .5), out = Vec3.atLowerCornerOf(facing.getNormal());
            for (int yaw = -45; yaw <= 45; yaw += 5)
                for (int pitch = -10; pitch <= 20; pitch += 5) {
                    Vec3 step = Vec3.directionFromRotation(pitch, facing.toYRot() + yaw).scale(.05);
                    for (int i = 1; i <= 480; i++) {
                        Vec3 at = eye.add(step.scale(i));
                        if (pitch != 0 && at.subtract(Vec3.atCenterOf(gun)).dot(out) > 1) break;
                        BlockPos q = BlockPos.containing(at);
                        assertFalse(cells.containsKey(q), id + ": the gunner of the cannon at " + gun + " looking " + yaw + "° off its bore and "
                                + pitch + "° down sees " + cells.get(q) + " at " + q);
                    }
                }
        }
    }

    /**
     * The Bastion's cannons fire from inside armoured barbettes: over every platform's brass rim the parapet is armour two high, open only
     * at a gun port (the cannon and the cell either side of it along its battery, two high) or over the ladder up, and an armour pier
     * two high stands between every two neighbouring guns of a battery.
     */
    @Test void bastionBarbettesAreWalled() {
        for (String id : List.of(BASTION, BASTION + "_steam")) {
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            Set<BlockPos> armour = new HashSet<>(PatternAudit.find(id, "skydock:armour_plate")), ladders = new HashSet<>(PatternAudit.find(id, "skydock:rope_ladder"));
            Set<BlockPos> brass = new HashSet<>(PatternAudit.find(id, "skydock:riveted_plating[color=brass]"));
            List<BlockPos> guns = PatternAudit.find(id, "skydock:aether_cannon");
            int floor = guns.getFirst().getY() - 1, rims = 0;
            for (BlockPos rim : brass) {
                if (rim.getY() != floor || brass.contains(rim.below()) || brass.contains(rim.above())) continue;
                rims++;
                BlockPos up = rim.above(), top = up.above();
                if (armour.contains(up) && armour.contains(top)) continue;
                boolean port = guns.stream().anyMatch(g -> {
                    Direction along = Direction.byName(PatternAudit.property(cells.get(g), "facing")).getClockWise();
                    return up.equals(g) || up.equals(g.relative(along)) || up.equals(g.relative(along.getOpposite()));
                });
                boolean climb = Direction.Plane.HORIZONTAL.stream().anyMatch(d -> ladders.contains(rim.relative(d)));
                assertTrue(port || climb, id + ": the parapet over the rim at " + rim + " is " + cells.get(up) + " / " + cells.get(top) + ", not armour two high");
                assertTrue(!cells.containsKey(top) && (!cells.containsKey(up) || guns.contains(up)), id + ": the opening over the rim at " + rim + " is not clear two high");
            }
            assertTrue(rims >= 4 * 24, id + ": " + rims + " rim cells round four barbettes");
            for (BlockPos g : guns) {
                Direction facing = Direction.byName(PatternAudit.property(cells.get(g), "facing")), along = facing.getClockWise();
                for (int k = 1; k <= 8; k++) {
                    BlockPos next = g.relative(along, k);
                    if (!guns.contains(next)) continue;
                    final int kk = k;
                    assertTrue(java.util.stream.IntStream.range(1, kk).anyMatch(j -> armour.contains(g.relative(along, j)) && armour.contains(g.relative(along, j).above())),
                            id + ": no armour pier between the cannons at " + g + " and " + next);
                    break;
                }
            }
        }
    }

    /** Every rope ladder can be climbed out of at the top: the cell over its highest rung is open. */
    @Test void everyLadderLeadsSomewhere() { for (String id : ALL) assertLaddersLeadSomewhere(id); }

    static void assertLaddersLeadSomewhere(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> ladders = new HashSet<>(PatternAudit.find(id, "skydock:rope_ladder"));
        for (BlockPos rung : ladders)
            if (!ladders.contains(rung.above()))
                assertFalse(cells.containsKey(rung.above()), id + ": the ladder at " + rung + " ends under " + cells.get(rung.above()));
    }

    /**
     * The crew can get to every gun: walking on one level from where some rope ladder lets them off at its top, over open cells with a
     * floor under them and head room above, they reach the cell behind the cannon's breech.
     */
    @Test void everyGunCanBeReachedFromALadder() { for (String id : ALL) assertGunsReachable(id); }

    static void assertGunsReachable(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> ladders = new HashSet<>(PatternAudit.find(id, "skydock:rope_ladder"));
        Set<BlockPos> decorations = new HashSet<>(PatternAudit.find(id, "#skydock:decorations"));
        java.util.function.Predicate<BlockPos> stand = p -> !cells.containsKey(p) && !cells.containsKey(p.above())
                && cells.containsKey(p.below()) && !decorations.contains(p.below());
        Set<BlockPos> reached = new HashSet<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        for (BlockPos rung : ladders) {
            if (ladders.contains(rung.above())) continue;
            BlockPos off = rung.above();
            for (BlockPos p : List.of(off, off.north(), off.south(), off.east(), off.west()))
                if (stand.test(p) && reached.add(p)) queue.add(p);
        }
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) if (stand.test(p.relative(d)) && reached.add(p.relative(d))) queue.add(p.relative(d));
        }
        for (BlockPos gun : PatternAudit.find(id, "skydock:aether_cannon")) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(gun), "facing"));
            assertTrue(reached.contains(gun.relative(facing.getOpposite())), id + ": no ladder leads to the crew of the cannon at " + gun);
        }
    }

    /** Each steam engine's uptake opens through the deck inside a ring of cells, so nobody walking the deck steps into the shaft. */
    @Test void everyUptakeIsRinged() {
        for (Map.Entry<String, Integer> twin : Map.of(MONITOR + "_steam", 7, BASTION + "_steam", 11).entrySet()) {
            String id = twin.getKey();
            int deck = twin.getValue();
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            int uptakes = 0;
            for (PatternAudit.Engine e : PatternAudit.engines(id))
                for (BlockPos smoke : CivilShipsAuditTest.smokeCells(e)) {
                    BlockPos opening = new BlockPos(smoke.getX(), deck, smoke.getZ());
                    assertFalse(cells.containsKey(opening), id + ": the uptake at " + opening + " is closed");
                    uptakes++;
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++)
                            if (dx != 0 || dz != 0)
                                assertTrue(cells.containsKey(opening.offset(dx, 1, dz)), id + ": the uptake at " + opening + " is open to the deck at " + opening.offset(dx, 1, dz));
                }
            assertTrue(uptakes > 0, id + " has no uptakes");
        }
    }

    /** A steam twin's funnel: courses of plating above the deck, a mounting collar at the foot and a flared cap at the mouth. */
    private static final int FUNNEL = 7;

    /**
     * Each uptake stands in its own smokestack: {@value #FUNNEL} courses of plating round the opening above the deck with the shaft open up
     * the middle, a brass band against black, and a flared cap whose lip reaches out a cell along every side at the mouth (its corners
     * open); a clear cell all round the stack below the lip and all round the lip (its far corners aside), so no two stacks (or a stack and anything else) run
     * together.
     */
    @Test void everyUptakeHasItsOwnFunnel() {
        for (Map.Entry<String, Integer> twin : Map.of(MONITOR + "_steam", 7, BASTION + "_steam", 11).entrySet()) {
            String id = twin.getKey();
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            for (PatternAudit.Engine e : PatternAudit.engines(id))
                for (BlockPos smoke : CivilShipsAuditTest.smokeCells(e)) {
                    BlockPos opening = new BlockPos(smoke.getX(), twin.getValue(), smoke.getZ());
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
     * and over the gun deck roof above any cannon crew (the Monitor's citadel), so it shows from broadside; and an engine's smoke rises
     * up its open uptake to the funnel mouth (EffectMath.uptakeRise, as the engine renderer places it) with clear sky above.
     */
    @Test void everyFunnelTopsItsArmourAndSmokesAtTheMouth() {
        for (Map.Entry<String, Integer> twin : Map.of(MONITOR + "_steam", 7, BASTION + "_steam", 11).entrySet()) {
            String id = twin.getKey();
            Map<BlockPos, String> cells = PatternAudit.cells(id);
            int roof = Integer.MIN_VALUE;
            for (BlockPos gun : PatternAudit.find(id, "skydock:aether_cannon")) {
                BlockPos crew = gun.relative(Direction.byName(PatternAudit.property(cells.get(gun), "facing")).getOpposite());
                for (int up = 1; up <= 6; up++) if (cells.containsKey(crew.above(up))) { roof = Math.max(roof, crew.getY() + up); break; }
            }
            for (PatternAudit.Engine e : PatternAudit.engines(id))
                for (BlockPos smoke : CivilShipsAuditTest.smokeCells(e)) {
                    int top = twin.getValue() + FUNNEL, line = roof;
                    for (BlockPos a : PatternAudit.find(id, "skydock:armour_plate"))
                        if (Math.max(Math.abs(a.getX() - smoke.getX()), Math.abs(a.getZ() - smoke.getZ())) <= 6) line = Math.max(line, a.getY());
                    assertTrue(top >= line + 2, id + ": the funnel over " + smoke + " tops out at y " + top + ", not two over the armour and roof at y " + line);
                    BlockPos mouth = smoke.above(EffectMath.uptakeRise(cells::containsKey, smoke));
                    assertEquals(top + 1, mouth.getY(), id + ": the smoke from " + smoke + " shows at " + mouth + ", not at the funnel mouth");
                    for (int y = mouth.getY(); y <= mouth.getY() + 48; y++)
                        assertFalse(cells.containsKey(new BlockPos(mouth.getX(), y, mouth.getZ())), id + ": the sky over the funnel mouth at " + mouth + " is closed");
                }
        }
    }

    @Test void searchlightsCanBeSwitchedOn() { for (String id : ALL) CivilShipsAuditTest.assertSearchlightsReachable(id); }

    @Test void sidesAreArmouredOnTheTwinsToo() { assertArmouredSides(MONITOR + "_steam", 7); assertArmouredSides(BASTION + "_steam", 11); }

    @Test void bastionAnimatedPartsStayWithinTheFrameBudget() {
        for (String id : List.of(BASTION, BASTION + "_steam"))
            assertTrue(DreadnoughtShipsAuditTest.partDraws(id) <= DreadnoughtShipsAuditTest.PART_BUDGET, id + " asks " + DreadnoughtShipsAuditTest.partDraws(id) + " part draws a frame");
    }
}
