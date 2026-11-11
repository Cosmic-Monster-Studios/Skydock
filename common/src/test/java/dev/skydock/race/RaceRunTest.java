package dev.skydock.race;

import dev.skydock.ship.ShipPose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import static dev.skydock.race.RaceRun.Event.*;
import static org.junit.jupiter.api.Assertions.*;

class RaceRunTest {
    static final UUID SHIP = new UUID(1, 1), PILOT = new UUID(2, 2), COURSE = new UUID(3, 3);
    static final GlobalPos G1 = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 0)), G2 = GlobalPos.of(Level.OVERWORLD, new BlockPos(500, 64, 0));

    static List<Courses.Gate> lap3() { return List.of(CoursesTest.start(), CoursesTest.ring(1, 10), CoursesTest.ring(2, 20)); }

    @Test void lapsAndTheFinishAreTimedFromTheStartCrossing() {
        RaceRun run = new RaceRun(SHIP, PILOT, COURSE, Level.OVERWORLD, lap3(), 2, "scout", .48, 99.4, 100);
        assertEquals(99.4, run.lastGateTick, 1e-9, "the timeout counts from the start crossing");
        List<RaceRun.Event> events = new ArrayList<>();
        for (double t : new double[]{120, 140, 160, 180, 200, 219.4}) events.add(run.pass(t));
        assertEquals(List.of(GATE, GATE, LAP, GATE, GATE, FINISH), events); assertEquals(219.4, run.lastGateTick, 1e-9, "and from each gate after it");
        assertEquals(List.of(303, 297), run.lapTimes()); assertEquals(297, run.bestLap().getAsInt()); assertEquals(600, run.total());
        assertArrayEquals(new int[]{103, 203, 303, 403, 503, 600}, run.splits());
    }
    @Test void theRunWalksTheLapGateByGate() {
        RaceRun run = new RaceRun(SHIP, PILOT, COURSE, Level.OVERWORLD, lap3(), 2, "scout", .48, 0, 0);
        assertEquals(List.of(1, 1, 2), List.of(run.next(), run.lapNumber(), run.ringGates()));
        assertEquals(10, run.nextGate().pos().pos().getX());
        run.pass(10); run.pass(20);
        assertEquals(0, run.next(), "after the last ring the start gate closes the lap"); assertTrue(run.lastLap().isEmpty());
        run.pass(30);
        assertEquals(List.of(1, 2), List.of(run.next(), run.lapNumber())); assertEquals(150, run.lastLap().getAsInt());
    }
    @Test void theRunFreezesItsLayout() {
        RaceRun run = new RaceRun(SHIP, PILOT, COURSE, Level.OVERWORLD, lap3(), 2, "scout", .48, 0, 0);
        assertEquals(Courses.fingerprint(lap3(), 2), run.fingerprint);
        assertEquals(Courses.lapLength(lap3()) * 2, run.length, 1e-9);
        assertEquals(Medals.par(run.length, .48), run.par, 1e-9);
        assertFalse(run.eligible, "two ring gates in a straight line earn no medals");
        RaceRun square = new RaceRun(SHIP, PILOT, COURSE, Level.OVERWORLD,
                Courses.assemble(CoursesTest.squareStart(), CoursesTest.squareRings(), 0).lap(), 1, "scout", .5, 0, 0);
        assertTrue(square.eligible);
    }
    @Test void theSplitComparesTheLatestPassageWithTheBestRun() {
        RaceRun run = new RaceRun(SHIP, PILOT, COURSE, Level.OVERWORLD, lap3(), 1, "scout", .48, 99.4, 100);
        run.bestSplits = new int[]{100}; run.pass(120);
        assertEquals(3, run.split().getAsInt()); run.pass(140); assertTrue(run.split().isEmpty());
    }
    @Test void samplesAreRelativeToTheStartGateAndCapped() {
        RaceRun run = new RaceRun(SHIP, PILOT, COURSE, Level.OVERWORLD, lap3(), 1, "scout", .48, 0, 0);
        run.sample(new ShipPose(12.5, 70, -3, 45), new BlockPos(10, 64, 0));
        assertEquals(new GhostTrack.Sample(2.5, 6, -3, 45), run.samples.getFirst());
        for (int i = 0; i < GhostTrack.MAX_SAMPLES + 5; i++) run.sample(new ShipPose(0, 0, 0, 0), BlockPos.ZERO);
        assertEquals(GhostTrack.MAX_SAMPLES, run.samples.size());
    }
    @Test void aDifferentPilotVoidsTheRun() {
        assertEquals("message.skydock.race_void_helm", RaceRun.voidReason(true, false, true, 0, 0), "a teammate taking the helm is not the racer");
        assertEquals("message.skydock.race_void_helm", RaceRun.voidReason(false, false, false, 0, 0));
    }
    @Test void jumpsDimensionsAndTimeoutsVoidTheRun() {
        assertEquals("message.skydock.race_void_helm", RaceRun.voidReason(true, true, false, 0, 0), "a dimension change is the ship no longer flying here");
        assertEquals("message.skydock.race_void_jump", RaceRun.voidReason(true, true, true, 32.01, 0)); assertNull(RaceRun.voidReason(true, true, true, 32, 0));
        assertNull(RaceRun.voidReason(true, true, true, 0, 2400)); assertEquals("message.skydock.race_void_timeout", RaceRun.voidReason(true, true, true, 0, 2401));
    }
    @Test void cruiseHeadingLockGlideOrRouteMakeARunAssisted() {
        assertTrue(RaceRun.assisted(true, Double.NaN, 0)); assertTrue(RaceRun.assisted(false, 90, 0));
        assertTrue(RaceRun.assisted(false, Double.NaN, 1)); assertTrue(RaceRun.assisted(false, Double.NaN, 2));
        assertFalse(RaceRun.assisted(false, Double.NaN, 0));
    }
    @Test void aRunStartsOnlyFromTheGateCheckedInWithinFiveMinutes() {
        assertTrue(RaceRun.checkedIn(G1, 1000, G1, 7000)); assertFalse(RaceRun.checkedIn(G1, 1000, G1, 7001));
        assertFalse(RaceRun.checkedIn(G2, 1000, G1, 1001)); assertFalse(RaceRun.checkedIn(null, 0, G1, 1));
    }
    @Test void theHelmIsItsCellCentreAtThePose() {
        assertEquals(new Vec3(10.5, 64.5, 10.5), RaceRun.helm(new ShipPose(10, 64, 10, 90), Vec3.ZERO, new BlockPos(0, 0, -1)));
    }
    @Test void ghostSamplesEveryHalfSecond() {
        assertTrue(RaceRun.sampleDue(100, 100)); assertFalse(RaceRun.sampleDue(100, 105)); assertTrue(RaceRun.sampleDue(100, 110));
    }
}
