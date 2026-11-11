package dev.skydock.data;

import dev.skydock.cargo.Shop;
import dev.skydock.engine.EngineDesign;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static dev.skydock.ship.HullStats.Part.BUNKER;
import static dev.skydock.ship.HullStats.Part.ENVELOPE;
import static dev.skydock.ship.HullStats.Part.OIL_TANK;
import static dev.skydock.ship.HullStats.Part.RUDDER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Dragonfly: a slim turbine racer, the prize for a first gold race medal, and its steam twin. */
class DragonflyAuditTest {
    @Test void theDragonflyMeetsItsDesign() {
        PatternAudit.Audit a = PatternAudit.audit("dragonfly");
        PatternAudit.assertValid(a, 0, ShipPattern.Unlock.PRIZE);
        assertEquals(DockTier.SCOUT, a.tier()); assertEquals(List.of(9, 7, 23), List.of(a.width(), a.height(), a.length()));
        PatternAudit.assertNear(a.cells(), 520, "cells"); PatternAudit.assertNear(a.mass(), 10_500, "mass"); PatternAudit.assertNear(a.lift(), 12_500, "lift");
        assertTrue(a.lift() >= a.mass(), "it floats");
        assertEquals(List.of(1, 1, 10), List.of(a.engines(), a.clamps(), a.liftSources()));
        assertEquals(List.of(2, 5, 1, 0), List.of(a.parts().get(RUDDER), a.parts().get(ENVELOPE), a.parts().get(OIL_TANK), a.parts().getOrDefault(BUNKER, 0)));
        assertEquals(1, PatternAudit.count("dragonfly", "skydock:turbine_engine_controls[formed=1]"), "one turbine medium");
    }

    @Test void theDragonflyReachesItsTurbineSpeedLimit() {
        double limit = EngineDesign.byId("turbine_engine_medium").orElseThrow().maxSpeed() * 20;
        assertEquals(limit, PatternAudit.topSpeed("dragonfly"), 1e-9, "the turbine limit binds, not the thrust");
        PatternAudit.assertNear(PatternAudit.topSpeed("dragonfly"), 11.0, "speed");
        PatternAudit.assertNear(PatternAudit.topSpeed("dragonfly") * Telegraph.FLANK_SPEED, 12.1, "flank speed");
    }

    @Test void theSteamTwinCopiesTheDragonfly() {
        PatternAudit.Audit a = PatternAudit.audit("dragonfly"), twin = CivilShipsAuditTest.assertTwin("dragonfly", 1, 2, 2, 0);
        assertTrue(twin.lift() >= twin.mass(), "the twin floats");
        assertEquals(1, PatternAudit.count("dragonfly_steam", "skydock:steam_engine_controls[formed=2]"), "one steam medium");
        assertEquals(0, PatternAudit.count("dragonfly_steam", "skydock:turbine_engine_controls") + PatternAudit.count("dragonfly_steam", "skydock:oil_tank"), "no oil aboard");
        assertEquals(List.of(2, 2), List.of(PatternAudit.count("dragonfly_steam", "skydock:steam_jet[facing=south]"),
                PatternAudit.count("dragonfly_steam", "skydock:steam_jet[facing=west]") + PatternAudit.count("dragonfly_steam", "skydock:steam_jet[facing=east]")));
        assertEquals(1, twin.parts().get(BUNKER));
        assertEquals(EngineDesign.byId("steam_engine_medium").orElseThrow().maxSpeed() * 20, PatternAudit.topSpeed("dragonfly_steam"), 1e-9, "10.0 b/s on steam");
        assertEquals(List.of(a.width(), a.height(), a.length()), List.of(twin.width(), twin.height(), twin.length()));
        Predicate<BlockPos> fore = p -> p.getZ() < 13;
        assertEquals(PatternAudit.cells("dragonfly").entrySet().stream().filter(e -> fore.test(e.getKey())).collect(Collectors.toSet()),
                PatternAudit.cells("dragonfly_steam").entrySet().stream().filter(e -> fore.test(e.getKey())).collect(Collectors.toSet()), "the fore half is shared, cell for cell");
    }

