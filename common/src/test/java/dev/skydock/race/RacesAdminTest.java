package dev.skydock.race;

import dev.skydock.race.RaceSavedData.Course;
import dev.skydock.race.RaceSavedData.Row;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RacesAdminTest {
    static final UUID A = CoursesTest.A, PILOT = new UUID(7, 7);

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static GlobalPos at(int x, int z) { return GlobalPos.of(Level.OVERWORLD, new BlockPos(x, 64, z)); }
    static Row row(String name, int time) { return new Row(UUID.nameUUIDFromBytes(name.getBytes()), name, "Swift", time, Math.max(1, time / 2), 3); }
    static GateBlockEntity gate(GlobalPos pos, Courses.Role role) {
        GateBlockEntity g = new GateBlockEntity(BlockEntityType.SIGN, pos.pos(), Blocks.OAK_WALL_SIGN.defaultBlockState(), role);
        g.owner = A;
        return g;
    }
    static GateBlockEntity ring(GlobalPos pos) { return gate(pos, Courses.Role.RING); }
    static GateBlockEntity startGate(GlobalPos pos) { return gate(pos, Courses.Role.START); }

    @Test void settingsReachTheGateAndTheRegistry() {
        RaceSavedData data = new RaceSavedData(); GateBlockEntity ring = ring(at(10, 0)); data.addGate(ring.gate(Level.OVERWORLD));
        assertTrue(Races.applyConfig(data, ring, Level.OVERWORLD, 40, 3, 20, 9));
        assertEquals(List.of(32, 3, 16, 1), List.of(ring.number, ring.channel, ring.radius, ring.laps), "a ring gate has no laps");
        assertEquals(List.of(32, 3, 16), List.of(data.gates.get(at(10, 0)).number(), data.gates.get(at(10, 0)).channel(), data.gates.get(at(10, 0)).radius()));
        assertFalse(Races.applyConfig(data, ring, Level.OVERWORLD, 32, 3, 16, 1));
    }

    @Test void aStartGatesLapsAndNameReachItsCourse() {
        RaceSavedData data = new RaceSavedData(); GateBlockEntity start = startGate(at(0, 0)); data.addGate(start.gate(Level.OVERWORLD));
        Course c = data.openCourse(at(0, 0), A, "").course();
        Races.applyConfig(data, start, Level.OVERWORLD, 1, 5, 6, 3); Races.applyName(data, start, Level.OVERWORLD, "Red Loop");
        assertEquals(List.of(3, 5), List.of(c.laps, c.channel)); assertEquals("Red Loop", c.name); assertEquals("Red Loop", start.courseName);
    }

    @Test void resettingABoardKeepsMedals() {
        RaceSavedData data = new RaceSavedData(); Course c = data.openCourse(at(0, 0), A, "").course();
        c.adopt(42, 6); c.submit("scout", row("ann", 600)); data.setMedal(PILOT, c.id, "gold");
        RaceGhosts ghosts = new RaceGhosts(); ghosts.offer(new RaceGhosts.Ghost(PILOT, "scout", 600, new int[]{1, 2}, new int[]{3}));
        data.setDirty(false);
        assertTrue(Races.reset(data, ghosts, c.id));
        assertTrue(c.boards.values().stream().allMatch(List::isEmpty)); assertEquals(List.of(0L, 0), List.of(c.fingerprint, c.gates));
        assertTrue(ghosts.ghosts().isEmpty()); assertEquals(Optional.of("gold"), data.medal(PILOT, c.id));
        assertTrue(data.isDirty(), "a reset reaches the file");
        assertDoesNotThrow(() -> Races.reset(data, null, c.id), "a course with no ghost file");
    }

    @Test void anOperatorRenameIsCleanedNotFiltered() {
        RaceSavedData data = new RaceSavedData(); data.openCourse(at(0, 0), A, "");
        assertTrue(Races.rename(data, at(0, 0), "§cNight Run")); assertEquals("Night Run", data.courseAt(at(0, 0)).orElseThrow().name);
        assertFalse(Races.rename(data, at(9, 9), "Nowhere"));
    }
    @Test void theGateScreensSaveIsTakenOnceASecond() {
        java.util.Map<UUID, Long> last = new java.util.HashMap<>(); UUID other = new UUID(3, 3);
        assertTrue(Races.paced(last, A, 100)); assertFalse(Races.paced(last, A, 101)); assertFalse(Races.paced(last, A, 119), "a name cannot be resent every tick");
        assertTrue(Races.paced(last, other, 105), "each player is paced on their own");
        assertTrue(Races.paced(last, A, 120)); assertTrue(last.containsKey(other), "still held back at 120");
        assertFalse(Races.paced(last, A, 125)); assertFalse(last.containsKey(other), "pruned once it holds nobody back");
        assertTrue(Races.paced(last, A, 50), "a game time that went backwards takes the Save");
        last.clear(); assertTrue(Races.paced(last, A, 51), "a cleared map holds nobody back");
    }
}
