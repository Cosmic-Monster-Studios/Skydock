package dev.skydock.engine;

import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.Handling;

/**
 * How jets turn engine thrust into motion (design §4.3): aft jets cap the drive of the engines they reach, fore jets (or, without
 * them, half the aft ones) drive astern, side, lift and trim jets open the burn gate when used, and four lift jets hover a ship
 * a little too heavy to float. With no jets every rule gives today's figure.
 */
public final class Vectoring {
    private Vectoring() {}

    /** Ahead: a network's burning multiblock thrust, capped by its aft jets. */
    public static double forward(double burningMultiblockThrust, double mainCapacity) {
        return Math.min(burningMultiblockThrust, mainCapacity);
    }

    /** Astern: capped by the fore jets when there are any, else half of what the aft jets pass. */
    public static double astern(double burningMultiblockThrust, NozzleState live) {
        return live.reverseCapacity() > 0 ? Math.min(burningMultiblockThrust, live.reverseCapacity())
                : .5 * Math.min(burningMultiblockThrust, live.mainCapacity());
    }

    /** Whether the jets are in use and so ask the engines to burn: lift jets climbing, trim jets descending or side jets sliding. */
    public static boolean burns(NozzleState live, double climb, double slide) {
        return live.lift() > 0 && climb > .01 || live.trim() > 0 && climb < -.01 || live.slideSide() > 0 && Math.abs(slide) > .01;
    }

    /**
     * The ship's drive thrust: old engines' direct thrust plus, per network {@code i}, its burning multiblock thrust through its
     * jets, ahead or astern.
     */
    public static double drive(double directThrust, double[] networkThrust, NozzleState[] networkNozzles, boolean astern) {
        double sum = directThrust;
        for (int i = 0; i < networkThrust.length; i++)
            sum += astern ? astern(networkThrust[i], networkNozzles[i]) : forward(networkThrust[i], networkNozzles[i].mainCapacity());
        return sum;
    }

    /**
     * Top forward speed in blocks per tick: the terminal speed under the .97 per-tick drag, {@code ACCELERATION × thrust ÷ inertia
     * ÷ .03} = .4 × thrust ÷ inertia, limited by the best engine's speed. {@code multiblockForwardThrust} is already capped by each
     * network's aft jets.
     */
    public static double topSpeed(double directThrust, double multiblockForwardThrust, double bestMaxSpeed, double mass) {
        return Math.min(bestMaxSpeed, FlightDynamics.ACCELERATION / .03 * (directThrust + multiblockForwardThrust) / FlightDynamics.inertia(mass));
    }

    /** Extra descent per tick from live trim jets at full Shift: .02 each, at most .08. */
    public static double trimDescent(int trim) {
        return Math.min(.08, .02 * Math.max(0, trim));
    }

    /** Whether the ship should hover: someone holds it (pilot, autopilot, telegraph or cruise) and its fitted lift jets could. */
    public static boolean hoverWanted(double buoyancy, int fittedLift, boolean held) {
        return held && Handling.hovers(buoyancy, fittedLift, true);
    }

    /**
     * The vertical speed target: a hovering ship climbs as a neutral one, a heavy one sinks (slowed by live lift jets), a buoyant one
     * climbs with its authority; then live trim jets speed a powered descent. Hover checks {@code powered}, not whether the ship is
     * held, so a ship whose telegraph lapsed keeps hovering for the few ticks its residual throttle takes to fade.
     */
    public static double vertical(double buoyancy, double appliedClimb, NozzleState live, boolean powered) {
        double vertical;
        if (Handling.hovers(buoyancy, live.lift(), powered)) vertical = appliedClimb * Handling.climbAuthority(0, live.lift(), true);
        else if (buoyancy < 0) vertical = Handling.sink(buoyancy, live.lift(), powered);
        else vertical = appliedClimb * Handling.climbAuthority(buoyancy, live.lift(), powered);
        if (powered && appliedClimb < 0) vertical += appliedClimb * trimDescent(live.trim());
        return vertical;
    }
}
