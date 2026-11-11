package dev.skydock.race;

import dev.skydock.race.RaceSavedData.Course;
import dev.skydock.race.RaceSavedData.Row;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RaceFinishTest {
    static final UUID A = CoursesTest.A, PILOT = new UUID(7, 7), OTHER = new UUID(8, 8), SHIP = new UUID(1, 1);
    static final GlobalPos START = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 0));

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static Row row(String name, int time) { return new Row(UUID.nameUUIDFromBytes(name.getBytes()), name, "Swift", time, Math.max(1, time / 2), 3); }

    /** The two-lap three-gate run of {@code RaceRunTest}, finished at 600 with a best lap of 297. */
    static RaceRun finishedRun(UUID course, boolean clean) {
        RaceRun run = new RaceRun(SHIP, PILOT, course, Level.OVERWORLD, RaceRunTest.lap3(), 2, "scout", .48, 99.4, 100);
        run.clean = clean;
        run.sample(new dev.skydock.ship.ShipPose(0.5, 65, 0.5, 90), START.pos());
        RaceRun.Event last = null;
        for (double t : new double[]{120, 140, 160, 180, 200, 219.4}) last = run.pass(t);
        assertEquals(RaceRun.Event.FINISH, last);
        return run;
    }

    @Test void aCleanFinishPostsARowAndKeepsTheGhost() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); RaceGhosts ghosts = new RaceGhosts();
        RaceRun run = finishedRun(c.id, true); data.setDirty(false);
        Races.Settled s = Races.settle(data, ghosts, run, run.fingerprint, 300, PILOT, "Ann", "Swift", 12);
        assertTrue(s.newBest()); assertTrue(s.ghostKept()); assertFalse(s.boardCleared()); assertTrue(data.isDirty(), "the new row reaches the file");
        Row top = c.boards.get("scout").getFirst();
        assertEquals(List.of(600, 297, 12L), List.of(top.time(), top.bestLap(), top.day())); assertEquals("Swift", top.ship());
        assertArrayEquals(run.splits(), ghosts.best(PILOT, "scout").orElseThrow().splits());
        assertEquals(run.fingerprint, c.fingerprint); assertEquals(2, c.gates);
    }
    @Test void anAssistedFinishCountsForNothing() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); RaceGhosts ghosts = new RaceGhosts();
        Races.Settled s = Races.settle(data, ghosts, finishedRun(c.id, false), live(), 300, PILOT, "Ann", "Swift", 12);
        assertFalse(s.newBest()); assertFalse(s.ghostKept()); assertTrue(c.boards.values().stream().allMatch(List::isEmpty)); assertTrue(ghosts.ghosts().isEmpty());
    }
    @Test void aFinishOnANewLayoutClearsTheOldBoardAndGhosts() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); c.adopt(42, 2); c.submit("brig", row("bo", 100));
        RaceGhosts ghosts = new RaceGhosts(); ghosts.offer(new RaceGhosts.Ghost(OTHER, "brig", 100, new int[0], new int[0]));
        Races.Settled s = Races.settle(data, ghosts, finishedRun(c.id, true), live(), 300, PILOT, "Ann", "", 12);
        assertTrue(s.boardCleared()); assertTrue(c.boards.getOrDefault("brig", List.of()).isEmpty());
        assertEquals(List.of(PILOT), ghosts.ghosts().stream().map(RaceGhosts.Ghost::player).toList());
    }
    @Test void aFinishOnADroppedCourseRecordsNothing() {
        RaceSavedData data = new RaceSavedData(); RaceGhosts ghosts = new RaceGhosts();
        assertEquals(new Races.Settled(false, false, false, false), Races.settle(data, ghosts, finishedRun(UUID.randomUUID(), true), live(), 300, PILOT, "Ann", "Swift", 12));
        assertTrue(ghosts.ghosts().isEmpty());
    }
    /** The fingerprint of {@link #finishedRun}'s layout, as the live gates would assemble it. */
    static long live() { return Courses.fingerprint(RaceRunTest.lap3(), 2); }

    @Test void aFinishOnALayoutChangedSinceItsStartRecordsNothing() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); c.adopt(42, 2); c.submit("brig", row("bo", 100));
        RaceGhosts ghosts = new RaceGhosts(); ghosts.offer(new RaceGhosts.Ghost(OTHER, "brig", 100, new int[0], new int[0]));
        RaceRun run = finishedRun(c.id, true);
        Races.Settled s = Races.settle(data, ghosts, run, 42, 300, PILOT, "Ann", "Swift", 12);
        assertEquals(new Races.Settled(false, false, false, true), s, "the live gates no longer make the run's layout");
        assertEquals(42, c.fingerprint); assertEquals(List.of(100), c.boards.get("brig").stream().map(Row::time).toList());
        assertEquals(List.of(OTHER), ghosts.ghosts().stream().map(RaceGhosts.Ghost::player).toList());
    }
    @Test void aStaleFinishDoesNotWipeANewerLayoutsBoard() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); RaceGhosts ghosts = new RaceGhosts();
        RaceRun old = finishedRun(c.id, true); // started at game time 100 on its layout
        // A newer layout was adopted at 200, after the old run started; the owner then put the old layout back.
        c.adopt(42, 2); c.adoptedAt = 200; c.submit("brig", row("bo", 100));
        Races.Settled s = Races.settle(data, ghosts, old, old.fingerprint, 300, PILOT, "Ann", "Swift", 12);
        assertTrue(s.stale()); assertFalse(s.boardCleared()); assertEquals(42, c.fingerprint); assertEquals(1, c.boards.get("brig").size());
        assertTrue(ghosts.ghosts().isEmpty());
    }
    @Test void aLayoutAdoptedBeforeTheRunStartedIsReplaced() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); RaceGhosts ghosts = new RaceGhosts();
        c.adopt(42, 2); c.adoptedAt = 100; c.submit("brig", row("bo", 100));
        RaceRun run = finishedRun(c.id, true);
        Races.Settled s = Races.settle(data, ghosts, run, run.fingerprint, 300, PILOT, "Ann", "Swift", 12);
        assertFalse(s.stale()); assertTrue(s.boardCleared()); assertEquals(run.fingerprint, c.fingerprint); assertEquals(300, c.adoptedAt);
    }
    @Test void theGhostAndSplitsGoOnlyWithTheirOwnLayout() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(START, A, "").course(); RaceGhosts ghosts = new RaceGhosts();
        ghosts.offer(new RaceGhosts.Ghost(PILOT, "scout", 600, new int[0], new int[]{20, 40}));
        RaceRun run = new RaceRun(SHIP, PILOT, c.id, Level.OVERWORLD, RaceRunTest.lap3(), 2, "scout", .48, 99.4, 100);
        c.adopt(42, 2);
        assertTrue(Races.ghostFor(c, ghosts, run).isEmpty(), "a ghost from another layout is not sent");
        c.adopt(run.fingerprint, 2);
        assertArrayEquals(new int[]{20, 40}, Races.ghostFor(c, ghosts, run).orElseThrow().splits());
        assertTrue(Races.ghostFor(c, null, run).isEmpty());
    }
    @Test void onlyAnActivePilotedShipCanStartARun() {
        dev.skydock.ship.Ship ship = new dev.skydock.ship.Ship();
        ship.tier = dev.skydock.data.DockTier.SCOUT; ship.pilot = PILOT; ship.pilotHelm = BlockPos.ZERO;
        ship.pose = ship.previousPose = new dev.skydock.ship.ShipPose(0, 64, 0, 0);
        assertTrue(Races.mayRace(ship));
        ship.phase = "docking";
        assertFalse(Races.mayRace(ship), "a ship that is not active opens no run");
        ship.phase = "active"; ship.pilot = null;
        assertFalse(Races.mayRace(ship));
    }
    @Test void aFinishCrossingDoesNotStartTheNextRun() {
        Races.CheckIn in = new Races.CheckIn(START, 1000);
        assertFalse(Races.mayStart(false, true, in, START, 1200), "the finish segment is not a new start");
        assertTrue(Races.mayStart(false, false, in, START, 1200), "a fresh crossing on a later tick is");
        assertFalse(Races.mayStart(true, false, in, START, 1200)); assertFalse(Races.mayStart(false, false, null, START, 1200));
    }
    @Test void staleCheckInsAgeOutAndAStoppedServerForgetsThem() {
        Races.CHECK_INS.clear();
        Races.CHECK_INS.put(PILOT, new Races.CheckIn(START, 1000)); Races.CHECK_INS.put(OTHER, new Races.CheckIn(START, 6000));
        Races.expire(7001);
        assertEquals(List.of(OTHER), List.copyOf(Races.CHECK_INS.keySet()), "a check-in older than five minutes is dropped");
        Races.stopped(null);
        assertTrue(Races.CHECK_INS.isEmpty());
    }
}
