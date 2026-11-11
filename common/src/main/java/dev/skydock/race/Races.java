package dev.skydock.race;

import dev.architectury.registry.menu.MenuRegistry;
import dev.skydock.block.SkydockSounds;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.cargo.Offers;
import dev.skydock.cargo.Rewards;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPhysics;
import dev.skydock.ship.ShipNames;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

/** The race server: keeps the gate registry and course records in step with the gate blocks, serves the gate screen and the race commands. */
public final class Races {
    /** A pilot checked in at a start gate, at that overworld game time. */
    record CheckIn(GlobalPos start, long tick) {}

    /** The latest check-in of each player; never saved, and dropped once older than {@link RaceRun#CHECK_IN}. */
    static final Map<UUID, CheckIn> CHECK_INS = new HashMap<>();
    /** The run of each ship mid-race, by ship id; never saved. */
    static final Map<UUID, RaceRun> RUNS = new HashMap<>();
    /** The gate screen's Save is taken at most once a second per player, as {@link ShipNames#RENAME_TICKS} paces a dock rename. */
    static final int CONFIGURE_TICKS = ShipNames.RENAME_TICKS;
    /** The game time of each player's last accepted Save; never saved, pruned on every Save, and forgotten when they leave. */
    static final Map<UUID, Long> LAST_CONFIGURE = new HashMap<>();

    /**
     * What a finish changed: the board started again on a new layout, the row is the pilot's new best, the ghost was kept, or the run's layout
     * went stale during it and nothing was recorded.
     */
    record Settled(boolean boardCleared, boolean newBest, boolean ghostKept, boolean stale) {}
    /**
     * What a finish won: the medal (null when none), whether it is the player's first gold, and whether a crate medal waits for tomorrow (the
     * medal is then bronze or none).
     */
    record Award(String medal, boolean firstGold, boolean waitsForTomorrow) {}

    private Races() {}

    /** Registers a gate its player just placed: a ring joins its owner's nearest start gate's channel, a start gate opens its course. */
    public static void placed(ServerLevel level, BlockPos pos, ServerPlayer placer) {
        if (!(level.getBlockEntity(pos) instanceof GateBlockEntity gate) || gate.owner == null) return;
        RaceSavedData data = RaceSavedData.get(level.getServer());
        if (gate.start()) {
            RaceSavedData.Course course = open(level.getServer(), data, GlobalPos.of(level.dimension(), pos), gate.owner, gate.team);
            if (course != null) restore(gate, course);
            else ShipManager.tell(placer, "message.skydock.race_course_limit", Courses.MAX_COURSES);
        } else {
            Courses.Gate self = gate.gate(level.dimension());
            Optional<Courses.Gate> start = data.gates.values().stream()
                    .filter(g -> g.role() == Courses.Role.START && !g.pos().equals(self.pos()) && Courses.sameOwner(g, self) && inRange(g.pos(), self.pos()))
                    .min(Comparator.comparingDouble(g -> horizontal(g.pos(), self.pos())));
            gate.channel = start.map(Courses.Gate::channel).orElse(0);
            Courses.Gate anchor = start.orElse(self);
            gate.number = Courses.nextNumber(rings(anchor, gate.channel, data.gates.values()).stream()
                    .filter(g -> !g.pos().equals(self.pos())).map(Courses.Gate::number).toList());
            gate.setChanged();
        }
        data.addGate(gate.gate(level.dimension()));
        data.setDirty();
        updated(level, pos);
    }

    /** A broken gate leaves the registry; its course record stays, so a start gate put back restores its board. */
    public static void removed(ServerLevel level, BlockPos pos) {
        RaceSavedData.get(level.getServer()).removeGate(GlobalPos.of(level.dimension(), pos));
    }

    /** Copies a course record's channel, name and laps onto its start gate. */
    static void restore(GateBlockEntity start, RaceSavedData.Course course) {
        start.channel = course.channel; start.courseName = course.name; start.laps = course.laps;
        start.setChanged();
    }

    /** Opens the start gate's course record, emptying the ghost file of every record that makes way for it; null at the course limit. */
    static RaceSavedData.Course open(MinecraftServer server, RaceSavedData data, GlobalPos start, UUID owner, String team) {
        RaceSavedData.OpenResult result = data.openCourse(start, owner, team);
        for (UUID dropped : result.dropped()) {
            RaceGhosts ghosts = RaceGhosts.peek(server, dropped);
            if (ghosts != null) ghosts.clear();
        }
        return result.course();
    }

