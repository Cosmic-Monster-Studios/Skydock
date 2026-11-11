package dev.skydock.harbour;

/**
 * What a harbour's services cost and how far they reach. Fees are reputation paid from the balance, as shop purchases are, so a
 * player's rank is never lowered.
 */
public final class HarbourFees {
    private HarbourFees() {}
    /** A Fill tops each store up to this many full-load ticks: 20 minutes of flight at full load. */
    public static final int FILL_TO = 24000;
    /** Full-load ticks of fuel one reputation buys at the pump: 4 minutes. */
    public static final int TICKS_PER_REPUTATION = 4800;
    /** How near, hull to service block, a moored ship must lie to be fuelled or repaired. */
    public static final int SERVICE_RANGE = 32;
    /** How near, hull to the harbour master's pad, a moored ship must lie for its cargo to be delivered. */
    public static final int DELIVERY_RANGE = 64;
    /** The least labour fee the gantry charges for any repair. */
    public static final int MIN_LABOUR = 2;

    /** Reputation for {@code addedTicks} full-load ticks of fuel: one per {@value #TICKS_PER_REPUTATION}, rounded up; 0 for nothing added. */
    public static int pump(double addedTicks) {
        return addedTicks <= 1e-6 ? 0 : (int) Math.ceil(addedTicks / TICKS_PER_REPUTATION - 1e-9);
    }
    /** Reputation for restoring {@code blocks} blocks: one per block, and at least {@value #MIN_LABOUR}. */
    public static int labour(int blocks) { return Math.max(MIN_LABOUR, blocks); }
}
