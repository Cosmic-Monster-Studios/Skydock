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
    @Test void theSharedCountStartsAfreshEachTick() {
        var budget = new ParticleBudget.Counter();
        assertEquals(40, budget.spend(1, 40, 10), "the old engines spend first");
        assertEquals(24, budget.spend(1, 40, 10), "a formed engine's renderer gets what the tick has left");
        assertEquals(0, budget.spend(1, 5, 10));
        assertEquals(5, budget.spend(2, 5, 10), "a new tick, a new budget");
        assertEquals(0, budget.spend(2, 5, 128.01), "too far spends nothing");
        assertEquals(59, budget.spend(2, 100, 10));
    }
    @Test void pacingKeepsTheFractionAndOwesWholeParticles() {
        var pace = new ParticleBudget.Pace(); int total = 0;
        for (int t = 0; t < 20; t++) total += pace.due(1, false);
        assertEquals(1, total, "1 a second is one particle in twenty ticks");
        total = 0;
        for (int t = 0; t < 20; t++) total += pace.due(30, false);
        assertEquals(30, total, "1.5 a tick alternates 1 and 2");
    }
    @Test void deniedParticlesAreNotCarriedOver() {
        var pace = new ParticleBudget.Pace(); var budget = new ParticleBudget.Counter();
        budget.spend(1, 64, 10);
        assertEquals(0, budget.spend(1, pace.due(40, false), 10), "the tick's budget is gone");
        assertEquals(2, budget.spend(2, pace.due(40, false), 10), "the next tick owes only its own two");
    }
    @Test void pausedTicksOweNothingSoUnpausingNeverBursts() {
        var pace = new ParticleBudget.Pace();
        for (int t = 0; t < 200; t++) assertEquals(0, pace.due(12, true));
        assertEquals(0, pace.due(12, false), "0.6 owed after the first unpaused tick");
        assertEquals(1, pace.due(12, false));
        assertEquals(0, pace.due(0, false)); assertEquals(0, pace.due(-5, false));
    }
    @Test void theEmitEntryPointAppliesSettingDistanceAndTheSharedCap() {
        var budget = new ParticleBudget.Counter();
        var near = new ParticleBudget.Pace(); var mid = new ParticleBudget.Pace(); var far = new ParticleBudget.Pace(); var off = new ParticleBudget.Pace();
        assertEquals(40, near.emit(budget, 1, 800, 10, ParticleStatus.ALL, false));
        assertEquals(24, mid.emit(budget, 1, 1600, 60, ParticleStatus.ALL, false), "half rate is 40, the cap leaves 24");
        assertEquals(0, far.emit(budget, 1, 1600, 129, ParticleStatus.ALL, false));
        assertEquals(0, off.emit(budget, 1, 1600, 10, ParticleStatus.MINIMAL, false));
        assertEquals(20, new ParticleBudget.Pace().emit(budget, 2, 800, 10, ParticleStatus.DECREASED, false), "Decreased halves 40 to 20");
        assertEquals(0, new ParticleBudget.Pace().emit(budget, 3, 800, 10, ParticleStatus.ALL, true), "paused owes nothing");
    }
    @Test void anImpactBurstAndAPacedEmitterDrawOnOneCount() {
        var budget = new ParticleBudget.Counter();
        assertEquals(60, new ParticleBudget.Pace().emit(budget, 1, 1200, 10, ParticleStatus.ALL, false), "the engines spend 60 of the tick's 64");
        assertEquals(4, ParticleBudget.burst(budget, 1, 8, 10, ParticleStatus.ALL, false), "an impact gets the 4 left");
        assertEquals(0, new ParticleBudget.Pace().emit(budget, 1, 1200, 10, ParticleStatus.ALL, false), "and nothing is left after it");
        assertEquals(8, ParticleBudget.burst(budget, 2, 8, 10, ParticleStatus.ALL, false), "a new tick, the whole burst");
        assertEquals(4, ParticleBudget.burst(budget, 2, 8, 60, ParticleStatus.ALL, false), "half beyond 48 blocks");
        assertEquals(4, ParticleBudget.burst(budget, 2, 8, 10, ParticleStatus.DECREASED, false), "Decreased halves it");
        assertEquals(0, ParticleBudget.burst(budget, 2, 8, 10, ParticleStatus.MINIMAL, false));
        assertEquals(0, ParticleBudget.burst(budget, 2, 8, 129, ParticleStatus.ALL, false));
        assertEquals(0, ParticleBudget.burst(budget, 2, 8, 10, ParticleStatus.ALL, true), "paused spends nothing");
        assertEquals(64 - 16, new ParticleBudget.Pace().emit(budget, 2, 2000, 10, ParticleStatus.ALL, false), "the bursts' 16 came out of the same 64");
    }
}
