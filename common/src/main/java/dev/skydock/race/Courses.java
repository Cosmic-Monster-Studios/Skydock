package dev.skydock.race;

import dev.skydock.ship.ShipNames;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Pure course rules: which gates make a course, whether it can be raced, and its fingerprint, length and turning. */
public final class Courses {
    public static final int RANGE = 2048, MAX_NUMBER = 32, CHANNELS = 16, MAX_COURSES = 16, MAX_NAME = 24, MAX_LAPS = 5;
    private static final long FNV_OFFSET = 0xcbf29ce484222325L, FNV_PRIME = 0x100000001b3L;
    private Courses() {}

    /** What a gate block is: the one start gate of a course, or a numbered ring. */
    public enum Role {
        START, RING;
        public String key() { return this == START ? "start" : "ring"; }
        public static Optional<Role> parse(String value) {
            for (Role r : values()) if (r.key().equals(value)) return Optional.of(r);
            return Optional.empty();
        }
    }

    /** One placed gate; the team is the owner's team at placement. */
    public record Gate(GlobalPos pos, UUID owner, String team, Role role, int channel, int number, int radius, Direction facing) {
        public Vec3 centre() { return RaceGeometry.centre(pos.pos(), radius); }
    }

    /** A course's lap (the start gate, then ring gates by number), or the reason it cannot be raced. */
    public record Assembly(List<Gate> lap, String problem, int problemArg) {
        public boolean raceable() { return problem.isEmpty(); }
    }

    /** Same owner, or the same non-empty team stored at placement. */
    public static boolean sameOwner(Gate a, Gate b) {
        return a.owner().equals(b.owner()) || (!a.team().isEmpty() && a.team().equals(b.team()));
    }

    /** Gathers the start's ring gates (same dimension and channel, same owner or team, within range) and checks their numbering. */
    public static Assembly assemble(Gate start, Collection<Gate> gates, int rememberedGates) {
        List<Gate> rings = new ArrayList<>();
        for (Gate g : gates) {
            if (g.role() != Role.RING || !g.pos().dimension().equals(start.pos().dimension()) || g.channel() != start.channel() || !sameOwner(start, g)) continue;
            double dx = g.pos().pos().getX() - start.pos().pos().getX(), dz = g.pos().pos().getZ() - start.pos().pos().getZ();
            if (Math.sqrt(dx * dx + dz * dz) <= RANGE) rings.add(g);
        }
        if (rings.isEmpty()) return failure("gui.skydock.race_status_no_gates", 0);
        rings.sort(Comparator.comparingInt(Gate::number));
        Set<Integer> seen = new HashSet<>();
        for (Gate g : rings) if (!seen.add(g.number())) return failure("gui.skydock.race_status_clash", g.number());
        for (int n = 1; n <= rings.size(); n++) if (!seen.contains(n)) return failure("gui.skydock.race_status_missing", n);
        if (rings.size() < rememberedGates) return failure("gui.skydock.race_status_missing", rings.size() + 1);
        List<Gate> lap = new ArrayList<>(rings.size() + 1);
        lap.add(start);
        lap.addAll(rings);
        return new Assembly(List.copyOf(lap), "", 0);
    }

    private static Assembly failure(String problem, int arg) { return new Assembly(List.of(), problem, arg); }

    /** A 64-bit FNV-1a of the dimension, then each gate's position and radius in lap order, then the laps; stable across JVMs. */
    public static long fingerprint(List<Gate> lap, int laps) {
        long h = FNV_OFFSET;
        for (byte b : lap.getFirst().pos().dimension().location().toString().getBytes(StandardCharsets.UTF_8)) h = (h ^ (b & 0xff)) * FNV_PRIME;
        for (Gate g : lap) {
            h = fold(h, g.pos().pos().asLong());
            h = fold(h, g.radius());
        }
        return fold(h, laps);
    }

    private static long fold(long h, long value) {
        for (int i = 0; i < 8; i++) h = (h ^ ((value >>> (8 * i)) & 0xff)) * FNV_PRIME;
        return h;
    }

    /** The closed lap's length: the distances between consecutive ring centres, back to the start. */
    public static double lapLength(List<Gate> lap) {
        double sum = 0;
        for (int i = 0; i < lap.size(); i++) sum += lap.get(i).centre().distanceTo(lap.get((i + 1) % lap.size()).centre());
        return sum;
    }

    /** The total turning of the gates' facings round the closed lap, in degrees. */
    public static double headingChange(List<Gate> lap) {
        double sum = 0;
        for (int i = 0; i < lap.size(); i++)
            sum += Math.abs(Mth.wrapDegrees(lap.get((i + 1) % lap.size()).facing().toYRot() - lap.get(i).facing().toYRot()));
        return sum;
    }

    /** The lowest unused ring number in 1..32, or 1 when all are used. */
    public static int nextNumber(Collection<Integer> used) {
        for (int n = 1; n <= MAX_NUMBER; n++) if (!used.contains(n)) return n;
        return 1;
    }

    public static String cleanName(String raw) {
        String s = ShipNames.clean(Objects.requireNonNullElse(raw, ""));
        return (s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s).strip();
    }
    public static int clampNumber(int n) { return Mth.clamp(n, 1, MAX_NUMBER); }
    public static int clampChannel(int c) { return Mth.clamp(c, 0, CHANNELS - 1); }
    public static int clampRadius(int r) { return Mth.clamp(r, RaceGeometry.MIN_RADIUS, RaceGeometry.MAX_RADIUS); }
    public static int clampLaps(int l) { return Mth.clamp(l, 1, MAX_LAPS); }
}
