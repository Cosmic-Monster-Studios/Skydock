package dev.skydock.engine;

import dev.skydock.block.EngineKind;

/**
 * An engine the ship's one engine loop burns: a formed engine's controller, or an old engine block. {@link #direct()} sorts its thrust:
 * old engines push the hull directly, multiblock engines drive through their own sum.
 */
public interface Burner {
    EngineKind kind();
    double thrust();
    double maxSpeed();
    double fuelEfficiency();
    /** Burns one tick at {@code load} (1 = full), from the engine's own fuel and then the ship's {@code stores}; false when nothing burned. */
    boolean burn(double load, FuelStores stores);
    /** Ticks of full-load burning the engine holds itself, not counting the ship's stores. */
    double fuelTicks();
    /** True for an old engine block, whose thrust pushes the hull directly. */
    default boolean direct() { return false; }
}
