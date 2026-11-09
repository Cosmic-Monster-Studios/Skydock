package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.ship.NozzleJob;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The engine screen's data slots: their order, and values that always fit the 16-bit signed wire. */
class EngineControlsMenuTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static EngineDesign design(String id) { return EngineDesign.byId(id).orElseThrow(); }

    @Test void theSlotsComeInThePlannedOrder() {
        assertEquals(0, EngineControlsMenu.FUEL);
        assertEquals(1, EngineControlsMenu.OUTPUT);
        assertEquals(2, EngineControlsMenu.DESIGN);
        assertEquals(3, EngineControlsMenu.MISSING_CASING);
        assertEquals(4, EngineControlsMenu.MISSING_WORKING);
        assertEquals(5, EngineControlsMenu.MISSING_OUTLET);
        assertEquals(6, EngineControlsMenu.OIL_AVAILABLE);
        assertEquals(7, EngineControlsMenu.NOZZLES);
        assertEquals(12, EngineControlsMenu.BLOCKED);
        assertEquals(EngineControlsMenu.BLOCKED + 1, EngineControlsMenu.FUEL_TENTHS, "slots added after the planned ones keep 6b's indices");
        assertEquals(EngineControlsMenu.TARGET + 1, EngineControlsMenu.ENGINES, "6b's engine count follows 6a's slots");
        assertEquals(17, EngineControlsMenu.COUNT);
    }

    @Test void theFuelBarIsTheShareOfAFullStore() {
        assertEquals(0, EngineControlsMenu.fuelBar(0, 1000));
        assertEquals(500, EngineControlsMenu.fuelBar(500, 1000));
        assertEquals(1000, EngineControlsMenu.fuelBar(1000, 1000));
        assertEquals(1000, EngineControlsMenu.fuelBar(1e12, 1000), "a richer fuel than the reference reads full");
        assertEquals(0, EngineControlsMenu.fuelBar(-5, 1000));
        assertEquals(0, EngineControlsMenu.fuelBar(Double.NaN, 1000));
        assertEquals(0, EngineControlsMenu.fuelBar(500, 0), "no store (an empty tank of no oil) reads empty");
    }

    @Test void aFullStoreIsTheEraSlotsOrTankFilled() {
        assertEquals(5 * 64 * 1600.0, EngineControlsMenu.fullStore(Era.STEAM, 0), "five stacks of coal");
        assertEquals(6 * 64.0 * FuelStores.CRYSTAL_TICKS, EngineControlsMenu.fullStore(Era.AETHER, 0));
        assertEquals(EngineControllerBlockEntity.TURBINE_TANK * 2.5, EngineControlsMenu.fullStore(Era.TURBINE, 2.5));
        assertEquals(0, EngineControlsMenu.fullStore(Era.TURBINE, 0));
        // A full steam medium of coal holds about 146 minutes, and its bar reads full rather than saturating at 20.
        EngineDesign medium = design("steam_engine_medium");
        double held = 5 * 64 * 1600.0;
        assertEquals(1000, EngineControlsMenu.fuelBar(held, EngineControlsMenu.fullStore(Era.STEAM, 0)));
        assertEquals(500, EngineControlsMenu.fuelBar(held / 2, EngineControlsMenu.fullStore(Era.STEAM, 0)));
        assertTrue(held / EngineControllerBlockEntity.burnPerTick(1, medium) / 1200 > 140);
    }

    @Test void fuelMinutesAreTenthsRoundedDownAndCapped() {
        assertEquals(10, EngineControlsMenu.fuelTenths(1200));
        assertEquals(10, EngineControlsMenu.fuelTenths(1319), "never shows more fuel than there is");
        assertEquals(0, EngineControlsMenu.fuelTenths(119));
        assertEquals(Short.MAX_VALUE, EngineControlsMenu.fuelTenths(1e12));
        assertEquals(0, EngineControlsMenu.fuelTenths(Double.NaN));
        // A full aether breech, the largest store an engine holds: 6 stacks of crystals at the drive's full burn.
        EngineDesign aether = design("aether_engine_large");
        double breech = 6 * 64.0 * FuelStores.CRYSTAL_TICKS / EngineControllerBlockEntity.burnPerTick(1, aether);
        assertEquals((int) (breech / 120), EngineControlsMenu.fuelTenths(breech), "fits without the cap");
    }

    @Test void outputIsSignedHundredthsAndClamped() {
        assertEquals(75, EngineControlsMenu.outputSlot(.75));
        assertEquals(-50, EngineControlsMenu.outputSlot(-.5));
        assertEquals(0, EngineControlsMenu.outputSlot(Double.NaN));
        assertEquals(Short.MAX_VALUE, EngineControlsMenu.outputSlot(1e9));
        assertEquals(Short.MIN_VALUE, EngineControlsMenu.outputSlot(-1e9));
    }

    @Test void theDesignSlotIsTheIndexInTheEraPlusOne() {
        assertEquals(0, EngineControlsMenu.designSlot(Era.STEAM, null));
        assertEquals(1, EngineControlsMenu.designSlot(Era.STEAM, design("steam_engine_small")));
        assertEquals(2, EngineControlsMenu.designSlot(Era.STEAM, design("steam_engine_medium")));
        assertEquals(1, EngineControlsMenu.designSlot(Era.TURBINE, design("turbine_engine_medium")));
        assertEquals(2, EngineControlsMenu.designSlot(Era.TURBINE, design("turbine_engine_large")));
        assertEquals(1, EngineControlsMenu.designSlot(Era.AETHER, design("aether_engine_large")));
        assertEquals(0, EngineControlsMenu.designSlot(Era.AETHER, design("steam_engine_small")), "another era's design is not this controller's");
    }

    @Test void aDesignSlotReadsBackAndOutOfRangeIsNone() {
        for (Era era : Era.values()) for (EngineDesign d : EngineDesign.of(era)) {
            assertEquals(d, EngineControlsMenu.designOf(era, EngineControlsMenu.designSlot(era, d)));
        }
        assertNull(EngineControlsMenu.designOf(Era.STEAM, 0));
        assertNull(EngineControlsMenu.designOf(Era.STEAM, 3));
        assertNull(EngineControlsMenu.designOf(Era.AETHER, -1));
    }

    @Test void anEraReadFromTheWireIsClamped() {
        assertEquals(Era.STEAM, EngineControlsMenu.era(0));
        assertEquals(Era.AETHER, EngineControlsMenu.era(Era.AETHER.ordinal()));
        assertEquals(Era.STEAM, EngineControlsMenu.era(-4));
        assertEquals(Era.STEAM, EngineControlsMenu.era(99));
    }

    @Test void fuelPutInShovelsAtMostEveryTenTicks() {
        assertTrue(EngineControlsMenu.shovelSounds(0, 64, 100, Long.MIN_VALUE), "the first fuel in");
        assertTrue(EngineControlsMenu.shovelSounds(64, 65, 110, 100), "more fuel, ten ticks on");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControlsMenu.shovelSounds(64, 65, 109, 100), "within ten ticks: quiet");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControlsMenu.shovelSounds(65, 1, 500, 100), "fuel taken out: quiet");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControlsMenu.shovelSounds(5, 5, 500, 100), "nothing changed: quiet");
    }

    @Test void eachEraOpensWithItsOwnSound() {
        assertEquals("engine.steam.furnace_door", EngineControllerBlock.openCue(Era.STEAM));
        assertEquals("engine.turbine.valve_wheel", EngineControllerBlock.openCue(Era.TURBINE));
        assertEquals("engine.aether.breech_lock", EngineControllerBlock.openCue(Era.AETHER));
    }

    @Test void eachEraHasItsSlots() {
        assertEquals(5, EngineControllerBlockEntity.slots(Era.STEAM));
        assertEquals(0, EngineControllerBlockEntity.slots(Era.TURBINE));
        assertEquals(6, EngineControllerBlockEntity.slots(Era.AETHER));
    }
    @Test void screenCountsBlockedNozzles() {
        BlockPos c = new BlockPos(0, 64, 0);
        java.util.List<DriveNetworks.Nozzle> jets = java.util.List.of(
                new DriveNetworks.Nozzle(c.south(2), NozzleJob.MAIN, 2.0, false, false),
                new DriveNetworks.Nozzle(c.south(2).east(), NozzleJob.MAIN, 2.0, true, false),
                new DriveNetworks.Nozzle(c.south(2).west(), NozzleJob.MAIN, 2.0, false, false));
        DriveNetworks.Network n = new DriveNetworks.Network(Era.STEAM, java.util.List.of(c), jets);
        assertArrayEquals(new int[] {2, 0, 0, 0, 0, 1}, EngineControlsMenu.nozzleSlots(n));
        assertArrayEquals(new int[6], EngineControlsMenu.nozzleSlots(null), "an engine on no network reaches nothing");
    }

    @Test void theEngineSlotCountsTheNetworksEnginesAndZeroForNone() {
        BlockPos c = new BlockPos(0, 64, 0);
        assertEquals(0, EngineControlsMenu.engineSlot(null));
        assertEquals(1, EngineControlsMenu.engineSlot(new DriveNetworks.Network(Era.STEAM, java.util.List.of(c), java.util.List.of())));
        assertEquals(3, EngineControlsMenu.engineSlot(new DriveNetworks.Network(Era.STEAM, java.util.List.of(c, c.east(5), c.west(5)), java.util.List.of())));
    }
    @Test void theNozzleLineSaysWhyAnEnginePushesNothingAndBlockedShowsOnlyOnANetwork() {
        assertEquals(EngineControlsMenu.NozzleLine.NO_NETWORK, EngineControlsMenu.nozzleLine(0, 3, 1));
        assertEquals(EngineControlsMenu.NozzleLine.NONE, EngineControlsMenu.nozzleLine(1, 0, 0));
        assertEquals(EngineControlsMenu.NozzleLine.COUNTS, EngineControlsMenu.nozzleLine(2, 2, 0));
        assertEquals(EngineControlsMenu.NozzleLine.COUNTS, EngineControlsMenu.nozzleLine(1, 0, 2), "all blocked still lists the counts");
        assertTrue(EngineControlsMenu.showsBlocked(1, 2));
        assertFalse(EngineControlsMenu.showsBlocked(1, 0));
        assertFalse(EngineControlsMenu.showsBlocked(0, 2));
    }
}
