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
        net.minecraft.world.phys.AABB box = PirateBrain.hookBox(new net.minecraft.world.phys.AABB(0, 100, 0, 7, 108, 20), 6);
        assertEquals(new net.minecraft.world.phys.AABB(-6, 84, -6, 13, 114, 26), box);
        assertEquals(6, PirateBrain.hookReach(MAGPIE), 1e-9); assertEquals(PirateBrain.GRAB_CLEARANCE, PirateBrain.grabClearance(MAGPIE), 1e-9);
        assertEquals(6 + 8.5 * .3, PirateBrain.hookReach(ALBATROSS.hull()), 1e-9, "a big hull throws further");
        assertEquals(4 + 17.5 * .3, PirateBrain.grabClearance(LEVIATHAN), 1e-9, "and stands further off");
        for (Hull h : List.of(MAGPIE, ALBATROSS.hull(), LEVIATHAN))
            assertEquals(2, PirateBrain.hookReach(h) - PirateBrain.grabClearance(h), 1e-9, "every hull reaches 2 blocks past the air it keeps");
    }
    /**
     * A ship's make, as ShipPhysics flies it: its hull box, mass, length (for its turn rate), engine thrust, top speed (b/t), side jets
     * (for the turn factor), and its keel depth and top above the pivot. Pirate figures are their patterns' (PatternAudit); the Peregrine
     * stands in for a small player ship.
     */
    private record Make(String name, Hull hull, double mass, double length, double thrust, double top, int sideJets, double keel, double height) {
        double turnRate() {
            double factor = dev.skydock.ship.Handling.turnFactor(0, 1, sideJets);
            return Math.min(dev.skydock.ship.Handling.MAX_TURN, dev.skydock.ship.FlightDynamics.turnRate(mass, length) * factor) / factor;
        }
        double accel() { return (1 - dev.skydock.ship.FlightDynamics.DRAG) * top; }
    }
    private static final Make MAGPIE_SHIP = new Make("Magpie", new Hull(5.5, 11.5), 14_363, 23, 2, .48, 2, 4, 6),
            ALBATROSS = new Make("Grim Albatross", new Hull(10.5, 20.5), 64_655, 41, 7, .58, 2, 6, 9),
            LEVIATHAN_SHIP = new Make("Leviathan", LEVIATHAN, 127_930, 59, 11, .624, 4, 8, 12);

    /**
     * A ship flown tick by tick as ShipPhysics flies a held one, in the plane: the heading lock's steering (FlightDynamics.headingSteer,
     * divided and multiplied by the turn factor), the yaw rate ramping .18 a tick (.28 settling), cruise (FlightDynamics.cruiseThrottle) or
     * the telegraph, the applied throttle ramping .1 a tick, thrust .012 × thrust ÷ inertia (half astern, 1.25 at FLANK), .97 drag, .12
     * lateral damping, the top speed (1.1 at FLANK); and an altitude hold sinking or climbing at most .027 b/t, never below {@code floor}.
     */
    private static final class Flier {
        final Make make; Vec3 pos, vel; double yaw, rate, applied;
        Flier(Make make, Vec3 pos, double yaw, Vec3 vel) { this.make = make; this.pos = pos; this.yaw = yaw; this.vel = vel; }
        PirateBrain.Body body() { return new PirateBrain.Body(pos, yaw, make.hull(), new Vec3(vel.x, 0, vel.z), rate, make.turnRate(), make.accel()); }
        void fly(Command c, double floor) {
            double inertia = dev.skydock.ship.FlightDynamics.inertia(make.mass());
            Vec3 forward = dev.skydock.ship.ShipPose.rotate(new Vec3(0, 0, -1), yaw);
            double fwd = vel.x * forward.x + vel.z * forward.z;
            double factor = dev.skydock.ship.Handling.turnFactor(0, 1, make.sideJets());
            double steering = dev.skydock.ship.FlightDynamics.headingSteer(c.heading(), yaw, rate) / factor;
            double desired = steering * Math.min(dev.skydock.ship.Handling.MAX_TURN, dev.skydock.ship.FlightDynamics.turnRate(make.mass(), make.length()) * factor);
            rate = dev.skydock.ship.FlightDynamics.approach(rate, desired, desired == 0 ? .28 : .18);
            boolean cruise = !Double.isNaN(c.cruiseSpeed()), flank = !cruise && c.telegraph() == Telegraph.FLANK;
            double requested = cruise ? Math.clamp(dev.skydock.ship.FlightDynamics.cruiseThrottle(fwd, c.cruiseSpeed()) * inertia, -1, 1) : Telegraph.power(c.telegraph());
            applied = dev.skydock.ship.FlightDynamics.approach(applied, requested, dev.skydock.ship.FlightDynamics.THROTTLE_RAMP);
            double thrust = applied * dev.skydock.ship.FlightDynamics.ACCELERATION * make.thrust() * (applied < 0 ? .5 : 1) * (flank ? Telegraph.FLANK_THRUST : 1) / inertia;
            Vec3 flat = new Vec3(vel.x, 0, vel.z), lateral = flat.subtract(forward.scale(fwd));
            flat = flat.scale(dev.skydock.ship.FlightDynamics.DRAG).subtract(lateral.scale(.12)).add(forward.scale(thrust));
            double limit = make.top() * (flank ? Telegraph.FLANK_SPEED : 1);
            if (flat.length() > limit) flat = flat.scale(limit / flat.length());
            double vy = Math.clamp((Math.max(c.altitude(), floor) - pos.y) * .05, -.027, .027);
            vel = new Vec3(flat.x, vy, flat.z);
            yaw += rate;
            pos = pos.add(vel);
        }
        /** The hull's pivot-local box, and whether the pirate's hook reaches {@code pod}, measured as the game measures it. */
        net.minecraft.world.phys.AABB localBox() {
            return new net.minecraft.world.phys.AABB(-make.hull().halfBeam(), -make.keel(), -make.hull().halfLength(), make.hull().halfBeam(), make.height(), make.hull().halfLength());
        }
        boolean hooks(Vec3 pod) { return PirateBrain.hooks(new dev.skydock.ship.ShipPose(pos.x, pos.y, pos.z, yaw), localBox(), PirateBrain.hookReach(make.hull()), pod); }
        net.minecraft.world.phys.AABB box() {
            double hx = extent(make.hull(), yaw, new Vec3(1, 0, 0)), hz = extent(make.hull(), yaw, new Vec3(0, 0, 1));
            return new net.minecraft.world.phys.AABB(pos.x - hx, pos.y - make.keel(), pos.z - hz, pos.x + hx, pos.y + make.height(), pos.z + hz);
        }
    }

    @Test void aTurnedHullHooksNoFurtherThanASquareOne() {
        // R3: an Albatross and a Peregrine both heading north-east, the Albatross 6.55 blocks off the Peregrine's port side; a pod just
        // off the Peregrine's starboard side lies inside the world box round the turned Albatross, plus its reach, but beyond its hook
        Vec3 left = dev.skydock.ship.ShipPose.rotate(new Vec3(-1, 0, 0), 45);
        Vec3 target = new Vec3(0, 100, 0), pirate = target.add(left.scale(PEREGRINE.halfBeam() + PirateBrain.grabClearance(ALBATROSS.hull()) + ALBATROSS.hull().halfBeam())).add(0, 4, 0);
        Vec3 pod = target.add(left.scale(-(PEREGRINE.halfBeam() + 2))).add(0, -1, 0);
        Flier f = new Flier(ALBATROSS, pirate, 45, Vec3.ZERO);
        assertTrue(PirateBrain.hookBox(f.box(), PirateBrain.hookReach(ALBATROSS.hull())).contains(pod), "the world box would take it, through the target");
        assertFalse(f.hooks(pod), "measured in its own frame it is out of reach");
        assertTrue(f.hooks(target.add(left.scale(PEREGRINE.halfBeam() - 1)).add(0, -1, 0)), "a pod 1 inside the target's near side is in reach");
        Flier square = new Flier(ALBATROSS, new Vec3(30, 100, 0), 0, Vec3.ZERO);
        assertTrue(square.hooks(new Vec3(30 + 10.5 + 8.5, 95, 0)) && !square.hooks(new Vec3(30 + 10.5 + 8.6, 95, 0)), "8.55 off its side, square to the axes");
        assertTrue(square.hooks(new Vec3(30, 100 - 6 - 6 - 10 + .1, 0)) && !square.hooks(new Vec3(30, 100 - 6 - 6 - 10 - .1, 0)), "6 and the 10-block line below its keel");
    }
    @Test void aPodByTheTargetIsGrabbedFromAPlaceBesideIt() {
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        PirateBrain.Body albatross = new Flier(ALBATROSS, new Vec3(46.5, 104, 0), 0, Vec3.ZERO).body();
        double side = PEREGRINE.halfBeam() + PirateBrain.grabClearance(ALBATROSS.hull()) + ALBATROSS.hull().halfBeam();
        assertEquals(new Vec3(side, 99, 3), PirateBrain.standoff(new Vec3(5.5, 99, 3), albatross, them), "beside: straight abeam of the pod, side on and its clearance off");
        assertEquals(new Vec3(-side, 99, 3), PirateBrain.standoff(new Vec3(-5.5, 99, 3), albatross, them), "the far side");
        double end = PEREGRINE.halfLength() + PirateBrain.grabClearance(ALBATROSS.hull()) + ALBATROSS.hull().halfBeam();
        assertEquals(new Vec3(0, 97, end), PirateBrain.standoff(new Vec3(0, 97, 13), albatross, them), "past the stern on its centreline: off the stern, where the hook reaches it");
        assertEquals(new Vec3(60, 99, 0), PirateBrain.standoff(new Vec3(60, 99, 0), albatross, them), "well clear: the pod itself");
    }
    @Test void theFlierTurnsAndRunsAsTheHullsDo() {
        assertEquals(1.8, MAGPIE_SHIP.turnRate(), 1e-9); assertEquals(1, ALBATROSS.turnRate(), .02); assertEquals(.58, LEVIATHAN_SHIP.turnRate(), .01);
        Flier f = new Flier(ALBATROSS, new Vec3(0, 100, 0), 0, Vec3.ZERO);
        for (int i = 0; i < 400; i++) f.fly(new Command(0, 100, ALBATROSS.top(), Telegraph.STOP), 0);
        assertEquals(ALBATROSS.top(), f.vel.horizontalDistance(), .01, "it reaches its top speed under cruise");
        int ticks = 0;
        while (Math.abs(net.minecraft.util.Mth.wrapDegrees(f.yaw - 90)) > 2 && ticks < 1_000) { f.fly(new Command(90, 100, ALBATROSS.top(), Telegraph.STOP), 0); ticks++; }
        assertTrue(ticks > 90, "a quarter turn takes it more than 4.5 s: " + ticks);
        PirateBrain.Body b = f.body();
        assertEquals(ALBATROSS.turnRate(), b.turnRate(), 1e-9); assertEquals(ALBATROSS.top(), b.topSpeed(), 1e-9);
    }

    /** What the pod does once the pirate reaches it: nothing (the run stops at the hook), hooked (it flees), or landed first (it engages again). */
    private enum After { NONE, HOOKED, LANDED }
    /**
     * A pod falls from {@code podStart} off the target's pivot at {@code podVelocity}; the pirate, holding station, swings in for it,
     * flown as {@link Flier} flies it, and must hook it before it lands 36 blocks down, never touching the target. With {@code after} it
     * flies on 600 ticks once it reaches the pod: it keeps its last holds until its next look, then flees (hooked) or engages (landed).
     */
    private static int theft(Make make, Vec3 podStart, Vec3 podVelocity, double targetSpeed, String label, After after) {
        return theft(make, podStart, podVelocity, targetSpeed, label, after, true);
    }
    /** With {@code mustHook} false a pod that lands first is a miss (-1), and the run goes on as if it had landed: no contact either way. */
    private static int theft(Make make, Vec3 podStart, Vec3 podVelocity, double targetSpeed, String label, After after, boolean mustHook) {
        Vec3 target = new Vec3(0, 100, 0), targetVelocity = new Vec3(0, 0, -targetSpeed);
        double ground = target.y - 36, cap = PirateBrain.speedCap(.5);
        Flier pirate = new Flier(make, new Vec3(PirateBrain.station(make.hull(), PEREGRINE), target.y + PirateBrain.STATION_RISE, 0), 0, targetVelocity);
        Vec3 pod = target.add(podStart);
        double fleeY = 0;
        int hookedAt = -1;
        State state = GRAB;
        Command last = null;
        for (int tick = 0; tick < 3_000; tick++) {
            PirateBrain.Body self = pirate.body(), them = new PirateBrain.Body(target, 0, PEREGRINE, targetVelocity);
            if (hookedAt >= 0 && tick % 20 == 0) {
                State was = state;
                state = after == After.HOOKED ? FLEE : next(state, new Facts(true, pirate.pos.distanceTo(target),
                        PirateBrain.gap(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE), false, false, 5_000, false, 0, false, false));
                if (state == FLEE && was != FLEE) fleeY = pirate.pos.y;
            }
            Command c = switch (state) {
                case GRAB -> hookedAt >= 0 ? null : PirateBrain.grab(self, make.keel(), pod, podVelocity, make.top(), them);
                case FLEE -> PirateBrain.steered(PirateBrain.flee(pirate.pos, target, fleeY), self, them);
                case ENGAGE -> PirateBrain.steered(PirateBrain.engage(pirate.pos, make.hull(), target, PEREGRINE, 0, targetSpeed, cap), self, them);
                case APPROACH -> PirateBrain.steered(PirateBrain.approach(pirate.pos, target, cap), self, them);
                default -> null;
            };
            if (c == null) c = last;      // no command keeps the last holds
            last = c;
            pirate.fly(c, ground + make.keel() + 4);
            target = target.add(targetVelocity); pod = pod.add(podVelocity);
            String when = (hookedAt >= 0 ? after + " " + (tick - hookedAt) + " ticks on, " + state : "grabbing") + " at tick " + tick + ", " + pirate.pos + " yaw " + pirate.yaw;
            assertFalse(overlap(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE), label + ": the hulls touched, " + when);
            assertTrue(PirateBrain.clearance(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE) > 1, label + ": open air stays between the hulls, " + when);
            if (hookedAt >= 0) { if (tick - hookedAt >= 600) return hookedAt; continue; }
            // R5: the slack is taken from the margin, not from wherever the last tick left it, so it never wears the air down
            assertTrue(PirateBrain.clearance(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE) >= PirateBrain.grabClearance(make.hull()) - PirateBrain.CLOSE_SLACK - .2,
                    label + ": it keeps its grab clearance less the slack, " + when);
            if (pirate.hooks(pod)) {
                if (after == After.NONE) return tick;
                hookedAt = tick;
                continue;
            }
            if (!mustHook && pod.y <= ground) {
                if (after == After.NONE) return -1;
                after = After.LANDED; hookedAt = tick;
                continue;
            }
            assertTrue(pod.y > ground, label + ": the pod landed first, " + (pirate.box().minY - pod.y) + " below the keel and " + pirate.pos + " vs " + pod);
        }
        return fail(label + ": never hooked");
    }
    /** Pods thrown from beside, across, under the stern of and off the side of a target, stopped or under way. */
    /**
     * Pods thrown from beside, across, under the stern of and off the side of a target, stopped or under way. The Leviathan, which
     * turns at .58°/t (a 30-block circle at .3 b/t), is not held to hook a pod falling 36 blocks right beside a target or off one under
     * way; it must still never touch the target.
     */
    private static void everyTheft(Make make, After after) {
        Vec3 fall = new Vec3(0, -.05, 0);
        String label = make.name() + (after == After.NONE ? "" : ", then " + after);
        boolean nimble = make != LEVIATHAN_SHIP;
        theft(make, new Vec3(5.5, -1, 0), fall, 0, label + ", pod beside a stopped target", after, nimble);
        theft(make, new Vec3(-6, -1, 4), fall, 0, label + ", pod on the far side of a stopped target", after);
        theft(make, new Vec3(0, -3, 13), fall, 0, label + ", pod under the stern of a stopped target", after);
        theft(make, new Vec3(-5, -2, -10), fall, 0, label + ", pod by the bow on the far side of a stopped target", after);
        theft(make, new Vec3(5.5, -1, 0), new Vec3(.02, -.05, .03), .2, label + ", pod drifting off a target under way", after, nimble);
        theft(make, new Vec3(-6, -1, 0), fall, .2, label + ", pod off the far side of a target under way", after, nimble);
    }
    @Test void aPirateHooksAFallingPodBeforeItLandsAndNeverTouchesItsTarget() {
        for (Make make : List.of(MAGPIE_SHIP, ALBATROSS, LEVIATHAN_SHIP)) everyTheft(make, After.NONE);
    }
    @Test void afterTheHookOrTheLandingItTurnsAwayWithoutTouchingItsTarget() {
        for (Make make : List.of(MAGPIE_SHIP, ALBATROSS, LEVIATHAN_SHIP)) for (After after : List.of(After.HOOKED, After.LANDED)) everyTheft(make, after);
    }
    @Test void anAlbatrossSwingingInFromStationAtSpeedNeverReachesTheTargetsBow() {
        // R4 B2: from station off the target's quarter, the pods fall under and south of the stopped target; the Albatross turns about at
        // speed toward them, past the target's bow
        Make make = ALBATROSS;
        Vec3 target = new Vec3(0, 100, 0), pod = new Vec3(-3, 98, 8), fall = new Vec3(.01, -.05, .02);
        Flier pirate = new Flier(make, new Vec3(60, 104, -33), 306, dev.skydock.ship.ShipPose.rotate(new Vec3(0, 0, -1), 306).scale(.3));
        for (int tick = 0; tick < 900 && pod.y > 64; tick++) {
            Command c = PirateBrain.grab(pirate.body(), make.keel(), pod, fall, make.top(), new PirateBrain.Body(target, 0, PEREGRINE, Vec3.ZERO));
            pirate.fly(c, 0);
            pod = pod.add(fall);
            assertTrue(PirateBrain.clearance(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE) > 1, "open air stays at tick " + tick + ", " + pirate.pos + " yaw " + pirate.yaw);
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
     * A big pirate parallel to a stopped Peregrine with {@code air} blocks between their sides, its pivot {@code along} blocks astern of
     * the target's (negative: ahead, so its stern quarter lies alongside), is handed a command and flown as {@link Flier} flies it:
     * stepping out of the lane in ENGAGE (90° out at a stopped target) or fleeing from a player on the target's deck. Its hull must never
     * swing into the target.
     */
    private static void handOver(Make make, double air, double along, boolean flee) {
        Vec3 target = new Vec3(0, 100, 0);
        Flier pirate = new Flier(make, new Vec3(PEREGRINE.halfBeam() + air + make.hull().halfBeam(), 104, along), 0, new Vec3(0, 0, -.1));
        String label = make.name() + " " + air + " off and " + along + " along, " + (flee ? "fleeing" : "stepping out");
        double start = PirateBrain.clearance(pirate.pos, 0, make.hull(), target, 0, PEREGRINE);
        for (int tick = 0; tick < 900; tick++) {
            PirateBrain.Body self = pirate.body(), them = new PirateBrain.Body(target, 0, PEREGRINE, Vec3.ZERO);
            Command c = PirateBrain.steered(flee ? PirateBrain.flee(pirate.pos, target, 104) : PirateBrain.engage(pirate.pos, make.hull(), target, PEREGRINE, 0, 0, .45), self, them);
            pirate.fly(c, 0);
            assertFalse(overlap(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE), label + ": the hulls touched at tick " + tick);
            assertTrue(PirateBrain.clearance(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE) > 1, label + ": open air stays at tick " + tick);
        }
        double end = PirateBrain.clearance(pirate.pos, pirate.yaw, make.hull(), target, 0, PEREGRINE);
        assertTrue(flee ? end > start : end >= Math.min(start, PirateBrain.GRAB_CLEARANCE) - 1e-6, label + ": it ends clear, at " + pirate.pos + " yaw " + pirate.yaw + " clearance " + end);
    }
    @Test void aLeviathanHandedOverCloseInNeverSwingsItsSternIntoTheTarget() {
        // the heading it is handed, turned onto in place from parallel, keeps its stern GRAB_CLEARANCE off: 10 blocks of air is less
        // than the 18 a Leviathan's turn swings its stern quarter in, though more than the lane margin
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        Vec3 at = new Vec3(PEREGRINE.halfBeam() + 10 + LEVIATHAN.halfBeam(), 104, -20);
        PirateBrain.Body self = new Flier(LEVIATHAN_SHIP, at, 0, new Vec3(0, 0, -.1)).body();
        for (Command c : List.of(PirateBrain.engage(at, LEVIATHAN, them.pivot(), PEREGRINE, 0, 0, .4), PirateBrain.flee(at, them.pivot(), 104))) {
            assertTrue(c.heading() > 45 && c.heading() <= 90, "unsteered, it would turn well out: " + c.heading());
            double heading = PirateBrain.steered(c, self, them).heading(), sweep = net.minecraft.util.Mth.wrapDegrees(heading);
            for (int i = 0; i <= 100; i++)
                assertTrue(PirateBrain.clearance(at, sweep * i / 100, LEVIATHAN, them.pivot(), 0, PEREGRINE) >= PirateBrain.GRAB_CLEARANCE - 1e-6,
                        "the turn onto " + heading + " swings its stern in at " + sweep * i / 100 + "°");
        }
        for (Make make : List.of(ALBATROSS, LEVIATHAN_SHIP)) for (double air : new double[] {5, 10, 13}) for (double along : new double[] {-20, 0, 20}) {
            handOver(make, air, along, false); handOver(make, air, along, true);
        }
    }
    /** A Brig-sized parked ship (15 by 31), the size of the one the R5 Albatross ran into. */
    private static final Hull BRIG = new Hull(7.5, 15.5);

    @Test void approachingItsTargetItGoesRoundAParkedShipOnTheWay() {
        // R5 B1: the Albatross came in from the east at .43 b/t for its station by a stopped target, a parked Brig on its line
        for (double offset : new double[] {0, 6, -9}) {
            Vec3 target = new Vec3(0, 100, 0), brig = new Vec3(70, 100, offset);
            Flier pirate = new Flier(ALBATROSS, new Vec3(220, 104, 0), 270, new Vec3(-.43, 0, 0));
            PirateBrain.Body parked = new PirateBrain.Body(brig, 0, BRIG, Vec3.ZERO), them = new PirateBrain.Body(target, 0, PEREGRINE, Vec3.ZERO);
            boolean passed = false;
            for (int tick = 0; tick < 1_200; tick++) {
                Command c = PirateBrain.steered(PirateBrain.approach(pirate.pos, target, .45), pirate.body(), them, List.of(parked));
                pirate.fly(c, 0);
                assertFalse(overlap(pirate.pos, pirate.yaw, ALBATROSS.hull(), brig, 0, BRIG), "it ran into the parked ship at tick " + tick + " (offset " + offset + "), " + pirate.pos);
                assertTrue(PirateBrain.clearance(pirate.pos, pirate.yaw, ALBATROSS.hull(), brig, 0, BRIG) > 1, "open air from the parked ship at tick " + tick + " (offset " + offset + ")");
                passed |= pirate.pos.x < brig.x - 40;
            }
            assertTrue(passed, "it got past the parked ship (offset " + offset + "): " + pirate.pos);
        }
    }
    @Test void aFleeingPirateAndAGrabbingOneCrossWithoutTouching() {
        // R5 B3: a Leviathan fleeing at FLANK and an Albatross swinging in for a pod, on crossing courses; each keeps clear of the other
        for (double lateness : new double[] {0, 30, 60}) {
            Flier leviathan = new Flier(LEVIATHAN_SHIP, new Vec3(0, 104, -90), 180, new Vec3(0, 0, .3));
            Flier albatross = new Flier(ALBATROSS, new Vec3(90 + lateness * .4, 104, 0), 270, new Vec3(-.4, 0, 0));
            Vec3 threat = new Vec3(0, 100, -160), pod = new Vec3(-40, 98, 5), fall = new Vec3(0, -.03, 0);
            PirateBrain.Body victim = new PirateBrain.Body(new Vec3(-40, 100, 40), 0, PEREGRINE, Vec3.ZERO);
            for (int tick = 0; tick < 700; tick++) {
                PirateBrain.Body l = leviathan.body(), a = albatross.body();
                Command flee = PirateBrain.steered(PirateBrain.flee(leviathan.pos, threat, 104), l, null, List.of(a));
                Command grab = PirateBrain.grab(a, ALBATROSS.keel(), pod, fall, ALBATROSS.top(), victim, List.of(l));
                leviathan.fly(flee, 0); albatross.fly(grab, 0); pod = pod.add(fall);
                assertFalse(overlap(leviathan.pos, leviathan.yaw, LEVIATHAN, albatross.pos, albatross.yaw, ALBATROSS.hull()),
                        "the pirates touched at tick " + tick + " (lateness " + lateness + "): " + leviathan.pos + " / " + albatross.pos);
                if (albatross.hooks(pod)) break;
            }
        }
    }
    @Test void aTouchOnAShipOtherThanItsTargetBacksItOutFromThatShip() {
        PirateBrain.Body target = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        // R5: bow against a parked Brig's stern, 67 blocks from its target
        PirateBrain.Body brig = new PirateBrain.Body(new Vec3(70, 100, 0), 0, BRIG, Vec3.ZERO);
        PirateBrain.Body self = new Flier(ALBATROSS, new Vec3(70 + 7.5 + 20.5 - .5, 104, 0), 270, Vec3.ZERO).body();
        assertSame(brig, PirateBrain.nearest(self, List.of(target, brig)));
        Command out = PirateBrain.backOut(self, brig, 0);
        assertNotNull(out, "inside its clearance of the Brig: it backs out");
        assertEquals(Telegraph.ASTERN, out.telegraph(), "the Brig is off its bow"); assertEquals(270, out.heading(), 1e-9);
        assertNull(PirateBrain.backOut(self, target, 0), "its target is far: by its target alone it would not have backed out");
    }
    @Test void theCourseSearchStaysCheapBoxedIn() {
        // the worst case: boxed in by its target and three ships, every course and the brake tried and failed
        Flier f = new Flier(LEVIATHAN_SHIP, new Vec3(0, 104, 0), 0, new Vec3(0, 0, -.3));
        // all four closing on it, so no course and not the brake keeps the air: every heading is flown out twice
        List<PirateBrain.Body> round = List.of(new PirateBrain.Body(new Vec3(0, 100, -70), 0, ARK, new Vec3(0, 0, .3)),
                new PirateBrain.Body(new Vec3(-50, 100, 0), 0, ARK, new Vec3(.3, 0, 0)), new PirateBrain.Body(new Vec3(0, 100, 70), 0, ARK, new Vec3(0, 0, -.3)));
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(50, 100, 0), 0, ARK, new Vec3(-.3, 0, 0));
        assertEquals(0, PirateBrain.clearHeading(f.body(), 90, .5, them, round).speed(), "boxed in: it brakes");
        for (int i = 0; i < 200; i++) PirateBrain.clearHeading(f.body(), 90, .5, them, round);   // warm up
        long start = System.nanoTime();
        int runs = 200;
        for (int i = 0; i < runs; i++) PirateBrain.clearHeading(f.body(), 90 + i, .5, them, round);
        double ms = (System.nanoTime() - start) / 1e6 / runs;
        assertTrue(ms < 20, "a boxed-in search costs " + ms + " ms");
        // the ceiling: 74 courses flown out in full against four ships with no early stop
        PirateBrain.Body[] four = {them, round.get(0), round.get(1), round.get(2)};
        double[] none = {-1e9, -1e9, -1e9, -1e9};
        for (int i = 0; i < 2_000; i++) PirateBrain.flies(f.body(), i, .5, four, none, 4);
        start = System.nanoTime();
        for (int i = 0; i < 7_400; i++) PirateBrain.flies(f.body(), i, .5, four, none, 4);
        double ceiling = (System.nanoTime() - start) / 1e6 / 100;
        assertTrue(ceiling < 20, "the ceiling is " + ceiling + " ms");
    }
    @Test void afterATouchItBacksStraightOutAlongItsLength() {
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        // R4: an Albatross ahead of a stopped target and facing back at it, its bow on the target's bow
        PirateBrain.Body facing = new Flier(ALBATROSS, new Vec3(10.8, 104, -30.5), 180, Vec3.ZERO).body();
        Command out = PirateBrain.backOut(facing, them, 0);
        assertNotNull(out);
        assertEquals(180, out.heading(), 1e-9, "no turn: nothing swings"); assertEquals(Telegraph.ASTERN, out.telegraph(), "the target is off its bow: astern");
        assertTrue(Double.isNaN(out.cruiseSpeed())); assertEquals(107, out.altitude(), 1e-9, "easing up, away from the target below");
        PirateBrain.Body sternOn = new Flier(ALBATROSS, new Vec3(10.8, 104, -30.5), 0, Vec3.ZERO).body();
        assertEquals(Telegraph.HALF, PirateBrain.backOut(sternOn, them, 0).telegraph(), "its stern on the target: ahead");
        assertEquals(Telegraph.ASTERN, PirateBrain.backOut(sternOn, them, -1).telegraph(), "touched again backing that way: the other way");
        assertNull(PirateBrain.backOut(new Flier(ALBATROSS, new Vec3(60, 104, 0), 0, Vec3.ZERO).body(), them, 0), "clear: it steers again");
        // flown out, it only ever gains air (its hull box overlaps the target's to start with: the blocks touch, the boxes cross)
        Flier f = new Flier(ALBATROSS, new Vec3(10.8, 104, -30.5), 180, Vec3.ZERO);
        int ticks = 0;
        double air = PirateBrain.clearance(f.pos, f.yaw, ALBATROSS.hull(), them.pivot(), 0, PEREGRINE);
        for (Command c; (c = PirateBrain.backOut(f.body(), them, 0)) != null && ticks < PirateBrain.BACK_OUT_TICKS; ticks++) {
            f.fly(c, 0);
            double now = PirateBrain.clearance(f.pos, f.yaw, ALBATROSS.hull(), them.pivot(), 0, PEREGRINE);
            assertTrue(now >= air - 1e-9, "backing out lost air at tick " + ticks);
            air = now;
        }
        assertTrue(ticks < PirateBrain.BACK_OUT_TICKS, "clear within the back-out time: " + ticks);
    }
    @Test void aTouchStartsABackOutAndATouchWhileBackingTurnsItRoundOnce() throws Exception {
        PirateBrain brain = new PirateBrain(); Ship ship = new Ship();
        java.lang.reflect.Field ticks = PirateBrain.class.getDeclaredField("backOutTicks"), sign = PirateBrain.class.getDeclaredField("backOutSign");
        ticks.setAccessible(true); sign.setAccessible(true);
        brain.resumed(ship);
        assertEquals(PirateBrain.BACK_OUT_TICKS, ticks.getInt(brain)); assertEquals(0, sign.getInt(brain), "the way is chosen on the first tick");
        sign.setInt(brain, 1); ticks.setInt(brain, 50);
        brain.resumed(ship);
        assertEquals(-1, sign.getInt(brain), "touched while backing ahead: astern now"); assertEquals(PirateBrain.BACK_OUT_TICKS, ticks.getInt(brain));
        brain.resumed(ship);
        assertEquals(0, ticks.getInt(brain), "touched again backing the other way: it gives up backing and steers");
        brain.resumed(ship);
        assertEquals(PirateBrain.BACK_OUT_TICKS, ticks.getInt(brain)); assertEquals(0, sign.getInt(brain), "a later touch starts afresh");
    }
    @Test void aGrabNeverSteersIntoTheTarget() {
        PirateBrain.Body them = new PirateBrain.Body(new Vec3(0, 100, 0), 0, PEREGRINE, Vec3.ZERO);
        // abeam, parallel and 6 blocks of open air off; the pod is on the far side: the straight bearing runs through the target
        PirateBrain.Body self = new PirateBrain.Body(new Vec3(4 + 3.5 + 6, 104, 0), 0, MAGPIE, new Vec3(0, 0, -.2));
        double heading = PirateBrain.grab(self, 3, new Vec3(-8, 99, 0), Vec3.ZERO, .4, them).heading();
        assertNotEquals(270, heading, 1e-9);
        assertEquals(0, net.minecraft.util.Mth.wrapDegrees(heading), 10 + 1e-9, "it runs on alongside rather than swing its bow in");
        assertTrue(PirateBrain.flies(self, heading, .4, them, 0) >= PirateBrain.GRAB_CLEARANCE - PirateBrain.CLOSE_SLACK - 1e-6, "and keeps its air on that course");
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
