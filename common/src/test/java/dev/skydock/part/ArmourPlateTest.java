package dev.skydock.part;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArmourPlateTest {
    @Test void eachHitAddsADentAndTheFourthBreaksThePlate() {
        assertEquals(1, ArmourPlateBlock.afterHit(0)); assertEquals(2, ArmourPlateBlock.afterHit(1)); assertEquals(3, ArmourPlateBlock.afterHit(2));
        assertEquals(-1, ArmourPlateBlock.afterHit(3), "the fourth hit breaks it");
    }
    @Test void mendingRemovesOneDentAndNeverGoesBelowNone() {
        assertEquals(2, ArmourPlateBlock.afterMend(3)); assertEquals(0, ArmourPlateBlock.afterMend(1)); assertEquals(0, ArmourPlateBlock.afterMend(0));
    }
    @Test void aPlateShowsUpToThreeDents() { assertEquals(Set.of(0, 1, 2, 3), Set.copyOf(ArmourPlateBlock.DENTS.getPossibleValues())); }
    @Test void mendingNeedsADentAndAnIngotOutsideCreative() {
        assertEquals(ArmourPlateBlock.Mend.FALL_THROUGH, ArmourPlateBlock.mendOutcome(0, false, true), "an undented plate takes the normal hammer repair");
        assertEquals(ArmourPlateBlock.Mend.FALL_THROUGH, ArmourPlateBlock.mendOutcome(0, true, true));
        assertEquals(ArmourPlateBlock.Mend.NEEDS_INGOT, ArmourPlateBlock.mendOutcome(2, false, false));
        assertEquals(ArmourPlateBlock.Mend.MENDED, ArmourPlateBlock.mendOutcome(2, false, true));
        assertEquals(ArmourPlateBlock.Mend.MENDED, ArmourPlateBlock.mendOutcome(2, true, false), "free in Creative");
    }
}
