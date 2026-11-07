package dev.skydock.block;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Engine kinds extend the four shipped tiers without moving them. */
class EngineKindTest {
    @Test void theOldTiersAreTheFirstFourKinds() {
        for (EngineTier tier : EngineTier.values()) {
            assertEquals(tier.ordinal(), EngineKind.of(tier).ordinal(), tier.name());
            assertEquals(tier.name(), EngineKind.of(tier).name());
        }
    }
    @Test void rankFollowsTheOldSpeedLimits() {
        assertEquals(List.of(0, 1, 3, 5, 1, 2, 4, 6), Arrays.stream(EngineKind.values()).map(EngineKind::rank).toList());
        for (EngineTier a : EngineTier.values()) for (EngineTier b : EngineTier.values())
            assertEquals(Integer.signum(Double.compare(a.maxSpeed, b.maxSpeed)), Integer.signum(Integer.compare(EngineKind.of(a).rank(), EngineKind.of(b).rank())), a + " vs " + b);
    }
    @Test void everyKindHasAnEra() {
        assertEquals(List.of(Era.STEAM, Era.STEAM, Era.TURBINE, Era.AETHER, Era.STEAM, Era.STEAM, Era.TURBINE, Era.AETHER),
                Arrays.stream(EngineKind.values()).map(EngineKind::era).toList());
    }
    @Test void byIdClamps() {
        assertEquals(EngineKind.BRASS, EngineKind.byId(-4)); assertEquals(EngineKind.OIL_TURBINE, EngineKind.byId(6));
        assertEquals(EngineKind.AETHER_DRIVE, EngineKind.byId(7)); assertEquals(EngineKind.AETHER_DRIVE, EngineKind.byId(99));
    }
}
