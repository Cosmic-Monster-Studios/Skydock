package dev.skydock.client.part;

import dev.skydock.client.ShipPartRenderer;
import dev.skydock.ship.Ship;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A nameplate draws text at text range, and an unnamed hull's plates spend no draw slot. */
class NameplateRendererTest {
    @Test void aNameplateDrawsAtTextRange() { assertEquals(ShipPartRenderer.RANGE_TEXT, new NameplateRenderer().range()); }
    @Test void anUnnamedHullsPlatesAreIdle() {
        Ship ship = new Ship();
        NameplateRenderer renderer = new NameplateRenderer();
        assertTrue(renderer.idleAboard(ship, BlockPos.ZERO));
        ship.name = "Kestrel";
        assertFalse(renderer.idleAboard(ship, BlockPos.ZERO));
    }
}
