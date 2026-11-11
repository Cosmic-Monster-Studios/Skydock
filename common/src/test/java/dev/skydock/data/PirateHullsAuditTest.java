package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.ship.HullStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The four pirate hulls, the Grim Albatross's steam twin, the Corsair prize and the wreck loot tables. */
class PirateHullsAuditTest {
    /** {@code controller} is the formed controller state the hull's engines carry; {@code aft}/{@code side} count that era's jets. */
    record Hull(String id, DockTier tier, int cannons, int engines, String controller, String jet, int aft, int side, String store, double maxMass) {}
    static final List<Hull> HULLS = List.of(
            new Hull("pirate_magpie", DockTier.SCOUT, 2, 1, "skydock:steam_engine_controls[formed=1]", "skydock:steam_jet", 1, 2, "skydock:fuel_bunker", 31_800),
            new Hull("pirate_black_kestrel", DockTier.BRIG, 4, 1, "skydock:steam_engine_controls[formed=2]", "skydock:steam_jet", 2, 2, "skydock:fuel_bunker", 55_100),
            new Hull("pirate_grim_albatross", DockTier.CRUISER, 6, 1, "skydock:turbine_engine_controls[formed=2]", "skydock:exhaust_jet", 3, 2, "skydock:oil_tank", 96_000),
            new Hull("pirate_grim_albatross_steam", DockTier.CRUISER, 6, 2, "skydock:steam_engine_controls[formed=2]", "skydock:steam_jet", 4, 2, "skydock:fuel_bunker", 111_500),
            new Hull("pirate_leviathan", DockTier.DREADNOUGHT, 10, 1, "skydock:aether_engine_breech[formed=1]", "skydock:aether_jet", 3, 4, "skydock:crystal_rack", 140_600));
    /** Every hull this task ships: the pirates and the Corsair. */
    static final List<String> ALL = List.of("pirate_magpie", "pirate_black_kestrel", "pirate_grim_albatross", "pirate_grim_albatross_steam", "pirate_leviathan", "corsair");

    static int stateCount(String id, String state) { return PatternAudit.count(id, state); }

    /** The layer characters of {@code id} whose palette string satisfies {@code state}. */
    static int cells(String id, Predicate<String> state) { return (int) PatternAudit.cells(id).values().stream().filter(state).count(); }

