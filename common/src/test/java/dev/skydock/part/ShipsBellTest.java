package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShipsBellTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void oneRingASecondPerShipHoweverManyBells() {
        Map<UUID, Long> last = new HashMap<>(); UUID a = new UUID(0, 1), b = new UUID(0, 2);
        assertTrue(ShipsBell.tryRing(last, a, 100)); assertFalse(ShipsBell.tryRing(last, a, 119), "a second bell on the same ship");
        assertTrue(ShipsBell.tryRing(last, b, 105), "another ship rings on its own"); assertTrue(ShipsBell.tryRing(last, a, 120));
    }
    @Test void aBellInTheWorldRingsOnceASecond() {
        Map<GlobalPos, Long> last = new HashMap<>(); GlobalPos bell = GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 2, 3));
        assertTrue(ShipsBell.tryRing(last, bell, 0)); assertFalse(ShipsBell.tryRing(last, bell, 19)); assertTrue(ShipsBell.tryRing(last, bell, 20));
    }
    @Test void anEarlierClockNeverSilencesABell() {
        Map<UUID, Long> last = new HashMap<>(); UUID a = new UUID(0, 1);
        assertTrue(ShipsBell.tryRing(last, a, 5_000)); assertTrue(ShipsBell.tryRing(last, a, 100), "another world opened with an earlier game time");
    }
    @Test void oldRingsAreForgotten() {
        Map<UUID, Long> last = new HashMap<>(); ShipsBell.tryRing(last, new UUID(0, 1), 0); ShipsBell.tryRing(last, new UUID(0, 2), 100);
        assertEquals(Set.of(new UUID(0, 2)), last.keySet());
    }
    @Test void theRingCarriesSixtyFourBlocks() {
        assertEquals(64f, SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("skydock", "ships_bell")).getRange(ShipsBell.RANGE_VOLUME));
    }
    @Test void theSwingLastsASecondAndAHalf() {
        assertEquals(30, ShipsBell.SWING_TICKS, "1.5 s");
        assertEquals(0, ShipsBell.swing(-1)); assertEquals(0, ShipsBell.swing(ShipsBell.SWING_TICKS));
        assertNotEquals(0, ShipsBell.swing(29), "still swinging just before 1.5 s");
        assertTrue(ShipsBell.swing(2.5) > 20, "near full swing early on");
        for (double t = 0; t < 30; t += .25) assertTrue(Math.abs(ShipsBell.swing(t)) <= 25);
    }
}
