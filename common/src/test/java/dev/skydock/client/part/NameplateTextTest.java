package dev.skydock.client.part;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** How a nameplate lays out its ship's name: one line when it fits, else two, broken at a space near the middle or halved. */
class NameplateTextTest {
    @Test void aShortNameFitsOnOneLine() { assertEquals(List.of("Kestrel"), NameplateText.lines("Kestrel", String::length, 16)); }
    @Test void aLongNameBreaksAtTheSpaceNearestTheMiddle() {
        assertEquals(List.of("The Grim", "Albatross"), NameplateText.lines("The Grim Albatross", String::length, 12));
    }
    @Test void aNameWithNoSpaceSplitsInHalf() {
        assertEquals(List.of("ABCDEFGHIJKLMNOP", "QRSTUVWXYZ012345"), NameplateText.lines("ABCDEFGHIJKLMNOPQRSTUVWXYZ012345", String::length, 20));
    }
    @Test void halvingNeverSplitsACharacter() {
        for (String line : NameplateText.lines("a" + "🚀".repeat(10), String::length, 10)) assertFalse(Character.isHighSurrogate(line.charAt(line.length() - 1)));
    }
    @Test void anUnnamedPlateDrawsNothing() { assertEquals(List.of(), NameplateText.lines("", String::length, 16)); }
    @Test void aSpaceAtAnEndIsNoPlaceToBreak() {
        assertEquals(List.of("ABCD", "EFGH "), NameplateText.lines("ABCDEFGH ", String::length, 4));
    }
}
