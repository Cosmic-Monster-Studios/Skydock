package dev.skydock.client;

import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.part.SmokestackBlock;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * Pure rules behind engine and smokestack effects: colours by engine kind, smoke by era, emission rates, emitter points, engine and wind
 * sound, the conduit glow pulse and the speed pennant's streamer.
 */
public final class EffectMath {
    public static final int AMBER = 0xE8A63A, COPPER = 0xD9733B, BLUE_WHITE = 0x9FD8FF, VIOLET = 0xB36BFF;
    /** FLANK extras, per second: large smoke per steam-era exhaust, and one plume per stack top. */
    public static final double LARGE_SMOKE_RATE = 3;
    static final double PLUME_RATE = 1;
    private static final double ENGINE_FLANK_RATE = 12, STACK_FLANK_RATE = 10, FULL_RATE = 8, IDLE_RATE = 1;
    /** How far outside its cell's centre a puff starts. */
    private static final double PUFF_OFFSET = .55;
    /** Engine loops carry 48 blocks (their sounds.json range); at most six engines play, each layer fading over 10 ticks. */
    public static final int ENGINE_RANGE = 48, MAX_ENGINE_LOOPS = 6, FADE_TICKS = 10;
    /** The chance per tick that a heard, burning aether drive chimes: about one every 20 s. */
    public static final double CHIME_CHANCE = 1 / 400.0;
    private static final double WIND_SILENT = 2, WIND_FULL = 12;
    /** The conduit pulse: 1.5 Hz, crests six conduits apart, at most 128 glowing conduits per ship. */
    public static final double PULSE_HZ = 1.5, PULSE_SPACING = 6;
    public static final int MAX_GLOWING = 128;
    /** The dimmest a lit conduit glows, as a share of the engine's colour, so the pulse's trough never goes near black. */
    public static final double CONDUIT_FLOOR = .6;
    /** The streamer: 1.4 blocks long at full stretch in 7 segments, hung from the finial at the top of the mast. */
    public static final double PENNANT_LENGTH = 1.4;
    public static final int PENNANT_SEGMENTS = 7;
    public static final Vec3 PENNANT_FINIAL = new Vec3(.5, .9375, .5);
    /** Speed in b/s at full stretch and level flight, at 6 Hz flutter; the rest droop; the tip's sideways sway. */
    private static final double PENNANT_FULL = 8, FLUTTER_FULL = 12, REST_DROOP = Math.toRadians(60), SWAY = .08;
    /** Horizontal airflow in b/t: at or below {@code STILL_AIR} the streamer trails along FACING, from {@code FULL_AIR} against the airflow, and between the two its yaw blends. */
    public static final double STILL_AIR = .025, FULL_AIR = .1;
    /** The most blocks an engine's smoke is carried up its uptake to the mouth. */
    public static final int UPTAKE_REACH = 32;
    private EffectMath() {}

    /**
     * How many blocks the smoke of an engine emitter in hull cell {@code cell} rises before it shows: up its open uptake to the mouth. Going
     * up the shaft from the emitter, open space under the deck is passed through; from the first level walled by a hull block among the
     * eight cells round the shaft (the deck it opens through, then the funnel), the uptake runs on while every level is walled, and the
     * mouth is the first level that is not, so the smoke leaves a funnel at its top rather than starting inside it or under the deck. It
     * never rises past the last open cell of the shaft; 0 when the emitter's own cell is taken or nothing walls the shaft within reach.
     * {@code solid} says whether a hull cell holds a block.
     */
    public static int uptakeRise(Predicate<BlockPos> solid, BlockPos cell) {
        boolean walled = false;
        for (int up = 0; up <= UPTAKE_REACH; up++) {
            BlockPos c = cell.above(up);
            if (solid.test(c)) return walled ? Math.max(0, up - 1) : 0;
            boolean round = false;
            for (int dx = -1; dx <= 1 && !round; dx++)
                for (int dz = -1; dz <= 1 && !round; dz++)
                    round = (dx != 0 || dz != 0) && solid.test(c.offset(dx, 0, dz));
            if (walled && !round) return up;
            walled |= round;
        }
        return walled ? UPTAKE_REACH : 0;
    }

    public enum Smoke { SOOT, STEAM, SPARK }

