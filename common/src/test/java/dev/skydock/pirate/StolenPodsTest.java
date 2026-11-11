package dev.skydock.pirate;

import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.Contract;
import dev.skydock.cargo.CrateRank;
import dev.skydock.cargo.PodCargo;
import dev.skydock.cargo.PodTag;
import dev.skydock.data.DockTier;
import dev.skydock.ship.NpcShips;
import dev.skydock.ship.ShipSavedData;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Pods a pirate escapes with are lost to their contract once, and only while the contract still holds them. */
class StolenPodsTest {
    private static final UUID HOLDER = new UUID(0, 41), PIRATE = new UUID(0, 99);
    private static final GlobalPos ORIGIN = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
    private static final GlobalPos DEST = GlobalPos.of(Level.OVERWORLD, new BlockPos(1500, 0, 0));

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static PodCargo pod(long contract, int index) {
        return new PodCargo(new PodTag(contract, index, false), "cargo.skydock.name.silk", GlobalPos.of(Level.OVERWORLD, new BlockPos(900, 64, 0)));
    }
    private static CargoSavedData world(int pods) {
        CargoSavedData d = new CargoSavedData();
        d.profile(HOLDER).contracts.put(41L, new Contract(41, ORIGIN, DEST, 2, CrateRank.COPPER, "cargo.skydock.name.silk", pods, 100_000L, 25));
        return d;
    }

    @Test void aStolenPodIsLostToItsContract() {
        CargoSavedData d = world(2);
        assertEquals(Set.of(HOLDER), NpcShips.settle(d, List.of(pod(41, 0))));
        assertEquals(Set.of(0), d.profile(HOLDER).contracts.get(41L).lost);
    }
    @Test void losingTheLastPodSettlesAndVoidsTheContract() {
        CargoSavedData d = world(2); NpcShips.settle(d, List.of(pod(41, 0), pod(41, 1)));
        assertFalse(d.profile(HOLDER).contracts.containsKey(41L)); assertTrue(d.voided.contains(41L));
        assertTrue(d.profile(HOLDER).pendingCrates.isEmpty(), "no pod delivered, so no crate");
    }
    @Test void aPodSettledTwiceCountsOnce() {
        CargoSavedData d = world(3); NpcShips.settle(d, List.of(pod(41, 0), pod(41, 0))); NpcShips.settle(d, List.of(pod(41, 0)));
        assertEquals(Set.of(0), d.profile(HOLDER).contracts.get(41L).lost);
    }
    @Test void aDeliveredPodIsNeverLostAfterwards() {
        CargoSavedData d = world(2); d.profile(HOLDER).contracts.get(41L).delivered.add(0);
        assertEquals(Set.of(), NpcShips.settle(d, List.of(pod(41, 0))));
    }
    @Test void aPodOfAGoneContractChangesNothing() {
        CargoSavedData d = world(2);
        assertEquals(Set.of(), NpcShips.settle(d, List.of(pod(99, 0)))); assertTrue(d.voided.isEmpty());
    }
    @Test void releasedPodsLeaveTheStolenList() {
        ShipSavedData ships = new ShipSavedData();
        ships.npcLive.put(PIRATE, new ShipSavedData.NpcRegion(PIRATE, 4, DockTier.SCOUT, new ArrayList<>(List.of(pod(41, 0)))));
        assertEquals(List.of(pod(41, 0)), NpcShips.takeStolen(ships, PIRATE));
        assertTrue(ships.npcLive.get(PIRATE).stolen().isEmpty()); assertTrue(ships.isDirty());
        CargoSavedData d = world(2); NpcShips.settle(d, ships.npcLive.get(PIRATE).stolen());
        assertTrue(d.profile(HOLDER).contracts.get(41L).lost.isEmpty(), "a pod released from the wreck still pays when recovered");
        assertEquals(List.of(), NpcShips.takeStolen(ships, HOLDER), "a ship with no entry has stolen nothing");
    }
}
