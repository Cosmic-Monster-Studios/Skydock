package dev.skydock.race;

import dev.skydock.fuzz.Fuzz;
import dev.skydock.fuzz.NbtFuzz;
import dev.skydock.race.RaceGhosts.Ghost;
import dev.skydock.race.RaceSavedData.Course;
import dev.skydock.race.RaceSavedData.Row;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RaceSavedDataTest {
    static final UUID A = CoursesTest.A, B = CoursesTest.B, PILOT = new UUID(7, 7);
    static final GlobalPos START = at(0, 0);
    static final String[] TIERS = {"scout", "cruiser", "galleon"};

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static GlobalPos at(int x, int z) { return GlobalPos.of(Level.OVERWORLD, new BlockPos(x, 64, z)); }
    static Row row(String name, int time) { return new Row(UUID.nameUUIDFromBytes(name.getBytes()), name, "Swift", time, Math.max(1, time / 2), 3); }
    static Courses.Gate startGate(GlobalPos pos) { return new Courses.Gate(pos, A, "", Courses.Role.START, 0, 1, 6, Direction.EAST); }
    static RaceSavedData squareData() {
        RaceSavedData data = new RaceSavedData();
        data.addGate(CoursesTest.squareStart());
        CoursesTest.squareRings().forEach(data::addGate);
        return data;
    }

    @Test void oneRowPerPlayerPerTierKeepsTheirBest() {
        List<Row> board = RaceSavedData.submit(List.of(), row("ann", 600));
        board = RaceSavedData.submit(board, row("bo", 500)); board = RaceSavedData.submit(board, row("ann", 700));
        assertEquals(List.of(500, 600), board.stream().map(Row::time).toList(), "a slower run never replaces a best");
        board = RaceSavedData.submit(board, row("ann", 450));
        assertEquals(List.of("ann", "bo"), board.stream().map(Row::playerName).toList());
    }
    @Test void theBoardKeepsTheTopTen() {
        List<Row> board = List.of(); for (int i = 0; i < 12; i++) board = RaceSavedData.submit(board, row("p" + i, 1000 - i));
        assertEquals(10, board.size()); assertEquals(989, board.getFirst().time()); assertEquals(998, board.getLast().time());
    }
    @Test void anEqualTimeRanksAfterTheEarlierEntry() {
        List<Row> board = RaceSavedData.submit(RaceSavedData.submit(List.of(), row("ann", 500)), row("bo", 500));
        assertEquals(List.of("ann", "bo"), board.stream().map(Row::playerName).toList());
    }
    @Test void aMovedGateClearsTheBoardAtTheNextFinish() {
        Course c = new RaceSavedData().openCourse(START, A, "").course();
        assertFalse(c.adopt(42, 6)); c.submit("scout", row("ann", 600));
        assertFalse(c.adopt(42, 6)); assertEquals(1, c.boards.get("scout").size());
        assertTrue(c.adopt(43, 6)); assertTrue(c.boards.values().stream().allMatch(List::isEmpty)); assertEquals(43, c.fingerprint);
    }
    @Test void aBrokenAndReplacedGateKeepsTheBoard() {
        RaceSavedData data = squareData(); Course c = data.openCourse(START, A, "").course();
        var lap = Courses.assemble(data.gates.get(START), data.gates.values(), 0).lap(); c.adopt(Courses.fingerprint(lap, 1), 6); c.submit("scout", row("ann", 600));
        Courses.Gate last = lap.getLast(); data.removeGate(last.pos());
        assertFalse(Courses.assemble(data.gates.get(START), data.gates.values(), c.gates).raceable(), "gate 6 is missing");
        data.addGate(last);
        var back = Courses.assemble(data.gates.get(START), data.gates.values(), c.gates);
        assertFalse(c.adopt(Courses.fingerprint(back.lap(), 1), 6)); assertEquals(1, c.boards.get("scout").size());
    }
    @Test void theRecordIsTheFastestRowOfAnyTierAndAResetClearsIt() {
        Course c = new RaceSavedData().openCourse(START, A, "").course();
        assertTrue(c.record().isEmpty());
        assertTrue(c.submit("scout", row("ann", 600))); assertTrue(c.submit("cruiser", row("bo", 550))); assertFalse(c.submit("scout", row("ann", 650)));
        assertEquals("bo", c.record().orElseThrow().playerName());
        c.adopt(9, 7); c.reset();
        assertTrue(c.record().isEmpty()); assertEquals(0, c.fingerprint); assertEquals(0, c.gates);
    }
    @Test void eachOwnerHasSixteenCourses() {
        RaceSavedData data = new RaceSavedData();
        for (int i = 0; i < 16; i++) { GlobalPos p = at(i * 100, 0); data.addGate(startGate(p)); assertNotNull(data.openCourse(p, A, "").course()); }
        assertNull(data.openCourse(at(5000, 0), A, "").course(), "every start gate is still standing");
        UUID oldest = data.courseAt(at(0, 0)).orElseThrow().id; data.removeGate(at(0, 0)); data.setMedal(PILOT, oldest, "gold");
        var opened = data.openCourse(at(5000, 0), A, "");
        assertNotNull(opened.course()); assertEquals(List.of(oldest), opened.dropped());
        assertTrue(data.medal(PILOT, oldest).isEmpty(), "a dropped course takes its medals"); assertTrue(data.hasGold(PILOT), "but a first gold stays won");
    }
    @Test void aStartGatePutBackByItsOwnerFindsItsCourse() {
        RaceSavedData data = new RaceSavedData(); UUID first = data.openCourse(START, A, "").course().id;
        assertEquals(first, data.openCourse(START, A, "").course().id);
        var taken = data.openCourse(START, B, "");
        assertNotEquals(first, taken.course().id); assertTrue(taken.dropped().isEmpty(), "another owner's gate there drops nothing");
        assertTrue(data.courses.containsKey(first));
    }
    static Courses.Gate startGate(GlobalPos pos, UUID owner) { return new Courses.Gate(pos, owner, "", Courses.Role.START, 0, 1, 6, Direction.EAST); }
    @Test void aStrangerPuttingBackAnOwnersStartGateLeavesTheirCourseWhole() {
        RaceSavedData data = new RaceSavedData(); data.addGate(startGate(START, A));
        Course a = data.openCourse(START, A, "").course(); a.name = "Loop"; a.adopt(42, 6); a.submit("scout", row("ann", 600)); data.setMedal(PILOT, a.id, "silver");
        data.removeGate(START);
        data.addGate(startGate(START, B));
        var stranger = data.openCourse(START, B, "");
        assertTrue(stranger.dropped().isEmpty()); assertNotEquals(a.id, stranger.course().id);
        assertSame(a, data.courses.get(a.id), "the owner's record stays");
        assertEquals(List.of("Loop", 42L, 1), List.of(a.name, a.fingerprint, a.boards.get("scout").size()));
        assertEquals("silver", data.medal(PILOT, a.id).orElseThrow(), "and every medal won on it");
        assertEquals(stranger.course().id, data.courseAt(START).orElseThrow().id, "the gate standing there reads its own owner's record");
        assertTrue(data.startOf(a).isEmpty(), "the owner's course has no start gate while the stranger's stands there");
        assertTrue(data.startOf(stranger.course()).isPresent());
    }
    @Test void anOwnerPuttingBackTheirStartGateAfterAStrangerRestoresTheBoard() {
        RaceSavedData data = new RaceSavedData(); data.addGate(startGate(START, A));
        Course a = data.openCourse(START, A, "").course(); a.adopt(42, 6); a.submit("scout", row("ann", 600)); data.setMedal(PILOT, a.id, "gold");
        data.removeGate(START); data.addGate(startGate(START, B)); data.openCourse(START, B, "");
        data.removeGate(START); data.addGate(startGate(START, A));
        var back = data.openCourse(START, A, "");
        assertSame(a, back.course()); assertTrue(back.dropped().isEmpty());
        assertEquals(a, data.courseAt(START).orElseThrow()); assertTrue(data.startOf(a).isPresent());
        assertEquals(600, a.record().orElseThrow().time()); assertEquals("gold", data.medal(PILOT, a.id).orElseThrow());
    }
    @Test void aCourseUnderAStrangersGateCountsAsGoneAtTheLimit() {
        RaceSavedData data = new RaceSavedData();
        for (int i = 0; i < 16; i++) { GlobalPos p = at(i * 100, 0); data.addGate(startGate(p)); data.openCourse(p, A, ""); }
        UUID covered = data.courseAt(at(300, 0), A).orElseThrow().id;
        data.removeGate(at(300, 0)); data.addGate(startGate(at(300, 0), B)); data.openCourse(at(300, 0), B, "");
        var opened = data.openCourse(at(5000, 0), A, "");
        assertNotNull(opened.course()); assertEquals(List.of(covered), opened.dropped(), "only the owner's own records count, as before");
        assertTrue(data.courseAt(at(300, 0), B).isPresent(), "the stranger's record is theirs");
    }
    @Test void aNewCourseStartsAsANewGateDoes() {
        Course c = new RaceSavedData().openCourse(START, A, "blue").course();
        assertEquals(List.of(0, "", 1, "blue"), List.of(c.channel, c.name, c.laps, c.team));
    }
    @Test void crateDaysAndMedalsAreKeptPerPlayer() {
        RaceSavedData data = new RaceSavedData(); UUID course = data.openCourse(START, A, "").course().id;
        assertEquals(Long.MIN_VALUE, data.crateDay(PILOT)); assertFalse(data.hasGold(PILOT));
        data.setCrateDay(PILOT, 12); data.setMedal(PILOT, course, "silver");
        assertEquals(12, data.crateDay(PILOT)); assertEquals("silver", data.medal(PILOT, course).orElseThrow()); assertFalse(data.hasGold(PILOT));
    }
    @Test void gatesAreFoundByChunkNearTheHelm() {
        RaceSavedData data = new RaceSavedData(); data.addGate(startGate(at(40, 0))); data.addGate(startGate(at(70, 0)));
        data.addGate(startGate(GlobalPos.of(Level.NETHER, new BlockPos(10, 64, 0))));
        assertEquals(List.of(at(40, 0)), data.near(Level.OVERWORLD, new Vec3(0, 64, 0), 48).stream().map(Courses.Gate::pos).toList());
        data.removeGate(at(40, 0));
        assertTrue(data.near(Level.OVERWORLD, new Vec3(0, 64, 0), 48).isEmpty(), "a removed gate leaves the index");
    }
    @Test void racesRoundTripExactly() {
        Fuzz.check("RaceSavedData round trip", 200, (r, log) -> {
            RaceSavedData data = randomData(r, log);
            CompoundTag saved = data.save(new CompoundTag(), RegistryAccess.EMPTY);
            assertEquals(saved, RaceSavedData.load(saved, RegistryAccess.EMPTY).save(new CompoundTag(), RegistryAccess.EMPTY));
        });
    }
    @Test void ghostFilesKeepSixtyFourAndOnlyFasterRuns() {
        RaceGhosts ghosts = new RaceGhosts();
        for (int i = 0; i < 70; i++) assertTrue(ghosts.offer(new Ghost(new UUID(0, i), "scout", 1000, new int[]{i, i}, new int[]{500})));
        assertEquals(64, ghosts.ghosts().size()); assertEquals(new UUID(0, 6), ghosts.ghosts().getFirst().player());
        assertFalse(ghosts.offer(new Ghost(new UUID(0, 10), "scout", 1200, new int[0], new int[0])));
        assertTrue(ghosts.offer(new Ghost(new UUID(0, 10), "scout", 900, new int[]{1, 2}, new int[]{3})));
        assertEquals(new UUID(0, 10), ghosts.ghosts().getLast().player());
        RaceGhosts back = RaceGhosts.load(ghosts.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        assertArrayEquals(new int[]{1, 2}, back.best(new UUID(0, 10), "scout").orElseThrow().samples());
        back.clear(); assertTrue(back.ghosts().isEmpty());
        assertEquals("skydock_race_" + PILOT, RaceGhosts.name(PILOT));
    }
    @Test void ghostFilesRoundTripExactlyAndLoseOnlyDamagedEntries() {
        Fuzz.check("RaceGhosts round trip", 200, (r, log) -> {
            CompoundTag saved = randomGhosts(r, log).save(new CompoundTag(), RegistryAccess.EMPTY);
            assertEquals(saved, RaceGhosts.load(saved, RegistryAccess.EMPTY).save(new CompoundTag(), RegistryAccess.EMPTY));
        });
        CompoundTag good = randomGhosts(new Random(13), new StringBuilder()).save(new CompoundTag(), RegistryAccess.EMPTY);
        Fuzz.check("RaceGhosts corrupt load", 500, (r, log) -> assertDoesNotThrow(() -> RaceGhosts.load(NbtFuzz.corrupt(r, good.copy(), .05, log), RegistryAccess.EMPTY)));
        CompoundTag file = ghostFile(ghost(1, 2, 1), ghost(2, 3, 1), ghost(3, 2402, 1), ghost(4, 2, 166));
        assertEquals(List.of(new UUID(0, 1)), RaceGhosts.load(file, RegistryAccess.EMPTY).ghosts().stream().map(RaceGhosts.Ghost::player).toList(),
                "an odd track, a track over 2,400 ints and more than 165 splits are dropped one by one");
    }
    @Test void damagedRaceSavesLoseOnlyTheDamagedEntries() {
        CompoundTag good = squareData().save(new CompoundTag(), RegistryAccess.EMPTY);
        Fuzz.check("RaceSavedData corrupt load", 500, (r, log) -> assertDoesNotThrow(() -> RaceSavedData.load(NbtFuzz.corrupt(r, good.copy(), .05, log), RegistryAccess.EMPTY)));
        CompoundTag one = good.copy(); one.getList("Gates", Tag.TAG_COMPOUND).getCompound(0).putString("Role", "spire");
        assertEquals(6, RaceSavedData.load(one, RegistryAccess.EMPTY).gates.size(), "the other six gates load");
    }
    @Test void outOfRangeValuesAreClampedOnLoad() {
        RaceSavedData back = RaceSavedData.load(handWrittenTag(), RegistryAccess.EMPTY);
        Courses.Gate g = back.gates.values().iterator().next();
        assertEquals(List.of(15, 16, 1), List.of(g.channel(), g.radius(), g.number())); assertEquals(1, back.gates.size());
        Course c = back.courses.values().iterator().next(); assertEquals(List.of(5, 32), List.of(c.laps, c.gates)); assertEquals(10, c.boards.get("scout").size());
        Row first = c.boards.get("scout").getFirst(); assertEquals(List.of(1, 1), List.of(first.time(), first.bestLap()));
        assertTrue(back.medal(PILOT, c.id).isEmpty(), "an unknown medal is skipped");
    }

    @Test void aRowOrGhostWithNoTimeIsSkippedNotMadeUnbeatable() {
        CompoundTag tag = handWrittenTag();
        tag.getList("Courses", Tag.TAG_COMPOUND).getCompound(0).getList("Boards", Tag.TAG_COMPOUND).getCompound(0).getList("Rows", Tag.TAG_COMPOUND).getCompound(1).remove("Time");
        List<Row> rows = RaceSavedData.load(tag, RegistryAccess.EMPTY).courses.values().iterator().next().boards.get("scout");
        assertTrue(rows.stream().noneMatch(r -> r.player().equals(new UUID(1, 1))), "a row with no time is dropped");
        assertEquals(10, rows.size(), "and the next row takes its place");
        CompoundTag timeless = ghost(2, 2, 1); timeless.remove("Time");
        assertEquals(List.of(new UUID(0, 1)), RaceGhosts.load(ghostFile(ghost(1, 2, 1), timeless), RegistryAccess.EMPTY).ghosts().stream().map(Ghost::player).toList());
    }

    // ---- helpers ----

    static String word(Random r, int max) {
        StringBuilder s = new StringBuilder(); int n = r.nextInt(max + 1);
        for (int i = 0; i < n; i++) s.append((char) ('a' + r.nextInt(26)));
        return s.toString();
    }
    static RaceSavedData randomData(Random r, StringBuilder log) {
        RaceSavedData data = new RaceSavedData();
        UUID[] owners = {A, B, new UUID(3, 3)};
        int gates = r.nextInt(12);
        List<GlobalPos> starts = new ArrayList<>();
        for (int i = 0; i < gates; i++) {
            GlobalPos pos = GlobalPos.of(r.nextBoolean() ? Level.OVERWORLD : Level.NETHER, new BlockPos(r.nextInt(20_000) - 10_000, r.nextInt(300) - 60, r.nextInt(20_000) - 10_000));
            Courses.Role role = r.nextInt(3) == 0 ? Courses.Role.START : Courses.Role.RING;
            data.addGate(new Courses.Gate(pos, Fuzz.pick(r, owners), word(r, 6), role, r.nextInt(16), 1 + r.nextInt(32), 3 + r.nextInt(14),
                    Direction.Plane.HORIZONTAL.getRandomDirection(net.minecraft.util.RandomSource.create(r.nextLong()))));
            if (role == Courses.Role.START) starts.add(pos);
        }
        int courses = r.nextInt(8);
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < courses; i++) {
            GlobalPos start = starts.isEmpty() || r.nextBoolean() ? at(r.nextInt(5000), r.nextInt(5000)) : Fuzz.pick(r, starts);
            Course c = data.openCourse(start, Fuzz.pick(r, owners), word(r, 5)).course();
            if (c == null) continue;
            c.channel = r.nextInt(16); c.name = word(r, 24); c.laps = 1 + r.nextInt(5);
            c.adopt(r.nextLong(), r.nextInt(33));
            for (String tier : TIERS) {
                int rows = r.nextInt(14);
                for (int k = 0; k < rows; k++) {
                    int time = 1 + r.nextInt(100_000);
                    c.submit(tier, new Row(new UUID(r.nextInt(20), r.nextInt(20)), word(r, 16), word(r, 32), time, 1 + r.nextInt(time), r.nextLong()));
                }
            }
            ids.add(c.id);
        }
        ids.retainAll(data.courses.keySet());
        int players = r.nextInt(6);
        for (int i = 0; i < players; i++) {
            UUID player = new UUID(9, r.nextInt(8));
            if (!ids.isEmpty() && r.nextBoolean()) data.setMedal(player, Fuzz.pick(r, ids), Fuzz.pick(r, "bronze", "silver", "gold"));
            if (r.nextBoolean()) data.setCrateDay(player, r.nextLong());
        }
        log.append("gates=").append(data.gates.size()).append(" courses=").append(data.courses.size());
        return data;
    }
    static RaceGhosts randomGhosts(Random r, StringBuilder log) {
        RaceGhosts ghosts = new RaceGhosts();
        int n = r.nextInt(70);
        for (int i = 0; i < n; i++) {
            int[] samples = new int[2 * r.nextInt(r.nextInt(10) == 0 ? 1201 : 40)];
            for (int k = 0; k < samples.length; k++) samples[k] = r.nextInt();
            int[] splits = new int[r.nextInt(166)];
            for (int k = 0; k < splits.length; k++) splits[k] = r.nextInt(1_000_000);
            ghosts.offer(new Ghost(new UUID(0, i), Fuzz.pick(r, TIERS), 1 + r.nextInt(100_000), samples, splits));
        }
        log.append("ghosts=").append(ghosts.ghosts().size());
        return ghosts;
    }
    static CompoundTag ghost(int player, int samples, int splits) {
        CompoundTag g = new CompoundTag();
        g.putUUID("Player", new UUID(0, player)); g.putString("Tier", "scout"); g.putInt("Time", 100);
        g.putIntArray("Samples", new int[samples]); g.putIntArray("Splits", new int[splits]);
        return g;
    }
    static CompoundTag ghostFile(CompoundTag... entries) {
        ListTag list = new ListTag(); for (CompoundTag e : entries) list.add(e);
        CompoundTag file = new CompoundTag(); file.put("Ghosts", list); return file;
    }
    static Tag pos(GlobalPos pos) { return GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).getOrThrow(); }
    static CompoundTag handWrittenTag() {
        CompoundTag gate = new CompoundTag();
        gate.put("Pos", pos(START)); gate.putUUID("Owner", A); gate.putString("Team", ""); gate.putString("Role", "ring");
        gate.putInt("Channel", 40); gate.putInt("Number", 0); gate.putInt("Radius", 99); gate.putString("Facing", "east");
        CompoundTag up = gate.copy(); up.put("Pos", pos(at(10, 0))); up.putInt("Channel", 0); up.putInt("Number", 2); up.putInt("Radius", 6); up.putString("Facing", "up");
        ListTag gates = new ListTag(); gates.add(gate); gates.add(up);

        UUID id = new UUID(5, 5);
        ListTag rows = new ListTag();
        for (int i = 0; i < 15; i++) {
            CompoundTag row = new CompoundTag();
            row.putUUID("Player", new UUID(1, i)); row.putString("PlayerName", "p" + i); row.putString("Ship", "Swift");
            row.putInt("Time", i == 0 ? -5 : 100 * i); row.putInt("BestLap", i == 0 ? 40 : 50 * i); row.putLong("Day", 2);
            rows.add(row);
        }
        CompoundTag board = new CompoundTag(); board.putString("Tier", "scout"); board.put("Rows", rows);
        ListTag boards = new ListTag(); boards.add(board);
        CompoundTag course = new CompoundTag();
        course.putUUID("Id", id); course.putUUID("Owner", A); course.putString("Team", ""); course.put("Start", pos(START));
        course.putInt("Channel", 0); course.putString("Name", "Red Loop"); course.putInt("Laps", 9); course.putInt("Gates", 99);
        course.putLong("Fingerprint", 77); course.put("Boards", boards);
        ListTag courses = new ListTag(); courses.add(course);

        CompoundTag medal = new CompoundTag(); medal.putUUID("Player", PILOT); medal.putUUID("Course", id); medal.putString("Medal", "platinum");
        ListTag medals = new ListTag(); medals.add(medal);

        CompoundTag tag = new CompoundTag();
        tag.put("Gates", gates); tag.put("Courses", courses); tag.put("Medals", medals);
        return tag;
    }
}
