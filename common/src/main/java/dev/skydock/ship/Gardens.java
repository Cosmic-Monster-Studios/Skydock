package dev.skydock.ship;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/** Only tagged crop cells random-tick aboard a ship: the shipyard is never ticked by the world's own random ticks, so crops would otherwise stand still in flight. */
public final class Gardens {
    /** Ticks between garden passes for one ship. */
    public static final int PERIOD = 200;
    /** The most garden cells a ship tracks. */
    public static final int MAX_CELLS = 2048;
    /** How near a player must be for a garden to grow: {@link ShipSleep#ATTEND_RANGE}, the attend check the ship tick reuses. */
    public static final int RANGE = 64;
    /** Random-tick calls per cell per pass, at most. */
    static final int MAX_DRAWS = 2;
    static final Predicate<BlockState> TAG = s -> s.is(SkydockBlocks.SHIP_GARDEN);

    /** {@code skydockShipGardens}: crops aboard a launched ship grow while a player is near. */
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
            GameRules.register("skydockShipGardens", GameRules.Category.MISC, GameRules.BooleanValue.create(true));

    private Gardens() {}

    /** Registers the gamerule by loading this class. */
    public static void init() {}

    /** The garden pass for one ship on one of its once-a-second ticks, after {@code unattendedTicks} was updated. Cheapest checks first. */
    public static void tick(MinecraftServer server, ServerLevel yard, Ship ship, long tick) {
        if (yard == null || ship.dormant || ship.yardLost || !due(tick, ship.id) || ship.unattendedTicks != 0) return;
        if (!server.getGameRules().getBoolean(RULE) || ship.gardenCells().isEmpty()) return;
        RandomSource random = yard.getRandom();
        int speed = server.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        grow(ship, TAG, () -> draws(random, speed),
                p -> { BlockState s = yard.getBlockState(ship.yard.offset(p)); return s == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s; },
                p -> { BlockPos at = ship.yard.offset(p); yard.getBlockState(at).randomTick(yard, at, random); });
    }

    /** A tagged crop that grows in place (never into another cell) and still has growing to do. */
    static boolean eligible(BlockState state, Predicate<BlockState> gardenTag) {
        return gardenTag.test(state) && state.isRandomlyTicking()
                && (state.getBlock() instanceof CropBlock || state.getBlock() instanceof NetherWartBlock || state.getBlock() instanceof SweetBerryBushBlock);
    }

    /** Random-tick calls for one cell in one pass: the world's rate, randomTickSpeed x PERIOD / 4096, as a whole count with a random remainder, at most {@link #MAX_DRAWS}. */
    static int draws(RandomSource random, int randomTickSpeed) {
        if (randomTickSpeed <= 0) return 0;
        double mean = (double) randomTickSpeed * PERIOD / 4096.0;
        int whole = (int) Math.min(MAX_DRAWS, Math.floor(mean));
        if (whole >= MAX_DRAWS) return MAX_DRAWS;
        return whole + (random.nextDouble() < mean - whole ? 1 : 0);
    }

    /** Whether a garden pass falls on this tick; always a tick of the ship's once-a-second check. */
    static boolean due(long tick, UUID ship) {
        return (tick + Math.floorMod(ship.hashCode(), PERIOD)) % PERIOD == 0;
    }

    /** The eligible cells in hull order, at most {@link #MAX_CELLS}. */
    static List<BlockPos> cells(Map<BlockPos, BlockState> blocks, Predicate<BlockState> gardenTag) {
        List<BlockPos> found = new ArrayList<>();
        for (var entry : blocks.entrySet()) {
            if (found.size() >= MAX_CELLS) break;
            if (eligible(entry.getValue(), gardenTag)) found.add(entry.getKey());
        }
        return List.copyOf(found);
    }

    /**
     * One pass over a ship's garden: each cell is random-ticked in the shipyard up to its draw count while it still grows, and a changed state is copied into the hull.
     * The revision moves once if anything changed; the blueprint is never touched. Returns the cells changed.
     */
    static int grow(Ship ship, Predicate<BlockState> gardenTag, IntSupplier draws, Function<BlockPos, BlockState> yard, Consumer<BlockPos> randomTick) {
        int changed = 0;
        for (BlockPos cell : ship.gardenCells(gardenTag)) {
            int n = draws.getAsInt();
            for (int i = 0; i < n && eligible(yard.apply(cell), gardenTag); i++) randomTick.accept(cell);
            BlockState now = yard.apply(cell);
            if (now != null && now != ship.blocks.get(cell)) { ship.blocks.put(cell, now); changed++; }
        }
        if (changed > 0) ship.revision++;
        return changed;
    }
}
