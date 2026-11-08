package dev.skydock.client.part;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.engine.EngineShape;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A formed engine's motion, free of any level: crank speed by drive state, its bounded change, chuff crossings, the slider-crank gear
 * of the steam rigs, the facing turn, the render reach and the glow's brightness. Rigs are read from the slicer's
 * {@code skydock_emitters/<id>.json}; positions there are pixels in the engine frame (the controller facing south, the origin at the
 * controller cell's lower north-west corner). A crank angle of 0 is the pose the rig was authored in.
 */
public final class EngineMotion {
    /** Crank speeds in rev/s: idling, the running range over |output|, FLANK; and the largest change in rev/s per second. */
    static final double IDLE = .3, RUN = 1.7, FLANK = 2.4, ACCEL = 1.2;
    /** Phase is kept within this many turns; every rig speed and scroll cycle count turns a whole number of times in it. */
    static final double WRAP = 4;
    /** Glow brightness at STOP (lit, idling) and at FULL. */
    static final double DIM = .4;
    private static final Map<String, Rig> RIGS = new ConcurrentHashMap<>();
    private EngineMotion() {}

    /** Crank speed wanted, rev/s: 0 unlit, idling unless powered, else with |output| (FLANK fastest), reversed astern. */
    static double targetRevs(boolean lit, boolean powered, double output, boolean flank) {
        if (!lit) return 0;
        if (!powered) return IDLE;
        double revs = flank ? FLANK : IDLE + RUN * Math.min(1, Math.abs(output));
        return output < 0 ? -revs : revs;
    }
    /** {@code revs} moved toward {@code target} by at most {@link #ACCEL} rev/s per second over {@code seconds}. */
    static double approach(double revs, double target, double seconds) {
        double step = ACCEL * seconds;
        return revs + Math.clamp(target - revs, -step, step);
    }
    /** How many of {@code perTurn} evenly spaced marks per turn the phase (in turns) passed going from {@code before} to {@code after}. */
    static int crossings(double phaseBefore, double phaseAfter, int perTurn) {
        if (perTurn <= 0) return 0;
        return (int) Math.abs(Math.floor(phaseAfter * perTurn) - Math.floor(phaseBefore * perTurn));
    }
    /** The turn from the engine frame (controller facing south) to a controller facing {@code facing}, as the body blockstates' {@code y}. */
    static Quaternionf facingTurn(Direction facing) {
        return Axis.YP.rotationDegrees(-facing.toYRot());
    }
    /** A crosshead's height over mid-stroke at crank angle {@code phaseDeg} (0 at the top), for a crank {@code crankThrow} and a rod {@code rod}. */
    static double slider(double phaseDeg, double crankThrow, double rod) {
        double t = Math.toRadians(phaseDeg), s = crankThrow * Math.sin(t);
        return crankThrow * Math.cos(t) + Math.sqrt(rod * rod - s * s) - rod;
    }
    /** The connecting rod's lean from upright at crank angle {@code phaseDeg}, in degrees. */
    static double conrodAngle(double phaseDeg, double crankThrow, double rod) {
        return Math.toDegrees(Math.asin(crankThrow * Math.sin(Math.toRadians(phaseDeg)) / rod));
    }
    /** A valve rod's offset: {@code crankThrow × sin(turn + phase)}. */
    static double slide(double turnDeg, double phaseDeg, double crankThrow) {
        return crankThrow * Math.sin(Math.toRadians(turnDeg + phaseDeg));
    }
    /** The blocks a formed engine reaches from its controller cell along any axis, in any facing: the render box's inflation. */
    public static int reach(EngineShape shape) {
        int reach = 0;
        for (EngineShape.Cell c : shape.cells())
            reach = Math.max(reach, Math.max(Math.abs(c.offset().getX()), Math.max(Math.abs(c.offset().getY()), Math.abs(c.offset().getZ()))));
        return reach;
    }
    /** The glow's brightness: off when not lit, {@link #DIM} idling or at STOP, full at FULL and FLANK. */
    static double brightness(boolean lit, boolean powered, double output) {
        if (!lit) return 0;
        return powered ? DIM + (1 - DIM) * Math.min(1, Math.abs(output)) : DIM;
    }
    /** Smooth value noise in 0..1 over {@code t}, one stream per {@code seed}. */
    static double noise(double t, int seed) {
        double f = Math.floor(t), u = t - f;
        u = u * u * (3 - 2 * u);
        double a = hash((long) f, seed), b = hash((long) f + 1, seed);
        return a + (b - a) * u;
    }
    private static double hash(long n, int seed) {
        long h = n * 0x9E3779B97F4A7C15L + seed * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    /**
     * Applies {@code piece}'s motion at {@code turns} crank turns to {@code poses}, in engine pixels: a spin turns about its pivot by
     * its speed, a piston rides its crank's slider, a conrod rides with it and leans, a slide follows the crank's sine, a scroll moves
     * {@code distance} per cycle and starts over.
     */
    static void move(PoseStack poses, Piece piece, Rig rig, double turns) {
        double own = turns * piece.speed;
        double crankDeg = 360 * turns * (piece.crank == null ? 1 : rig.speedOf(piece.crank));
        switch (piece.kind) {
            case "spin" -> rotate(poses, piece.axis, piece.pivot, 360 * own);
            case "piston" -> shift(poses, piece.axis, slider(crankDeg + piece.phase, piece.crankThrow, piece.rod) - piece.crankThrow);
            case "conrod" -> {
                // The cylinders stand upright, so the small end rides up and down with the crosshead and the rod leans about it.
                shift(poses, 'y', slider(crankDeg + piece.phase, piece.crankThrow, piece.rod) - piece.crankThrow);
                rotate(poses, piece.axis, piece.pivot, -conrodAngle(crankDeg + piece.phase, piece.crankThrow, piece.rod));
            }
            case "slide" -> shift(poses, piece.axis, slide(crankDeg, piece.phase, piece.crankThrow));
            case "scroll" -> {
                double cycle = own * piece.cycles;
                shift(poses, piece.axis, piece.distance * (cycle - Math.floor(cycle)));
            }
            default -> {}
        }
    }
    private static void shift(PoseStack poses, char axis, double by) {
        float d = (float) by;
        poses.translate(axis == 'x' ? d : 0, axis == 'y' ? d : 0, axis == 'z' ? d : 0);
    }
    private static void rotate(PoseStack poses, char axis, Vector3f pivot, double degrees) {
        Vector3f at = pivot == null ? new Vector3f() : pivot;
        poses.translate(at.x, at.y, at.z);
        poses.mulPose((axis == 'x' ? Axis.XP : axis == 'y' ? Axis.YP : Axis.ZP).rotationDegrees((float) degrees));
        poses.translate(-at.x, -at.y, -at.z);
    }

    /** One moving piece of a rig: {@code body} and {@code glow} say whether {@code <engine>_<id>} and {@code <engine>_<id>_glow} exist. */
    public record Piece(String id, String kind, char axis, Vector3f pivot, Vector3f origin, double speed, String crank, double phase,
                        double crankThrow, double rod, double distance, double cycles, float scale, boolean body, boolean glow) {}
    /** A particle source: {@code at} and {@code dir} in engine pixels and directions, {@code rate} a per-tick chance at full output. */
    public record Emitter(String name, String kind, Vector3f at, Vector3f dir, double rate) {}
    /** The static glow piece's frame: model pixels map to engine pixels as {@code origin + scale × m}. */
    public record Glow(Vector3f origin, float scale) {}
    /** One engine's rig: its chuffs per turn, moving pieces, glow and emitters. */
    public record Rig(int chuffs, List<Piece> pieces, Glow glow, List<Emitter> emitters) {
        public Piece piece(String id) {
            for (Piece p : pieces) if (p.id.equals(id)) return p;
            return null;
        }
        double speedOf(String id) {
            Piece p = piece(id);
            return p == null ? 1 : p.speed;
        }
    }

    /** The rig of engine {@code id}, read once from the classpath (it must match the baked piece models). */
    public static Rig rig(String id) { return RIGS.computeIfAbsent(id, EngineMotion::load); }

    private static Rig load(String id) {
        String file = "/assets/skydock/skydock_emitters/" + id + ".json";
        try (InputStream in = EngineMotion.class.getResourceAsStream(file)) {
            if (in == null) throw new IllegalStateException("missing engine rig " + file);
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
    static Rig parse(JsonObject json) {
        List<Piece> pieces = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray("pieces")) {
            JsonObject p = e.getAsJsonObject();
            pieces.add(new Piece(p.get("id").getAsString(), p.get("kind").getAsString(), p.has("axis") ? p.get("axis").getAsString().charAt(0) : 'y',
                    p.has("pivot") ? vector(p.getAsJsonArray("pivot")) : null, vector(p.getAsJsonArray("origin")), number(p, "speed", 1),
                    p.has("crank") ? p.get("crank").getAsString() : null, number(p, "phase", 0), number(p, "throw", 0), number(p, "rod", 1),
                    number(p, "distance", 0), number(p, "cycles", 1), (float) number(p, "scale", 1),
                    !p.has("body") || p.get("body").getAsBoolean(), p.has("glow") && p.get("glow").getAsBoolean()));
        }
        Glow glow = null;
        if (json.has("glow") && json.get("glow").isJsonObject()) {
            JsonObject g = json.getAsJsonObject("glow");
            glow = new Glow(vector(g.getAsJsonArray("origin")), (float) number(g, "scale", 1));
        }
        List<Emitter> emitters = new ArrayList<>();
        if (json.has("emitters")) for (JsonElement e : json.getAsJsonArray("emitters")) {
            JsonObject m = e.getAsJsonObject();
            emitters.add(new Emitter(m.get("name").getAsString(), m.get("kind").getAsString(), vector(m.getAsJsonArray("at")), vector(m.getAsJsonArray("dir")),
                    number(m, "rate", 0)));
        }
        return new Rig(json.has("chuffs") ? json.get("chuffs").getAsInt() : 0, List.copyOf(pieces), glow, List.copyOf(emitters));
    }
    private static Vector3f vector(JsonArray a) { return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()); }
    private static double number(JsonObject o, String key, double fallback) { return o.has(key) ? o.get(key).getAsDouble() : fallback; }
}
