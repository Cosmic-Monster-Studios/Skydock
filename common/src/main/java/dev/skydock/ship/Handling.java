package dev.skydock.ship;

/**
 * What rudder fins, stabilisers and side and lift nozzles do to a ship's handling (design §4.3). Every formula gives today's
 * literal when no part is fitted.
 */
public record Handling(int fins, int stabilisers, int sideNozzles, int liftNozzles, double authority) {
    public static final Handling NONE = new Handling(0, 0, 0, 0, 0);
    /** The fastest a ship may turn, in degrees per tick, whatever its parts. */
    public static final double MAX_TURN = 3.0;

    /** Fitted part and nozzle counts of a hull, with the stabilisers' authority over the given mass. */
    public static Handling of(HullStats stats, double mass) {
        int stabilisers = stats.count(HullStats.Part.STABILISER);
        return new Handling(stats.count(HullStats.Part.RUDDER), stabilisers, stats.nozzles(NozzleJob.SIDE), stats.nozzles(NozzleJob.LIFT),
                authority(stabilisers, mass));
    }

    /** These parts with the side and lift jets the engines reach in place of every jet by facing, so a dead jet gives no turn, slide or climb. */
    public Handling reaching(dev.skydock.engine.NozzleState reachable) {
        return new Handling(fins, stabilisers, reachable.slideSide(), reachable.lift(), authority);
    }

    /** Airflow row: horizontal speed over .2 blocks/tick, clamped to [.25, 1], and .25 for NaN; unused with no fins. */
    public static double airflow(double horizontalSpeed) {
        return Double.isNaN(horizontalSpeed) ? .25 : Math.clamp(horizontalSpeed / .2, .25, 1);
    }

    /** Turn factor row: fins stop counting at four and are scaled by airflow (a quarter at rest); side nozzles share the same .6 cap; exactly 1, today's, with neither. */
    public static double turnFactor(int fins, double airflow, int sideNozzles) {
        return 1 + Math.min(.6, Math.min(.6, .15 * Math.max(0, fins)) * airflow + .15 * Math.max(0, sideNozzles));
    }

    /** Stabiliser authority k: 25,000 kg per stabiliser over the mass, in [0, 1]; 0 with none, which gives today's steps. */
    public static double authority(int stabilisers, double mass) {
        if (stabilisers <= 0 || Double.isNaN(mass)) return 0;
        if (mass <= 0) return 1;
        return Math.clamp(stabilisers * 25000.0 / mass, 0, 1);
    }

    /** Lateral damping row: .12 + .12k; today's .12 with no stabilisers. */
    public static double lateralDamping(double k) { return .12 + .12 * k; }

    /** Yaw settle step row: .28 + .17k; today's .28 with no stabilisers. */
    public static double settleStep(double k) { return .28 + .17 * k; }

    /** Steering ramp step row: .18 + .06k; today's .18 with no stabilisers. */
    public static double rampStep(double k) { return .18 + .06 * k; }

    /** Climb authority row: today's min(.16, .035 + buoyancy × .025), plus min(.12, .03 × lift nozzles) when powered and buoyant. */
    public static double climbAuthority(double buoyancy, int liftNozzles, boolean powered) {
        double climb = Math.min(.16, .035 + buoyancy * .025);
        return powered && buoyancy >= 0 ? climb + Math.min(.12, .03 * Math.max(0, liftNozzles)) : climb;
    }

    /** Sink row: today's max(-.18, buoyancy × .12), slowed by up to half by lift nozzles when powered. */
    public static double sink(double buoyancy, int liftNozzles, boolean powered) {
        double sink = Math.max(-.18, buoyancy * .12);
        return powered ? sink * (1 - Math.min(.5, .125 * Math.max(0, liftNozzles))) : sink;
    }

    /** Slide acceleration row: min(.02, .004 × side nozzles) over inertia; today's 0, no slide, with none. */
    public static double slideAcceleration(int sideNozzles, double inertia) {
        return Math.min(.02, .004 * Math.max(0, sideNozzles)) / inertia;
    }

    /** Sideways push this tick: the slide input times the slide acceleration, only when powered, with side nozzles and a real input. Positive is starboard. */
    static double slidePush(boolean powered, int sideNozzles, double slide, double inertia) {
        return powered && sideNozzles > 0 && Math.abs(slide) > .01 ? slide * slideAcceleration(sideNozzles, inertia) : 0;
    }

    /** Fuel load with jets in use: at least .35 × the larger of the climb and slide inputs, as the roadmap set for thrusters; unchanged when not vectored. */
    public static double nozzleLoad(double effectiveLoad, boolean vectored, double climb, double slide) {
        return vectored ? Math.max(effectiveLoad, .35 * Math.max(Math.abs(climb), Math.abs(slide))) : effectiveLoad;
    }

    /** Hover row: a powered ship with at least four live lift jets and buoyancy in (-.25, 0) flies as if neutral. */
    public static boolean hovers(double buoyancy, int liveLiftNozzles, boolean powered) {
        return powered && liveLiftNozzles >= 4 && buoyancy > -.25 && buoyancy < 0;
    }

    /** Lateral damping, halved while a slide is pushing so the push can build up speed. */
    static double slideDamping(double k, boolean sliding) { return lateralDamping(k) / (sliding ? 2 : 1); }
}
