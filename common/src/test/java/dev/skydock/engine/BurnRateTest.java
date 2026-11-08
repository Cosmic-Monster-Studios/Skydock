package dev.skydock.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A formed engine burns furnace ticks at its thrust over its efficiency, and a shared store counts at its burners' harmonic mean rate. */
class BurnRateTest {
    @Test void aSmallSteamEngineAtFullBurnsACoalIn880Ticks() {
        EngineDesign d = EngineDesign.byId("steam_engine_small").orElseThrow();
        assertEquals(2.0 / 1.10, EngineControllerBlockEntity.burnPerTick(1, d), 1e-9);
        assertEquals(880, 1600 / EngineControllerBlockEntity.burnPerTick(1, d), 1);
    }

    @Test void aBucketOfDieselRunsAMediumTurbineFor15000Ticks() {
        assertEquals(15_000, 50_000 / EngineControllerBlockEntity.burnPerTick(1, EngineDesign.byId("turbine_engine_medium").orElseThrow()), 1);
    }

    @Test void aCrystalRunsTheAetherDriveForAbout3500Ticks() {
        assertEquals(3491, 24_000 / EngineControllerBlockEntity.burnPerTick(1, EngineDesign.byId("aether_engine_large").orElseThrow()), 1);
    }

    @Test void flankDoublesTheBurn() {
        for (EngineDesign d : EngineDesign.ALL) {
            assertEquals(2 * EngineControllerBlockEntity.burnPerTick(1, d), EngineControllerBlockEntity.burnPerTick(2, d), 1e-12, d.id());
        }
    }

    @Test void storeEnergyCountsAtTheHarmonicMeanRate() {
        assertEquals(48_000, FuelStores.fullLoadTicks(96_000, new double[] {2.0, 2.0}), 1e-9);
        assertEquals(0, FuelStores.fullLoadTicks(96_000, new double[0]), 0);
    }

    @Test void theCartridgeSoundsOnceALoadAtMostEveryTenTicks() {
        assertTrue(EngineControllerBlockEntity.cartridgeSounds(0, 3, 100, Long.MIN_VALUE), "first crystals in");
        assertTrue(EngineControllerBlockEntity.cartridgeSounds(3, 4, 110, 100), "a hopper adding to a stack, ten ticks on");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControllerBlockEntity.cartridgeSounds(3, 4, 109, 100), "within ten ticks: quiet");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControllerBlockEntity.cartridgeSounds(4, 3, 500, 100), "a crystal burned: quiet");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControllerBlockEntity.cartridgeSounds(4, 4, 500, 100), "nothing changed: quiet");
    }

    @Test void aRefuelOfAQuarterBucketSoundsAndAPipesAtMostOnceASecond() {
        assertTrue(EngineControllerBlockEntity.refuelSounds(1000, false, 100, 99), "a bucket always sounds");
        assertTrue(EngineControllerBlockEntity.refuelSounds(250, true, 100, Long.MIN_VALUE), "a pipe's first quarter bucket");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControllerBlockEntity.refuelSounds(249, false, 100, Long.MIN_VALUE), "under 250 mB: quiet");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControllerBlockEntity.refuelSounds(249, true, 100, Long.MIN_VALUE), "a trickle: quiet");
        org.junit.jupiter.api.Assertions.assertFalse(EngineControllerBlockEntity.refuelSounds(1000, true, 119, 100), "a pipe within a second: quiet");
        assertTrue(EngineControllerBlockEntity.refuelSounds(1000, true, 120, 100), "a pipe a second on");
    }
}
