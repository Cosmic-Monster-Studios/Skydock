package dev.skydock.client;

import dev.skydock.fuzz.Fuzz;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class TiltMathTest {
    @Test void bankFollowsYawRateAndSpeed() {
        assertEquals(3.0, TiltMath.bank(1.8, .2, 1), 1e-9);
        assertEquals(1.5, TiltMath.bank(.9, .2, 1), 1e-9);
        assertEquals(1.5, TiltMath.bank(1.8, .1, 1), 1e-9, "half speed, half bank");
        assertEquals(3.0, TiltMath.bank(3.0, .6, 1), 1e-9, "fins past 1.8 degrees a tick lean no further");
        assertEquals(-3.0, TiltMath.bank(-1.8, .2, 1), 1e-9);
        assertEquals(0, TiltMath.bank(1.8, 0, 1), 1e-9, "turning in place does not bank");
    }
    @Test void pitchFollowsClimb() {
        assertEquals(2.5, TiltMath.pitch(.16, 1), 1e-9);
        assertEquals(-1.25, TiltMath.pitch(-.08, 1), 1e-9);
        assertEquals(2.5, TiltMath.pitch(.5, 1), 1e-9);
    }
    @Test void heavyHullsAndStabilisersLeanLess() {
        assertEquals(1, TiltMath.leanScale(1.8, 0), 1e-9);
        assertEquals(.75, TiltMath.leanScale(1.35, 0), 1e-9);
        assertEquals(.5, TiltMath.leanScale(.45, 0), 1e-9, "turnRate's floor .45 would give .25; the scale floors at .5");
        assertEquals(.5, TiltMath.leanScale(1.8, 1), 1e-9, "full stabiliser authority halves sway");
        assertEquals(.25, TiltMath.leanScale(.45, 1), 1e-9);
    }
    @Test void combinedAngleIsCappedAtTwoPointOneDegrees() {
        assertArrayEquals(new double[]{2.1, 0}, TiltMath.cap(3, 0), 1e-9);
        double[] both = TiltMath.cap(3, 2.5);
        assertEquals(2.1, Math.hypot(both[0], both[1]), 1e-9);
        assertEquals(3 / 2.5, both[0] / both[1], 1e-9, "direction kept");
        assertArrayEquals(new double[]{1, 1}, TiltMath.cap(1, 1), 1e-9);
    }
    @Test void worstCaseReachMovesLessThanAQuarterBlock() {
        assertEquals(1.62 + 5.0, TiltMath.REACH, 1e-9);
        assertTrue(TiltMath.REACH * Math.sin(Math.toRadians(TiltMath.MAX_COMBINED)) < .25);
        for (double[] raw : new double[][]{{3, 2.5}, {-3, 2.5}, {3, -2.5}, {-3, -2.5}, {3, 0}, {0, 2.5}}) {
            double[] capped = TiltMath.cap(raw[0], raw[1]);
            Quaternionf q = TiltMath.rotation(capped[0], capped[1]);
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                if (x == 0 && y == 0 && z == 0) continue;
                Vector3f p = new Vector3f(x, y, z).normalize().mul((float) TiltMath.REACH);
                assertTrue(q.transform(new Vector3f(p)).distance(p) < .25f, Arrays.toString(raw) + " moves " + p);
            }
        }
    }
    @Test void rightTurnLowersStarboardAndClimbRaisesTheBow() {
        assertTrue(TiltMath.rotation(2, 0).transform(new Vector3f(1, 0, 0)).y < 0);
        assertTrue(TiltMath.rotation(0, 2).transform(new Vector3f(0, 0, -1)).y > 0);
    }
    @Test void restingOrSnappedShipsDoNotTilt() {
        assertArrayEquals(new double[]{0, 0}, TiltMath.target(1.8, .2, .16, 1, true), 1e-9);
        assertArrayEquals(new double[]{0, 0}, TiltMath.target(1.8, 40, 0, 1, false), 1e-9, "a summon's jump is not motion");
        assertArrayEquals(new double[]{0, 0}, TiltMath.target(0, 0, -40, 1, false), 1e-9, "a drop to a lower berth is not motion");
        double[] t = TiltMath.target(1.8, .2, .16, 1, false);
        assertEquals(2.1, Math.hypot(t[0], t[1]), 1e-9);
    }
    @Test void easingIsFrameRateIndependent() {
        double once = TiltMath.ease(0, 2, .4), stepped = 0;
        for (int i = 0; i < 40; i++) stepped = TiltMath.ease(stepped, 2, .01);
        assertEquals(once, stepped, 1e-9);
        assertEquals(2 * (1 - Math.exp(-1)), once, 1e-9, "0.4 s time constant");
        assertEquals(1.5, TiltMath.ease(1.5, 0, -0.2), 1e-9, "a clock that stepped back does not push the lean away");
    }
    @Test void theFrustumSweepCoversALeaningHull() {
        AABB berth = new AABB(0, 0, 0, 96, 48, 96);
        assertEquals(.5 * Math.sqrt(96 * 96 + 48 * 48 + 96 * 96) * Math.sin(Math.toRadians(2.1)), TiltMath.sweep(berth), 1e-9);
        assertTrue(TiltMath.sweep(berth) > 2, "a Dreadnought berth's ends move past plan 1's two-block margin");
    }
    @Test void theCullingMarginAllowsForAPivotAtAnyCorner() {
        AABB berth = new AABB(0, 0, 0, 96, 48, 96);
        double diagonal = Math.sqrt(96 * 96 + 48 * 48 + 96 * 96);
        assertEquals(diagonal * Math.sin(Math.toRadians(2.1)), TiltMath.cullSweep(berth), 1e-9, "aboard, the pivot is the viewer's feet, maybe at one corner");
        // The far corner, leaning the cap about the near corner, moves no farther than the margin.
        Quaternionf q = TiltMath.rotation(TiltMath.cap(3, 2.5)[0], TiltMath.cap(3, 2.5)[1]);
        Vector3f far = new Vector3f(96, 48, 96);
        assertTrue(q.transform(new Vector3f(far)).distance(far) <= TiltMath.cullSweep(berth) + 1e-4);
    }
    @Test void aSettledLeanComesToRest() {
        assertEquals(0, TiltMath.settle(5e-5), 0);
        assertEquals(0, TiltMath.settle(-5e-5), 0);
        assertEquals(2e-4, TiltMath.settle(2e-4), 0);
        double bank = TiltMath.MAX_COMBINED;
        int frames = 0;
        while (bank != 0 && frames < 10_000) { bank = TiltMath.settle(TiltMath.ease(bank, 0, .05)); frames++; }
        assertEquals(0, bank, 0, "easing toward level reaches exactly 0");
        assertTrue(frames < 200, "within ten seconds at 20 frames a second, not minutes: " + frames);
    }
    @Test void easedLeanNeverExceedsTheCap() {
        Fuzz.check("TiltMath eased lean stays capped", 5000, (r, log) -> {
            double bank = 0, pitch = 0;
            for (int frame = 0; frame < 50; frame++) {
                double[] t = TiltMath.target(r.nextGaussian() * 3, r.nextDouble() * .7, r.nextGaussian() * .3, .25 + r.nextDouble() * .75, r.nextInt(10) == 0);
                double dt = r.nextInt(20) == 0 ? r.nextDouble() * 2 : r.nextDouble() * .05;
                bank = TiltMath.ease(bank, t[0], dt); pitch = TiltMath.ease(pitch, t[1], dt);
                log.append(String.format(Locale.ROOT, "%.4f,%.4f;", bank, pitch));
                assertTrue(Math.hypot(bank, pitch) <= TiltMath.MAX_COMBINED + 1e-9);
            }
        });
    }
    @Test void viewersOffTheShipSeeTheTiltFade() {
        assertEquals(1, TiltMath.viewerScale(false, 20), 1e-9);
        assertEquals(1, TiltMath.viewerScale(false, 16), 1e-9);
        assertEquals(.5, TiltMath.viewerScale(false, 12), 1e-9);
        assertEquals(0, TiltMath.viewerScale(false, 8), 1e-9);
        assertEquals(0, TiltMath.viewerScale(false, 2), 1e-9);
        assertEquals(1, TiltMath.viewerScale(true, 0), 1e-9, "aboard, the pivot is under your feet");
    }
    @Test void pivotIsYourFeetAboardAndTheHullCentreOtherwise() {
        AABB hull = new AABB(-4, 0, -10, 4, 6, 10);
        assertEquals(new Vec3(1, 2, 3), TiltMath.pivot(true, new Vec3(1, 2, 3), hull));
        assertEquals(new Vec3(0, 3, 0), TiltMath.pivot(false, new Vec3(1, 2, 3), hull));
    }
    @Test void motionSettingsTurnTheLeanDownOrOff() {
        assertEquals(0, TiltMath.accessibility(false, 1), 1e-9, "View Bobbing off");
        assertEquals(0, TiltMath.accessibility(true, 0), 1e-9, "Distortion Effects 0");
        assertEquals(.5, TiltMath.accessibility(true, .5), 1e-9);
    }
    @Test void onlyWorldEntityRendersTilt() {
        Vec3 entity = new Vec3(100, 64, 100), camera = new Vec3(96, 65.62, 100);
        assertTrue(TiltMath.worldCall(4, -1.62, 0, entity, camera));
        assertFalse(TiltMath.worldCall(0, 0, 0, entity, camera), "the inventory preview draws at the origin");
        assertFalse(TiltMath.worldCall(0, 0, 0, new Vec3(100, 64, 100), new Vec3(100, 64.4, 100)), "a crawling player's inventory preview");
    }
    @Test void riderStackPopsOnlyWhatItPushed() {
        TiltMath.RiderStack stack = new TiltMath.RiderStack();
        assertFalse(stack.end(), "an unmatched return pops nothing");
        stack.begin(true); stack.begin(false);
        assertFalse(stack.end()); assertTrue(stack.end());
        assertEquals(0, stack.depth());
    }
}
