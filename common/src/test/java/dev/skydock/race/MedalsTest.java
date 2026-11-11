package dev.skydock.race;

import dev.skydock.cargo.CrateRank;
import dev.skydock.cargo.Rewards;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class MedalsTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void parIsTheLengthAtSixtyFivePercentOfTopSpeed() {
        assertEquals(200, Medals.par(1300, .5), 1e-9);
        assertEquals(2000 / 6.24, Medals.par(2000, .48), 1e-9, "a steam small (or Compound) top speed is 9.6 b/s");
    }
    @Test void medalsAreStrictlyUnderParEightyFiveAndSeventyTwoPercent() {
        assertEquals(Optional.of("gold"), Medals.medal(143.99, 200)); assertEquals(Optional.of("silver"), Medals.medal(144, 200));
        assertEquals(Optional.of("silver"), Medals.medal(169.99, 200)); assertEquals(Optional.of("bronze"), Medals.medal(170, 200));
        assertEquals(Optional.of("bronze"), Medals.medal(199.99, 200)); assertEquals(Optional.empty(), Medals.medal(200, 200));
    }
    @Test void medalCoursesNeedSixGatesAThousandBlocksAndAFullTurn() {
        assertTrue(Medals.eligible(6, 1000, 360));
        assertFalse(Medals.eligible(5, 5000, 720)); assertFalse(Medals.eligible(6, 999.9, 360)); assertFalse(Medals.eligible(6, 1000, 359.9));
    }
    @Test void aMedalRisesOnlyAboveTheOneHeld() {
        assertEquals(Optional.of("bronze"), Medals.award(Optional.empty(), Optional.of("bronze"), true));
        assertEquals(Optional.empty(), Medals.award(Optional.of("silver"), Optional.of("bronze"), true));
        assertEquals(Optional.empty(), Medals.award(Optional.of("silver"), Optional.of("silver"), true));
        assertEquals(Optional.of("gold"), Medals.award(Optional.of("bronze"), Optional.of("gold"), true));
    }
    @Test void aCrateMedalWaitsForADayWhoseCrateIsUnpaid() {
        assertEquals(Optional.of("bronze"), Medals.award(Optional.empty(), Optional.of("silver"), false), "a crate medal not due still takes bronze");
        assertEquals(Optional.of("bronze"), Medals.award(Optional.empty(), Optional.of("gold"), false));
        assertEquals(Optional.empty(), Medals.award(Optional.of("bronze"), Optional.of("gold"), false), "but never repays a bronze held");
        assertEquals(Optional.empty(), Medals.award(Optional.of("silver"), Optional.of("gold"), false));
        assertEquals(Optional.of("bronze"), Medals.award(Optional.empty(), Optional.of("bronze"), false), "pennants are not a crate");
    }
    @Test void oneCratePerDayOnGameTime() {
        assertTrue(Medals.crateDue(Long.MIN_VALUE, 0));
        assertFalse(Medals.crateDue(5, 5 * 24_000)); assertFalse(Medals.crateDue(5, 6 * 24_000 - 1)); assertTrue(Medals.crateDue(5, 6 * 24_000));
    }
    @Test void sleepingOrASecondCourseCannotPayASecondCrate() {
        long silverOnA = 130_000, day = silverOnA / 24_000;
        // Sleeping jumps the day time, not the game time: ten thousand ticks later is still day 5.
        assertFalse(Medals.crateDue(day, 140_000));
        assertEquals(Optional.of("bronze"), Medals.award(Optional.empty(), Optional.of("gold"), Medals.crateDue(day, 140_000)), "no crate, only bronze");
    }
    @Test void medalsPayPennantsACopperOrABrassCrate() {
        ItemStack pennants = new ItemStack(Items.STICK, 4);
        Rewards.Grant bronze = Medals.grant("bronze", null, pennants);
        assertEquals(4, bronze.items().getFirst().getCount()); assertNull(bronze.crate()); assertNull(bronze.pattern());
        assertEquals(CrateRank.COPPER, Medals.grant("silver", null, pennants).crate());
        ResourceLocation dragonfly = ResourceLocation.parse("skydock:dragonfly");
        assertEquals(CrateRank.BRASS, Medals.grant("gold", dragonfly, pennants).crate()); assertEquals(dragonfly, Medals.grant("gold", dragonfly, pennants).pattern());
        assertNull(Medals.grant("gold", null, pennants).pattern());
    }
    @Test void timesReadInMinutesSecondsAndHundredths() {
        assertEquals("0:00.00", Medals.time(0)); assertEquals("0:02.53", Medals.time(253)); assertEquals("1:00.01", Medals.time(6001));
        assertEquals("-0.42", Medals.split(-42)); assertEquals("+1.05", Medals.split(105)); assertEquals("+0.00", Medals.split(0));
    }
}
