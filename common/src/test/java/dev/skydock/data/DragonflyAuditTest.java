package dev.skydock.data;

import dev.skydock.cargo.Shop;
import dev.skydock.engine.EngineDesign;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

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
        assertEquals(List.of(2, 1), List.of(a.parts().get(RUDDER), a.parts().get(OIL_TANK)));
        assertTrue(a.parts().get(ENVELOPE) > 0, "it rides on aether envelopes");
    }

    @Test void theDragonflyReachesItsTurbineSpeedLimit() {
        double limit = EngineDesign.byId("turbine_engine_medium").orElseThrow().maxSpeed() * 20;
        assertEquals(limit, PatternAudit.topSpeed("dragonfly"), 1e-9, "the turbine limit binds, not the thrust");
        PatternAudit.assertNear(PatternAudit.topSpeed("dragonfly"), 11.0, "speed");
        PatternAudit.assertNear(PatternAudit.topSpeed("dragonfly") * Telegraph.FLANK_SPEED, 12.1, "flank speed");
    }

    /** The two race alike: the fore half is shared cell for cell, and the steam twin reaches its own engine's limit. */
    @Test void theSteamTwinCopiesTheDragonfly() {
        assertEquals(EngineDesign.byId("steam_engine_medium").orElseThrow().maxSpeed() * 20, PatternAudit.topSpeed("dragonfly_steam"), 1e-9, "10.0 b/s on steam");
        double middle = 3 + PatternAudit.audit("dragonfly").length() * .45;
        Predicate<BlockPos> fore = p -> p.getZ() < middle;
        assertEquals(PatternAudit.cells("dragonfly").entrySet().stream().filter(e -> fore.test(e.getKey())).collect(Collectors.toSet()),
                PatternAudit.cells("dragonfly_steam").entrySet().stream().filter(e -> fore.test(e.getKey())).collect(Collectors.toSet()), "the fore half is shared, cell for cell");
    }

    @Test void theDragonflyCarriesItsSignatureParts() {
        String id = "dragonfly";
        PatternAudit.Audit a = PatternAudit.audit(id);
        assertTrue(PatternAudit.count(id, "skydock:canopy_glass") + PatternAudit.count(id, "skydock:canopy_glass_slab") + PatternAudit.count(id, "skydock:canopy_glass_stairs") > 0, "a bubble canopy");
        CivilShipsAuditTest.assertLivery(id, "red", "white");
        assertEquals(2, CivilShipsAuditTest.stern(id, "skydock:rudder_fin").size(), "twin fins at the tail");
        BlockPos helm = PatternAudit.find(id, "skydock:helm").getFirst(), clamp = PatternAudit.find(id, "skydock:mooring_clamp").getFirst();
        assertTrue(clamp.getZ() > helm.getZ() && clamp.distManhattan(helm) <= 5, "the clamp sits just behind the cockpit");
        int port = (a.tier().width - a.width()) / 2, starboard = port + a.width() - 1;
        List<BlockPos> pennants = PatternAudit.find(id, "skydock:speed_pennant");
        assertTrue(pennants.size() >= 4 && pennants.stream().allMatch(p -> p.getX() <= port + 2 || p.getX() >= starboard - 2), "pennants on the wingtips");
    }

    @Test void theDragonflyIsARacePrizeNotForSale() throws IOException {
        assertFalse(Files.readString(Path.of("src/main/resources/data/skydock/cargo/shop.json")).contains("skydock:dragonfly"));
        assertTrue(Files.readString(Path.of("src/main/resources/data/skydock/races/prizes.json")).contains("\"skydock:dragonfly\""));
        assertEquals("dragonfly", PatternAudit.steamTwinOf("dragonfly_steam"), "the first gold also unlocks the twin");
        ShipPattern twin = BuiltInStandIns.parseShipped("dragonfly_steam");
        Predicate<BlockState> turbine = s -> s.is(Blocks.CARVED_PUMPKIN);
        assertTrue(Shop.visible(Set.of(ResourceLocation.parse("skydock:dragonfly")), twin, turbine, false), "the first gold unlocks the twin");
        assertFalse(Shop.visible(Set.of(), twin, turbine, false));
    }
}
