package dev.skydock.cargo;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RewardsTest {
    private static final ResourceLocation DRAGONFLY = ResourceLocation.parse("skydock:dragonfly");

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void anOfflinePlayersCrateWaitsForTheirNextTerminalVisit() {
        CargoProfile p = new CargoProfile();
        assertTrue(Rewards.apply(p, new Rewards.Grant(0, null, List.of(), CrateRank.BRASS), false));
        assertEquals(List.of(CrateRank.BRASS), p.pendingCrates);
        assertEquals(List.of(CrateRank.BRASS), CargoProfile.load(p.save()).pendingCrates, "the queued crate is saved");
    }
    @Test void anOnlinePlayersCrateIsHandedOverNotQueued() {
        CargoProfile p = new CargoProfile();
        assertFalse(Rewards.apply(p, new Rewards.Grant(0, null, List.of(), CrateRank.BRASS), true));
        assertTrue(p.pendingCrates.isEmpty());
    }
    @Test void aPatternThatIsNotLoadedYetIsStillUnlockedAndSaved() {
        CargoProfile p = new CargoProfile();
        assertTrue(Rewards.apply(p, new Rewards.Grant(0, DRAGONFLY, List.of(), null), false));
        assertTrue(CargoProfile.load(p.save()).unlocked.contains(DRAGONFLY));
        assertFalse(Rewards.apply(p, new Rewards.Grant(0, DRAGONFLY, List.of(), null), true), "owning it already changes nothing");
    }
    @Test void reputationIsGainedSaturatesAndNeverFalls() {
        CargoProfile p = new CargoProfile(); p.reputation = Integer.MAX_VALUE - 5;
        assertTrue(Rewards.apply(p, new Rewards.Grant(500, null, List.of(), null), true));
        assertEquals(Integer.MAX_VALUE, p.reputation);
        assertFalse(Rewards.apply(new CargoProfile(), new Rewards.Grant(0, null, List.of(), null), true));
        assertThrows(IllegalArgumentException.class, () -> new Rewards.Grant(-1, null, List.of(), null));
    }
}
