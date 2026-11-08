package dev.skydock.ship;

/** The drive state a ship's gauges read, and the fuel endurance it is measured from. */
public final class DriveTelemetry {
    /** Endurance of a ship with no engines: there is nothing to run dry. */
    public static final int NO_ENGINES = 65535;
    private DriveTelemetry() {}

    /** True when the ship has engines and fuel for at least a second at full load. */
    public static boolean fuelled(int endurance) { return endurance > 0 && endurance != NO_ENGINES; }

    /** Seconds the ship's fuel lasts with every engine at full load; {@link #NO_ENGINES} without engines. */
    public static int endurance(double fullLoadTicks, int engines) {
        if (engines == 0) return NO_ENGINES;
        return (int) Math.clamp(Math.round(fullLoadTicks / engines / 20), 0, NO_ENGINES - 1);
    }

    /** Keeps the live drive state across a hull install, whose header carries none of it. */
    public static void carry(Ship from, Ship to) {
        to.telegraph = from.telegraph; to.output = from.output; to.powered = from.powered;
        to.bestKind = from.bestKind; to.endurance = from.endurance; to.autopilotMode = from.autopilotMode; to.landed = from.landed;
    }
}
