package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Checks on a use a client reports against a hull. */
class ShipInteractionsTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final Vec3 CENTER = new Vec3(4.5, 0, 6.5);
    /** A pilot's eye 1.6 above a deck cell, looking along the hull's +X, as the client reports it in the block frame. */
    private static final Vec3 LOCAL_EYE = new Vec3(3.5, 2.6, 5.5), LOCAL_RAY = new Vec3(4.5, 0, 0);

    @Test void aCarriedPlayerMayUseWhileTheViewedPoseTrailsTheShip() {
        // The client saw the hull half a second (10 ticks at 8 b/s) behind where the server has it now, turning as it went.
        ShipPose viewed = new ShipPose(100, -59, 200, 30), now = new ShipPose(104, -59, 200, 36);
        Vec3 eye = now.toWorld(LOCAL_EYE.subtract(CENTER)), look = ShipPose.rotate(LOCAL_RAY.normalize(), now.yaw());
        assertTrue(ShipInteractions.viewMatches(viewed, now, CENTER, LOCAL_EYE, LOCAL_RAY, eye, look), "the pilot is carried in the hull's current frame");
    }
    @Test void aPlayerOffTheHullIsCheckedAtTheViewedPose() {
        ShipPose viewed = new ShipPose(100, -59, 200, 30), now = new ShipPose(104, -59, 200, 36);
        Vec3 eye = viewed.toWorld(LOCAL_EYE.subtract(CENTER)), look = ShipPose.rotate(LOCAL_RAY.normalize(), viewed.yaw());
        assertTrue(ShipInteractions.viewMatches(viewed, now, CENTER, LOCAL_EYE, LOCAL_RAY, eye, look));
    }
    @Test void anEyeOrLookThatIsNotThePlayersIsRefused() {
        ShipPose viewed = new ShipPose(100, -59, 200, 30), now = new ShipPose(104, -59, 200, 36);
        Vec3 eye = now.toWorld(LOCAL_EYE.subtract(CENTER)), look = ShipPose.rotate(LOCAL_RAY.normalize(), now.yaw());
        assertFalse(ShipInteractions.viewMatches(viewed, now, CENTER, LOCAL_EYE.add(0, 0, 3), LOCAL_RAY, eye, look), "an eye 3 blocks from the player's");
        assertFalse(ShipInteractions.viewMatches(viewed, now, CENTER, LOCAL_EYE, new Vec3(0, 0, 4.5), eye, look), "a ray at right angles to the look");
        assertFalse(ShipInteractions.viewMatches(viewed, now, CENTER, LOCAL_EYE, LOCAL_RAY, eye.add(0, 2, 0), look), "a player 2 blocks off both frames");
    }
    @Test void atRestBothFramesAgree() {
        ShipPose pose = new ShipPose(100, -59, 200, 90);
        Vec3 eye = pose.toWorld(LOCAL_EYE.subtract(CENTER)), look = ShipPose.rotate(LOCAL_RAY.normalize(), pose.yaw());
        assertTrue(ShipInteractions.viewMatches(pose, pose, CENTER, LOCAL_EYE, LOCAL_RAY, eye.add(1.2, 0, 0), look), "within 1.5 blocks");
        assertFalse(ShipInteractions.viewMatches(pose, pose, CENTER, LOCAL_EYE, LOCAL_RAY, eye.add(1.6, 0, 0), look));
    }
}
