package dev.skydock.network;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which players are synced between the once-a-second syncs. */
class MovedPlayerSyncTest {
    private static final Vec3 SYNCED = new Vec3(100, 64, -20);

    @Test void walkingWithinTheResyncDistanceWaitsForTheRegularSync() {
        assertFalse(ShipNetwork.movedFar(true, SYNCED, SYNCED));
        assertFalse(ShipNetwork.movedFar(true, SYNCED, SYNCED.add(ShipNetwork.RESYNC_DISTANCE, 0, 0)));
        assertFalse(ShipNetwork.movedFar(true, SYNCED, SYNCED.add(9, 9, 9)));
    }
    @Test void aTeleportOrALongFlightSyncsAtOnce() {
        assertTrue(ShipNetwork.movedFar(true, SYNCED, SYNCED.add(ShipNetwork.RESYNC_DISTANCE + .01, 0, 0)));
        assertTrue(ShipNetwork.movedFar(true, SYNCED, SYNCED.add(400, 8, 0)));
        assertTrue(ShipNetwork.movedFar(true, SYNCED, SYNCED.add(0, -40, 0)), "vertical moves count");
    }
    @Test void aHullJustOutOfRangeIsHeldForTheGraceThenReleased() {
        assertTrue(ShipNetwork.heldOutOfRange(1000, 1000));
        assertTrue(ShipNetwork.heldOutOfRange(1000, 1000 + ShipNetwork.UNTRACK_GRACE));
        assertFalse(ShipNetwork.heldOutOfRange(1000, 1001 + ShipNetwork.UNTRACK_GRACE));
    }
    @Test void aDimensionChangeSyncsAtOnceWherever() {
        assertTrue(ShipNetwork.movedFar(false, SYNCED, SYNCED));
    }
}
