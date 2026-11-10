package dev.skydock.gun;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The aether shot's pure rules: its range, which hit along a tick's segment wins, and the live cap. */
class AetherShotTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aShotFizzlesAfter128Blocks() { assertFalse(AetherShot.spent(127.9)); assertTrue(AetherShot.spent(128)); }
    @Test void theNearestHitWins() {
        assertEquals(1, AetherShot.nearest(9, 4, Double.NaN), "a hull in front of the terrain");
        assertEquals(2, AetherShot.nearest(Double.NaN, 3, 2.5), "a creature in front of the hull");
        assertEquals(0, AetherShot.nearest(1, Double.NaN, Double.NaN));
        assertEquals(0, AetherShot.nearest(2, 2, 2), "ties go to the lower index");
        assertEquals(-1, AetherShot.nearest(Double.NaN, Double.NaN, Double.NaN), "a miss");
    }
    @Test void aLevelHoldsAtMost64LiveShots() { assertTrue(AetherShot.underCap(63)); assertFalse(AetherShot.underCap(64)); }
}
