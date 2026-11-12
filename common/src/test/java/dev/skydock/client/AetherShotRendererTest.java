package dev.skydock.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** An aether shot's drawn size: as authored up close, wider with distance so a far shot still covers a few pixels. */
class AetherShotRendererTest {
    @Test void aShotKeepsItsAuthoredWidthAtTheCamera() {
        assertEquals(AetherShotRenderer.WIDTH, AetherShotRenderer.width(AetherShotRenderer.WIDTH, 0), 1e-6);
        assertEquals(AetherShotRenderer.CORE, AetherShotRenderer.width(AetherShotRenderer.CORE, 0), 1e-6);
        assertEquals(AetherShotRenderer.WIDTH, AetherShotRenderer.width(AetherShotRenderer.WIDTH, -5), 1e-6);
    }
    @Test void aFarShotStaysAboutAsWideOnScreen() {
        // Width over distance is the on-screen size: at the cannon's range it holds at least the growth per block.
        for (double distance : new double[]{32, 64, 128})
            assertTrue(AetherShotRenderer.width(AetherShotRenderer.WIDTH, distance) / distance >= AetherShotRenderer.GROWTH, "at " + distance);
        assertEquals(AetherShotRenderer.WIDTH + AetherShotRenderer.GROWTH * 100, AetherShotRenderer.width(AetherShotRenderer.WIDTH, 100), 1e-5);
    }
    @Test void theCoreKeepsItsShareOfTheStreak() {
        float share = AetherShotRenderer.CORE / AetherShotRenderer.WIDTH;
        for (double distance : new double[]{0, 20, 128})
            assertEquals(share, AetherShotRenderer.width(AetherShotRenderer.CORE, distance) / AetherShotRenderer.width(AetherShotRenderer.WIDTH, distance), 1e-6);
    }
    @Test void theStreakIsShorterThanOneTickOfFlightUpClose() {
        assertEquals(AetherShotRenderer.LENGTH, AetherShotRenderer.length(AetherShotRenderer.WIDTH), 1e-6);
        assertTrue(AetherShotRenderer.LENGTH < dev.skydock.gun.CannonAim.SPEED, "consecutive frames never overlap into a solid line");
    }
    @Test void aFarStreakStaysLongerThanItIsWide() {
        for (double distance : new double[]{0, 40, 100, 128}) {
            float width = AetherShotRenderer.width(AetherShotRenderer.WIDTH, distance);
            assertTrue(AetherShotRenderer.length(width) >= AetherShotRenderer.SLENDER * width - 1e-6, "at " + distance);
        }
    }
}