    public static int kindColour(EngineKind kind) {
        return switch (kind) {
            case BRASS, STEAM_SMALL -> AMBER;
            case COMPOUND, STEAM_MEDIUM -> COPPER;
            case TURBINE, OIL_TURBINE -> BLUE_WHITE;
            case AETHER, AETHER_DRIVE -> VIOLET;
        };
    }
    public static Smoke smoke(Era era) {
        return switch (era) { case STEAM -> Smoke.SOOT; case TURBINE -> Smoke.STEAM; case AETHER -> Smoke.SPARK; };
    }
    /** What a smokestack gives off: soot when any steam engine is aboard, else steam for turbines, else nothing. */
    static Smoke stackSmoke(Set<Era> eras) {
        return eras.contains(Era.STEAM) ? Smoke.SOOT : eras.contains(Era.TURBINE) ? Smoke.STEAM : null;
    }
    /** FLANK as a client sees it: powered, not cruising, telegraph at FLANK. */
    static boolean flank(int telegraph, boolean cruise, boolean powered) { return powered && !cruise && telegraph == Telegraph.FLANK; }

    /** Puffs a second from one old-engine exhaust. */
    public static double engineSmokeRate(boolean fuelled, boolean powered, double output, boolean flank) {
        return rate(fuelled, powered, output, flank, ENGINE_FLANK_RATE);
    }
    /** Puffs a second from one stack top. */
    static double stackRate(boolean fuelled, boolean powered, double output, boolean flank) {
        return rate(fuelled, powered, output, flank, STACK_FLANK_RATE);
    }
    /** None unless fuelled; one a second idling; 8 × |output| (at least 1) while powered; {@code flankRate} at FLANK. */
    private static double rate(boolean fuelled, boolean powered, double output, boolean flank, double flankRate) {
        if (!fuelled) return 0;
        if (!powered) return IDLE_RATE;
        if (flank) return flankRate;
        return Math.max(IDLE_RATE, FULL_RATE * Math.abs(output));
    }

    /** One old-engine exhaust: a point in block space, the way it blows, and the era of the engine. */
    record Puff(Vec3 point, Direction direction, Era era) {}
    /** Every effect source of a hull, in block space; {@code eras} holds the era of every engine aboard, old or formed. */
    record Emitters(List<Puff> exhausts, List<Vec3> stackTops, Set<Era> eras) {}
    /** How blocks are recognised; {@code formed} is a multiblock controller's {@code FORMED} value, 0 for any other block. */
    record Parts(Predicate<BlockState> oldEngine, Predicate<BlockState> anyEngine, Predicate<BlockState> stack,
                 Function<BlockState, EngineKind> kind, ToIntFunction<BlockState> formed) {
        static Parts skydock() {
            return new Parts(s -> s.is(SkydockBlocks.ENGINES), HullStats.Classifier.TAGS::engine, s -> s.getBlock() instanceof SmokestackBlock,
                    HullStats.Classifier.TAGS::kind, s -> s.hasProperty(EngineControllerBlock.FORMED) ? s.getValue(EngineControllerBlock.FORMED) : 0);
        }
    }

