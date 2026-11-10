package dev.skydock.gun;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A deck cannon swings 45 degrees either side of its facing, 35 up and 20 down, and leads a moving target. */
class CannonAimTest {
    private static void near(Vec3 expected, Vec3 actual) { assertTrue(expected.distanceTo(actual) < 1e-3, expected + " != " + actual); }

    @Test void specValues() {
        assertEquals(45, CannonAim.ARC_YAW); assertEquals(-20, CannonAim.PITCH_MIN); assertEquals(35, CannonAim.PITCH_MAX);
        assertEquals(4, CannonAim.SPEED); assertEquals(128, CannonAim.RANGE); assertEquals(64, CannonAim.FALLBACK);
        assertEquals(40, CannonAim.RELOAD); assertEquals(2, CannonAim.INPUT_GAP);
    }
    @Test void theArcIsFortyFiveDegreesEitherSideThirtyFiveUpAndTwentyDown() {
        assertTrue(CannonAim.inArc(Direction.NORTH, 180, 0));
        assertTrue(CannonAim.inArc(Direction.NORTH, 225, 0)); assertFalse(CannonAim.inArc(Direction.NORTH, 226, 0));
        assertTrue(CannonAim.inArc(Direction.NORTH, 135, 0)); assertFalse(CannonAim.inArc(Direction.NORTH, 134, 0));
        assertTrue(CannonAim.inArc(Direction.NORTH, 180, -35), "35 degrees up"); assertFalse(CannonAim.inArc(Direction.NORTH, 180, -36));
        assertTrue(CannonAim.inArc(Direction.NORTH, 180, 20), "20 degrees down"); assertFalse(CannonAim.inArc(Direction.NORTH, 180, 21));
        assertTrue(CannonAim.inArc(Direction.EAST, -90, 0)); assertFalse(CannonAim.inArc(Direction.EAST, 0, 0));
    }
    @Test void arcHoldsAcrossTheYawSeam() {
        assertTrue(CannonAim.inArc(Direction.NORTH, -180, 0));
        assertTrue(CannonAim.inArc(Direction.NORTH, -179, 0));
        assertTrue(CannonAim.inArc(Direction.NORTH, 539, 0), "an unwrapped yaw past 360");
        assertTrue(CannonAim.inArc(Direction.NORTH, -135, 0)); assertFalse(CannonAim.inArc(Direction.NORTH, -134, 0));
        assertTrue(CannonAim.inArc(Direction.SOUTH, 359, 0)); assertFalse(CannonAim.inArc(Direction.SOUTH, -46, 0));
    }
    @Test void aimFollowsTheLookAndStopsAtTheArcEdge() {
        near(new Vec3(0, 0, -1), CannonAim.aim(Direction.NORTH, 180, 0));
        near(new Vec3(Math.sqrt(.5), 0, -Math.sqrt(.5)), CannonAim.aim(Direction.NORTH, 270, 0)); // looking east stops north-east
        assertEquals(Math.sin(Math.toRadians(35)), CannonAim.aim(Direction.NORTH, 180, -60).y, 1e-3);
        assertEquals(-Math.sin(Math.toRadians(20)), CannonAim.aim(Direction.NORTH, 180, 60).y, 1e-3);
        Vec3 inside = new Vec3(.3, .2, -1).normalize();
        near(inside, CannonAim.aim(Direction.NORTH, CannonAim.yawOf(inside), CannonAim.pitchOf(inside)));
    }
    @Test void anglesUseMinecraftsConvention() {
        assertEquals(0, CannonAim.yawOf(new Vec3(0, 0, 1)), 1e-4);
        assertEquals(90, CannonAim.yawOf(new Vec3(-1, 0, 0)), 1e-4);
        assertEquals(-90, CannonAim.yawOf(new Vec3(1, 0, 0)), 1e-4);
        assertEquals(-90, CannonAim.pitchOf(new Vec3(0, 1, 0)), 1e-4);
    }
    /** How far {@code target} lies from the line through {@code from} along the unit {@code dir}. */
    private static double miss(Vec3 from, Vec3 dir, Vec3 target) {
        Vec3 d = target.subtract(from);
        return d.subtract(dir.scale(d.dot(dir))).length();
    }
    @Test void aGunnersBoltMeetsTheCloseTargetTheyLookAt() {
        // The muzzle sits 1.1 below the eye; a pig 12 blocks out sits on the crosshair.
        Vec3 eye = new Vec3(0, 1.1, 1.6), muzzle = Vec3.ZERO, look = new Vec3(0, 0, -1), pig = eye.add(look.scale(12));
        assertTrue(miss(muzzle, CannonAim.aim(Direction.NORTH, CannonAim.yawOf(look), CannonAim.pitchOf(look)), pig) > 1, "a bolt along the view passes under it");
        Vec3 dir = CannonAim.converge(Direction.NORTH, muzzle, pig, look);
        assertEquals(1, dir.length(), 1e-6);
        assertTrue(miss(muzzle, dir, pig) < 1e-3, "the bolt meets the point looked at");
    }
    @Test void aConvergedAimStaysInTheArc() {
        Vec3 dir = CannonAim.converge(Direction.NORTH, Vec3.ZERO, new Vec3(0, 20, -4), new Vec3(0, 0, -1));
        assertEquals(Math.sin(Math.toRadians(35)), dir.y, 1e-3, "held at 35 degrees up");
        near(new Vec3(Math.sqrt(.5), 0, -Math.sqrt(.5)), CannonAim.converge(Direction.NORTH, Vec3.ZERO, new Vec3(30, 0, -1), new Vec3(0, 0, -1)));
    }
    @Test void aPointAtOrBehindTheMuzzleKeepsTheView() {
        Vec3 look = new Vec3(.3, -.1, -1).normalize();
        near(CannonAim.aim(Direction.NORTH, CannonAim.yawOf(look), CannonAim.pitchOf(look)),
                CannonAim.converge(Direction.NORTH, new Vec3(0, 0, -1), new Vec3(0, 1, -1.5), look));
        near(CannonAim.aim(Direction.NORTH, CannonAim.yawOf(look), CannonAim.pitchOf(look)), CannonAim.converge(Direction.NORTH, Vec3.ZERO, Vec3.ZERO, look));
    }
    @Test void leadMeetsAMovingTarget() {
        near(new Vec3(40, 0, 10.328), CannonAim.lead(Vec3.ZERO, new Vec3(40, 0, 0), new Vec3(0, 0, 1), CannonAim.SPEED));
        assertEquals(new Vec3(40, 0, 0), CannonAim.lead(Vec3.ZERO, new Vec3(40, 0, 0), Vec3.ZERO, CannonAim.SPEED));
        assertEquals(new Vec3(40, 0, 0), CannonAim.lead(Vec3.ZERO, new Vec3(40, 0, 0), new Vec3(5, 0, 0), CannonAim.SPEED), "a target outrunning the shot is aimed at directly");
    }
}
