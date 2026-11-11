package dev.skydock.race;

import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** World-wide race state: every gate, every course record with its boards, the medals won and each player's crate day and gold flag. */
public final class RaceSavedData extends SavedData {
    public static final int BOARD_ROWS = 10;

    /** One board entry; times in centiseconds, {@code day} the overworld day players see when it was set. */
    public record Row(UUID player, String playerName, String ship, int time, int bestLap, long day) {}

    /** A course record, kept by its start gate's position and its owner. Its mutators do not mark the file dirty: their callers do. */
    public static final class Course {
        public final UUID id, owner;
        public String team;
        public final GlobalPos start;
        public int channel;
        public String name = "";
        public int laps = 1;
        public long fingerprint;
        public int gates;
        public final Map<String, List<Row>> boards = new LinkedHashMap<>();
        /** The overworld game time a finish last adopted a new layout; never saved, as no run outlives the server. */
        public long adoptedAt = Long.MIN_VALUE;

        public Course(UUID id, UUID owner, String team, GlobalPos start) {
            this.id = id; this.owner = owner; this.team = team; this.start = start;
        }

        /** Takes the layout's fingerprint; a different one clears every board. True when it replaced a non-zero fingerprint. */
        public boolean adopt(long fingerprint, int gates) {
            if (fingerprint == this.fingerprint) return false;
            boolean replaced = this.fingerprint != 0;
            boards.clear();
            this.fingerprint = fingerprint;
            this.gates = gates;
            return replaced;
        }

        /** True when the row is now that player's entry on the tier's board. */
        public boolean submit(String tier, Row row) {
            List<Row> board = RaceSavedData.submit(boards.getOrDefault(tier, List.of()), row);
            boards.put(tier, board);
            return board.contains(row);
        }

        /** The fastest row across every tier. */
        public Optional<Row> record() {
            return boards.values().stream().flatMap(List::stream).min(Comparator.comparingInt(Row::time));
        }

        public void reset() { boards.clear(); fingerprint = 0; gates = 0; }
    }

    public record OpenResult(Course course, List<UUID> dropped) {}

    private record Crate(long day, boolean gold) {}

    public final Map<GlobalPos, Courses.Gate> gates = new LinkedHashMap<>();
    public final Map<UUID, Course> courses = new LinkedHashMap<>();
    private final Map<UUID, Map<UUID, String>> medals = new LinkedHashMap<>();
    private final Map<UUID, Crate> crates = new LinkedHashMap<>();
    /** Gate positions by dimension and chunk; rebuilt on load, never saved. */
    private final Map<ResourceKey<Level>, Map<Long, Set<GlobalPos>>> index = new HashMap<>();

    public RaceSavedData() {}