    /**
     * Where a hull smokes. An old engine puffs from its rear face when that cell is open, else from its top when the cell above is
     * open, else not at all. A stack smokes only from a segment whose cell above is open. Open means air, or outside the hull.
     */
    static Emitters emitters(Map<BlockPos, BlockState> blocks, Parts parts) {
        List<Puff> exhausts = new ArrayList<>(); List<Vec3> stackTops = new ArrayList<>(); Set<Era> eras = EnumSet.noneOf(Era.class);
        for (Map.Entry<BlockPos, BlockState> cell : blocks.entrySet()) {
            BlockPos pos = cell.getKey(); BlockState state = cell.getValue();
            if (parts.anyEngine().test(state)) eras.add(parts.kind().apply(state).era());
            if (parts.oldEngine().test(state)) {
                Optional<Direction> facing = state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING);
                if (facing.isPresent()) {
                    Direction rear = facing.get().getOpposite();
                    Direction out = open(blocks, pos.relative(rear)) ? rear : open(blocks, pos.above()) ? Direction.UP : null;
                    if (out != null) exhausts.add(new Puff(puffPoint(pos, out), out, parts.kind().apply(state).era()));
                }
            }
            if (parts.stack().test(state) && open(blocks, pos.above())) stackTops.add(puffPoint(pos, Direction.UP));
        }
        return new Emitters(List.copyOf(exhausts), List.copyOf(stackTops), Collections.unmodifiableSet(eras));
    }
    private static boolean open(Map<BlockPos, BlockState> blocks, BlockPos pos) {
        BlockState state = blocks.get(pos);
        return state == null || state.isAir();
    }
    private static Vec3 puffPoint(BlockPos pos, Direction out) {
        return Vec3.atCenterOf(pos).add(out.getStepX() * PUFF_OFFSET, out.getStepY() * PUFF_OFFSET, out.getStepZ() * PUFF_OFFSET);
    }

    /** The sounds an engine loops, base layer first; {@code formed} is the controller's size, 0 for an old engine. */
    public static List<String> layers(EngineKind kind, int formed) {
        return switch (kind) {
            case BRASS, COMPOUND, STEAM_SMALL -> List.of("engine.steam.fire");
            case STEAM_MEDIUM -> List.of("engine.steam.fire", "engine.steam.governor");
            case TURBINE -> List.of("engine.turbine.run_medium");
            case OIL_TURBINE -> formed == 2 ? List.of("engine.turbine.run_large", "engine.turbine.oil_burner", "engine.turbine.lp_whine")
                    : List.of("engine.turbine.run_medium", "engine.turbine.oil_burner");
            case AETHER, AETHER_DRIVE -> List.of("engine.aether.hum");
        };
    }
    /** Whether a layer rises in pitch with power; the fire, the governor and the oil burner keep their recorded speed. */
    public static boolean pitched(String layer) {
        return switch (layer) {
            case "engine.turbine.run_medium", "engine.turbine.run_large", "engine.turbine.lp_whine", "engine.aether.hum" -> true;
            default -> false;
        };
    }
    /** 0.25 idling up to 1 at full output, astern as loud as ahead. */
    public static double engineVolume(double output) { return .25 + .75 * Math.min(1, Math.abs(output)); }
    public static double layerPitch(String layer, double output) { return pitched(layer) ? .85 + .3 * Math.min(1, Math.abs(output)) : 1; }
    /** Silent below 2 b/s, then (speed ÷ 12)^1.5, full from 12 b/s. */
    public static double windVolume(double speedBps) {
        return speedBps < WIND_SILENT ? 0 : Math.min(1, Math.pow(speedBps / WIND_FULL, 1.5));
    }
    public static double windPitch(double speedBps) { return .8 + speedBps / 30; }
    /** A loop's share of its last volume, {@code ticksUnpowered} ticks after its fade began. */
    public static double loopFade(int ticksUnpowered) { return Math.clamp(1 - ticksUnpowered / (double) FADE_TICKS, 0, 1); }

    /** The engines heard: the powered ones within {@link #ENGINE_RANGE}, nearest first, at most {@link #MAX_ENGINE_LOOPS}. */
    public static <T> List<T> loudest(Collection<T> engines, ToDoubleFunction<T> distance, Predicate<T> powered) {
        record Heard<T>(T engine, double distance) {}
        List<Heard<T>> heard = new ArrayList<>();
        for (T engine : engines) {
            if (!powered.test(engine)) continue;
            double d = distance.applyAsDouble(engine);
            if (d <= ENGINE_RANGE) heard.add(new Heard<>(engine, d));
        }
        heard.sort(Comparator.comparingDouble(Heard::distance));
        List<T> out = new ArrayList<>(Math.min(heard.size(), MAX_ENGINE_LOOPS));
        for (int i = 0; i < heard.size() && i < MAX_ENGINE_LOOPS; i++) out.add(heard.get(i).engine());
        return out;
    }
    /** This tick's loops: the heard engines that play, resumed or started, nearest first, and the playing engines that fade. */
    record LoopPlan<K>(List<K> play, List<K> fade) {}
    /**
     * Every engine still playing keeps its slot, a fading one included, so at most {@link #MAX_ENGINE_LOOPS} engines ever play. A heard
     * engine already playing resumes; a newly heard one starts only while a slot is free, nearest first. Playing engines not heard fade.
     */
    static <K> LoopPlan<K> loopPlan(List<K> heard, Set<K> playing) {
        Set<K> heardSet = new HashSet<>(heard);
        List<K> fade = new ArrayList<>();
        for (K engine : playing) if (!heardSet.contains(engine)) fade.add(engine);
        List<K> play = new ArrayList<>();
        int used = playing.size();
        for (K engine : heard) {
            if (playing.contains(engine)) play.add(engine);
            else if (used < MAX_ENGINE_LOOPS) { play.add(engine); used++; }
        }
        return new LoopPlan<>(List.copyOf(play), List.copyOf(fade));
    }
    /** Whether a heard engine chimes this tick: only a burning aether drive, never the old Aether Drive. */
    public static boolean chimes(EngineKind kind, boolean powered, double roll) {
        return kind == EngineKind.AETHER_DRIVE && powered && roll < CHIME_CHANCE;
    }
    /** A glow's strength: 0 while not POWERED, else 0.2 + 0.8 × min(1, |output|), so a ship that is only turning glows faintly. */
    public static double glowLevel(boolean powered, double output) { return powered ? .2 + .8 * Math.min(1, Math.abs(output)) : 0; }
    /** A conduit's brightness {@code hops} conduits from an engine: the glow × (0.4 + 0.6 × a wave running outward at {@link #PULSE_HZ}). */
    public static double conduitGlow(boolean powered, double output, int hops, double timeTicks) {
        double wave = .5 + .5 * Math.cos(2 * Math.PI * (timeTicks / 20 * PULSE_HZ - hops / PULSE_SPACING));
        return glowLevel(powered, output) * (.4 + .6 * wave);
    }
    /**
     * A conduit's glow colour: the engine's colour dimmed to {@code glow}, never below {@link #CONDUIT_FLOOR} nor above full, so the
     * pulse dims and brightens without changing hue.
     */
    public static int conduitTint(int kindColour, double glow) {
        double k = Math.clamp(glow, CONDUIT_FLOOR, 1);
        int rgb = 0;
        for (int shift = 16; shift >= 0; shift -= 8) rgb |= (int) Math.round((kindColour >> shift & 0xFF) * k) << shift;
        return rgb;
    }
    /**
     * Each conduit's distance in conduits from the nearest engine: 0 beside an engine, then a breadth-first walk over face-adjacent
     * conduits. At most {@code cap} conduits are assigned, nearest first; conduits joined to no engine are absent.
     */
    public static Map<BlockPos, Integer> hops(Set<BlockPos> conduits, Set<BlockPos> engines, int cap) {
        Map<BlockPos, Integer> hops = new HashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos engine : engines) {
            for (Direction face : Direction.values()) {
                if (hops.size() >= cap) return hops;
                BlockPos next = engine.relative(face);
                if (conduits.contains(next) && hops.putIfAbsent(next, 0) == null) queue.add(next);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll(); int hop = hops.get(at) + 1;
            for (Direction face : Direction.values()) {
                if (hops.size() >= cap) return hops;
                BlockPos next = at.relative(face);
                if (conduits.contains(next) && hops.putIfAbsent(next, hop) == null) queue.add(next);
            }
        }
        return hops;
    }

    /**
     * The streamer's trail direction as a yaw (x = sin, z = cos): along {@code facing} in still air, against the horizontal airflow (b/t)
     * from {@link #FULL_AIR}, and between {@link #STILL_AIR} and {@code FULL_AIR} turned the short way from one to the other, so a
     * slowing ship's pennant swings round instead of jumping.
     */
    public static double trailYaw(Direction facing, Vec3 airflow) {
        double still = Math.atan2(facing.getStepX(), facing.getStepZ());
        double horizontal = Math.sqrt(airflow.x * airflow.x + airflow.z * airflow.z);
        double share = Math.clamp((horizontal - STILL_AIR) / (FULL_AIR - STILL_AIR), 0, 1);
        if (share == 0) return still;
        double turn = Math.atan2(-airflow.x, -airflow.z) - still;
        turn = Math.IEEEremainder(turn, 2 * Math.PI);
        return still + share * turn;
    }
    /** The streamer's share of its full length: 40 % at rest, full from 8 b/s. */
    public static double pennantLength(double speedBps) { return .4 + .6 * Math.min(1, speedBps / PENNANT_FULL); }
    /** Flutter cycles a second: 1 at rest, 6 from 12 b/s. */
    public static double flutterHz(double speedBps) { return 1 + 5 * Math.min(1, speedBps / FLUTTER_FULL); }
    /**
     * The streamer's joints, the finial first and the tip last, relative to the cell's lower north-west corner. It trails along
     * {@link #trailYaw}, droops 60° at rest and flies level from 8 b/s, and each joint sways
     * sideways with the flutter phase {@code flutterCycles} (in cycles, accumulated by the caller), up to 0.08 block at the tip.
     */
    public static List<Vec3> pennantPoints(Direction facing, Vec3 airflow, double speedBps, double flutterCycles) {
        double yaw = trailYaw(facing, airflow), tx = Math.sin(yaw), tz = Math.cos(yaw);
        double speed = Math.max(0, speedBps);
        double droop = REST_DROOP * (1 - Math.min(1, speed / PENNANT_FULL));
        double segment = PENNANT_LENGTH * pennantLength(speed) / PENNANT_SEGMENTS;
        double along = segment * Math.cos(droop), down = segment * Math.sin(droop);
        List<Vec3> points = new ArrayList<>(PENNANT_SEGMENTS + 1);
        for (int i = 0; i <= PENNANT_SEGMENTS; i++) {
            double side = SWAY * i / PENNANT_SEGMENTS * Math.sin(2 * Math.PI * flutterCycles - .9 * i);
            points.add(PENNANT_FINIAL.add(tx * along * i - tz * side, -down * i, tz * along * i + tx * side));
        }
        return List.copyOf(points);
    }
}
