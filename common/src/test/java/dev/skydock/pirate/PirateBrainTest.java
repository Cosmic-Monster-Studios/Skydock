package dev.skydock.pirate;

import dev.skydock.pirate.PirateBrain.Command;
import dev.skydock.pirate.PirateBrain.Facts;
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
    private static Facts facts(double d) { return new Facts(true, d, false, false, 5_000, false, 0, false, false); }
    private static Facts F(double d, boolean moored, boolean landed, double berth, boolean harbour, double lost, boolean pod, boolean hooked) {
        return new Facts(true, d, moored, landed, berth, harbour, lost, pod, hooked);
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
        Facts gone = new Facts(false, Double.POSITIVE_INFINITY, false, false, Double.POSITIVE_INFINITY, false, 0, false, false);
        for (State s : List.of(APPROACH, ENGAGE, GRAB)) assertEquals(FLEE, next(s, gone));
        int ticks = 0; for (int second = 0; second < 30; second++) ticks = PirateBrain.count(PirateBrain.lostContact(gone), ticks);
        assertTrue(PirateBrain.ends(ticks, 0, 0), "30 s without a target ends the encounter");
    }
    @Test void anEncounterEndsAfterThirtySecondsOutOfContactOrAlone() {
        assertEquals(600, PirateBrain.count(true, 580)); assertEquals(0, PirateBrain.count(false, 580));
        assertFalse(PirateBrain.ends(580, 580, 580)); assertTrue(PirateBrain.ends(600, 0, 0)); assertTrue(PirateBrain.ends(0, 600, 0)); assertTrue(PirateBrain.ends(0, 0, 600));
        assertFalse(PirateBrain.lostContact(facts(288))); assertTrue(PirateBrain.lostContact(facts(289)));
        assertFalse(PirateBrain.abandoned(false, 288)); assertTrue(PirateBrain.abandoned(false, 289)); assertFalse(PirateBrain.abandoned(true, 1_000));
    }
    @Test void itNeverRunsFasterThanNinetyPercentOfItsTargetsTopSpeed() {
        assertEquals(.378, PirateBrain.speedCap(.42), 1e-9); assertEquals(.5616, PirateBrain.speedCap(.624), 1e-9);
        Command c = PirateBrain.approach(new Vec3(0, 100, 200), new Vec3(0, 100, 0), .378);
        assertEquals(0, c.heading(), 1e-9, "due north to its target"); assertEquals(104, c.altitude(), 1e-9); assertEquals(.378, c.cruiseSpeed(), 1e-9);
        assertEquals(.378, PirateBrain.engage(new Vec3(32, 104, 0), new Vec3(0, 100, 0), 0, .5, .378).cruiseSpeed(), 1e-9, "matching a faster target stays capped");
    }
    @Test void onStationItHoldsAParallelCourseBesideAndAbove() {
        Vec3 target = new Vec3(0, 100, 0);
        Command at = PirateBrain.engage(new Vec3(32, 104, 0), target, 0, .3, 1);
        assertEquals(0, at.heading(), 1e-9); assertEquals(104, at.altitude(), 1e-9); assertEquals(.3, at.cruiseSpeed(), 1e-9);
        assertEquals(.5, PirateBrain.engage(new Vec3(32, 104, 20), target, 0, .3, 1).cruiseSpeed(), 1e-9, "20 blocks behind its station");
        assertEquals(15, PirateBrain.engage(new Vec3(22, 104, 0), target, 0, .3, 1).heading(), 1e-9, "10 blocks inside its station, starboard side");
        assertEquals(345, PirateBrain.engage(new Vec3(-22, 104, 0), target, 0, .3, 1).heading(), 1e-9, "the same on the port side");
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
    @Test void itIsCrippledAtFortyPercentLostOrWithoutLiftOrEngines() {
        assertFalse(PirateBrain.crippled(1000, 601, 40_000, 26_000, 2)); assertTrue(PirateBrain.crippled(1000, 600, 40_000, 26_000, 2));
        assertTrue(PirateBrain.crippled(1000, 900, 25_000, 26_000, 2)); assertTrue(PirateBrain.crippled(1000, 900, 40_000, 26_000, 0));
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
    @Test void aPirateCannonKeepsAPlayersReloadAndRange() {
        assertFalse(PirateBrain.reloaded(1_000, 960 + 1, 60), "a 60 tick interval waits its 60 ticks");
        assertTrue(PirateBrain.reloaded(1_000, 940, 60));
        assertEquals(dev.skydock.gun.CannonAim.RELOAD, PirateBrain.gap(10), "never faster than a player's reload");
        assertTrue(PirateBrain.inRange(128)); assertFalse(PirateBrain.inRange(128.5), "a shot flies 128 blocks and no further");
    }
}
