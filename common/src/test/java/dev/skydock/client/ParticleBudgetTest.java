package dev.skydock.client;

import net.minecraft.client.ParticleStatus;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The shared particle budget: one cap for every ship, thinned by distance and by the Particles setting. */
class ParticleBudgetTest {
    @Test void budgetCapsEveryShipTogetherNearestFirst() {
        int used = 0; int[] got = new int[8];
        for (int ship = 0; ship < 8; ship++) { got[ship] = ParticleBudget.allowed(12, 10 + ship, used); used += got[ship]; }
        assertEquals(64, used);
        assertArrayEquals(new int[]{12, 12, 12, 12, 12, 4, 0, 0}, got);
    }
    @Test void distanceHalvesThenStopsParticles() {
        assertEquals(1, ParticleBudget.rateScale(48), 1e-9);
        assertEquals(.5, ParticleBudget.rateScale(48.01), 1e-9);
        assertEquals(.5, ParticleBudget.rateScale(128), 1e-9);
        assertEquals(0, ParticleBudget.rateScale(128.01), 1e-9);
        assertEquals(0, ParticleBudget.allowed(5, 128.01, 0));
        assertEquals(5, ParticleBudget.allowed(5, 100, 0), "drawn past vanilla's 32-block cull");
    }
    @Test void theParticleSettingIsRespected() {
        assertEquals(1, ParticleBudget.settingScale(ParticleStatus.ALL), 1e-9);
        assertEquals(.5, ParticleBudget.settingScale(ParticleStatus.DECREASED), 1e-9);
        assertEquals(0, ParticleBudget.settingScale(ParticleStatus.MINIMAL), 1e-9);
    }
    @Test void nothingWantedOrNothingLeftGivesNothing() {
        assertEquals(0, ParticleBudget.allowed(0, 5, 0)); assertEquals(0, ParticleBudget.allowed(-3, 5, 0)); assertEquals(0, ParticleBudget.allowed(4, 5, 70));
    }
}