    /** The ring gates on a channel that share an owner with the anchor and lie within course range of it, as {@link Courses#assemble} gathers them. */
    static List<Courses.Gate> rings(Courses.Gate anchor, int channel, Collection<Courses.Gate> gates) {
        return gates.stream().filter(g -> g.role() == Courses.Role.RING && g.channel() == channel && Courses.sameOwner(anchor, g) && inRange(anchor.pos(), g.pos())).toList();
    }

    /** Same dimension and within {@link Courses#RANGE} on the same horizontal Euclidean metric as {@link Courses#assemble}. */
    static boolean inRange(GlobalPos a, GlobalPos b) { return a.dimension().equals(b.dimension()) && horizontal(a, b) <= Courses.RANGE; }

    private static double horizontal(GlobalPos a, GlobalPos b) {
        double dx = a.pos().getX() - b.pos().getX(), dz = a.pos().getZ() - b.pos().getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ---- the race loop ----

    /** Runs every race a tick, after {@code ShipManager.tick} has moved the ships: voids, assists, ghost samples, gate passages and starts. */
    public static void tick(MinecraftServer server) {
        if (RUNS.isEmpty() && CHECK_INS.isEmpty()) return;
        long now = server.overworld().getGameTime();
        expire(now);
        Set<UUID> ended = new HashSet<>();
        for (RaceRun run : List.copyOf(RUNS.values())) {
            Ship ship = ShipManager.get(server, run.ship);
            boolean active = ship != null && ship.phase.equals("active") && ship.pilotHelm != null && ship.previousPose != null && ship.pose != null;
            Vec3 from = active ? RaceRun.helm(ship.previousPose, ship.center(), ship.pilotHelm) : null;
            Vec3 to = active ? RaceRun.helm(ship.pose, ship.center(), ship.pilotHelm) : null;
            String reason = RaceRun.voidReason(active, active && run.pilot.equals(ship.pilot), active && ship.dimension.equals(run.dimension),
                    active ? from.distanceTo(to) : 0, now - run.lastGateTick);
            if (reason != null) { end(server, run, reason); ended.add(run.ship); continue; }
            ServerPlayer pilot = server.getPlayerList().getPlayer(run.pilot);
            if (run.clean && RaceRun.assisted(ship.cruise, ship.headingLock, ship.autopilotMode)) {
                run.clean = false;
                if (pilot != null) ShipManager.tell(pilot, "message.skydock.race_assisted");
            }
            if (RaceRun.sampleDue(run.startedAt, now)) run.sample(ship.pose, run.lap.getFirst().pos().pos());
            Courses.Gate gate = run.nextGate();
            OptionalDouble t = RaceGeometry.crossing(from, to, gate.centre(), RaceGeometry.normal(gate.facing()), gate.radius());
            if (t.isEmpty()) continue;
            double tick = now - 1 + t.getAsDouble();
            switch (run.pass(tick)) {
                case GATE -> {
                    play(pilot, SkydockSounds.RACE_GATE.get());
                    if (pilot != null) RaceNetwork.send(pilot, state("run", run, courseName(server, run), run.total(), false).save());
                }
                case LAP -> {
                    play(pilot, SkydockSounds.RACE_LAP.get());
                    if (pilot != null) {
                        ShipManager.tell(pilot, "message.skydock.race_lap", run.lapTimes().size(), Medals.time(run.lastLap().orElse(0)));
                        RaceNetwork.send(pilot, state("run", run, courseName(server, run), run.total(), false).save());
                    }
                }
                case FINISH -> { finish(server, run, ship); ended.add(run.ship); }
            }
        }
        if (CHECK_INS.isEmpty()) return;
        RaceSavedData data = RaceSavedData.get(server);
        for (ServerLevel level : server.getAllLevels()) for (Ship ship : ShipManager.ships(level)) {
            if (!mayRace(ship)) continue;
            CheckIn in = CHECK_INS.get(ship.pilot);
            if (in == null || !in.start().dimension().equals(level.dimension())) continue;
            Vec3 from = RaceRun.helm(ship.previousPose, ship.center(), ship.pilotHelm), to = RaceRun.helm(ship.pose, ship.center(), ship.pilotHelm);
            for (Courses.Gate gate : data.near(level.dimension(), to, RaceRun.GATE_RANGE)) {
                if (gate.role() != Courses.Role.START || !mayStart(RUNS.containsKey(ship.id), ended.contains(ship.id), in, gate.pos(), now)) continue;
                OptionalDouble t = RaceGeometry.crossing(from, to, gate.centre(), RaceGeometry.normal(gate.facing()), gate.radius());
                if (t.isPresent()) start(server, data, ship, gate, now - 1 + t.getAsDouble(), now);
            }
        }
    }

    /** Drops the check-ins older than {@link RaceRun#CHECK_IN} ticks at game time {@code now}. */
    static void expire(long now) { CHECK_INS.values().removeIf(c -> now - c.tick() > RaceRun.CHECK_IN); }

    /**
     * Whether a start-ring crossing opens a run: none running, none ended this tick (a finish is itself a start-ring crossing), and a live
     * check-in at this gate. Starting does not use the check-in up, so a pilot may go round again within its five minutes.
     */
    static boolean mayStart(boolean running, boolean endedThisTick, CheckIn in, GlobalPos start, long now) {
        return !running && !endedThisTick && in != null && RaceRun.checkedIn(in.start(), in.tick(), start, now);
    }

    /** Whether a ship can open a run: active, with a pilot at a helm and a pose to cross a ring with. */
    static boolean mayRace(Ship ship) {
        return ship.phase.equals("active") && ship.pilot != null && ship.pilotHelm != null && ship.previousPose != null && ship.pose != null && ship.tier != null;
    }

    /** A summoned ship's run is void. */
    public static void summoned(MinecraftServer server, Ship ship) {
        RaceRun run = RUNS.get(ship.id);
        if (run != null) end(server, run, "message.skydock.race_void_summoned");
    }

    /** Whether both ships are mid-run, so a collision between them breaks nothing. */
    public static boolean rivals(Ship a, Ship b) { return a != null && b != null && RUNS.containsKey(a.id) && RUNS.containsKey(b.id); }

    /** Forgets every run, check-in and paced Save when the server stops. */
    public static void stopped(MinecraftServer server) {
        RUNS.clear();
        CHECK_INS.clear();
        LAST_CONFIGURE.clear();
    }

    /** Forgets a leaving player's paced Save. */
    public static void playerLeft(ServerPlayer player) { LAST_CONFIGURE.remove(player.getUUID()); }

    /**
     * Whether a Save from {@code player} at game time {@code now} is taken: none taken within {@link #CONFIGURE_TICKS} before it. A taken Save
     * is remembered; entries that no longer hold anyone back are pruned. A game time that went backwards takes the Save.
     */
    static boolean paced(Map<UUID, Long> last, UUID player, long now) {
        last.values().removeIf(at -> now < at || now - at >= CONFIGURE_TICKS);
        if (last.containsKey(player)) return false;
        last.put(player, now);
        return true;
    }

    private static void start(MinecraftServer server, RaceSavedData data, Ship ship, Courses.Gate gate, double startTick, long now) {
        ServerPlayer pilot = server.getPlayerList().getPlayer(ship.pilot);
        Optional<RaceSavedData.Course> found = data.courseAt(gate.pos(), gate.owner());
        Courses.Assembly assembly = found.map(c -> Courses.assemble(gate, data.gates.values(), c.gates)).orElse(null);
        if (assembly == null || !assembly.raceable()) {
            Component status = assembly == null ? Component.translatable("gui.skydock.race_status_limit")
                    : Component.translatable(assembly.problem(), assembly.problemArg());
            if (pilot != null) ShipManager.tell(pilot, "message.skydock.race_not_ready", status);
            CHECK_INS.remove(ship.pilot);
            return;
        }
        RaceSavedData.Course course = found.get();
        // An engineless ship has no top speed: its par is infinite and it earns no medal.
        double topSpeed = ship.enginePositions().isEmpty() ? 0 : ShipPhysics.installedMaxSpeed(ship);
        RaceRun run = new RaceRun(ship.id, ship.pilot, course.id, ship.dimension, assembly.lap(), course.laps, ship.tier.key(), topSpeed, startTick, now);
        run.sample(ship.pose, gate.pos().pos());
        if (RaceRun.assisted(ship.cruise, ship.headingLock, ship.autopilotMode)) run.clean = false;
        Optional<RaceGhosts.Ghost> ghost = ghostFor(course, RaceGhosts.peek(server, course.id), run);
        ghost.ifPresent(g -> run.bestSplits = g.splits());
        RUNS.put(ship.id, run);
        if (pilot == null) return;
        RaceNetwork.RunState state = state("run", run, course.name, run.elapsed(now), true);
        RaceNetwork.send(pilot, new RaceNetwork.RunState(state.kind(), state.course(), state.name(), state.lap(), state.laps(), state.elapsed(), state.last(),
                state.best(), state.split(), state.next(), state.gates(), ghost.map(RaceGhosts.Ghost::samples).orElse(new int[0]),
                ghost.map(RaceGhosts.Ghost::tier).orElse("")).save());
        ShipManager.tell(pilot, "message.skydock.race_started", courseName(course.name), course.laps);
        if (!run.clean) ShipManager.tell(pilot, "message.skydock.race_assisted");
        play(pilot, SkydockSounds.RACE_GATE.get());
    }

    /** The pilot's best ghost for the run's tier, only when the course's board is on the run's own layout, so splits compare like passages. */
    static Optional<RaceGhosts.Ghost> ghostFor(RaceSavedData.Course course, RaceGhosts ghosts, RaceRun run) {
        if (ghosts == null || course.fingerprint != run.fingerprint) return Optional.empty();
        return ghosts.best(run.pilot, run.tier);
    }

    /** Voids a run: tells the pilot why and clears their race display. */
    private static void end(MinecraftServer server, RaceRun run, String reason) {
        RUNS.remove(run.ship);
        ServerPlayer pilot = server.getPlayerList().getPlayer(run.pilot);
        if (pilot == null) return;
        ShipManager.tell(pilot, reason);
        RaceNetwork.send(pilot, clear(run));
    }

    /** A finished run: posts its row and ghost, tells the pilot their time and refreshes the start gate's plinth. */
    private static void finish(MinecraftServer server, RaceRun run, Ship ship) {
        RUNS.remove(run.ship);
        ServerPlayer pilot = server.getPlayerList().getPlayer(run.pilot);
        RaceSavedData data = RaceSavedData.get(server);
        RaceSavedData.Course course = data.courses.get(run.course);
        if (course == null) {
            if (pilot != null) RaceNetwork.send(pilot, clear(run));
            return;
        }
        String playerName = pilot != null ? pilot.getGameProfile().getName() : ownerName(server, run.pilot);
        long day = server.overworld().getDayTime() / Offers.DAY_TICKS;
        long now = server.overworld().getGameTime();
        Settled settled = settle(data, run.clean ? RaceGhosts.get(server, course.id) : RaceGhosts.peek(server, course.id), run, liveFingerprint(data, course),
                now, run.pilot, playerName, ship.name, day);
        if (pilot != null) {
            Object name = courseName(course.name);
            ShipManager.tell(pilot, "message.skydock.race_finished", name, Medals.time(run.total()));
            if (settled.newBest()) ShipManager.tell(pilot, "message.skydock.race_best", name);
            if (settled.boardCleared()) ShipManager.tell(pilot, "message.skydock.race_board_cleared");
            if (settled.stale()) ShipManager.tell(pilot, "message.skydock.race_layout_stale");
            RaceNetwork.send(pilot, state("end", run, course.name, run.total(), false).save());
            play(pilot, SkydockSounds.RACE_FINISH.get());
        }
        // The game time, which sleeping does not move, decides the crate day; the day time is only for the board row.
        Award award = award(data, run, run.pilot, now);
        if (award.medal() != null) {
            Rewards.Grant grant = Medals.grant(award.medal(), award.firstGold() ? RacePrizes.firstGold() : null, new ItemStack(SkydockBlocks.SPEED_PENNANT.get(), 4));
            Rewards.grant(server, run.pilot, grant, medalKey(award.medal(), award.firstGold()), courseName(course.name));
        }
        if (award.waitsForTomorrow() && pilot != null) ShipManager.tell(pilot, "message.skydock.race_crate_tomorrow");
        ServerLevel level = server.getLevel(course.start.dimension());
        if (level != null && level.isLoaded(course.start.pos())) updated(level, course.start.pos());
    }

    /** The fingerprint the course's gates make now, or 0 when they make no raceable course. */
    private static long liveFingerprint(RaceSavedData data, RaceSavedData.Course course) {
        Courses.Gate start = data.startOf(course).orElse(null);
        if (start == null) return 0;
        Courses.Assembly assembly = Courses.assemble(start, data.gates.values(), course.gates);
        return assembly.raceable() ? Courses.fingerprint(assembly.lap(), course.laps) : 0;
    }

    /**
     * Whether a finish is on a stale layout: the live gates ({@code liveFingerprint}) no longer make the run's layout, or a finish adopted
     * another layout after the run started. A stale finish must not adopt its layout, or it would wipe the newer board.
     */
    static boolean stale(RaceSavedData.Course course, RaceRun run, long liveFingerprint) {
        return liveFingerprint != run.fingerprint || (course.fingerprint != run.fingerprint && course.adoptedAt > run.startedAt);
    }

    /**
     * Records a finished run on its course at game time {@code now}: adopts the run's layout (a changed one starts the board and the ghosts
     * again), and for a clean run submits the pilot's row to the tier's board and offers the ghost. A course record dropped mid-run, or a
     * layout gone {@link #stale} during the run, takes nothing.
     */
    static Settled settle(RaceSavedData data, RaceGhosts ghosts, RaceRun run, long liveFingerprint, long now, UUID player, String playerName,
            String shipName, long day) {
        RaceSavedData.Course course = data.courses.get(run.course);
        if (course == null) return new Settled(false, false, false, false);
        if (stale(course, run, liveFingerprint)) return new Settled(false, false, false, true);
        if (course.fingerprint != run.fingerprint) course.adoptedAt = now;
        boolean cleared = course.adopt(run.fingerprint, run.ringGates());
        if (cleared && ghosts != null) ghosts.clear();
        boolean best = false, kept = false;
        if (run.clean) {
            int total = run.total();
            best = course.submit(run.tier, new RaceSavedData.Row(player, playerName, shipName, total, run.bestLap().orElse(total), day));
            if (ghosts != null) kept = ghosts.offer(new RaceGhosts.Ghost(player, run.tier, total, GhostTrack.pack(run.samples), run.splits()));
        }
        data.setDirty();
        return new Settled(cleared, best, kept, false);
    }

    /**
     * The medal a finished run wins on its course, read by course id: none unless the run is clean, on a medal course and has a finite par.
     * A medal is won once per course, outranking the one held; a crate medal pays only when the player's daily race crate is due.
     */
    static Award award(RaceSavedData data, RaceRun run, UUID player, long gameTime) {
        // An engineless ship has no top speed, so its par is infinite: it earns nothing rather than a gold for any time.
        if (!run.clean || !run.eligible || !Double.isFinite(run.par) || run.par <= 0) return new Award(null, false, false);
        Optional<String> earned = Medals.medal(run.total() / 100.0, run.par);
        Optional<String> held = data.medal(player, run.course);
        boolean due = Medals.crateDue(data.crateDay(player), gameTime);
        Optional<String> won = Medals.award(held, earned, due);
        boolean waits = earned.isPresent() && Medals.paysCrate(earned.get()) && !due && Medals.rank(earned.get()) > Medals.rank(held.orElse(null));
        if (won.isEmpty()) return new Award(null, false, waits);
        String medal = won.get();
        boolean first = Medals.GOLD.equals(medal) && !data.hasGold(player);
        data.setMedal(player, run.course, medal);
        if (Medals.paysCrate(medal)) data.setCrateDay(player, gameTime / Offers.DAY_TICKS);
        return new Award(medal, first, waits);
    }

    /** The chat line for a medal, whole keys so each is found in the lang file. */
    private static String medalKey(String medal, boolean firstGold) {
        return switch (medal) {
            case Medals.GOLD -> firstGold ? "message.skydock.race_medal_gold_first" : "message.skydock.race_medal_gold";
            case Medals.SILVER -> "message.skydock.race_medal_silver";
            default -> "message.skydock.race_medal_bronze";
        };
    }

    /** The run's state for its pilot's display; the gates go only with the first {@code run} of a run, the ghost is added by {@code start}. */
    private static RaceNetwork.RunState state(String kind, RaceRun run, String name, int elapsed, boolean withGates) {
        List<RaceNetwork.GateView> gates = withGates
                ? run.lap.stream().map(g -> new RaceNetwork.GateView(g.pos().pos(), g.radius(), g.facing(), g.number())).toList() : List.of();
        return new RaceNetwork.RunState(kind, run.course, name, run.lapNumber(), run.laps, elapsed, run.lastLap().orElse(-1), run.bestLap().orElse(-1),
                run.split(), run.next(), gates, new int[0], "");
    }

    private static net.minecraft.nbt.CompoundTag clear(RaceRun run) {
        return new RaceNetwork.RunState("clear", run.course, "", 0, 0, 0, -1, -1, OptionalInt.empty(), 0, List.of(), new int[0], "").save();
    }

    private static String courseName(MinecraftServer server, RaceRun run) {
        RaceSavedData.Course course = RaceSavedData.get(server).courses.get(run.course);
        return course == null ? "" : course.name;
    }

    private static void play(ServerPlayer pilot, SoundEvent sound) {
        if (pilot != null) pilot.playNotifySound(sound, SoundSource.PLAYERS, 1, 1);
    }

    // ---- the gate screen ----

    /** A start gate opens for anyone, shows its board and checks the player in; a ring gate opens only for its owner or their team. */
    public static void use(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(pos) instanceof GateBlockEntity gate)) return;
        MinecraftServer server = level.getServer();
        if (gate.start()) {
            RaceSavedData data = RaceSavedData.get(server);
            GlobalPos at = GlobalPos.of(level.dimension(), pos);
            // Placed while its owner held the most courses: try again, keeping what the owner has set on the gate since.
            if (gate.owner != null && data.courseAt(at, gate.owner).isEmpty()) {
                RaceSavedData.Course course = open(server, data, at, gate.owner, gate.team);
                if (course != null) {
                    course.channel = gate.channel; course.name = gate.courseName; course.laps = gate.laps;
                    data.setDirty();
                }
            }
            // A start gate with no course record (placed by a dispenser, or at its owner's course limit) checks nobody in.
            if (data.courseAt(at, gate.owner).isPresent()) {
                CHECK_INS.put(player.getUUID(), new CheckIn(at, server.overworld().getGameTime()));
                ShipManager.tell(player, "message.skydock.race_checked_in", courseName(gate.courseName));
            }
        } else if (!ShipManager.shares(player, gate.owner, gate.team)) {
            ShipManager.tell(player, "message.skydock.race_not_owner");
            return;
        }
        MenuRegistry.openExtendedMenu(player, new SimpleMenuProvider((id, inventory, ignored) -> new GateMenu(id, inventory, pos), level.getBlockState(pos).getBlock().getName()),
                buffer -> buffer.writeBlockPos(pos));
        sendBoard(player, pos);
    }

    /** Sends the gate's board: a start gate's course status, length, medals and rows; a ring gate only whether the viewer may edit it. */
    public static void sendBoard(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!(level.getBlockEntity(pos) instanceof GateBlockEntity gate)) return;
        boolean editable = ShipManager.shares(player, gate.owner, gate.team), owner = player.getUUID().equals(gate.owner);
        if (!gate.start()) {
            RaceNetwork.send(player, new RaceNetwork.BoardView(pos, "", 1, "", 0, editable, owner, 0, false, "", Map.of()).save());
            return;
        }
        RaceSavedData data = RaceSavedData.get(level.getServer());
        GlobalPos at = GlobalPos.of(level.dimension(), pos);
        Optional<RaceSavedData.Course> found = data.courseAt(at, gate.owner);
        if (found.isEmpty()) {
            RaceNetwork.send(player, new RaceNetwork.BoardView(pos, gate.courseName, gate.laps, "gui.skydock.race_status_limit", 0, editable, owner, 0, false, "", Map.of()).save());
            return;
        }
        RaceSavedData.Course course = found.get();
        Status status = status(data, course);
        RaceNetwork.send(player, new RaceNetwork.BoardView(pos, course.name, course.laps, status.key, status.arg, editable, owner, status.length, status.medals,
                data.medal(player.getUUID(), course.id).orElse(""), new LinkedHashMap<>(course.boards)).save());
    }

    /** A course's status line and, when it can be raced, its race length in blocks and whether it can earn medals. */
    private record Status(String key, int arg, int length, boolean medals) {}

    private static Status status(RaceSavedData data, RaceSavedData.Course course) {
        Courses.Gate start = data.startOf(course).orElse(null);
        if (start == null) return new Status("message.skydock.race_list_start_missing", 0, 0, false);
        Courses.Assembly assembly = Courses.assemble(start, data.gates.values(), course.gates);
        if (!assembly.raceable()) return new Status(assembly.problem(), assembly.problemArg(), 0, false);
        int rings = assembly.lap().size() - 1;
        double length = Courses.lapLength(assembly.lap()) * course.laps;
        return new Status("gui.skydock.race_status_ready", rings, (int) Math.round(length), Medals.eligible(rings, length, Courses.headingChange(assembly.lap())));
    }

    /** The gate screen's Save: owner or team only, every value clamped; a new course name goes through the chat filter first. */
    public static void configure(ServerPlayer player, RaceNetwork.Configure packet) {
        if (!(player.containerMenu instanceof GateMenu menu) || menu.containerId != packet.containerId() || !menu.gate.equals(packet.gate()) || !menu.stillValid(player)) return;
        ServerLevel level = player.serverLevel();
        BlockPos pos = menu.gate;
        if (!(level.getBlockEntity(pos) instanceof GateBlockEntity gate)) return;
        if (!ShipManager.shares(player, gate.owner, gate.team)) { ShipManager.tell(player, "message.skydock.race_not_owner"); return; }
        // Each Save marks the file dirty, updates the block, sends the board and may start a filter call: a fast stream of them is dropped.
        if (!paced(LAST_CONFIGURE, player.getUUID(), level.getServer().overworld().getGameTime())) return;
        RaceSavedData data = RaceSavedData.get(level.getServer());
        ResourceKey<Level> dimension = level.dimension();
        applyConfig(data, gate, dimension, packet.number(), packet.channel(), packet.radius(), packet.laps());
        String cleaned = Courses.cleanName(packet.name());
        if (gate.start() && !cleaned.equals(gate.courseName)) ShipNames.filter(player, cleaned, filtered -> {
            // A filter that hides the name or fails hands on empty text: refuse it rather than clear the name.
            if (filtered.isEmpty() && !cleaned.isEmpty()) ShipManager.tell(player, "message.skydock.race_name_refused");
            // The filter answers later: name the gate only if it is still the same start gate and the player may still change it.
            else if (level.getBlockEntity(pos) == gate && !gate.isRemoved() && gate.start() && ShipManager.shares(player, gate.owner, gate.team)) {
                applyName(data, gate, dimension, filtered);
                updated(level, pos);
                sendBoard(player, pos);
            }
        });
        updated(level, pos);
        sendBoard(player, pos);
    }

    /** Clamps and writes the settings to the gate, its registry entry and, for a start gate, its course; true when anything changed. */
    static boolean applyConfig(RaceSavedData data, GateBlockEntity gate, ResourceKey<Level> dimension, int number, int channel, int radius, int laps) {
        int n = Courses.clampNumber(number), c = Courses.clampChannel(channel), r = Courses.clampRadius(radius), l = gate.start() ? Courses.clampLaps(laps) : 1;
        boolean changed = n != gate.number || c != gate.channel || r != gate.radius || l != gate.laps;
        gate.number = n; gate.channel = c; gate.radius = r; gate.laps = l;
        if (changed) {
            gate.setChanged();
            if (gate.owner != null) data.addGate(gate.gate(dimension));
        }
        if (gate.start()) {
            Optional<RaceSavedData.Course> course = data.courseAt(GlobalPos.of(dimension, gate.getBlockPos()), gate.owner);
            if (course.isPresent() && (course.get().channel != c || course.get().laps != l)) {
                course.get().channel = c; course.get().laps = l;
                data.setDirty();
                changed = true;
            }
        }
        return changed;
    }

    /** Names a start gate and its course. */
    static void applyName(RaceSavedData data, GateBlockEntity gate, ResourceKey<Level> dimension, String name) {
        String cleaned = Courses.cleanName(name);
        gate.courseName = cleaned;
        gate.setChanged();
        data.courseAt(GlobalPos.of(dimension, gate.getBlockPos()), gate.owner).ifPresent(course -> {
            if (course.name.equals(cleaned)) return;
            course.name = cleaned;
            data.setDirty();
        });
    }

    /** Clears a course's boards, layout and ghosts; medals stay won. {@code ghosts} is null when the course has no ghost file. */
    static boolean reset(RaceSavedData data, RaceGhosts ghosts, UUID course) {
        RaceSavedData.Course c = data.courses.get(course);
        if (c == null) return false;
        c.reset();
        if (ghosts != null) ghosts.clear();
        data.setDirty();
        return true;
    }

    /** The operators' rename: the name is cleaned but not filtered. */
    static boolean rename(RaceSavedData data, GlobalPos start, String raw) {
        Optional<RaceSavedData.Course> course = data.courseAt(start);
        if (course.isEmpty()) return false;
        course.get().name = Courses.cleanName(raw);
        data.setDirty();
        return true;
    }

    /** The gate screen's Reset: the start gate's owner only. */
    public static void resetFromMenu(ServerPlayer player, GateMenu menu) {
        ServerLevel level = player.serverLevel();
        if (!menu.stillValid(player) || !(level.getBlockEntity(menu.gate) instanceof GateBlockEntity gate) || !gate.start()) return;
        if (!player.getUUID().equals(gate.owner)) { ShipManager.tell(player, "message.skydock.race_not_owner"); return; }
        RaceSavedData data = RaceSavedData.get(level.getServer());
        Optional<RaceSavedData.Course> course = data.courseAt(GlobalPos.of(level.dimension(), menu.gate), gate.owner);
        if (course.isEmpty()) return;
        UUID id = course.get().id;
        reset(data, RaceGhosts.peek(level.getServer(), id), id);
        ShipManager.tell(player, "message.skydock.race_reset");
        sendBoard(player, menu.gate);
        updated(level, menu.gate);
    }

    // ---- commands ----

    /** {@code /skydock race list}: every course with its start, owner, status and board rows. */
    public static int commandList(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        RaceSavedData data = RaceSavedData.get(server);
        Collection<RaceSavedData.Course> courses = data.courses.values();
        source.sendSuccess(() -> Component.translatable("message.skydock.race_list_header", courses.size()), false);
        for (RaceSavedData.Course course : courses) {
            Status status = status(data, course);
            int rows = course.boards.values().stream().mapToInt(List::size).sum();
            source.sendSuccess(() -> Component.translatable("message.skydock.race_list_entry", courseName(course.name), course.start.pos().toShortString(),
                    course.start.dimension().location().toString(), ownerName(server, course.owner), Component.translatable(status.key, status.arg), rows), false);
        }
        return courses.size();
    }

    /** {@code /skydock race reset <x y z>}: clears the board and ghosts of the course whose start gate is there. */
    public static int commandReset(CommandSourceStack source, BlockPos start) {
        ServerLevel level = source.getLevel();
        RaceSavedData data = RaceSavedData.get(source.getServer());
        Optional<RaceSavedData.Course> course = data.courseAt(GlobalPos.of(level.dimension(), start));
        if (course.isEmpty()) { source.sendFailure(Component.translatable("message.skydock.race_no_course", start.toShortString())); return 0; }
        UUID id = course.get().id;
        reset(data, RaceGhosts.peek(source.getServer(), id), id);
        if (level.isLoaded(start)) updated(level, start);
        source.sendSuccess(() -> Component.translatable("message.skydock.race_reset"), true);
        return 1;
    }

    /** {@code /skydock race rename <x y z> <name>}: renames the course whose start gate is there, without the chat filter. */
    public static int commandRename(CommandSourceStack source, BlockPos start, String name) {
        ServerLevel level = source.getLevel();
        RaceSavedData data = RaceSavedData.get(source.getServer());
        GlobalPos at = GlobalPos.of(level.dimension(), start);
        if (!rename(data, at, name)) { source.sendFailure(Component.translatable("message.skydock.race_no_course", start.toShortString())); return 0; }
        String renamed = data.courseAt(at).map(c -> c.name).orElse("");
        if (level.isLoaded(start) && level.getBlockEntity(start) instanceof GateBlockEntity gate && gate.start()) {
            gate.courseName = renamed;
            gate.setChanged();
            updated(level, start);
        }
        source.sendSuccess(() -> Component.translatable("message.skydock.race_renamed", courseName(renamed)), true);
        return 1;
    }

    // ---- helpers ----

    /** A course's name for chat, or "an unnamed course". */
    private static Object courseName(String name) {
        return name.isEmpty() ? Component.translatable("message.skydock.race_unnamed") : name;
    }

    private static String ownerName(MinecraftServer server, UUID owner) {
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online != null) return online.getScoreboardName();
        var cache = server.getProfileCache();
        return cache == null ? owner.toString() : cache.get(owner).map(com.mojang.authlib.GameProfile::getName).orElse(owner.toString());
    }

    /** Sends the gate's update tag to the players tracking it. */
    private static void updated(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
    }
}
