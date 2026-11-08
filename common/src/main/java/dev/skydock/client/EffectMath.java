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
import java.util.function.ToIntFunction;

/** Pure rules behind engine and smokestack effects: colours by engine kind, smoke by era, emission rates and emitter points. */
public final class EffectMath {
    public static final int AMBER = 0xE8A63A, COPPER = 0xD9733B, BLUE_WHITE = 0x9FD8FF, VIOLET = 0xB36BFF;
    /** FLANK extras, per second: large smoke per steam-era exhaust, and one plume per stack top. */
    public static final double LARGE_SMOKE_RATE = 3;
    static final double PLUME_RATE = 1;
    private static final double ENGINE_FLANK_RATE = 12, STACK_FLANK_RATE = 10, FULL_RATE = 8, IDLE_RATE = 1;
    /** How far outside its cell's centre a puff starts. */
    private static final double PUFF_OFFSET = .55;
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
}
