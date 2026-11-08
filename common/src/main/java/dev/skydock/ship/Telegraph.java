package dev.skydock.ship;

import java.util.Locale;

/** The engine-order telegraph: six latched steps and the pure rules that turn them into a demand. */
public final class Telegraph {
    public static final int ASTERN = -1, STOP = 0, SLOW = 1, HALF = 2, FULL = 3, FLANK = 4;
    public static final double FLANK_SPEED = 1.1, FLANK_THRUST = 1.25, FLANK_FUEL = 2.0;
    private static final double[] POWER = {-.5, 0, .25, .5, 1, 1};
    private static final String[] NAMES = {"astern", "stop", "slow", "half", "full", "flank"};
    /** Ticks between two refusal lines to one player. */
    public static final int REFUSAL_GAP = 20;
    private Telegraph() {}
    public static int clamp(int step) { return Math.clamp(step, ASTERN, FLANK); }
    public static double power(int step) { return POWER[clamp(step) + 1]; }
    public static int step(int current, int delta) { return clamp(current + delta); }
    /** The step whose power is closest to the given one; the lower step wins a tie. */
    public static int nearest(double power) {
        int best = ASTERN;
        for (int s = STOP; s <= FLANK; s++) if (Math.abs(power(s) - power) < Math.abs(power(best) - power)) best = s;
        return best;
    }
    /** Requested throttle for the tick: cruise, else the held throttle over the telegraph's power. */
    public static double demand(boolean cruise, double cruiseRequested, float throttle, int telegraph) {
        if (cruise) return cruiseRequested;
        if (telegraph == STOP) return throttle;
        if (throttle > .001) return Math.max(power(telegraph), throttle);
        return throttle < -.001 ? throttle : power(telegraph);
    }
    public static boolean flank(boolean cruise, float throttle, int telegraph) { return !cruise && telegraph == FLANK && throttle >= -.001; }
    public static boolean runsDry(boolean gateRan, int engines, int telegraph, boolean burned) { return gateRan && engines > 0 && telegraph != STOP && !burned; }
    public static int blockDelta(double yWithinCell) { return yWithinCell >= .5 ? 1 : -1; }
    public static String key(int step) {
        return switch (clamp(step)) {
            case ASTERN -> "hud.skydock.telegraph_astern";
            case STOP -> "hud.skydock.telegraph_stop";
            case SLOW -> "hud.skydock.telegraph_slow";
            case HALF -> "hud.skydock.telegraph_half";
            case FULL -> "hud.skydock.telegraph_full";
            default -> "hud.skydock.telegraph_flank";
        };
    }
    /** The step named, or -2 when the name is unknown. */
    public static int parse(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(n)) return i - 1;
        return -2;
    }
    /** Whether a step from {@code from} to {@code to} blows a steam engine's whistle: a rise to FULL or FLANK. */
    static boolean whistles(int from, int to) { return to > from && to >= FULL; }
    static int next(boolean cruise, double cruisePower, int telegraph, int delta) { return step(cruise ? nearest(cruisePower) : telegraph, delta); }
    static String refusal(boolean moored, int engines, int telegraph) {
        if (telegraph != STOP) return null;
        if (moored) return "message.skydock.telegraph_moored";
        return engines == 0 ? "message.skydock.telegraph_no_engine" : null;
    }
    static boolean ready(long now, long last, int gap) { return now - last >= gap; }
}
