package dev.skydock.engine;

import org.junit.jupiter.api.Test;

import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A running engine stays lit from one fuel item to the next, goes dark and sputters once when it runs dry, and never edits a hull to light. */
class EngineFuelTest {
    private static final EngineDesign SMALL = EngineDesign.byId("steam_engine_small").orElseThrow();
    private static final IntSupplier COAL = () -> 1600;

    private static double held(EngineFuel fuel) { return fuel.burner.remaining / EngineControllerBlockEntity.burnPerTick(1, SMALL); }

    /** Runs the engine on bunker coal for {@code ticks}, asserting it shows lit on every tick; returns how many item boundaries it crossed. */
    private static int runLit(double load, int ticks) {
        EngineFuel fuel = new EngineFuel();
        int boundaries = 0;
        for (long t = 0; t < ticks; t++) {
            assertTrue(fuel.burn(EngineControllerBlockEntity.burnPerTick(load, SMALL), COAL, t));
            if (fuel.burner.remaining == 0) boundaries++;
            assertTrue(fuel.lit(true, held(fuel), t), "dark at tick " + t + " (load " + load + ")");
            assertFalse(fuel.sputters(held(fuel), t));
        }
        return boundaries;
    }

    @Test void aSmallSteamEngineOnBunkerCoalStaysLitAcrossItemsAtFull() {
        assertTrue(runLit(1, 4 * 880) >= 3, "the run must cross item boundaries where it holds exactly nothing");
    }

    @Test void andAtFlank() {
        assertTrue(runLit(2, 4 * 440) >= 3, "the run must cross item boundaries where it holds exactly nothing");
    }

    @Test void anEngineThatRunsDryGoesDarkAndSputtersOnce() {
        EngineFuel fuel = new EngineFuel();
        double perTick = EngineControllerBlockEntity.burnPerTick(1, SMALL);
        int[] coals = {1};
        IntSupplier one = () -> coals[0]-- > 0 ? 1600 : 0;
        long t = 0;
        while (fuel.burn(perTick, one, t)) t++;
        assertEquals(0, fuel.burner.remaining, 0);
        assertFalse(fuel.lit(true, held(fuel), t), "a stalled engine holding nothing is dark at once");
        assertTrue(fuel.sputters(held(fuel), t + 5));
        assertFalse(fuel.sputters(held(fuel), t + 6), "it sputters once");
    }

    @Test void anIdleEngineIsLitOnlyWhileItHoldsFuelAndFormed() {
        EngineFuel fuel = new EngineFuel();
        assertFalse(fuel.lit(true, 0, 100));
        assertTrue(fuel.lit(true, 1, 100));
        assertFalse(fuel.lit(false, 1, 100));
        assertFalse(fuel.sputters(0, 100), "an engine that never burned does not sputter");
    }

    @Test void lightingAboardMakesNoHullEdit() {
        assertFalse(EngineFuel.writesState(true, false, true));
        assertFalse(EngineFuel.writesState(true, true, false));
        assertTrue(EngineFuel.writesState(false, false, true));
        assertTrue(EngineFuel.writesState(false, true, false));
        assertFalse(EngineFuel.writesState(false, true, true));
    }
}
