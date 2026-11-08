package dev.skydock.engine;

import dev.skydock.block.FuelBurner;

import java.util.function.IntSupplier;

/**
 * A formed engine's fuel state, free of any level: the energy drawn and not yet burned (furnace ticks), when it last burned, and
 * whether its last burn failed. It decides when the engine shows lit and when it sputters out.
 */
final class EngineFuel {
    /** Ticks a running engine stays lit with nothing held: the gap between two fuel items, and the sputter's window. */
    static final int WINDOW = 20;
    private static final long NEVER = Long.MIN_VALUE / 2;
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
