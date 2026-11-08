package dev.skydock.engine;

import dev.skydock.part.FuelBunkerBlockEntity;
import dev.skydock.ship.Ship;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.ToIntBiFunction;

/**
 * A ship's shared fuel stores, which engines draw on once their own fuel runs short. {@code solid} takes one furnace-fuel item from
 * the first fuel bunker holding any and returns its raw burn ticks; {@code oil.applyAsInt(ticks, simulate)} drains up to that many
 * furnace ticks of energy from the Oil Tanks and returns what it drained; {@code crystal} takes one aether crystal (24,000 ticks).
 * Each returns 0 when its stores are empty.
 */
public record FuelStores(IntSupplier solid, ToIntBiFunction<Integer, Boolean> oil, IntSupplier crystal) {
    /** No stores at all, as for an engine standing in the world. */
    public static final FuelStores NONE = new FuelStores(() -> 0, (ticks, simulate) -> 0, () -> 0);

    /** The stores aboard {@code ship}, read from its shipyard blocks when drawn. Oil Tanks and Crystal Racks hold nothing yet. */
    public static FuelStores of(ServerLevel yard, Ship ship) {
        return new FuelStores(() -> drawBunker(yard, ship), NONE.oil(), NONE.crystal());
    }

    /** One fuel item's raw burn ticks from the first bunker aboard that holds any; 0 when every bunker is empty. */
    private static int drawBunker(ServerLevel yard, Ship ship) {
        List<IntSupplier> bunkers = new ArrayList<>();
        for (BlockPos p : ship.bunkerPositions())
            if (yard.getBlockEntity(ship.yard.offset(p)) instanceof FuelBunkerBlockEntity bunker) bunkers.add(bunker::draw);
        return firstDraw(bunkers);
    }

    /** The first non-zero draw, asking the bunkers in order and stopping there; 0 when all are empty. */
    static int firstDraw(Iterable<IntSupplier> bunkers) {
        for (IntSupplier bunker : bunkers) { int ticks = bunker.getAsInt(); if (ticks > 0) return ticks; }
        return 0;
    }

    /**
     * Full-load ticks that {@code energy} furnace ticks of a shared store give the engines burning it at {@code rates} furnace ticks
     * per full-load tick: each burns an even share, so the whole counts at the harmonic mean rate. 0 when nothing burns it.
     */
    public static double fullLoadTicks(double energy, double[] rates) {
        if (rates.length == 0) return 0;
        double sum = 0;
        for (double rate : rates) sum += rate;
        return energy * rates.length / sum;
    }
}
