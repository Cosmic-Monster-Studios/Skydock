package dev.skydock.gun;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CannonChargesTest {
    @Test void loadingFillsTheOneStackAndNoMore() {
        assertEquals(4, CannonBlockEntity.loadable(10, 60, 64));
        assertEquals(10, CannonBlockEntity.loadable(10, 0, 64));
        assertEquals(0, CannonBlockEntity.loadable(0, 5, 64));
        assertEquals(0, CannonBlockEntity.loadable(10, 64, 64), "a full cannon takes nothing");
    }
}
