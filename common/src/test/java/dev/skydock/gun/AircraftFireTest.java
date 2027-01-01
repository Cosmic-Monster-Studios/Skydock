package dev.skydock.gun;

import dev.skydock.data.WeaponRules;
import org.junit.jupiter.api.Test;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class AircraftFireTest {

    @Test void aRoundThatCanPayBreaksTheBlockWhateverTheRoll() {
        assertEquals(2, AircraftFire.spend(2, 2, .999), "a bolt takes a plank");
        assertEquals(2, AircraftFire.spend(2, 1, .999), "and a lift cell");
    }

    @Test void aLighterRoundBreaksItByItsShareOfTheCost() {
        assertEquals(2, AircraftFire.spend(.1, 2, .049), "and then spends all the block costs");
        assertEquals(0, AircraftFire.spend(.1, 2, .051));
        Random random = new Random(1);
        int broken = 0;
        for (int i = 0; i < 100_000; i++) if (AircraftFire.spend(.1, 2, random.nextDouble()) > 0) broken++;
        assertEquals(5000, broken, 300, "a plank lasts about twenty bullets");
    }

    @Test void nothingBreaksTheHelmAndAHarmlessWeaponBreaksNothing() {
        assertEquals(0, AircraftFire.spend(.1, Double.POSITIVE_INFINITY, 0));
        assertEquals(0, AircraftFire.spend(0, .25, 0));
    }

    /** Points a second: five bullets, one bolt, and a cannon shot every two. */
    @Test void noAircraftGunOutdoesTheDeckCannon() {
        double cannon = WeaponRules.DEFAULT.damage() / 2;
        assertTrue(WeaponRules.LIGHT.damage() * 5 < cannon);
        assertTrue(WeaponRules.BOLT.damage() < cannon);
    }

    @Test void anythingAnAircraftDidNotFireIsUnknown() { assertNull(AircraftFire.of(null)); }
}
