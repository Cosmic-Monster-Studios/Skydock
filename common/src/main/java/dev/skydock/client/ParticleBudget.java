package dev.skydock.client;

import net.minecraft.client.ParticleStatus;

/**
 * The one particle budget every Skydock emitter spends from: at most {@link #MAX} particles a tick across all ships, nearest first,
 * at half rate beyond {@link #HALF_RATE_BEYOND} blocks and none beyond {@link #NONE_BEYOND}.
 */
public final class ParticleBudget {
    public static final int MAX = 64, HALF_RATE_BEYOND = 48, NONE_BEYOND = 128;
    private ParticleBudget() {}

    /** How many of {@code wanted} particles at {@code distance} blocks may spawn when {@code used} were spent already this tick. */
    public static int allowed(int wanted, double distance, int used) {
        if (wanted <= 0 || distance > NONE_BEYOND) return 0;
        return Math.max(0, Math.min(wanted, MAX - used));
    }
    /** Emission rate multiplier for an emitter {@code distance} blocks from the camera. */
    static double rateScale(double distance) { return distance <= HALF_RATE_BEYOND ? 1 : distance <= NONE_BEYOND ? .5 : 0; }
    /** Emission rate multiplier for the player's Particles setting. */
    static double settingScale(ParticleStatus status) {
        return switch (status) { case ALL -> 1; case DECREASED -> .5; case MINIMAL -> 0; };
    }
}
