package dev.skydock.race;

import dev.skydock.race.Courses.Gate;
import dev.skydock.race.Courses.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import static dev.skydock.race.Courses.Role.RING;
import static dev.skydock.race.Courses.Role.START;
import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class CoursesTest {
    static final UUID A = new UUID(0, 1), B = new UUID(0, 2);

    static Gate gate(Role role, UUID owner, String team, int channel, int number, int x, int z, Direction facing) {
        return new Gate(GlobalPos.of(Level.OVERWORLD, new BlockPos(x, 64, z)), owner, team, role, channel, number, 6, facing);
    }
    static Gate start() { return gate(START, A, "", 0, 1, 0, 0, EAST); }
    static Gate ring(int n, int x) { return gate(RING, A, "", 0, n, x, 0, EAST); }
    static Gate withRadius(Gate g, int r) { return new Gate(g.pos(), g.owner(), g.team(), g.role(), g.channel(), g.number(), r, g.facing()); }
    static Gate withChannel(Gate g, int c) { return new Gate(g.pos(), g.owner(), g.team(), g.role(), c, g.number(), g.radius(), g.facing()); }
    static Gate squareStart() { return start(); }
    static List<Gate> squareRings() {
        return List.of(gate(RING, A, "", 0, 1, 125, 0, EAST), gate(RING, A, "", 0, 2, 250, 0, SOUTH), gate(RING, A, "", 0, 3, 250, 125, SOUTH),
                gate(RING, A, "", 0, 4, 250, 250, WEST), gate(RING, A, "", 0, 5, 125, 250, WEST), gate(RING, A, "", 0, 6, 0, 250, NORTH));
    }

    @Test void aCourseIsItsChannelsRingGatesInNumberOrder() {
        Gate start = gate(START, A, "", 0, 1, 0, 0, EAST);
        List<Gate> gates = List.of(gate(RING, A, "", 0, 3, 30, 0, EAST), gate(RING, A, "", 0, 1, 10, 0, EAST), gate(RING, A, "", 0, 2, 20, 0, EAST),
                gate(RING, A, "", 1, 4, 40, 0, EAST), gate(RING, B, "", 0, 4, 40, 0, EAST), gate(RING, A, "", 0, 4, 2100, 0, EAST));
        Courses.Assembly a = Courses.assemble(start, gates, 0);
        assertTrue(a.raceable());
        assertEquals(List.of(1, 1, 2, 3), a.lap().stream().map(Gate::number).toList(), "other channels, other owners and gates beyond 2,048 blocks stay out");
    }
    @Test void teammatesGatesJoinTheCourse() {
        Gate start = gate(START, A, "blue", 0, 1, 0, 0, EAST);
        assertEquals(2, Courses.assemble(start, List.of(gate(RING, B, "blue", 0, 1, 10, 0, EAST)), 0).lap().size());
        assertFalse(Courses.assemble(gate(START, A, "", 0, 1, 0, 0, EAST), List.of(gate(RING, B, "", 0, 1, 10, 0, EAST)), 0).raceable(), "an empty team is nobody's team");
    }
    @Test void twoGatesWithOneNumberNameTheClash() {
        var a = Courses.assemble(start(), List.of(ring(1, 10), ring(2, 20), ring(2, 30)), 0);
        assertEquals("gui.skydock.race_status_clash", a.problem()); assertEquals(2, a.problemArg());
    }
    @Test void aGapNamesTheMissingGate() {
        var a = Courses.assemble(start(), List.of(ring(1, 10), ring(2, 20), ring(4, 40)), 0);
        assertEquals("gui.skydock.race_status_missing", a.problem()); assertEquals(3, a.problemArg());
    }
    @Test void aMissingLastGateBlocksTheCourseWhileItsBoardStands() {
        List<Gate> five = List.of(ring(1, 10), ring(2, 20), ring(3, 30), ring(4, 40), ring(5, 50));
        var held = Courses.assemble(start(), five, 6);
        assertEquals("gui.skydock.race_status_missing", held.problem()); assertEquals(6, held.problemArg());
        assertTrue(Courses.assemble(start(), five, 0).raceable(), "after a board reset the five gates race");
    }
    @Test void noRingGatesIsNotACourse() { assertEquals("gui.skydock.race_status_no_gates", Courses.assemble(start(), List.of(), 0).problem()); }
    @Test void theFingerprintFollowsPositionsRadiiOrderAndLaps() {
        List<Gate> lap = Courses.assemble(start(), List.of(ring(1, 10), ring(2, 20)), 0).lap();
        long base = Courses.fingerprint(lap, 2);
        assertEquals(base, Courses.fingerprint(Courses.assemble(start(), List.of(ring(2, 20), ring(1, 10)), 0).lap(), 2));
        assertNotEquals(base, Courses.fingerprint(lap, 3));
        assertNotEquals(base, Courses.fingerprint(Courses.assemble(start(), List.of(ring(1, 11), ring(2, 20)), 0).lap(), 2));
        assertNotEquals(base, Courses.fingerprint(List.of(lap.get(0), lap.get(1), withRadius(lap.get(2), 9)), 2));
        assertEquals(base, Courses.fingerprint(List.of(lap.get(0), lap.get(1), withChannel(lap.get(2), 5)), 2), "channel is not part of it");
        assertEquals(0xeda75a509fed0391L, base, "the same value in every JVM, so a saved board survives a restart");
        List<Gate> nether = lap.stream().map(g -> new Gate(GlobalPos.of(Level.NETHER, g.pos().pos()), g.owner(), g.team(), g.role(), g.channel(), g.number(), g.radius(), g.facing())).toList();
        assertNotEquals(base, Courses.fingerprint(nether, 2));
    }
    @Test void squareCircuitMeasuresAThousandBlocksAndAFullTurn() {
        List<Gate> lap = Courses.assemble(squareStart(), squareRings(), 0).lap();
        assertEquals(1000, Courses.lapLength(lap), 1e-9); assertEquals(360, Courses.headingChange(lap), 1e-9);
    }
    @Test void aStraightLineOfGatesTurnsNothing() {
        assertEquals(0, Courses.headingChange(Courses.assemble(start(), List.of(ring(1, 10), ring(2, 20), ring(3, 30)), 0).lap()), 1e-9);
    }
    @Test void newRingGatesTakeTheLowestFreeNumber() {
        assertEquals(3, Courses.nextNumber(List.of(1, 2, 4))); assertEquals(1, Courses.nextNumber(List.of()));
        assertEquals(1, Courses.nextNumber(IntStream.rangeClosed(1, 32).boxed().toList()));
    }
    @Test void courseNamesAreCleanedAndCutTo24() {
        assertEquals("Red Loop", Courses.cleanName("  §cRed Loop\u0007 "));
        assertEquals(24, Courses.cleanName("x".repeat(40)).length());
    }
    @Test void settingsClampIntoRange() {
        assertEquals(1, Courses.clampNumber(0)); assertEquals(32, Courses.clampNumber(40)); assertEquals(0, Courses.clampChannel(-1)); assertEquals(15, Courses.clampChannel(16));
        assertEquals(3, Courses.clampRadius(2)); assertEquals(16, Courses.clampRadius(17)); assertEquals(1, Courses.clampLaps(0)); assertEquals(5, Courses.clampLaps(6));
    }
}
