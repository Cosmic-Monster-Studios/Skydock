package dev.skydock.race;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RaceMedalsTest {
    static final UUID PILOT = new UUID(7, 7), SHIP = new UUID(1, 1);

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** Passes every gate of a run started at tick 0, the finish at {@code totalTicks}. */
    static RaceRun drive(RaceRun run, int totalTicks, boolean clean) {
        run.clean = clean;
        int passages = run.laps * run.lap.size();
        RaceRun.Event last = null;
        for (int i = 1; i <= passages; i++) last = run.pass(i == passages ? totalTicks : (double) totalTicks * i / passages);
        assertEquals(RaceRun.Event.FINISH, last);
        return run;
    }
    /** The square course (1,000 blocks, 6 rings, 360 degrees) on a fresh course id. */
    static RaceRun squareRun(int laps, double topSpeed, int totalTicks, boolean clean) { return squareRun(UUID.randomUUID(), laps, topSpeed, totalTicks, clean); }
    static RaceRun squareRun(UUID course, int laps, double topSpeed, int totalTicks, boolean clean) {
        List<Courses.Gate> lap = Courses.assemble(CoursesTest.squareStart(), CoursesTest.squareRings(), 0).lap();
        return drive(new RaceRun(SHIP, PILOT, course, Level.OVERWORLD, lap, laps, "scout", topSpeed, 0, 0), totalTicks, clean);
    }
    /** A clean finished run on a straight course of {@code rings} same-facing rings. */
    static RaceRun lapRun(int rings) {
        List<Courses.Gate> lap = new ArrayList<>(List.of(CoursesTest.start()));
        for (int i = 1; i <= rings; i++) lap.add(CoursesTest.ring(i, 400 * i));
        return drive(new RaceRun(SHIP, PILOT, UUID.randomUUID(), Level.OVERWORLD, lap, 1, "scout", .5, 0, 0), 200, true);
    }

    @Test void aCleanFastRunOnAMedalCourseWinsGold() {
        RaceSavedData data = new RaceSavedData(); RaceRun run = squareRun(1, .5, 2000, true);   // 100 s < 72% of par
        Races.Award a = Races.award(data, run, PILOT, 130_000);
        assertEquals("gold", a.medal()); assertTrue(a.firstGold()); assertEquals(Optional.of("gold"), data.medal(PILOT, run.course)); assertEquals(5, data.crateDay(PILOT));
    }
    @Test void aSecondGoldIsNotAFirstGold() {
        RaceSavedData data = new RaceSavedData(); data.setMedal(PILOT, UUID.randomUUID(), "gold");
        assertFalse(Races.award(data, squareRun(1, .5, 2000, true), PILOT, 130_000).firstGold());
    }
    @Test void shortCoursesAndAssistedRunsWinNothing() {
        assertNull(Races.award(new RaceSavedData(), lapRun(3), PILOT, 0).medal(), "three ring gates are not a medal course");
        assertNull(Races.award(new RaceSavedData(), squareRun(1, .5, 2000, false), PILOT, 0).medal());
    }
    @Test void aCrateMedalOnASecondCourseTheSameDayWaits() {
        RaceSavedData data = new RaceSavedData();
        assertEquals("silver", Races.award(data, squareRun(1, .5, 2600, true), PILOT, 130_000).medal());   // 130 s: under 85%, not 72%
        RaceRun second = squareRun(1, .5, 2000, true);
        Races.Award later = Races.award(data, second, PILOT, 140_000);                                     // another course, same game day
        assertEquals("bronze", later.medal(), "a gold time on a paid day still wins bronze"); assertTrue(later.waitsForTomorrow());
        assertEquals(5, data.crateDay(PILOT), "bronze pays no crate");
        Races.Award again = Races.award(data, squareRun(second.course, 1, .5, 2000, true), PILOT, 141_000);
        assertNull(again.medal(), "the bronze is held"); assertTrue(again.waitsForTomorrow());
        assertEquals("gold", Races.award(data, squareRun(second.course, 1, .5, 2000, true), PILOT, 144_000).medal(), "the gold outranks it on a later day");
    }
    @Test void aShipWithNoEngineSpeedWinsNothing() {
        RaceSavedData data = new RaceSavedData(); RaceRun run = squareRun(1, 0, 2000, true);
        assertEquals(new Races.Award(null, false, false), Races.award(data, run, PILOT, 130_000), "an infinite par is no medal");
        assertTrue(data.medal(PILOT, run.course).isEmpty());
    }
}
