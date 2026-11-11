package dev.skydock.ship;

import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A pirate leaves the yard with every formed engine holding the same run of full-load flight. */
class NpcFuelTest {
    @Test void everyFormedEngineStartsWithTwelveThousandFullLoadTicks() {
        for (EngineDesign d : EngineDesign.ALL)
            assertEquals(12_000, NpcShips.presetBurn(d) / EngineControllerBlockEntity.burnPerTick(1, d), 1e-6, d.id());
        assertEquals(12_000 * 11.0 / 1.60, NpcShips.presetBurn(EngineDesign.byId("aether_engine_large").orElseThrow()), 1e-6, "the aether drive burns 6.9 a tick at full");
    }
}
