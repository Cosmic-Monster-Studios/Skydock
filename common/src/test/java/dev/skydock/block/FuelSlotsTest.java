package dev.skydock.block;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The engine and bunker menus send a burn time as two 16-bit data slots and read back what they sent. */
class FuelSlotsTest {
    @Test void aBurnTimeRoundTripsThroughTwoDataSlots() {
        for (int ticks : new int[] {0, 1, 65535, 65536, 200000, 16000 * 64 * 9, Integer.MAX_VALUE}) {
            int low = FuelSlots.split(ticks, 0), high = FuelSlots.split(ticks, 1);
            assertTrue(low >= 0 && low <= 0xffff && high >= 0 && high <= 0xffff, ticks + " fits two 16-bit slots");
            assertEquals(ticks, FuelSlots.join(low, high), ticks + " round trip");
        }
    }
    @Test void joinIgnoresSignExtendedSlotValues() {
        // A data slot synced as a short arrives sign-extended; only its low 16 bits count.
        assertEquals(65535 + (1 << 16), FuelSlots.join((short) 0xffff, 1));
    }
}
