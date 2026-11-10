package dev.skydock.client.part;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Where the cannon's barrel points, in its cell's frame, and how far it is pulled back after a shot. */
class AetherCannonRendererTest {
    private static void near(Vec3 expected, Vec3 actual) { assertEquals(0, expected.distanceTo(actual), 1e-6, expected + " vs " + actual); }

    @Test void anUnmannedBarrelRestsLevelAlongItsFacing() {
        for (Direction facing : Direction.Plane.HORIZONTAL)
            near(new Vec3(facing.getStepX(), 0, facing.getStepZ()), AetherCannonRenderer.direction(facing, null, 37));
    }
    @Test void theGunnersViewIsTurnedIntoTheShipsFrameAndHeldToTheArc() {
        // At hull yaw 90 the ship's north points to world east (yaw -90 = 270), so a gunner looking east aims a north cannon straight ahead.
        near(new Vec3(0, 0, -1), AetherCannonRenderer.direction(Direction.NORTH, new float[] {270, 0}, 90));
        // Looking far up holds the barrel at 35 degrees up; looking far aside holds it 45 degrees off its facing.
        near(Vec3.directionFromRotation(-35, 180), AetherCannonRenderer.direction(Direction.NORTH, new float[] {180, -80}, 0));
        near(Vec3.directionFromRotation(0, 225), AetherCannonRenderer.direction(Direction.NORTH, new float[] {300, 0}, 0));
    }
    @Test void theHullYawIsInterpolatedAcrossTheTick() {
        // Halfway from hull yaw 350 to 10 the hull faces 0, through north, not round the long way.
        assertEquals(0, net.minecraft.util.Mth.wrapDegrees(AetherCannonRenderer.hullYaw(350, 10, .5f)), 1e-9);
        assertEquals(10, net.minecraft.util.Mth.wrapDegrees(AetherCannonRenderer.hullYaw(350, 10, 1)), 1e-9, "the whole tick reaches the new yaw");
    }
    @Test void theRecoilPullsBackTwoTenthsAndEasesHomeInEightTicks() {
        assertEquals(.2, AetherCannonRenderer.recoil(0), 1e-9);
        assertEquals(0, AetherCannonRenderer.recoil(8), 1e-9);
        assertEquals(0, AetherCannonRenderer.recoil(20), 1e-9);
        assertEquals(0, AetherCannonRenderer.recoil(-1), 1e-9, "no shot yet");
        assertEquals(0, AetherCannonRenderer.recoil((double) 1000 - Long.MIN_VALUE), 1e-9, "a cannon that never fired");
        for (double t = 0; t < 8; t += .5) assertTrue(AetherCannonRenderer.recoil(t + .5) < AetherCannonRenderer.recoil(t), "eases home at " + t);
    }
}
