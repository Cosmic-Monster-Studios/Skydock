package dev.skydock.engine;

import net.minecraft.world.level.material.Fluid;

/**
 * A store of one fuel oil, in millibuckets: a turbine controller's tank or an Oil Tank. It holds vanilla {@link Fluid}s only, accepts a
 * fluid only when {@link FuelOils#energy} gives it energy and the store is empty or holds the same fluid, and reports
 * {@link net.minecraft.world.level.material.Fluids#EMPTY} when empty. The loader module adapts it to its fluid capability.
 */
public interface OilStore {
    int capacity();
    int amount();
    Fluid fluid();
    /** Fills up to {@code mb} of {@code fluid}; returns what was (or, simulating, would be) taken. */
    int fill(Fluid fluid, int mb, boolean simulate);
    /** Drains up to {@code mb} of whatever it holds; returns what was (or, simulating, would be) drained. */
    int drain(int mb, boolean simulate);
}
