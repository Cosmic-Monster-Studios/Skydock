package dev.skydock.ship;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.function.IntSupplier;
import static org.junit.jupiter.api.Assertions.*;

class BunkerDrawTest {
    @Test void theFirstNonEmptyBunkerIsDrawnAndTheRestAreLeftAlone() {
        IntSupplier empty = () -> 0, full = () -> 1600, untouched = () -> { fail("drawn past a bunker that had fuel"); return 0; };
        assertEquals(1600, ShipPhysics.firstDraw(List.of(empty, empty, full, untouched)));
    }
    @Test void noBunkersOrOnlyEmptyOnesGiveNothing() {
        assertEquals(0, ShipPhysics.firstDraw(List.of()));
        assertEquals(0, ShipPhysics.firstDraw(List.of(() -> 0, () -> 0)));
    }
}
