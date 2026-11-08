package dev.skydock.engine;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Aether crystals grow only high up, under open sky, into an empty cell or their own cluster, through three stages, at the rule's chance. */
class AetherGrowthTest {
    @Test void growsOnlyHighUnderOpenSkyIntoRoom() {
        assertEquals(192, AetherGrowth.MIN_Y);
        assertTrue(AetherGrowth.grows(192, true, true));
        assertFalse(AetherGrowth.grows(191, true, true), "too low");
        assertFalse(AetherGrowth.grows(200, false, true), "covered");
        assertFalse(AetherGrowth.grows(200, true, false), "no room");
    }

    @Test void stagesRiseToLargeAndStop() {
        assertEquals(0, AetherGrowth.nextStage(-1), "a small cluster starts");
        assertEquals(1, AetherGrowth.nextStage(0));
        assertEquals(2, AetherGrowth.nextStage(1));
        assertEquals(2, AetherGrowth.nextStage(2), "a large cluster stays large");
    }

    @Test void theChanceComesFromTheRuleAndNeverDividesByZero() {
        assertTrue(AetherGrowth.picks(0));
        for (int roll = 1; roll < 4; roll++) assertFalse(AetherGrowth.picks(roll), "roll " + roll);
        assertEquals(4, AetherGrowth.chance(4));
        assertEquals(1, AetherGrowth.chance(1), "1 in 1 always picks");
        assertEquals(1, AetherGrowth.chance(0), "a rule below 1 counts as 1");
        assertEquals(1, AetherGrowth.chance(-7), "a rule below 1 counts as 1");
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 100; i++) {
            assertTrue(AetherGrowth.picks(0, random), "a zero rule rolls 1 in 1, never nextInt(0)");
            assertTrue(AetherGrowth.picks(-3, random), "a negative rule rolls 1 in 1");
        }
        int picked = 0;
        for (int i = 0; i < 40_000; i++) if (AetherGrowth.picks(4, random)) picked++;
        assertEquals(10_000, picked, 500, "about 1 in 4");
    }

    @Test void aLargeClusterTakesAbout80Minutes() {
        assertEquals(32_768, AetherGrowth.expectedTicks(4, 1), 1e-6, "4096 / 3 x 6 faces x 1 in 4");
        assertEquals(98_304, AetherGrowth.expectedTicks(4, 3), 1e-6);
        assertEquals(82, AetherGrowth.expectedTicks(4, 3) / 20 / 60, 1, "minutes");
        assertEquals(AetherGrowth.expectedTicks(1, 3), AetherGrowth.expectedTicks(0, 3), 1e-6, "the rule is clamped to 1");
    }

    @Test void anOutcropHasThreeToSixBuds() {
        java.util.List<Integer> cells = java.util.List.of(0, 1, 2, 3, 4, 5, 6, 7, 8);
        assertEquals(java.util.List.of(0, 1, 2, 3), AetherGrowth.buds(cells, 4));
        assertEquals(6, AetherGrowth.buds(cells, 9).size(), "never more than 6");
        assertEquals(3, AetherGrowth.buds(cells, 1).size(), "never fewer than 3");
        assertEquals(java.util.List.of(), AetherGrowth.buds(java.util.List.of(0, 1), 4), "too little ground: no outcrop at all");
        assertEquals(java.util.List.of(0, 1, 2), AetherGrowth.buds(java.util.List.of(0, 1, 2), 5));
    }
}
