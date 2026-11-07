package dev.skydock.ship;

import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** What a launch refusal names when another ship's envelope overlaps the launch envelope. */
class LaunchEnvelopeTest {
    private static final AABB LAUNCH = new AABB(54, -60, 0, 86, -40, 40);

    @Test void aHullInTheLaunchEnvelopeIsAShipInTheWay() {
        assertEquals("message.skydock.envelope_occupied", ShipManager.envelopeRefusal(LAUNCH, new AABB(50, -59, 10, 60, -55, 30), new AABB(24, -60, 0, 56, -40, 40)));
    }
    @Test void onlyTheOtherDocksBerthOverlappingIsNamedAsTheBerth() {
        // The other ship lies in its berth at x 24-56; its hull ends at x 45, and only the berth reaches into the launch envelope at x 54.
        assertEquals("message.skydock.envelope_berth", ShipManager.envelopeRefusal(LAUNCH, new AABB(33, -59, 10, 45, -55, 30), new AABB(24, -60, 0, 56, -40, 40)));
    }
    @Test void aShipAwayFromItsBerthWhoseEnvelopeOverlapsIsAShipInTheWay() {
        assertEquals("message.skydock.envelope_occupied", ShipManager.envelopeRefusal(LAUNCH, new AABB(40, -59, 10, 52, -55, 30), new AABB(500, -60, 0, 532, -40, 40)));
    }
}
