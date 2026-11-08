package dev.skydock.engine;

import dev.skydock.block.Era;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
        assertEquals(16, EngineControlsMenu.COUNT);
    }

    @Test void theFuelBarFillsAtTwentyMinutesAsTheHelmGaugeDoes() {
        assertEquals(0, EngineControlsMenu.fuelBar(0));
        assertEquals(500, EngineControlsMenu.fuelBar(12_000));
        assertEquals(1000, EngineControlsMenu.fuelBar(24_000));
        assertEquals(1000, EngineControlsMenu.fuelBar(1e12));
        assertEquals(0, EngineControlsMenu.fuelBar(-5));
        assertEquals(0, EngineControlsMenu.fuelBar(Double.NaN));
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

    @Test void eachEraHasItsSlots() {
        assertEquals(5, EngineControllerBlockEntity.slots(Era.STEAM));
        assertEquals(0, EngineControllerBlockEntity.slots(Era.TURBINE));
        assertEquals(6, EngineControllerBlockEntity.slots(Era.AETHER));
    }
}
