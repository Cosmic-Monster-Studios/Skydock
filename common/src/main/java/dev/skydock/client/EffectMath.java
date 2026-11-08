package dev.skydock.client;

import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import dev.skydock.block.SkydockBlocks;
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

/** Pure rules behind engine and smokestack effects: colours by engine kind, smoke by era, emission rates, emitter points and engine and wind sound. */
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
    private EffectMath() {}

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
    /** How blocks are recognised; {@code formed} is the hook for multiblock engines. */
    record Parts(Predicate<BlockState> oldEngine, Predicate<BlockState> anyEngine, Predicate<BlockState> stack,
                 Function<BlockState, EngineKind> kind, ToIntFunction<BlockState> formed) {
        static Parts skydock() {
            return new Parts(s -> s.is(SkydockBlocks.ENGINES), HullStats.Classifier.TAGS::engine, s -> s.getBlock() instanceof SmokestackBlock,
                    HullStats.Classifier.TAGS::kind, s -> 0);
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
}
