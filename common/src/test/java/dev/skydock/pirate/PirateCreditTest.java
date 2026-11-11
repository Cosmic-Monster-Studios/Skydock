package dev.skydock.pirate;

import dev.skydock.Skydock;
import dev.skydock.cargo.Rewards;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Who is credited with sinking a pirate: crews that broke a twentieth of what it lost in the last two minutes, each in full. */
class PirateCreditTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);

    @Test void aCrewThatBrokeFivePercentOfRecentLossesIsCredited() { PirateCredit c = new PirateCredit(); c.lost(100, 100); c.hit(100, A, 5); c.hit(100, B, 4); assertEquals(Set.of(A), c.credited(200)); }
    @Test void taggingALeviathanOnceEarnsNothing() { PirateCredit c = new PirateCredit(); c.lost(0, 400); c.hit(0, A, 3); assertTrue(c.credited(10).isEmpty(), "3 of 400 is under 5%"); }
    @Test void severalCrewsAreCreditedWithoutSplitting() { PirateCredit c = new PirateCredit(); c.lost(0, 100); c.hit(0, A, 50); c.hit(0, B, 50); assertEquals(Set.of(A, B), c.credited(0)); }
    @Test void onlyTheLastTwoMinutesCount() {
        PirateCredit c = new PirateCredit(); c.lost(0, 100); c.hit(0, A, 10); c.lost(2_500, 10); c.hit(2_500, B, 1);
        assertEquals(Set.of(B), c.credited(2_500), "the hit at tick 0 is older than 120 s");
    }
    @Test void nothingLostNothingCredited() { PirateCredit c = new PirateCredit(); c.hit(0, A, 5); assertTrue(c.credited(0).isEmpty()); }
    @Test void onlyTheFirstSinkingUnlocksTheCorsair() {
        ResourceLocation corsair = Skydock.id("corsair");
        assertEquals(new Rewards.Grant(80, corsair, List.of(), null), PirateCredit.grant(80, corsair, Set.of()));
        assertEquals(new Rewards.Grant(80, null, List.of(), null), PirateCredit.grant(80, corsair, Set.of(corsair)), "later sinkings pay reputation only");
    }
    @Test void aHitAddsUpAcrossShotsAndNothingIsLostOrHitTwiceForNoCells() {
        PirateCredit c = new PirateCredit(); c.lost(0, 0); c.hit(0, A, 0); c.lost(0, 40); c.hit(0, A, 1); c.hit(5, A, 1);
        assertEquals(Set.of(A), c.credited(5), "two single-cell hits are 5% of 40");
    }
}
