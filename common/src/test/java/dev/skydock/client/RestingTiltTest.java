package dev.skydock.client;

import dev.skydock.ship.Ship;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RestingTiltTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @Test void landedShipsDoNotTilt() {
        Ship ship = new Ship(); ship.moored = false; ship.landed = true;
        assertTrue(ShipTilt.resting(ship));
        ship.landed = false;
        assertFalse(ShipTilt.resting(ship), "a flying ship leans as plan 4 draws it");
    }
}
