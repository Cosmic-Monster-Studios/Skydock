package dev.skydock.ship;

import java.util.Arrays;
import java.util.Comparator;

/** The drive state a ship's gauges read, and the fuel endurance it is measured from. */
public final class DriveTelemetry {
    /** Endurance of a ship with no engines: there is nothing to run dry. */
    public static final int NO_ENGINES = 65535;
    private DriveTelemetry() {}

    /** The endurance a ship reports: a wreck's engines are dead, so it reports none, and nothing aboard shows fuelled or glows. */
    public static int reported(int endurance, boolean wrecked) { return wrecked ? 0 : endurance; }

    /** True when the ship has engines and fuel for at least a second at full load. */
    public static boolean fuelled(int endurance) { return endurance > 0 && endurance != NO_ENGINES; }

    /** Seconds that {@code fullLoadTicks} last shared evenly by {@code engines} at full load; {@link #NO_ENGINES} without engines. */
    public static int endurance(double fullLoadTicks, int engines) {
        if (engines == 0) return NO_ENGINES;
        return (int) Math.clamp(Math.round(fullLoadTicks / engines / 20), 0, NO_ENGINES - 1);
    }

    /**
     * One shared fuel store and the engines that burn it: each engine's own full-load ticks ({@code own}) and its burn rate in furnace
     * ticks per full-load tick ({@code rates}), and the store's {@code energy} in furnace ticks. Each engine burns its own fuel first and
     * draws on the store once that is gone; engines on different stores share nothing.
     */
    public record Store(double[] own, double[] rates, double energy) {}

    /**
     * Seconds until the last engine aboard runs dry, every engine at full load; {@link #NO_ENGINES} without engines. The ship stays
     * powered while any engine burns, so an engine with nothing to burn neither shortens nor lengthens it.
     */
    public static int endurance(int engines, Store... stores) {
        double last = 0;
        for (Store store : stores) last = Math.max(last, lastDry(store.own(), store.rates(), store.energy()));
        return endurance(last, Math.min(engines, 1));
    }

    /**
     * Full-load ticks until the last of these engines runs dry: each burns its {@code own} ticks, and each that has run dry draws on the
     * shared {@code energy} at its own rate until the store is empty. 0 when none has anything to burn.
     */
    public static double lastDry(double[] own, double[] rates, double energy) {
        Integer[] order = new Integer[own.length];
        double last = 0;
        for (int i = 0; i < own.length; i++) { order[i] = i; last = Math.max(last, own[i]); }
        if (energy <= 0 || own.length == 0) return last;
        Arrays.sort(order, Comparator.comparingDouble(i -> own[i]));
        // Water-filling: from each engine's dry time on, it draws on the store alongside those dry before it.
        double left = energy, drawing = 0, at = Math.max(0, own[order[0]]);
        for (int i : order) {
            double dry = Math.max(0, own[i]);
            if (drawing > 0 && drawing * (dry - at) >= left) break;
            left -= drawing * (dry - at);
            at = dry; drawing += rates[i];
        }
        return Math.max(last, drawing > 0 ? at + left / drawing : at);
    }

    /** Keeps the live drive state across a hull install, whose header carries none of it. */
    public static void carry(Ship from, Ship to) {
        to.telegraph = from.telegraph; to.output = from.output; to.powered = from.powered;
        to.bestKind = from.bestKind; to.endurance = from.endurance; to.autopilotMode = from.autopilotMode; to.landed = from.landed; to.nozzles = from.nozzles;
    }
}
