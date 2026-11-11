package dev.skydock.race;

import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The race server: keeps the gate registry and course records in step with the gate blocks. */
public final class Races {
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
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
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
}
