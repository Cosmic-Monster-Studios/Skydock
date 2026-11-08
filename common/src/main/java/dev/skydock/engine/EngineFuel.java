package dev.skydock.engine;

import dev.skydock.block.FuelBurner;

import java.util.function.IntSupplier;
import java.util.function.ToIntBiFunction;

/**
 * A formed engine's fuel state, free of any level: the energy drawn and not yet burned (furnace ticks), when it last burned, and
 * whether its last burn failed. It decides when the engine shows lit and when it sputters out.
 */
final class EngineFuel {
    /** Ticks a running engine stays lit with nothing held: the gap between two fuel items, and the sputter's window. */
    static final int WINDOW = 20;
    private static final long NEVER = Long.MIN_VALUE / 2;
    /** The burner's own tolerance: an amount this close to a tick's need covers it. */
    private static final double EPS = 1e-9;
    final FuelBurner burner = new FuelBurner();
    private long lastBurned = NEVER;
    private boolean stalled;

    /**
     * Burns {@code perTick} furnace ticks at game time {@code now}, drawing from {@code next} when short. On a failed burn (load above
     * zero) the fraction of a tick still held is let go, so an engine that ran dry reads empty. True when it burned.
     */
    boolean burn(double perTick, IntSupplier next, long now) {
        if (perTick <= 0) return false;
        boolean burned = burner.burn(perTick, next);
        stalled = !burned;
        if (burned) lastBurned = now;
        else burner.remaining = 0;
        return burned;
    }

    /**
     * A turbine's burn of {@code perTick} furnace ticks at game time {@code now}: when short, it draws whole millibuckets from its own
     * {@code tank} (each worth {@link FuelOils#energy} ticks), then energy from the ship's Oil Tanks through {@code stores} ({@code
     * stores.applyAsInt(ticks, simulate)}, furnace ticks). It drains nothing unless the tick can burn: the tank and a simulated draw
     * from the stores must cover it first. Energy drawn beyond this tick's need stays held for the next. True when it burned.
     */
    boolean burnOil(double perTick, OilStore tank, ToIntBiFunction<Integer, Boolean> stores, long now) {
        if (perTick <= 0) return false;
        double need = perTick - burner.remaining;
        if (need > EPS) {
            double energy = FuelOils.energy(tank.fluid());
            int ownMb = energy > 0 ? (int) Math.min(tank.amount(), Math.ceil((need - EPS) / energy)) : 0;
            double rest = need - ownMb * energy;
            int want = rest > EPS ? (int) Math.ceil(rest - EPS) : 0;
            if (want > 0 && stores.applyAsInt(want, true) < rest - EPS) return burn(perTick, () -> 0, now);
            if (ownMb > 0) burner.remaining += tank.drain(ownMb, false) * energy;
            if (want > 0) burner.remaining += Math.max(0, stores.applyAsInt(want, false));
        }
        return burn(perTick, () -> 0, now);
    }

    /**
     * Whether a formed engine shows lit: while it holds {@code heldTicks} of fuel, or while it is running, having burned within the
     * last {@link #WINDOW} ticks without failing, so the moment between one fuel item running out and the next being drawn never
     * darkens it.
     */
    boolean lit(boolean formed, double heldTicks, long now) {
        return formed && (heldTicks > 0 || (!stalled && now - lastBurned <= WINDOW));
    }

    /** Whether the engine sputters out now: it burned within the window, its last burn failed and it holds nothing. Once per stop. */
    boolean sputters(double heldTicks, long now) {
        if (!stalled || heldTicks > 0 || now - lastBurned > WINDOW) return false;
        lastBurned = NEVER;
        return true;
    }

    /**
     * Whether the fuel check writes {@code LIT} to the block state: only in the world. A controller aboard keeps its lit flag on its
     * block entity, since a block-state change there is a hull edit that resends and rebuilds the whole hull.
     */
    static boolean writesState(boolean aboard, boolean stateLit, boolean lit) {
        return !aboard && stateLit != lit;
    }
}
