package dev.skydock.client;

import dev.skydock.ship.Ship;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NettedPodTiltTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aNettedPodLeansWithTheShipItHangsFrom() {
        Ship ship = new Ship(); Map<UUID, Ship> ships = Map.of(ship.id, ship); UUID pod = new UUID(1, 2);
        assertSame(ship, ShipTilt.shipOf(pod, null, ship.id, ships), "drawn with the hull's lean, as a rider is");
        assertNull(ShipTilt.shipOf(pod, null, null, ships), "a free pod does not lean");
        assertNull(ShipTilt.shipOf(pod, null, new UUID(9, 9), ships), "its ship is not on this client");
    }
    @Test void ridersStillFindTheirShip() {
        Ship ship = new Ship(); Map<UUID, Ship> ships = Map.of(ship.id, ship); UUID rider = new UUID(3, 4);
        assertSame(ship, ShipTilt.shipOf(rider, ship.id, null, ships), "attached");
        assertNull(ShipTilt.shipOf(rider, null, null, ships));
        ship.pilot = rider; assertSame(ship, ShipTilt.shipOf(rider, null, null, ships), "piloting");
        ship.pilot = null; ship.seated.put(rider, new net.minecraft.core.BlockPos(0, 0, 0));
        assertSame(ship, ShipTilt.shipOf(rider, null, null, ships), "seated");
    }
}
