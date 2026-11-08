package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.vehicle.Boat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RampHoldTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @Test void looseItemsAndOrbsDoNotStopAGangway() {
        assertFalse(Ramps.blocksTread(ItemEntity.class, false));
        assertFalse(Ramps.blocksTread(ExperienceOrb.class, false));
        assertTrue(Ramps.blocksTread(Zombie.class, false));
        assertTrue(Ramps.blocksTread(Player.class, false));
        assertFalse(Ramps.blocksTread(Player.class, true), "spectators pass through");
        assertFalse(Ramps.blocksTread(Arrow.class, false), "an arrow stuck where a tread goes does not hold the gangway up");
        assertTrue(Ramps.blocksTread(Boat.class, false));
    }
    @Test void anEmptyRampCastsOffAtOnce() { assertEquals(Moorings.Unmoor.NOW, Moorings.holdOutcome(100, 100, false)); }
    @Test void anOccupiedRampHoldsForThreeSeconds() {
        assertEquals(60, Moorings.RAMP_HOLD_TICKS);
        assertEquals(Moorings.Unmoor.HELD, Moorings.holdOutcome(100, 159, true));
        assertEquals(Moorings.Unmoor.REFUSED, Moorings.holdOutcome(100, 160, true));
    }
    @Test void aRampClearedDuringTheHoldCastsOff() { assertEquals(Moorings.Unmoor.NOW, Moorings.holdOutcome(100, 130, false)); }
    @Test void aClockThatRanBackwardsEndsTheHold() { assertEquals(Moorings.Unmoor.REFUSED, Moorings.holdOutcome(500, 100, true)); }
    @Test void aLaterHelmRequestTakesOverAPendingHoldOnTheSameClock() {
        java.util.UUID ship = java.util.UUID.randomUUID(), clamp = java.util.UUID.randomUUID(), helm = java.util.UUID.randomUUID();
        Ramps.clear();
        Ramps.record(ship, new Ramps.Hold(clamp, 100, false));
        Ramps.join(ship, java.util.UUID.randomUUID(), false);
        assertEquals(new Ramps.Hold(clamp, 100, false), Ramps.pending(ship), "a second clamp request leaves the hold as it was");
        Ramps.join(ship, helm, true);
        assertEquals(new Ramps.Hold(helm, 100, true), Ramps.pending(ship));
        Ramps.clear();
    }
}
