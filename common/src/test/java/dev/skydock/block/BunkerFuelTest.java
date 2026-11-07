package dev.skydock.block;

import org.junit.jupiter.api.Test;
import java.util.function.IntSupplier;
import static org.junit.jupiter.api.Assertions.*;

class BunkerFuelTest {
    private static int lasts(FuelBurner burner, double load, int cap, IntSupplier next) {
        int n = 0; while (n < cap && burner.burn(load, next)) n++; return n;
    }
    @Test void anEnginesOwnSlotsComeFirst() { assertEquals(1600, EngineBlockEntity.scaledFuel(() -> 1600, () -> { fail("the bunker must not be drawn"); return 0; }, 1.0)); }
    @Test void aDryEngineDrawsFromTheBunker() { assertEquals(1600, EngineBlockEntity.scaledFuel(() -> 0, () -> 1600, 1.0)); }
    @Test void theEnginesEfficiencyAppliesOnceToBunkerFuel() { assertEquals(2560, EngineBlockEntity.scaledFuel(() -> 0, () -> 1600, EngineTier.AETHER.fuelEfficiency)); }
    @Test void aBunkerOfThreeCoalRunsAFullLoadEngineFor4800Ticks() {
        FuelBurner burner = new FuelBurner(); int[] coal = {3};
        IntSupplier bunker = () -> { if (coal[0] == 0) return 0; coal[0]--; return 1600; };
        assertEquals(4800, lasts(burner, 1, 10_000, () -> EngineBlockEntity.scaledFuel(() -> 0, bunker, 1.0)));
        assertEquals(0, coal[0]);
    }
    @Test void noLoadNeverDrawsFromTheBunker() { assertFalse(new FuelBurner().burn(0, () -> EngineBlockEntity.scaledFuel(() -> 0, () -> { fail("drawn at zero load"); return 0; }, 1.0))); }
    @Test void withNoFuelAnywhereTheEngineIsUnpowered() { assertFalse(new FuelBurner().burn(1, () -> EngineBlockEntity.scaledFuel(() -> 0, () -> 0, 1.0))); }
}
