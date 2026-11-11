package dev.skydock.engine;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ControllerTopUpTest {
    @Test void aSteamControllerTopsItsBurnInFullLoadTicks() {
        double bpt = 3.5 / 1.20;   // a steam medium at full load
        assertEquals(24_000 * bpt, EngineControllerBlockEntity.topUpBurn(0, 24_000, bpt), 1e-6);
        assertEquals(24_000 * bpt, EngineControllerBlockEntity.topUpBurn(12_000 * bpt, 24_000, bpt), 1e-6, "tops up, never doubles");
        assertEquals(30_000 * bpt, EngineControllerBlockEntity.topUpBurn(30_000 * bpt, 24_000, bpt), 1e-6, "never lowers a fuller store");
    }
}
