package dev.skydock.pirate;

import dev.skydock.pirate.PirateBrain.Command;
import dev.skydock.pirate.PirateBrain.Facts;
import dev.skydock.pirate.PirateBrain.Hull;
import dev.skydock.pirate.PirateBrain.State;
import dev.skydock.data.DockTier;
import dev.skydock.ship.Ship;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.skydock.pirate.PirateBrain.State.*;
import static dev.skydock.pirate.PirateBrain.next;
import static org.junit.jupiter.api.Assertions.*;

/** What a pirate decides: when it closes, holds station, grabs a pod, flees or gives up, and the holds it flies to do it. */
class PirateBrainTest {
    private static Facts facts(double d) { return new Facts(true, d, d, false, false, 5_000, false, 0, false, false); }
    private static Facts F(double d, boolean moored, boolean landed, double berth, boolean harbour, double lost, boolean pod, boolean hooked) {
        return new Facts(true, d, d, moored, landed, berth, harbour, lost, pod, hooked);
    }

    @Test void itClosesUntil48BlocksOutThenEngages() {
        assertEquals(APPROACH, next(APPROACH, facts(60))); assertEquals(ENGAGE, next(APPROACH, facts(48)));
        assertEquals(ENGAGE, next(ENGAGE, facts(60)), "slack before it chases again"); assertEquals(APPROACH, next(ENGAGE, facts(65)));
    }
    @Test void aDriftingPodPullsItInAndAHookedPodSendsItHome() {
        assertEquals(GRAB, next(APPROACH, F(60, false, false, 5_000, false, 0, true, false))); assertEquals(GRAB, next(ENGAGE, F(30, false, false, 5_000, false, 0, true, false)));
        assertEquals(ENGAGE, next(GRAB, facts(30)), "the pod is gone, the target is near"); assertEquals(APPROACH, next(GRAB, facts(100)));
        assertEquals(FLEE, next(GRAB, F(30, false, false, 5_000, false, 0, true, true)), "hooked: it runs even with another pod near");
    }
    @Test void aQuarterOfItsBlocksGoneSendsItFleeing() {
        assertEquals(ENGAGE, next(ENGAGE, F(30, false, false, 5_000, false, .24, false, false))); assertEquals(FLEE, next(ENGAGE, F(30, false, false, 5_000, false, .25, false, false)));
        assertEquals(FLEE, next(FLEE, F(30, false, false, 5_000, false, 0, true, false)), "a fleeing pirate never turns back for a pod");
        assertEquals(CRIPPLED, next(CRIPPLED, facts(30)), "a crippled pirate never fights again");
    }
    @Test void itBreaksOffWhenItsTargetIsSafe() {
        assertEquals(FLEE, next(APPROACH, F(30, true, false, 5_000, false, 0, false, false)), "moored");
        assertEquals(FLEE, next(APPROACH, F(30, false, true, 5_000, false, 0, false, false)), "landed");
        assertEquals(FLEE, next(APPROACH, F(30, false, false, 192, false, 0, false, false)), "192 blocks from its berth");
        assertEquals(ENGAGE, next(APPROACH, F(30, false, false, 193, false, 0, false, false)));
        assertEquals(FLEE, next(APPROACH, F(100, false, false, 5_000, true, 0, false, false)), "near a harbour");
    }
    @Test void aTargetThatIsGoneBreaksOffAndCountsAsLostContact() {
        Facts gone = new Facts(false, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, false, false, Double.POSITIVE_INFINITY, false, 0, false, false);
        for (State s : List.of(APPROACH, ENGAGE, GRAB)) assertEquals(FLEE, next(s, gone));
        int ticks = 0; for (int second = 0; second < 30; second++) ticks = PirateBrain.count(PirateBrain.lostContact(gone), ticks);
        assertTrue(PirateBrain.ends(ticks, 0, 0, 0), "30 s without a target ends the encounter");
    }
    @Test void anEncounterEndsAfterThirtySecondsOutOfContactOrAlone() {
        assertEquals(600, PirateBrain.count(true, 580)); assertEquals(0, PirateBrain.count(false, 580));
        assertFalse(PirateBrain.ends(580, 580, 580, 0)); assertTrue(PirateBrain.ends(600, 0, 0, 0)); assertTrue(PirateBrain.ends(0, 600, 0, 0)); assertTrue(PirateBrain.ends(0, 0, 600, 0));
        assertFalse(PirateBrain.lostContact(facts(288))); assertTrue(PirateBrain.lostContact(facts(289)));
        assertFalse(PirateBrain.abandoned(false, 288)); assertTrue(PirateBrain.abandoned(false, 289)); assertFalse(PirateBrain.abandoned(true, 1_000));
    }
    @Test void jitterNeverTakesAShotOutsideThePlayerArc() {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            float f = facing.toYRot();
            // aims on the arc's edges and corners, each jittered three degrees further out
            for (double edge : new double[] {-dev.skydock.gun.CannonAim.ARC_YAW, dev.skydock.gun.CannonAim.ARC_YAW})
                for (double pitch : new double[] {-dev.skydock.gun.CannonAim.PITCH_MAX, -dev.skydock.gun.CannonAim.PITCH_MIN}) {
                    Vec3 local = Vec3.directionFromRotation((float) pitch, (float) (f + edge));
                    float[] look = PirateBrain.jittered(facing, local, Math.signum(edge) * 3, Math.signum(pitch) * 3);
                    assertTrue(dev.skydock.gun.CannonAim.inArc(facing, look[0], look[1]), facing + " " + edge + " " + pitch + ": " + look[0] + ", " + look[1]);
                }
            Vec3 ahead = Vec3.directionFromRotation(0, f);
            float[] look = PirateBrain.jittered(facing, ahead, 1.5, -1.5);
            assertEquals(1.5, net.minecraft.util.Mth.wrapDegrees(look[0] - f), 1e-3, "jitter inside the arc is kept"); assertEquals(-1.5, look[1], 1e-3);
        }
    }
    @Test void aStealWhoseWriteFailsWaitsTenSecondsBeforeTheNextTry() {
        assertTrue(PirateBrain.mayHook(0, Long.MIN_VALUE), "no failure yet");
        long again = PirateBrain.hookBackoff(1_000);
        assertFalse(PirateBrain.mayHook(1_001, again), "not the next tick"); assertFalse(PirateBrain.mayHook(1_199, again));
        assertTrue(PirateBrain.mayHook(1_200, again));
    }
    @Test void aPirateFleesForThreeMinutesAtMostWhoeverStaysNearIt() {
        int ticks = 0; for (int second = 0; second < 179; second++) ticks = PirateBrain.count(true, ticks);
        assertFalse(PirateBrain.ends(0, 0, 0, ticks), "still fleeing at 2 min 59 s");
        assertTrue(PirateBrain.ends(0, 0, 0, PirateBrain.count(true, ticks)), "gone at 3 min, a player pinned on it or not");
    }
    @Test void itNeverRunsFasterThanNinetyPercentOfItsTargetsTopSpeed() {
        assertEquals(.378, PirateBrain.speedCap(.42), 1e-9); assertEquals(.5616, PirateBrain.speedCap(.624), 1e-9);
        Command c = PirateBrain.approach(new Vec3(0, 100, 200), new Vec3(0, 100, 0), .378);
        assertEquals(0, c.heading(), 1e-9, "due north to its target"); assertEquals(104, c.altitude(), 1e-9); assertEquals(.378, c.cruiseSpeed(), 1e-9);
        assertEquals(.378, PirateBrain.engage(new Vec3(32, 104, 0), Hull.POINT, new Vec3(0, 100, 0), Hull.POINT, 0, .5, .378).cruiseSpeed(), 1e-9, "matching a faster target stays capped");
    }
    @Test void onStationItHoldsAParallelCourseBesideAndAbove() {
        Vec3 target = new Vec3(0, 100, 0);
        Command at = PirateBrain.engage(new Vec3(32, 104, 0), Hull.POINT, target, Hull.POINT, 0, .3, 1);
        assertEquals(0, at.heading(), 1e-9); assertEquals(104, at.altitude(), 1e-9); assertEquals(.3, at.cruiseSpeed(), 1e-9);
        assertEquals(.5, PirateBrain.engage(new Vec3(32, 104, 20), Hull.POINT, target, Hull.POINT, 0, .3, 1).cruiseSpeed(), 1e-9, "20 blocks behind its station");
        assertEquals(15, PirateBrain.engage(new Vec3(22, 104, 0), Hull.POINT, target, Hull.POINT, 0, .3, 1).heading(), 1e-9, "10 blocks inside its station, starboard side");
        assertEquals(345, PirateBrain.engage(new Vec3(-22, 104, 0), Hull.POINT, target, Hull.POINT, 0, .3, 1).heading(), 1e-9, "the same on the port side");
    }
    /** A Leviathan-sized pirate (29 by 59) and a Nomad Ark-sized target (35 by 57). */
    private static final Hull LEVIATHAN = new Hull(14.5, 29.5), ARK = new Hull(17.5, 28.5);

    @Test void rangeIsTheOpenAirBetweenTheHullsNotThePivots() {
        assertEquals(48, PirateBrain.gap(new Vec3(0, 104, 106), 0, LEVIATHAN, Vec3.ZERO, 0, ARK), 1e-9, "bow to stern, 106 pivot to pivot");
        assertEquals(32, PirateBrain.gap(new Vec3(64, 104, 0), 0, LEVIATHAN, Vec3.ZERO, 0, ARK), 1e-9, "side to side, 64 pivot to pivot");
        assertEquals(48, PirateBrain.gap(new Vec3(106, 0, 0), 90, LEVIATHAN, Vec3.ZERO, 270, ARK), 1e-9, "the same hulls turned east and west");
        assertEquals(48, PirateBrain.gap(new Vec3(0, 0, 48), 0, Hull.POINT, Vec3.ZERO, 0, Hull.POINT), 1e-9, "points keep the pivot distance");
        assertEquals(ENGAGE, next(APPROACH, new Facts(true, 106, 48, false, false, 5_000, false, 0, false, false)), "engages on the gap, not the 106 between pivots");
        assertEquals(64, PirateBrain.station(LEVIATHAN, ARK), 1e-9, "32 of open air between the two sides");
        assertEquals(32, PirateBrain.station(Hull.POINT, Hull.POINT), 1e-9);
    }
    @Test void aDreadnoughtPirateFromAsternEngagesAndHoldsStationWithoutTouching() {
        double max = .6, cap = PirateBrain.speedCap(max);
        for (double targetSpeed : new double[] {.3, 0}) {
            Vec3 target = new Vec3(0, 100, 0), pirate = new Vec3(0, 104, 260);
            double yaw = 0;
            State state = APPROACH;
            boolean engaged = false;
            for (int tick = 0; tick < 3_000; tick++) {
                if (tick % 20 == 0) {
                    double gap = PirateBrain.gap(pirate, yaw, LEVIATHAN, target, 0, ARK);
                    state = next(state, new Facts(true, pirate.distanceTo(target), gap, false, false, 5_000, false, 0, false, false));
                    engaged |= state == ENGAGE;
                }
                Command c = state == APPROACH ? PirateBrain.approach(pirate, target, cap) : PirateBrain.engage(pirate, LEVIATHAN, target, ARK, 0, targetSpeed, cap);
                assertTrue(c.cruiseSpeed() <= cap + 1e-9);
                yaw = c.heading();
                pirate = pirate.add(dev.skydock.ship.ShipPose.rotate(new Vec3(0, 0, -1), yaw).scale(c.cruiseSpeed()));
                target = target.add(0, 0, -targetSpeed);
                assertFalse(overlap(pirate, yaw, LEVIATHAN, target, 0, ARK), "the hulls touched at tick " + tick + " at " + targetSpeed + " b/t");
                assertTrue(PirateBrain.gap(pirate, yaw, LEVIATHAN, target, 0, ARK) > 8, "open air stays between the hulls at tick " + tick + " at " + targetSpeed + " b/t");
            }
            assertTrue(engaged, "it engaged");
            assertEquals(ENGAGE, state, "it is still engaged");
            double abeam = pirate.x - target.x, along = pirate.z - target.z;
            assertTrue(abeam > PirateBrain.lane(LEVIATHAN, ARK), "out of the target's lane, beside it: " + abeam);
            if (targetSpeed > 0) {
                assertEquals(64, abeam, 1, "on station, abeam");
                assertEquals(0, along, 2, "on station, level with it");
                assertEquals(0, Math.min(yaw, 360 - yaw), 2, "on a parallel course");
            }
        }
    }
    /** Whether two hull boxes overlap horizontally, by separating axes. */
    private static boolean overlap(Vec3 a, double yawA, Hull ha, Vec3 b, double yawB, Hull hb) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        for (double yaw : new double[] {yawA, yawB}) for (Vec3 axis : new Vec3[] {new Vec3(1, 0, 0), new Vec3(0, 0, 1)}) {
            Vec3 u = dev.skydock.ship.ShipPose.rotate(axis, yaw);
            if (Math.abs(d.dot(u)) > extent(ha, yawA, u) + extent(hb, yawB, u)) return false;
        }
        return true;
    }
    private static double extent(Hull h, double yaw, Vec3 u) {
        Vec3 x = dev.skydock.ship.ShipPose.rotate(new Vec3(1, 0, 0), yaw), z = dev.skydock.ship.ShipPose.rotate(new Vec3(0, 0, 1), yaw);
        return Math.abs(u.dot(x)) * h.halfBeam() + Math.abs(u.dot(z)) * h.halfLength();
    }
    /** A Magpie-sized pirate (7 by 20) and a Peregrine-sized target (8 by 24). */
    private static final Hull MAGPIE = new Hull(3.5, 10), PEREGRINE = new Hull(4, 12);

    @Test void itLeadsADriftingPodAndSetsItsKeelAtThePodsHeight() {
        Vec3 led = PirateBrain.lead(new Vec3(20, 104, 0), new Vec3(0, 100, 0), new Vec3(0, -.05, .1), .4);
        assertEquals(0, led.distanceTo(new Vec3(0, 97.5, 5)), 1e-9, "20 blocks at .4 b/t take 50 ticks");
        assertEquals(new Vec3(0, 95, 10), PirateBrain.lead(new Vec3(400, 104, 0), new Vec3(0, 100, 0), new Vec3(0, -.05, .1), .4), "never more than 100 ticks ahead");
        PirateBrain.Body pirate = new PirateBrain.Body(new Vec3(40, 104, 0), 0, MAGPIE, Vec3.ZERO);
        Command c = PirateBrain.grab(pirate, 3, new Vec3(0, 100, 0), new Vec3(0, -.05, 0), .4, null);
        assertEquals(270, c.heading(), 1e-9); assertEquals(98, c.altitude(), 1e-9, "its keel, 3 below its pivot, at where the pod will be");
        assertEquals(.4, c.cruiseSpeed(), 1e-9, "full speed while the pod is far from hook reach");
        Command near = PirateBrain.grab(new PirateBrain.Body(new Vec3(14, 104, 0), 270, MAGPIE, Vec3.ZERO), 3, new Vec3(0, 100, 0), Vec3.ZERO, .4, null);
        assertEquals(PirateBrain.GRAB_MIN, near.cruiseSpeed(), 1e-9, "the pod within 6 of its bow: it eases in");
    }
    @Test void itsGrapnelLineReachesBelowItsHookRange() {
        net.minecraft.world.phys.AABB box = PirateBrain.hookBox(new net.minecraft.world.phys.AABB(0, 100, 0, 7, 108, 20));
        assertEquals(new net.minecraft.world.phys.AABB(-6, 84, -6, 13, 114, 26), box);
    }
    /**
     * A pod falls from beside the target at 1 b/s; the pirate, holding station, turns in for it with a ship's lag (4°/t of turn, .01 b/t of
     * speed a tick, sinking at most .027 b/t, the slowest a buoyant pirate's hold sinks) and must hook it before it lands 36 blocks down,
     * never touching the target.
     */
    /** What the pod does once the pirate reaches it: nothing (the run stops at the hook), hooked (it flees), or landed first (it engages again). */
    private enum After { NONE, HOOKED, LANDED }
    private static int theft(Hull pirateHull, double maxSpeed, Vec3 podStart, Vec3 podVelocity, double targetSpeed, String label) {
        return theft(pirateHull, maxSpeed, podStart, podVelocity, targetSpeed, label, After.NONE);
    }
    private static int theft(Hull pirateHull, double maxSpeed, Vec3 podStart, Vec3 podVelocity, double targetSpeed, String label, After after) {
        Vec3 target = new Vec3(0, 100, 0), targetVelocity = new Vec3(0, 0, -targetSpeed);
        double station = PirateBrain.station(pirateHull, PEREGRINE), keel = 3, top = 6, ground = target.y - 36;
        Vec3 pirate = new Vec3(station, target.y + PirateBrain.STATION_RISE, 0), pirateVelocity = targetVelocity, pod = target.add(podStart);
        double yaw = 0, fleeY = 0;
        int hookedAt = -1;
        State state = GRAB;
        Command last = null;
        for (int tick = 0; tick < 2_000; tick++) {
            PirateBrain.Body self = new PirateBrain.Body(pirate, yaw, pirateHull, pirateVelocity), them = new PirateBrain.Body(target, 0, PEREGRINE, targetVelocity);
            if (hookedAt >= 0 && tick % 20 == 0) {
                // the brain's once-a-second look moves its state on
                State was = state;
                state = after == After.HOOKED ? FLEE : next(state, new Facts(true, pirate.distanceTo(target), PirateBrain.gap(pirate, yaw, pirateHull, target, 0, PEREGRINE),
                        false, false, 5_000, false, 0, false, false));
                if (state == FLEE && was != FLEE) fleeY = pirate.y;
            }
            Command c = switch (state) {
                case GRAB -> hookedAt >= 0 ? null : PirateBrain.grab(self, keel, pod, podVelocity, maxSpeed, them);
                case FLEE -> PirateBrain.steered(PirateBrain.flee(pirate, target, fleeY), self, them);
                case ENGAGE -> PirateBrain.steered(PirateBrain.engage(pirate, pirateHull, target, PEREGRINE, 0, targetSpeed, maxSpeed), self, them);
                case APPROACH -> PirateBrain.steered(PirateBrain.approach(pirate, target, maxSpeed), self, them);
                default -> null;
            };
            if (c == null) c = last;      // no command keeps the last holds
            last = c;
            double cruise = Double.isNaN(c.cruiseSpeed()) ? maxSpeed : c.cruiseSpeed();
            double altitude = Math.max(c.altitude(), ground + keel + 4);    // its terrain hold
            yaw += Math.clamp(net.minecraft.util.Mth.wrapDegrees(c.heading() - yaw), -4, 4);
            double speed = pirateVelocity.horizontalDistance(), vy = Math.clamp((altitude - pirate.y) * .05, -.027, .027);
            speed += Math.clamp(cruise - speed, -.01, .01);
            pirateVelocity = dev.skydock.ship.ShipPose.rotate(new Vec3(0, 0, -1), yaw).scale(speed).add(0, vy, 0);
            pirate = pirate.add(pirateVelocity); target = target.add(targetVelocity); pod = pod.add(podVelocity);
            String when = label + (hookedAt >= 0 ? " " + after + " " + (tick - hookedAt) + " ticks on, " + state : "") + " at tick " + tick;
            assertFalse(overlap(pirate, yaw, pirateHull, target, 0, PEREGRINE), label + ": the hulls touched, " + when);
            assertTrue(PirateBrain.clearance(pirate, yaw, pirateHull, target, 0, PEREGRINE) > 1, label + ": open air stays between the hulls, " + when);
            if (hookedAt >= 0) { if (tick - hookedAt >= 600) return hookedAt; continue; }
            double hx = extent(pirateHull, yaw, new Vec3(1, 0, 0)), hz = extent(pirateHull, yaw, new Vec3(0, 0, 1));
            net.minecraft.world.phys.AABB hull = new net.minecraft.world.phys.AABB(pirate.x - hx, pirate.y - keel, pirate.z - hz, pirate.x + hx, pirate.y + top, pirate.z + hz);
            if (PirateBrain.hookBox(hull).contains(pod)) {
                if (after == After.NONE) return tick;
                hookedAt = tick;
                continue;
            }
            assertTrue(pod.y > ground, label + ": the pod landed first, " + (hull.minY - pod.y) + " below the keel and " + pirate + " vs " + pod);
        }
        return fail(label + ": never hooked");
    }
    @Test void aPirateHooksAFallingPodBeforeItLandsAndNeverTouchesItsTarget() {
        for (Hull hull : List.of(MAGPIE, LEVIATHAN)) for (double max : new double[] {.25, .45}) {
            String label = (hull == MAGPIE ? "Magpie" : "Leviathan") + " at " + max;
            Vec3 fall = new Vec3(0, -.05, 0);
            theft(hull, max, new Vec3(5.5, -1, 0), fall, 0, label + ", pod beside a stopped target");
            theft(hull, max, new Vec3(-6, -1, 4), fall, 0, label + ", pod on the far side of a stopped target");
            theft(hull, max, new Vec3(0, -3, 13), fall, 0, label + ", pod under the stern of a stopped target");
            theft(hull, max, new Vec3(5.5, -1, 0), new Vec3(.02, -.05, .03), .2, label + ", pod drifting off a target under way");
            theft(hull, max, new Vec3(-6, -1, 0), fall, .2, label + ", pod off the far side of a target under way");
        }
    }
    @Test void afterTheHookOrTheLandingItTurnsAwayWithoutTouchingItsTarget() {
        // the moment the pod is gone it keeps its last holds until its next look, then flees (hooked) or engages again (landed), all of it
        // starting a few blocks off the target's side
        for (Hull hull : List.of(MAGPIE, LEVIATHAN)) for (double max : new double[] {.25, .45}) for (After after : List.of(After.HOOKED, After.LANDED)) {
            String label = (hull == MAGPIE ? "Magpie" : "Leviathan") + " at " + max;
            Vec3 fall = new Vec3(0, -.05, 0);
            theft(hull, max, new Vec3(5.5, -1, 0), fall, 0, label + ", pod beside a stopped target", after);
            theft(hull, max, new Vec3(-6, -1, 4), fall, 0, label + ", pod on the far side of a stopped target", after);
            theft(hull, max, new Vec3(0, -3, 13), fall, 0, label + ", pod under the stern of a stopped target", after);
            theft(hull, max, new Vec3(5.5, -1, 0), new Vec3(.02, -.05, .03), .2, label + ", pod drifting off a target under way", after);
        }
    }
    @Test void steeringLeavesACommandAloneOnceClearOfTheLane() {
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        Command away = PirateBrain.flee(new Vec3(40, 104, 0), new Vec3(0, 100, 0), 104);
        assertEquals(away, PirateBrain.steered(away, new PirateBrain.Body(new Vec3(40, 104, 0), 90, MAGPIE, Vec3.ZERO), them), "32 blocks of air, already turned: its own course");
        assertSame(away, PirateBrain.steered(away, new PirateBrain.Body(new Vec3(40, 104, 0), 0, MAGPIE, Vec3.ZERO), null));
        Command close = PirateBrain.steered(away, new PirateBrain.Body(new Vec3(4 + 3.5 + 4, 104, 0), 0, MAGPIE, new Vec3(0, 0, -.2)), them);
        assertNotEquals(90, close.heading(), 1e-9, "4 blocks off, it does not swing its stern in to run straight away");
        assertTrue(Double.isNaN(close.cruiseSpeed())); assertEquals(Telegraph.FLANK, close.telegraph());
    }
    @Test void aMinuteWithoutEnginesBeatsAPirate() {
        int ticks = 0;
        for (int s = 0; s < 59; s++) ticks = PirateBrain.count(true, ticks);
        assertFalse(PirateBrain.beatenPowerless(ticks), "59 seconds powerless");
        assertTrue(PirateBrain.beatenPowerless(PirateBrain.count(true, ticks)), "a minute");
        assertEquals(0, PirateBrain.count(false, ticks), "an engine back starts the clock again");
    }
    @Test void clearanceReadsHullsSideBySideAsApart() {
        assertEquals(6, PirateBrain.clearance(new Vec3(13.5, 0, -16), 0, MAGPIE, Vec3.ZERO, 0, PEREGRINE), 1e-9, "beside it and out of line, 6 apart");
        assertTrue(PirateBrain.gap(new Vec3(13.5, 0, -16), 0, MAGPIE, Vec3.ZERO, 0, PEREGRINE) < 0, "the pivot-line gap reads them as touching");
        assertEquals(32, PirateBrain.clearance(new Vec3(64, 104, 0), 0, LEVIATHAN, Vec3.ZERO, 0, ARK), 1e-9);
        assertEquals(32, PirateBrain.clearance(new Vec3(0, 0, 64), 90, LEVIATHAN, Vec3.ZERO, 90, ARK), 1e-9, "the same, both turned east");
        assertTrue(PirateBrain.clearance(new Vec3(10, 0, 0), 90, MAGPIE, Vec3.ZERO, 0, PEREGRINE) < 0, "bow into its side");
        assertEquals(PirateBrain.clearance(new Vec3(10, 0, 3), 37, MAGPIE, Vec3.ZERO, 0, PEREGRINE),
                PirateBrain.clearance(Vec3.ZERO, 0, PEREGRINE, new Vec3(10, 0, 3), 37, MAGPIE), 1e-9, "the same from either hull");
    }
    /**
     * A Leviathan parallel to a stopped Peregrine with {@code air} blocks between their sides, its pivot {@code along} blocks astern of
     * the target's (negative: ahead, so its stern quarter lies alongside), is handed a command, with a ship's lag (2°/t
     * of turn, .01 b/t of speed a tick): stepping out of the lane in ENGAGE (90° out at a stopped target) or fleeing from a player on the
     * target's deck. Its stern must never swing into the target.
     */
    private static void handOver(double air, double along, boolean flee, double max) {
        Vec3 target = new Vec3(0, 100, 0), pirate = new Vec3(PEREGRINE.halfBeam() + air + LEVIATHAN.halfBeam(), 104, along), velocity = new Vec3(0, 0, -.1);
        double yaw = 0;
        double turn = 0;
        String label = "Leviathan " + air + " off and " + along + " along, " + (flee ? "fleeing" : "stepping out") + " at " + max;
        for (int tick = 0; tick < 600; tick++) {
            PirateBrain.Body self = new PirateBrain.Body(pirate, yaw, LEVIATHAN, velocity), them = new PirateBrain.Body(target, 0, PEREGRINE, Vec3.ZERO);
            Command c = PirateBrain.steered(flee ? PirateBrain.flee(pirate, target, 104) : PirateBrain.engage(pirate, LEVIATHAN, target, PEREGRINE, 0, 0, max), self, them);
            double cruise = Double.isNaN(c.cruiseSpeed()) ? max : c.cruiseSpeed(), speed = velocity.horizontalDistance();
            // a heading lock with momentum: the turn rate builds and dies .2°/t a tick, up to 2°/t
            turn += Math.clamp(Math.clamp(net.minecraft.util.Mth.wrapDegrees(c.heading() - yaw) * .1, -2, 2) - turn, -.2, .2);
            yaw += turn;
            speed += Math.clamp(cruise - speed, -.01, .01);
            velocity = dev.skydock.ship.ShipPose.rotate(new Vec3(0, 0, -1), yaw).scale(speed);
            pirate = pirate.add(velocity);
            assertFalse(overlap(pirate, yaw, LEVIATHAN, target, 0, PEREGRINE), label + ": the hulls touched at tick " + tick);
            assertTrue(PirateBrain.clearance(pirate, yaw, LEVIATHAN, target, 0, PEREGRINE) > 1, label + ": open air stays at tick " + tick);
        }
        // fleeing it gets well clear; stepping out at a stopped target it may come to rest short of station (ENGAGE asks no speed of a
        // pirate ahead of its station), its stern held clear rather than swung in
        double end = PirateBrain.clearance(pirate, yaw, LEVIATHAN, target, 0, PEREGRINE);
        assertTrue(flee ? end > air : end >= Math.min(air, PirateBrain.GRAB_CLEARANCE) - 1e-6, label + ": it ends clear, at " + pirate + " yaw " + yaw + " clearance " + end);
    }
    @Test void aLeviathanHandedOverCloseInNeverSwingsItsSternIntoTheTarget() {
        // the heading it is handed, turned onto in place from parallel, keeps its stern GRAB_CLEARANCE off: 10 blocks of air is less
        // than the 18 a Leviathan's turn swings its stern quarter in, though more than the lane margin
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        Vec3 at = new Vec3(PEREGRINE.halfBeam() + 10 + LEVIATHAN.halfBeam(), 104, -20);
        PirateBrain.Body self = new PirateBrain.Body(at, 0, LEVIATHAN, new Vec3(0, 0, -.1));
        for (Command c : List.of(PirateBrain.engage(at, LEVIATHAN, them.pivot(), PEREGRINE, 0, 0, .4), PirateBrain.flee(at, them.pivot(), 104))) {
            assertTrue(c.heading() > 45 && c.heading() <= 90, "unsteered, it would turn well out: " + c.heading());
            double heading = PirateBrain.steered(c, self, them).heading(), sweep = net.minecraft.util.Mth.wrapDegrees(heading);
            for (int i = 0; i <= 100; i++)
                assertTrue(PirateBrain.clearance(at, sweep * i / 100, LEVIATHAN, them.pivot(), 0, PEREGRINE) >= PirateBrain.GRAB_CLEARANCE - 1e-6,
                        "the turn onto " + heading + " swings its stern in at " + sweep * i / 100 + "°");
        }
        for (double air : new double[] {5, 10, 13}) for (double along : new double[] {-20, 0, 20}) for (double max : new double[] {.25, .45}) {
            handOver(air, along, false, max); handOver(air, along, true, max);
        }
    }
    @Test void aGrabNeverSteersIntoTheTarget() {
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        // abeam, parallel and 6 blocks of open air off; the pod is on the far side: the straight bearing runs through the target
        PirateBrain.Body self = new PirateBrain.Body(new Vec3(4 + 3.5 + 6, 104, 0), 0, MAGPIE, new Vec3(0, 0, -.2));
        double heading = PirateBrain.grab(self, 3, new Vec3(-8, 99, 0), Vec3.ZERO, .4, them).heading();
        assertNotEquals(270, heading, 1e-9);
        assertEquals(0, heading, 1e-9, "it runs on alongside rather than swing its bow in");
        assertTrue(PirateBrain.clearance(new Vec3(13.5, 0, 0), heading, MAGPIE, Vec3.ZERO, 0, PEREGRINE) >= PirateBrain.GRAB_CLEARANCE - 1e-6);
        assertEquals(270, PirateBrain.grab(self, 3, new Vec3(-8, 99, 0), Vec3.ZERO, .4, null).heading(), 1e-9, "with no target to keep clear of it goes straight");
        PirateBrain.Body far = new PirateBrain.Body(new Vec3(200, 104, 0), 0, MAGPIE, Vec3.ZERO);
        assertEquals(270, PirateBrain.grab(far, 3, new Vec3(100, 99, 0), Vec3.ZERO, .4, them).heading(), 1e-9, "far from the target its course is its own");
    }

    @Test void fleeingItRunsAtFlankAwayAndClimbsTwenty() {
        Command c = PirateBrain.flee(new Vec3(0, 100, 0), new Vec3(0, 100, 50), 100);
        assertEquals(0, c.heading(), 1e-9); assertEquals(120, c.altitude(), 1e-9); assertTrue(Double.isNaN(c.cruiseSpeed())); assertEquals(Telegraph.FLANK, c.telegraph());
    }
    @Test void terrainAheadRaisesItsCourseAndSlowsItWhenTooSteep() {
        Command c = PirateBrain.approach(new Vec3(0, 100, 200), new Vec3(0, 100, 0), .378);
        assertEquals(150, PirateBrain.clearTerrain(c, 150).altitude(), 1e-9); assertEquals(104, PirateBrain.clearTerrain(c, 90).altitude(), 1e-9);
        assertEquals(.75, PirateBrain.slowing(1, true), 1e-9); assertEquals(0, PirateBrain.slowing(.25, true), 1e-9); assertEquals(1, PirateBrain.slowing(.25, false), 1e-9);
        assertEquals(.378 * .75, PirateBrain.slowed(c, .75).cruiseSpeed(), 1e-9);
        Command run = PirateBrain.flee(Vec3.ZERO, new Vec3(0, 0, 9), 0);
        assertEquals(Telegraph.FULL, PirateBrain.slowed(run, .75).telegraph()); assertEquals(Telegraph.STOP, PirateBrain.slowed(run, 0).telegraph());
    }
    @Test void afterACollisionPauseItReassertsItsHoldsAndSpeed() {
        Ship ship = new Ship(); PirateBrain brain = new PirateBrain();
        brain.issue(ship, new PirateBrain.Command(270, 140, .3, Telegraph.STOP));
        ship.cruise = false; ship.holdAltitude = ship.headingLock = Double.NaN;          // what a collision clears
        brain.resumed(ship);
        assertTrue(ship.cruise); assertEquals(.3, ship.cruiseSpeed, 1e-9); assertEquals(140, ship.holdAltitude, 1e-9); assertEquals(270, ship.headingLock, 1e-9);
        brain.issue(ship, PirateBrain.flee(Vec3.ZERO, new Vec3(0, 0, 9), 0));
        ship.headingLock = Double.NaN; ship.telegraph = Telegraph.STOP; brain.resumed(ship);    // a collision returns the telegraph to STOP too
        assertFalse(ship.cruise); assertEquals(Telegraph.FLANK, ship.telegraph);
    }
    @Test void aFluidTouchClearsWhatResumingPutsBack() {
        // a pirate meets water as terrain: the stop clears its telegraph, cruise and holds, and the NPC pause ends in resumed
        Ship ship = new Ship(); PirateBrain brain = new PirateBrain();
        brain.issue(ship, new PirateBrain.Command(90, 120, .25, Telegraph.STOP));
        ship.cruise = false; ship.telegraph = Telegraph.STOP; ship.holdAltitude = ship.headingLock = Double.NaN;
        brain.resumed(ship);
        assertTrue(ship.cruise); assertEquals(.25, ship.cruiseSpeed, 1e-9); assertEquals(Telegraph.STOP, ship.telegraph);
        assertEquals(120, ship.holdAltitude, 1e-9); assertEquals(90, ship.headingLock, 1e-9);
        Ship fresh = new Ship(); new PirateBrain().resumed(fresh);
        assertTrue(Double.isNaN(fresh.headingLock) && Double.isNaN(fresh.holdAltitude) && !fresh.cruise, "nothing issued yet: nothing to put back");
    }
    @Test void itIsCrippledAtFortyPercentLostOrWithoutLiftOrEnginesOnceBeaten() {
        assertFalse(PirateBrain.crippled(1000, 601, 40_000, 26_000, 2)); assertTrue(PirateBrain.crippled(1000, 600, 40_000, 26_000, 2));
        assertTrue(PirateBrain.crippled(1000, 990, 25_000, 26_000, 2), "lift short of its mass cripples it on its own");
        assertTrue(PirateBrain.crippled(1000, 900, 40_000, 26_000, 0), "no engines and a tenth of its blocks gone");
        assertFalse(PirateBrain.crippled(1000, 901, 40_000, 26_000, 0), "no engines but barely scratched: powerless, not sunk");
        assertFalse(PirateBrain.crippled(7238, 7234, 40_000, 26_000, 0), "four blocks of a Leviathan through its crystal rack");
        assertTrue(PirateBrain.crippled(1000, 600, 40_000, 26_000, 0));
        assertEquals(.25, PirateBrain.lostFraction(1000, 750), 1e-9); assertEquals(0, PirateBrain.lostFraction(0, 0), 1e-9);
    }
    @Test void itSlowsOnlyWhenItCannotClimbOverTheGroundAheadInTime() {
        // .4 b/t at a .1 b/t climb: 22 blocks to climb take 228 ticks, and it runs 91 blocks in them
        assertTrue(PirateBrain.mustSlow(.4, .1, List.of(new double[] {36, 22})), "a ridge 36 blocks ahead and 22 above the keel");
        assertFalse(PirateBrain.mustSlow(.4, .1, List.of(new double[] {36, -3}, new double[] {92, 22})), "ground below the keel, and the ridge far enough out");
        assertFalse(PirateBrain.mustSlow(.4, .1, List.of()), "nothing known ahead");
    }

    @Test void mateCrewsGetFiveSecondsBetweenVolleysOthersThree() { assertEquals(100, PirateBrain.fireInterval(2)); assertEquals(60, PirateBrain.fireInterval(3)); assertEquals(60, PirateBrain.fireInterval(5)); }
    @Test void scoutsShootWider() { assertEquals(3, PirateBrain.spread(DockTier.SCOUT)); assertEquals(1.5, PirateBrain.spread(DockTier.BRIG)); assertEquals(1.5, PirateBrain.spread(DockTier.DREADNOUGHT)); }
    @Test void itNeverFiresOnAShipWithNobodyAboardOrNear() { assertFalse(PirateBrain.mayFire(false, false)); assertTrue(PirateBrain.mayFire(true, false)); assertTrue(PirateBrain.mayFire(false, true)); }
    @Test void mostVolleysGoForAPod() { RandomSource r = RandomSource.create(3); int pods = 0; for (int i = 0; i < 10_000; i++) if (PirateBrain.prefersPod(r)) pods++; assertEquals(6_000, pods, 250); }
    @Test void onlyCannonsWhoseArcHoldsTheAimFire() {
        assertTrue(PirateBrain.bears(Direction.EAST, new Vec3(1, 0, 0))); assertTrue(PirateBrain.bears(Direction.EAST, new Vec3(1, 0, -.9)), "42° off the barrel");
        assertFalse(PirateBrain.bears(Direction.EAST, new Vec3(1, 0, -1.1)), "48°"); assertFalse(PirateBrain.bears(Direction.EAST, new Vec3(-1, 0, 0)));
        assertFalse(PirateBrain.bears(Direction.EAST, new Vec3(1, -.4, 0)), "22° down"); assertTrue(PirateBrain.bears(Direction.EAST, new Vec3(1, .69, 0)), "35° up");
    }
    @Test void aNearMissKnocksAPodFromCrewOnlyWhenTheHullHasNone() {
        assertTrue(PirateBrain.knocksPod(2, true, 0)); assertFalse(PirateBrain.knocksPod(2.01, true, 0));
        assertFalse(PirateBrain.knocksPod(1, false, 0)); assertFalse(PirateBrain.knocksPod(1, true, 1));
    }
    @Test void aCannonThatCannotFireWaitsBeforeTryingAgainButKeepsItsClock() {
        // reloaded at 1,000 (last shot 940, a 60 tick interval) but it could not bear: it tries again 10 ticks later, not every tick
        long retry = PirateBrain.retryAt(1_000, 940, 60);
        assertEquals(1_010, retry);
        assertFalse(PirateBrain.due(1_001, 940, 60, retry), "the tick after, it does not aim again");
        assertFalse(PirateBrain.due(1_009, 940, 60, retry));
        assertTrue(PirateBrain.due(1_010, 940, 60, retry), "then it tries again, its clock untouched");
        assertTrue(PirateBrain.due(1_000, 940, 60, Long.MIN_VALUE), "with no failed try it is due on its reload");
        assertEquals(1_040, PirateBrain.retryAt(990, 980, 60), "never sooner than its reload");
        assertFalse(PirateBrain.due(1_005, 960, 60, Long.MIN_VALUE), "a retry wait never makes it fire before its reload");
    }
    @Test void aPirateCannonKeepsAPlayersReloadAndRange() {
        assertFalse(PirateBrain.reloaded(1_000, 960 + 1, 60), "a 60 tick interval waits its 60 ticks");
        assertTrue(PirateBrain.reloaded(1_000, 940, 60));
        assertEquals(dev.skydock.gun.CannonAim.RELOAD, PirateBrain.gap(10), "never faster than a player's reload");
        assertTrue(PirateBrain.inRange(128)); assertFalse(PirateBrain.inRange(128.5), "a shot flies 128 blocks and no further");
    }
}
