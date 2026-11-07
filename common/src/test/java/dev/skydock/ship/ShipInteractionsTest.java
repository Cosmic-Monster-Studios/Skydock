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

    /** A Scout with a plank deck at y 0 (world -59 to -58) and a stand-in for the helm on it at (3, 1, 5). */
    private static Ship deckWithHelm() {
        Ship ship = new Ship(); ship.tier = dev.skydock.data.DockTier.SCOUT;
        for (int x = 0; x < 7; x++) for (int z = 0; z < 12; z++) ship.blocks.put(new net.minecraft.core.BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
        ship.blocks.put(HELM, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState());
        ship.initializePivot(); ship.pose = new ShipPose(100, -59, 200, 0); ship.previousPose = ship.pose;
        return ship;
    }
    private static final net.minecraft.core.BlockPos HELM = new net.minecraft.core.BlockPos(3, 1, 5);
    private static ShipInteractions.Hit aimAtHelm(Ship ship, Vec3 eye) {
        Vec3 helm = ship.blockToWorld(Vec3.atCenterOf(HELM)), end = eye.add(helm.subtract(eye).normalize().scale(5));
        return ShipInteractions.pickHull(ship, eye, end, eye.distanceToSqr(end));
    }
    @Test void fromAboveTheDeckTheHelmIsStruck() {
        Ship ship = deckWithHelm();
        Vec3 eye = ship.blockToWorld(new Vec3(1.5, 2.62, 5.5));
        assertEquals(HELM, aimAtHelm(ship, eye).localHit().getBlockPos());
    }
    @Test void fromBelowTheDeckTheDeckIsStruckBeforeTheHelm() {
        Ship ship = deckWithHelm();
        Vec3 eye = ship.blockToWorld(new Vec3(2.5, -.4, 5.5));
        assertEquals(0, aimAtHelm(ship, eye).localHit().getBlockPos().getY(), "a player standing under the deck strikes the deck");
    }
    @Test void anEyeInsideTheDeckStrikesTheDeck() {
        // A player standing at y -60 under a deck at -59 has their eye 1.62 up, inside the deck block.
        Ship ship = deckWithHelm();
        Vec3 eye = new Vec3(ship.blockToWorld(new Vec3(2.5, 0, 5.5)).x, -60 + 1.62, ship.blockToWorld(new Vec3(2.5, 0, 5.5)).z);
        double localY = ship.worldToBlock(eye).y;
        assertTrue(localY >= 0 && localY < 1, "the eye must start inside the deck layer, not " + localY);
        assertEquals(0, aimAtHelm(ship, eye).localHit().getBlockPos().getY());
    }

    /** Terrain holding only a stone wall across x = 1, from y 63 to 66. */
    private static final net.minecraft.world.level.BlockGetter WALL = new net.minecraft.world.level.BlockGetter() {
        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) { return null; }
        @Override public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) {
            return (pos.getX() == 1 && pos.getY() >= 63 && pos.getY() <= 66 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState();
        }
        @Override public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    };
    @Test void aReportedEyeBeyondAWallIsRefused() {
        var context = net.minecraft.world.phys.shapes.CollisionContext.empty();
        Vec3 eye = new Vec3(.6, 64.6, .5);
        assertFalse(ShipInteractions.clearOfTerrain(WALL, eye, new Vec3(2.05, 64.6, .5), context), "1.45 blocks away, through the wall");
        assertTrue(ShipInteractions.clearOfTerrain(WALL, eye, new Vec3(-.8, 64.6, .5), context), "1.4 blocks away, on the player's own side");
        assertTrue(ShipInteractions.clearOfTerrain(WALL, eye, eye, context), "the real eye itself");
    }
}