    /** For every cell whose palette string satisfies {@code state}, the layer above holds no block at its x and z. */
    static boolean clearAbove(String id, Predicate<String> state) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        return cells.entrySet().stream().filter(e -> state.test(e.getValue())).noneMatch(e -> cells.containsKey(e.getKey().above()));
    }

    static Predicate<String> is(String block) { return s -> s.equals(block) || s.startsWith(block + "["); }

    static JsonObject table(String tier) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/loot_table/pirate/" + tier + ".json"))).getAsJsonObject();
    }
    static String name(JsonObject entry) { return entry.has("name") ? entry.get("name").getAsString() : ""; }
    static int weight(JsonObject entry) { return entry.has("weight") ? entry.get("weight").getAsInt() : 1; }

    static void flysOnItsJets(String id, String jet, int aft, int side) {
        assertEquals(0, stateCount(id, "#skydock:engines"), id + ": no old single-block engines");
        for (String gone : List.of("skydock:propeller", "skydock:vector_thruster", "skydock:exhaust_nozzle")) assertEquals(0, stateCount(id, gone), id + ": " + gone + " is removed");
        assertEquals(aft, stateCount(id, jet + "[facing=south]"), id + " aft jets");
        assertEquals(side, stateCount(id, jet + "[facing=west]") + stateCount(id, jet + "[facing=east]"), id + " side jets");
        Map<BlockPos, String> cells = PatternAudit.cells(id); int length = PatternAudit.audit(id).length();
        for (BlockPos p : PatternAudit.find(id, "#skydock:nozzles")) {
            Direction blows = Direction.byName(PatternAudit.property(cells.get(p), "facing"));
            assertFalse(cells.containsKey(p.relative(blows)), id + ": the jet at " + p + " blows into open air");
            if (blows.getAxis() == Direction.Axis.X) assertTrue(p.getZ() >= 3 + length * .75, id + ": the side jet at " + p + " turns the ship");
        }
    }

    @Test void pirateHullsAreNpcOnlyWarshipsThatKeepUp() {
        for (Hull h : HULLS) {
            PatternAudit.Audit a = PatternAudit.audit(h.id()); PatternAudit.assertValid(a, 0, ShipPattern.Unlock.NPC);
            assertEquals(h.tier(), a.tier(), h.id());
            assertEquals(h.cannons(), a.parts().getOrDefault(HullStats.Part.CANNON, 0), h.id() + " cannons");
            assertEquals(h.engines(), a.engines(), h.id()); assertEquals(h.engines(), stateCount(h.id(), h.controller()), h.id() + " engine");
            flysOnItsJets(h.id(), h.jet(), h.aft(), h.side());
            assertTrue(stateCount(h.id(), h.store()) >= 1, h.id() + " carries its era's fuel store");
            assertTrue(a.parts().getOrDefault(HullStats.Part.ARMOUR, 0) > 0, h.id() + " armour");
            assertTrue(cells(h.id(), s -> is("skydock:riveted_plating").test(s) && s.contains("color=black")) > 0, h.id() + " black plating");
            assertEquals(1, cells(h.id(), is("minecraft:chest")), h.id() + " one loot chest");
            assertTrue(clearAbove(h.id(), is("minecraft:chest")), h.id() + " loot chest opens");
            assertTrue(cells(h.id(), s -> is("minecraft:black_wool").test(s) || is("minecraft:black_carpet").test(s)) > 0, h.id() + " torn gasbags");
            assertTrue(cells(h.id(), s -> is("skydock:searchlight").test(s) && s.contains("lit=true")) > 0, h.id() + " searchlight");
            assertTrue(a.mass() <= h.maxMass(), h.id() + " reaches its engines' top speed");
        }
        assertEquals("pirate_grim_albatross", PatternAudit.steamTwinOf("pirate_grim_albatross_steam"));
        assertEquals(0, stateCount("pirate_grim_albatross_steam", "skydock:turbine_engine_controls") + stateCount("pirate_grim_albatross_steam", "skydock:oil_tank"), "the twin burns no oil");
        CivilShipsAuditTest.assertTwin("pirate_grim_albatross", 2, 4, 2, 0);
    }

    /** The vanilla blocks whose block entity takes a loot table, as a wreck's loot goes into one. */
    static final List<String> LOOT_CONTAINERS = List.of("minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel", "minecraft:dispenser", "minecraft:dropper", "minecraft:hopper");
    static boolean lootContainer(String state) { return LOOT_CONTAINERS.stream().anyMatch(b -> is(b).test(state)) || state.startsWith("minecraft:") && state.contains("shulker_box"); }

    /** The wreck's loot goes into the hull's one chest, never a barrel that comes before it in pattern order (the Leviathan has 36). */
    @Test void theLootGoesIntoTheLootChest() {
        for (Hull h : HULLS) {
            Map<BlockPos, String> cells = PatternAudit.cells(h.id());
            List<BlockPos> order = new ArrayList<>(cells.keySet());
            order.sort(java.util.Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX));
            List<ShipPattern.Block> blocks = new ArrayList<>();
            for (BlockPos p : order) {
                String s = cells.get(p);
                net.minecraft.world.level.block.state.BlockState state = is("minecraft:chest").test(s) ? net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState()
                        : is("minecraft:barrel").test(s) ? net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState() : net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
                blocks.add(new ShipPattern.Block(p, state, false));
            }
            List<BlockPos> chests = PatternAudit.find(h.id(), "minecraft:chest");
            assertEquals(1, chests.size(), h.id());
            assertEquals(java.util.Optional.of(chests.get(0)), dev.skydock.ship.NpcShips.lootCell(blocks, p -> lootContainer(cells.get(p))), h.id() + ": the loot goes into the loot chest");
        }
    }

    @Test void theCorsairIsTheBrigPrize() throws IOException {
        PatternAudit.Audit a = PatternAudit.audit("corsair"); PatternAudit.assertValid(a, 0, ShipPattern.Unlock.PRIZE);
        assertEquals(DockTier.BRIG, a.tier());
        PatternAudit.assertNear(a.cells(), 1_900, "cells"); PatternAudit.assertNear(a.mass(), 32_000, "mass"); PatternAudit.assertNear(a.lift(), 40_000, "lift");
        PatternAudit.assertNear(a.width(), 15, "width"); PatternAudit.assertNear(a.height(), 13, "height"); PatternAudit.assertNear(a.length(), 33, "length");
        assertEquals(1, a.engines()); assertEquals(1, stateCount("corsair", "skydock:steam_engine_controls[formed=2]"), "one steam medium");
        flysOnItsJets("corsair", "skydock:steam_jet", 2, 2); assertEquals(1, a.parts().get(HullStats.Part.BUNKER));
        PatternAudit.assertNear(PatternAudit.topSpeed("corsair"), 10.0, "speed");
        assertEquals(2, a.parts().get(HullStats.Part.CANNON)); assertEquals(2, a.parts().get(HullStats.Part.RUDDER)); assertEquals(1, a.parts().get(HullStats.Part.STABILISER));
        assertTrue(a.parts().getOrDefault(HullStats.Part.ARMOUR, 0) > 0);
        assertTrue(cells("corsair", s -> is("skydock:figurehead").test(s) && s.contains("design=eagle")) > 0);
        assertEquals(1, cells("corsair", is("minecraft:chest")));
        assertTrue(clearAbove("corsair", is("minecraft:chest")), "the charge locker opens");
        assertFalse(Files.readString(Path.of("src/main/resources/data/skydock/cargo/shop.json")).contains("skydock:corsair"), "a prize never comes from crates");
    }

    @Test void pirateLootHoldsAtMostOneEngineAndExactlyOneCrate() throws IOException {
        Map<String, String> engine = Map.of("scout", "skydock:steam_engine_controls", "brig", "skydock:steam_engine_controls", "cruiser", "skydock:turbine_engine_controls", "dreadnought", "skydock:aether_engine_breech");
        Map<String, Set<String>> crates = Map.of("scout", Set.of("skydock:copper_crate"), "brig", Set.of("skydock:brass_crate"),
                "cruiser", Set.of("skydock:gold_crate"), "dreadnought", Set.of("skydock:aether_crate", "skydock:gold_crate"));
        for (String tier : engine.keySet()) {
            JsonObject table = table(tier); assertEquals("minecraft:chest", table.get("type").getAsString(), tier);
            Set<String> allowed = new HashSet<>(Set.of("skydock:aether_charge", "skydock:armour_plate", "skydock:lift_cell", "skydock:aether_crystal", engine.get(tier))); allowed.addAll(crates.get(tier));
            if (tier.equals("cruiser")) allowed.add("skydock:steam_engine_controls"); // the no-oil fallback (C58)
            Predicate<JsonObject> empty = e -> e.get("type").getAsString().equals("minecraft:empty"), crate = e -> crates.get(tier).contains(name(e)), isEngine = e -> name(e).equals(engine.get(tier));
            int cratePools = 0, enginePools = 0, crystalPools = 0;
            for (JsonElement p : table.getAsJsonArray("pools")) {
                JsonObject pool = p.getAsJsonObject(); List<JsonObject> entries = new ArrayList<>(); pool.getAsJsonArray("entries").forEach(e -> entries.add(e.getAsJsonObject()));
                for (JsonObject e : entries) {
                    assertTrue(empty.test(e) || allowed.contains(name(e)), tier + ": " + e);
                    if ((crate.test(e) || isEngine.test(e)) && e.has("functions")) for (JsonElement f : e.getAsJsonArray("functions"))
                        assertNotEquals("minecraft:set_count", f.getAsJsonObject().get("function").getAsString(), tier + ": one engine or crate per roll");
                }
                if (entries.stream().anyMatch(crate)) {
                    cratePools++; assertEquals(1, pool.get("rolls").getAsInt(), tier); assertTrue(entries.stream().allMatch(crate), tier + ": the crate pool always pays one crate");
                    if (tier.equals("dreadnought")) { assertEquals(2, entries.size()); assertEquals(weight(entries.get(0)), weight(entries.get(1)), "aether or gold at even odds"); }
                }
                if (entries.stream().anyMatch(isEngine)) { enginePools++; assertEquals(1, pool.get("rolls").getAsInt(), tier); assertTrue(entries.stream().allMatch(isEngine.or(empty)), tier); }
                if (entries.stream().anyMatch(e -> name(e).equals("skydock:aether_crystal"))) {
                    crystalPools++; assertEquals(1, pool.get("rolls").getAsInt(), tier);
                    assertTrue(entries.stream().allMatch(e -> empty.test(e) || name(e).equals("skydock:aether_crystal")), tier + ": the crystal pool holds only crystals");
                }
            }
            assertEquals(1, cratePools, tier + ": one crate pool"); assertTrue(enginePools <= 1, tier + ": at most one engine pool");
            assertEquals(1, crystalPools, tier + ": crystals are never impossible (design §3.4)");
            for (JsonElement p : table.getAsJsonArray("pools")) for (JsonElement e : p.getAsJsonObject().getAsJsonArray("entries"))
                assertFalse(Set.of("skydock:engine", "skydock:engine_reinforced", "skydock:engine_turbine", "skydock:engine_aether").contains(name(e.getAsJsonObject())), tier + ": retired engines never drop");
        }
    }

    /** The cruiser's no-oil steam controller never drops beside a turbine one: its pool rolls only where the turbine pool cannot. */
    @Test void theCruiserDropsASteamControllerOnlyWithoutFuelOil() throws IOException {
        int steam = 0;
        for (JsonElement p : table("cruiser").getAsJsonArray("pools"))
            for (JsonElement e : p.getAsJsonObject().getAsJsonArray("entries")) {
                JsonObject entry = e.getAsJsonObject();
                if (name(entry).equals("skydock:turbine_engine_controls"))
                    assertEquals("skydock:fuel_oil_available", entry.getAsJsonArray("conditions").get(0).getAsJsonObject().get("condition").getAsString());
                if (!name(entry).equals("skydock:steam_engine_controls")) continue;
                steam++;
                JsonObject condition = entry.getAsJsonArray("conditions").get(0).getAsJsonObject();
                assertEquals("minecraft:inverted", condition.get("condition").getAsString());
                assertEquals("skydock:fuel_oil_available", condition.getAsJsonObject("term").get("condition").getAsString());
            }
        assertEquals(1, steam);
    }

    /** As on the shop gunships: every cannon has its crew cell and port, fires clear of its own hull, and its gunner sees out and can get to it. */
    @Test void everyGunCanBeMannedAndFiresClear() {
        for (String id : ALL) {
            GunshipsAuditTest.assertCannonsManned(id);
            GunshipsAuditTest.assertArcsClear(id);
            GunshipsAuditTest.assertGunnersSeeOut(id);
            GunshipsAuditTest.assertLaddersLeadSomewhere(id);
            GunshipsAuditTest.assertGunsReachable(id);
        }
    }

    @Test void searchlightsCanBeSwitchedOn() { for (String id : ALL) CivilShipsAuditTest.assertSearchlightsReachable(id); }

    @Test void animatedPartsStayWithinTheFrameBudget() {
        for (String id : ALL)
            assertTrue(DreadnoughtShipsAuditTest.partDraws(id) <= DreadnoughtShipsAuditTest.PART_BUDGET, id + " asks " + DreadnoughtShipsAuditTest.partDraws(id) + " part draws a frame");
    }

    /** The twin keeps every cell outside its engine room, so a pack without fuel oil meets the same ship. */
    @Test void theTwinSharesEveryCellOutsideItsEngineRoom() {
        Map<BlockPos, String> original = PatternAudit.cells("pirate_grim_albatross"), twin = PatternAudit.cells("pirate_grim_albatross_steam");
        Predicate<String> machinery = s -> s.contains("_engine_") || s.contains("steam_pipe") || s.contains("exhaust_trunk") || s.contains("_jet[")
                || s.contains("fuel_bunker") || s.contains("oil_tank");
        Set<BlockPos> room = new HashSet<>();
        original.forEach((p, s) -> { if (machinery.test(s)) room.add(p); });
        twin.forEach((p, s) -> { if (machinery.test(s)) room.add(p); });
        int minX = room.stream().mapToInt(BlockPos::getX).min().orElseThrow(), maxX = room.stream().mapToInt(BlockPos::getX).max().orElseThrow();
        int minZ = room.stream().mapToInt(BlockPos::getZ).min().orElseThrow();
        Predicate<BlockPos> inRoom = p -> p.getX() >= minX && p.getX() <= maxX && p.getZ() >= minZ;
        Set<BlockPos> all = new HashSet<>(original.keySet()); all.addAll(twin.keySet());
        for (BlockPos p : all) if (!inRoom.test(p)) assertEquals(original.get(p), twin.get(p), "the twin differs from its original at " + p);
    }

    @Test void theNpcTwinIsNamedForItsOriginalButPlayersMeetTheGrimAlbatross() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
        assertEquals("Grim Albatross", lang.get("pattern.skydock.pirate_grim_albatross.name").getAsString());
        assertEquals("Grim Albatross (Steam)", lang.get("pattern.skydock.pirate_grim_albatross_steam.name").getAsString());
        for (String id : List.of("corsair", "pirate_magpie", "pirate_black_kestrel", "pirate_grim_albatross", "pirate_grim_albatross_steam", "pirate_leviathan"))
            assertTrue(lang.has("pattern.skydock." + id + ".description"), id);
        assertTrue(lang.get("pattern.skydock.corsair.description").getAsString().contains("first pirate"));
    }
}
