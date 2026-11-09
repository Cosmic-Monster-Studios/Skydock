package dev.skydock.engine;

import dev.skydock.ship.Telegraph;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The design's ship speeds (design §7): each ship reaches its listed speed up to a mass ceiling, and heavier ships fall short of it. */
class EngineSpeedTableTest {
    private record Row(String ship, double thrust, double aftCapacity, double cap, double listed, double ceiling) {}

    private static final Row[] TABLE = {
        new Row("Dragonfly, Zephyr Yacht", 4.5, 6.0, .552, 11.0, 64_400),
        new Row("Lantern Moth, Gull Courier", 2.0, 2.0, .48, 9.6, 31_800),
        new Row("Corsair, Prospector", 3.5, 4.0, .50, 10.0, 55_100),
        new Row("Ironclad Monitor", 11.5, 12.0, .58, 11.6, 158_300),
        new Row("Lifeline Tender, Horizon Surveyor", 7.0, 9.0, .58, 11.6, 96_000),
        new Row("Aether drive (pirate Leviathan)", 11.0, 12.0, .624, 12.5, 140_600),
        new Row("Cruiser steam twin", 7.0, 8.0, .50, 10.0, 111_500),
    };

    private static double blocksPerSecond(double thrust, double aftCapacity, double cap, double mass) {
        return 20 * Vectoring.topSpeed(0, Vectoring.forward(thrust, aftCapacity), cap, mass);
    }

    @Test void everyDesignShipReachesItsListedSpeedBelowItsMassCeiling() {
        for (Row r : TABLE) {
            assertEquals(r.listed(), blocksPerSecond(r.thrust(), r.aftCapacity(), r.cap(), r.ceiling()), .05, r.ship() + " at its ceiling");
            double heavy = blocksPerSecond(r.thrust(), r.aftCapacity(), r.cap(), 1.15 * r.ceiling());
            assertTrue(heavy < r.listed(), r.ship() + " at 1.15 x its ceiling: " + heavy);
        }
    }

    @Test void arkAndLinerAreMassLimited() {
        assertEquals(11.4, blocksPerSecond(11.0, 12.0, .624, 154_000), .1, "Nomad Ark");
        assertEquals(12.2, blocksPerSecond(11.0, 12.0, .624, 144_000), .1, "Celestial Liner");
    }

    @Test void bastionIsMassLimitedNearElevenAndAHalf() {
        assertEquals(11.51, 20 * Vectoring.topSpeed(0, 18, .624, 250_000), .1);
        assertEquals(13.73, 20 * Vectoring.topSpeed(0, 18 * Telegraph.FLANK_THRUST, .624 * Telegraph.FLANK_SPEED, 250_000), .1, "at FLANK");
    }

    @Test void twoExhaustJetsHoldATurbineLargeToSix() {
        assertEquals(6.0, Vectoring.forward(7.0, 6.0), 1e-12);
    }

    @Test void directThrustAddsToTheJets() {
        assertEquals(Vectoring.topSpeed(0, 3.5, 1, 50_000), Vectoring.topSpeed(1.5, 2.0, 1, 50_000), 1e-12);
    }
}