    @Test void theDragonflyCarriesItsSignatureParts() {
        String id = "dragonfly";
        assertEquals(List.of(2, 2, 4, 5), List.of(PatternAudit.count(id, "skydock:exhaust_jet[facing=south]"),
                PatternAudit.count(id, "skydock:exhaust_jet[facing=west]") + PatternAudit.count(id, "skydock:exhaust_jet[facing=east]"),
                PatternAudit.count(id, "skydock:speed_pennant"), PatternAudit.count(id, "skydock:lift_cell")));
        assertEquals(0, PatternAudit.count(id, "#skydock:engines"), "no old single-block engines");
        for (String gone : List.of("skydock:propeller", "skydock:vector_thruster", "skydock:exhaust_nozzle")) assertEquals(0, PatternAudit.count(id, gone), gone + " is removed");
        assertTrue(PatternAudit.count(id, "skydock:canopy_glass_slab") > 0, "a bubble canopy");
        int red = PatternAudit.count(id, "skydock:riveted_plating[color=red]"), white = PatternAudit.count(id, "skydock:riveted_plating[color=white]");
        assertTrue(red > 0 && white > 0); assertEquals(PatternAudit.count(id, "skydock:riveted_plating"), red + white, "red-and-white plating only");
        List<BlockPos> fins = PatternAudit.find(id, "skydock:rudder_fin");
        assertEquals(2, fins.size()); assertTrue(fins.stream().allMatch(p -> p.getZ() >= 23), "twin fins at the tail");
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        List<BlockPos> side = PatternAudit.find(id, "skydock:exhaust_jet").stream().filter(p -> !"south".equals(PatternAudit.property(cells.get(p), "facing"))).toList();
        assertTrue(side.stream().anyMatch(p -> p.getX() == 11) && side.stream().anyMatch(p -> p.getX() == 19), "one side jet to port, one to starboard");
        assertTrue(side.stream().allMatch(p -> p.getZ() >= 21), "side jets a quarter length aft of centre, so they turn");
        for (BlockPos jet : PatternAudit.find(id, "#skydock:nozzles"))
            assertFalse(cells.containsKey(jet.relative(Direction.byName(PatternAudit.property(cells.get(jet), "facing")))), "the jet at " + jet + " blows into open air");
        assertTrue(PatternAudit.find(id, "skydock:aether_envelope").stream().allMatch(p -> p.getY() == 0), "the envelopes form a keel pod");
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst(), clamp = PatternAudit.find(id, "skydock:mooring_clamp").getFirst();
        assertTrue(clamp.getZ() > helm.getZ() && clamp.distManhattan(helm) <= 3, "the clamp sits just behind the cockpit");
        assertTrue(PatternAudit.find(id, "skydock:speed_pennant").stream().allMatch(p -> p.getX() == 11 || p.getX() == 19), "pennants on the wingtip masts");
    }

    @Test void theDragonflyIsARacePrizeNotForSale() throws IOException {
        assertFalse(Files.readString(Path.of("src/main/resources/data/skydock/cargo/shop.json")).contains("skydock:dragonfly"));
        assertTrue(Files.readString(Path.of("src/main/resources/data/skydock/races/prizes.json")).contains("\"skydock:dragonfly\""));
        assertEquals("dragonfly", PatternAudit.steamTwinOf("dragonfly_steam"), "the first gold also unlocks the twin (C54)");
        ShipPattern twin = BuiltInStandIns.parseShipped("dragonfly_steam");
        Predicate<BlockState> turbine = s -> s.is(Blocks.CARVED_PUMPKIN);
        assertTrue(Shop.visible(Set.of(ResourceLocation.parse("skydock:dragonfly")), twin, turbine, false), "the first gold unlocks the twin");
        assertFalse(Shop.visible(Set.of(), twin, turbine, false));
    }
}
