package dev.skydock.race;

import dev.architectury.registry.menu.MenuRegistry;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipNames;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The race server: keeps the gate registry and course records in step with the gate blocks, serves the gate screen and the race commands. */
public final class Races {
    /** A pilot checked in at a start gate, at that overworld game time. */
    record CheckIn(GlobalPos start, long tick) {}

    /** The latest check-in of each player; never saved. */
    static final Map<UUID, CheckIn> CHECK_INS = new HashMap<>();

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
            if (gate.owner != null && data.courseAt(at).isEmpty()) {
                RaceSavedData.Course course = open(server, data, at, gate.owner, gate.team);
                if (course != null) {
                    course.channel = gate.channel; course.name = gate.courseName; course.laps = gate.laps;
                    data.setDirty();
                }
            }
            CHECK_INS.put(player.getUUID(), new CheckIn(at, server.overworld().getGameTime()));
            ShipManager.tell(player, "message.skydock.race_checked_in", courseName(gate.courseName));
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
        Optional<RaceSavedData.Course> found = data.courseAt(at);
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
        Courses.Gate start = data.gates.get(course.start);
        if (start == null || start.role() != Courses.Role.START) return new Status("message.skydock.race_list_start_missing", 0, 0, false);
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
        RaceSavedData data = RaceSavedData.get(level.getServer());
        ResourceKey<Level> dimension = level.dimension();
        applyConfig(data, gate, dimension, packet.number(), packet.channel(), packet.radius(), packet.laps());
        String cleaned = Courses.cleanName(packet.name());
        if (gate.start() && !cleaned.equals(gate.courseName)) ShipNames.filter(player, cleaned, filtered -> {
            // A filter that hides the name or fails hands on empty text: refuse it rather than clear the name.
            if (filtered.isEmpty() && !cleaned.isEmpty()) ShipManager.tell(player, "message.skydock.race_name_refused");
            else if (level.getBlockEntity(pos) instanceof GateBlockEntity current && current.start()) {
                applyName(data, current, dimension, filtered);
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
            Optional<RaceSavedData.Course> course = data.courseAt(GlobalPos.of(dimension, gate.getBlockPos()));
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
        data.courseAt(GlobalPos.of(dimension, gate.getBlockPos())).ifPresent(course -> {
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
        Optional<RaceSavedData.Course> course = data.courseAt(GlobalPos.of(level.dimension(), menu.gate));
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