    public static RaceSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(RaceSavedData::new, RaceSavedData::load, null), "skydock_races");
    }

    /** A player's best row first: one row per player, ascending by time, an earlier entry first on a tie, at most {@link #BOARD_ROWS}. */
    static List<Row> submit(List<Row> board, Row row) {
        for (Row r : board) if (r.player().equals(row.player()) && r.time() <= row.time()) return board;
        List<Row> out = new ArrayList<>(board.size() + 1);
        for (Row r : board) if (!r.player().equals(row.player())) out.add(r);
        int at = 0;
        while (at < out.size() && out.get(at).time() <= row.time()) at++;
        out.add(at, row);
        return List.copyOf(out.size() > BOARD_ROWS ? out.subList(0, BOARD_ROWS) : out);
    }

    // ---- gates ----

    public void addGate(Courses.Gate gate) {
        gates.put(gate.pos(), gate);
        index(gate.pos());
        setDirty();
    }

    public void removeGate(GlobalPos pos) {
        if (gates.remove(pos) == null) return;
        Map<Long, Set<GlobalPos>> chunks = index.get(pos.dimension());
        if (chunks != null) {
            long key = ChunkPos.asLong(pos.pos().getX() >> 4, pos.pos().getZ() >> 4);
            Set<GlobalPos> in = chunks.get(key);
            if (in != null && in.remove(pos) && in.isEmpty()) chunks.remove(key);
        }
        setDirty();
    }

    private void index(GlobalPos pos) {
        index.computeIfAbsent(pos.dimension(), k -> new HashMap<>())
                .computeIfAbsent(ChunkPos.asLong(pos.pos().getX() >> 4, pos.pos().getZ() >> 4), k -> new LinkedHashSet<>()).add(pos);
    }

    /** The gates in the chunks overlapping the square of {@code range} round {@code at}. */
    public List<Courses.Gate> near(ResourceKey<Level> dimension, Vec3 at, double range) {
        Map<Long, Set<GlobalPos>> chunks = index.get(dimension);
        if (chunks == null || chunks.isEmpty()) return List.of();
        int minX = Mth.floor(at.x - range) >> 4, maxX = Mth.floor(at.x + range) >> 4, minZ = Mth.floor(at.z - range) >> 4, maxZ = Mth.floor(at.z + range) >> 4;
        List<Courses.Gate> out = new ArrayList<>();
        for (int cx = minX; cx <= maxX; cx++)
            for (int cz = minZ; cz <= maxZ; cz++) {
                Set<GlobalPos> in = chunks.get(ChunkPos.asLong(cx, cz));
                if (in != null) for (GlobalPos p : in) { Courses.Gate g = gates.get(p); if (g != null) out.add(g); }
            }
        return out;
    }

    // ---- courses ----

    /** The owner's record at a start position; records are kept by start position and owner, so another owner's gate there never touches it. */
    public Optional<Course> courseAt(GlobalPos start, UUID owner) {
        if (owner == null) return Optional.empty();
        for (Course c : courses.values()) if (c.start.equals(start) && c.owner.equals(owner)) return Optional.of(c);
        return Optional.empty();
    }

    /**
     * The record of the start gate standing at a position, read by that gate's owner; where no gate stands (an operator naming a position),
     * the first record there.
     */
    public Optional<Course> courseAt(GlobalPos start) {
        Courses.Gate gate = gates.get(start);
        if (gate != null) return courseAt(start, gate.owner());
        for (Course c : courses.values()) if (c.start.equals(start)) return Optional.of(c);
        return Optional.empty();
    }

    /** The record's own start gate: a start gate at its position placed by its owner, or empty while it is broken or another owner's stands there. */
    public Optional<Courses.Gate> startOf(Course course) {
        Courses.Gate gate = gates.get(course.start);
        return gate != null && gate.role() == Courses.Role.START && gate.owner().equals(course.owner) ? Optional.of(gate) : Optional.empty();
    }

    /**
     * The owner's record for a start gate: their own record there is kept with its board. Another owner's record at the same position is left
     * alone, so breaking a gate and placing it back never costs its owner the course. An owner holding {@link Courses#MAX_COURSES} records first
     * loses their oldest one whose own start gate is gone; when none is, {@code course} is null.
     */
    public OpenResult openCourse(GlobalPos start, UUID owner, String team) {
        Optional<Course> existing = courseAt(start, owner);
        if (existing.isPresent()) {
            Course c = existing.get();
            if (!c.team.equals(team)) { c.team = team; setDirty(); }
            return new OpenResult(c, List.of());
        }
        List<UUID> dropped = new ArrayList<>();
        if (courses.values().stream().filter(c -> c.owner.equals(owner)).count() >= Courses.MAX_COURSES) {
            Optional<Course> gone = courses.values().stream().filter(c -> c.owner.equals(owner) && startOf(c).isEmpty()).findFirst();
            if (gone.isEmpty()) return new OpenResult(null, List.of());
            drop(gone.get().id); dropped.add(gone.get().id);
        }
        Course c = new Course(UUID.randomUUID(), owner, team, start);
        courses.put(c.id, c);
        setDirty();
        return new OpenResult(c, List.copyOf(dropped));
    }

    /** Removes a record and every medal won on it. */
    private void drop(UUID course) {
        courses.remove(course);
        for (Iterator<Map<UUID, String>> it = medals.values().iterator(); it.hasNext(); ) {
            Map<UUID, String> won = it.next();
            won.remove(course);
            if (won.isEmpty()) it.remove();
        }
        setDirty();
    }

    // ---- medals and crates ----

    public Optional<String> medal(UUID player, UUID course) {
        Map<UUID, String> won = medals.get(player);
        return won == null ? Optional.empty() : Optional.ofNullable(won.get(course));
    }

    /** Records a medal; a gold also sets the player's gold flag, which outlives the course. */
    public void setMedal(UUID player, UUID course, String medal) {
        medals.computeIfAbsent(player, k -> new LinkedHashMap<>()).put(course, medal);
        if (Medals.GOLD.equals(medal)) crates.put(player, new Crate(crateDay(player), true));
        setDirty();
    }

    public boolean hasGold(UUID player) { Crate c = crates.get(player); return c != null && c.gold(); }

    /** The day of the player's last race crate, or {@code Long.MIN_VALUE} when never. */
    public long crateDay(UUID player) { Crate c = crates.get(player); return c == null ? Long.MIN_VALUE : c.day(); }

    public void setCrateDay(UUID player, long day) {
        crates.put(player, new Crate(day, hasGold(player)));
        setDirty();
    }

    // ---- persistence ----

    static CompoundTag savePos(GlobalPos pos) { return (CompoundTag) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).getOrThrow(); }
    static GlobalPos loadPos(Tag tag) { return GlobalPos.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow(); }

    private static boolean known(String medal) { return Medals.rank(medal) > 0; }

    /** Loads every entry on its own: one that cannot be read is logged and skipped, so it never costs the rest of the file. */
    static RaceSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        RaceSavedData data = new RaceSavedData();
        each(tag.getList("Gates", Tag.TAG_COMPOUND), "gate", saved -> {
            GlobalPos pos = loadPos(saved.get("Pos"));
            Courses.Role role = Courses.Role.parse(saved.getString("Role")).orElseThrow(() -> new IllegalArgumentException("unknown role"));
            Direction facing = Direction.byName(saved.getString("Facing"));
            if (facing == null || facing.getAxis().isVertical()) throw new IllegalArgumentException("facing is not horizontal");
            data.gates.put(pos, new Courses.Gate(pos, saved.getUUID("Owner"), saved.getString("Team"), role, Courses.clampChannel(saved.getInt("Channel")),
                    Courses.clampNumber(saved.getInt("Number")), Courses.clampRadius(saved.getInt("Radius")), facing));
            data.index(pos);
        });
        each(tag.getList("Courses", Tag.TAG_COMPOUND), "course", saved -> {
            Course c = new Course(saved.getUUID("Id"), saved.getUUID("Owner"), saved.getString("Team"), loadPos(saved.get("Start")));
            c.channel = Courses.clampChannel(saved.getInt("Channel"));
            c.name = Courses.cleanName(saved.getString("Name"));
            c.laps = Courses.clampLaps(saved.getInt("Laps"));
            c.gates = Mth.clamp(saved.getInt("Gates"), 0, Courses.MAX_NUMBER);
            c.fingerprint = saved.getLong("Fingerprint");
            each(saved.getList("Boards", Tag.TAG_COMPOUND), "board", board -> {
                List<Row> rows = new ArrayList<>();
                each(board.getList("Rows", Tag.TAG_COMPOUND), "board row", r -> {
                    if (rows.size() >= BOARD_ROWS) return;
                    // A row with no time would read as 1 and stand as an unbeatable record.
                    if (!r.contains("Time", Tag.TAG_INT)) throw new IllegalArgumentException("no time");
                    int time = Math.max(1, r.getInt("Time"));
                    rows.add(new Row(r.getUUID("Player"), r.getString("PlayerName"), r.getString("Ship"), time, Mth.clamp(r.getInt("BestLap"), 1, time), r.getLong("Day")));
                });
                c.boards.put(board.getString("Tier"), List.copyOf(rows));
            });
            data.courses.put(c.id, c);
        });
        each(tag.getList("Medals", Tag.TAG_COMPOUND), "medal", saved -> {
            UUID course = saved.getUUID("Course");
            String medal = saved.getString("Medal");
            if (!known(medal) || !data.courses.containsKey(course)) throw new IllegalArgumentException("unknown medal or course");
            data.medals.computeIfAbsent(saved.getUUID("Player"), k -> new LinkedHashMap<>()).put(course, medal);
        });
        each(tag.getList("CrateDays", Tag.TAG_COMPOUND), "crate day", saved -> {
            boolean day = saved.contains("Day", Tag.TAG_LONG), gold = saved.getBoolean("Gold");
            if (!day && !gold) throw new IllegalArgumentException("neither a day nor a gold");
            data.crates.put(saved.getUUID("Player"), new Crate(day ? saved.getLong("Day") : Long.MIN_VALUE, gold));
        });
        return data;
    }

    /** Runs {@code load} on each compound in the list, logging and skipping any that throws. */
    static void each(ListTag list, String what, Consumer<CompoundTag> load) {
        for (Tag t : list) {
            try { load.accept((CompoundTag) t); }
            catch (RuntimeException ex) { dev.skydock.Skydock.LOGGER.warn("Skipping unreadable race {}: {}", what, t, ex); }
        }
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag gateList = new ListTag();
        for (Courses.Gate g : gates.values()) {
            CompoundTag c = new CompoundTag();
            c.put("Pos", savePos(g.pos())); c.putUUID("Owner", g.owner()); c.putString("Team", g.team()); c.putString("Role", g.role().key());
            c.putInt("Channel", g.channel()); c.putInt("Number", g.number()); c.putInt("Radius", g.radius()); c.putString("Facing", g.facing().getSerializedName());
            gateList.add(c);
        }
        tag.put("Gates", gateList);
        ListTag courseList = new ListTag();
        for (Course course : courses.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Id", course.id); c.putUUID("Owner", course.owner); c.putString("Team", course.team); c.put("Start", savePos(course.start));
            c.putInt("Channel", course.channel); c.putString("Name", course.name); c.putInt("Laps", course.laps);
            if (course.gates > 0) c.putInt("Gates", course.gates);
            c.putLong("Fingerprint", course.fingerprint);
            ListTag boards = new ListTag();
            course.boards.forEach((tier, rows) -> {
                if (rows.isEmpty()) return;
                ListTag rowList = new ListTag();
                for (Row r : rows) {
                    CompoundTag rt = new CompoundTag();
                    rt.putUUID("Player", r.player()); rt.putString("PlayerName", r.playerName()); rt.putString("Ship", r.ship());
                    rt.putInt("Time", r.time()); rt.putInt("BestLap", r.bestLap()); rt.putLong("Day", r.day());
                    rowList.add(rt);
                }
                CompoundTag b = new CompoundTag(); b.putString("Tier", tier); b.put("Rows", rowList); boards.add(b);
            });
            c.put("Boards", boards);
            courseList.add(c);
        }
        tag.put("Courses", courseList);
        ListTag medalList = new ListTag();
        medals.forEach((player, won) -> won.forEach((course, medal) -> {
            CompoundTag c = new CompoundTag(); c.putUUID("Player", player); c.putUUID("Course", course); c.putString("Medal", medal); medalList.add(c);
        }));
        tag.put("Medals", medalList);
        ListTag crateList = new ListTag();
        crates.forEach((player, crate) -> {
            if (crate.day() == Long.MIN_VALUE && !crate.gold()) return;
            CompoundTag c = new CompoundTag(); c.putUUID("Player", player);
            if (crate.day() != Long.MIN_VALUE) c.putLong("Day", crate.day());
            if (crate.gold()) c.putBoolean("Gold", true);
            crateList.add(c);
        });
        tag.put("CrateDays", crateList);
        return tag;
    }
}
