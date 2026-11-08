package dev.skydock.client;

import net.minecraft.client.ParticleStatus;

/**
 * The one particle budget every Skydock emitter spends from: at most {@link #MAX} particles a tick across all ships, nearest first,
 * at half rate beyond {@link #HALF_RATE_BEYOND} blocks and none beyond {@link #NONE_BEYOND}.
 */
public final class ParticleBudget {
    public static final int MAX = 64, HALF_RATE_BEYOND = 48, NONE_BEYOND = 128;
    private static final Counter SHARED = new Counter();
    private ParticleBudget() {}

    /**
     * Spends from the budget shared by every Skydock emitter on this client: the count starts afresh each client tick ({@link SkydockClient#clientTick()}), so any emitter,
     * in a tick handler or a renderer, takes what this tick has left. Returns how many of {@code wanted} may spawn.
     */
    public static int spend(long clientTick, int wanted, double distance) { return SHARED.spend(clientTick, wanted, distance); }

    /** A running count of particles spent, reset whenever the tick it is spent in changes. */
    static final class Counter {
        private long tick = Long.MIN_VALUE;
        private int used;
        int spend(long clientTick, int wanted, double distance) {
            if (clientTick != tick) { tick = clientTick; used = 0; }
            int n = allowed(wanted, distance, used);
            used += n;
            return n;
        }
    }

    /**
     * The particles one emitter group owes, paced to a rate. Each tick adds a twentieth of the rate and hands out the whole particles
     * due, keeping only the fraction, so whatever the budget then denies is dropped rather than carried over. A paused tick adds
     * nothing, so unpausing never bursts.
     */
    static final class Pace {
        private double owed;
        int due(double perSecond, boolean paused) {
            if (paused || perSecond <= 0) return 0;
            owed += perSecond / 20;
            int n = (int) Math.floor(owed);
            owed -= n;
            return n;
        }
    }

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
