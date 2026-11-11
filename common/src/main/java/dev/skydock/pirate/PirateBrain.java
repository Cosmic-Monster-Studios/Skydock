package dev.skydock.pirate;

import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Telegraph;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * What a pirate decides: it closes on its target, holds station beside and above it, swings in for a drifting pod, and flees when
 * hurt, hooked or when its target reaches safety. It flies only through the holds a pilot has (heading lock, altitude hold, cruise and
 * the telegraph), so it never has thrust a player's ship could not have.
 */
public final class PirateBrain {
    public enum State { APPROACH, ENGAGE, GRAB, FLEE, CRIPPLED }

    /** A target this close to a harbour is safe: the pirate breaks off. */
    public static final double BREAK_OFF_HARBOUR = 192;
    /** It engages within 48 blocks and chases again only past 64. */
    public static final double ENGAGE_RANGE = 48, DISENGAGE_RANGE = 64;
    /** Its station: 32 blocks abeam of the target and 4 above. */
    public static final double STATION = 32, STATION_RISE = 4;
    /** It swings in for a drifting pod within 96 blocks and hooks one within 6 of its hull. */
    public static final double GRAB_RANGE = 96, HOOK_RANGE = 6;
    /** A target this close to its own berth is home: the pirate breaks off. */
    public static final double BREAK_OFF_BERTH = 192;
    /** Blocks it climbs above where it started to flee. */
    public static final double FLEE_CLIMB = 20;
    /** The share of its target's top speed it may fly at. */
    public static final double SPEED_CAP = .9;
    /** The share of its launch blocks lost that sends it fleeing, and that cripples it. */
    public static final double FLEE_LOSS = .25, CRIPPLE_LOSS = .40;
    /** Blocks past which it has lost contact with its target, or with every player. */
    public static final double CONTACT_RANGE = 288;
    /** Ticks a lost-contact, abandoned or escape counter runs before the encounter ends. */
    public static final int END_TICKS = 600;
    /** Station keeping: degrees of heading per block abeam, at most {@link #MAX_BEAR}; b/t of speed per block along. */
    public static final double LATERAL_GAIN = 1.5, MAX_BEAR = 30, ALONG_GAIN = .01;
    /** Closing on a pod: b/t of cruise per block away, never below {@link #GRAB_MIN}. */
    public static final double GRAB_GAIN = .015, GRAB_MIN = .05;
    /** The share of speed each slowing for terrain takes off, and each telegraph notch stands for. */
    private static final double SLOW_STEP = .25;

    /** What the brain knows once a second; distances are between the two ships' pose points. */
    public record Facts(boolean targetPresent, double targetDistance, boolean targetMoored, boolean targetLanded, double berthDistance,
                        boolean nearHarbour, double lostFraction, boolean podNear, boolean hooked) {}

    /** The holds to fly: a heading in [0, 360) (0 north, 90 east), an altitude, and a cruise speed, or NaN when the telegraph drives. */
    public record Command(double heading, double altitude, double cruiseSpeed, int telegraph) {}

    private Command last;

    PirateBrain() {}

    /** The state after {@code state}, given {@code f}. */
    static State next(State state, Facts f) {
        if (state == State.FLEE || state == State.CRIPPLED) return state;
        if (f.hooked() || f.lostFraction() >= FLEE_LOSS || breaksOff(f)) return State.FLEE;
        if (f.podNear()) return State.GRAB;
        return switch (state) {
            case APPROACH -> f.targetDistance() <= ENGAGE_RANGE ? State.ENGAGE : State.APPROACH;
            case ENGAGE -> f.targetDistance() > DISENGAGE_RANGE ? State.APPROACH : State.ENGAGE;
            case GRAB -> f.targetDistance() <= ENGAGE_RANGE ? State.ENGAGE : State.APPROACH;
            default -> state;
        };
    }
    /** Whether its target is gone or safe: moored, landed, near its berth or near a harbour. */
    static boolean breaksOff(Facts f) {
        return !f.targetPresent() || f.targetMoored() || f.targetLanded() || f.berthDistance() <= BREAK_OFF_BERTH || f.nearHarbour();
    }
    static boolean lostContact(Facts f) { return !f.targetPresent() || f.targetDistance() > CONTACT_RANGE; }
    /** Whether nobody is near: no crew aboard the target and no player within {@link #CONTACT_RANGE} (infinity with none in the level). */
    static boolean abandoned(boolean crewAboardTarget, double nearestPlayerToPirate) { return !crewAboardTarget && nearestPlayerToPirate > CONTACT_RANGE; }
    /** A once-a-second counter: twenty ticks more while {@code condition} holds, back to 0 when it does not. */
    static int count(boolean condition, int ticks) { return condition ? ticks + 20 : 0; }
    static boolean ends(int lostContact, int abandoned, int escape) { return lostContact >= END_TICKS || abandoned >= END_TICKS || escape >= END_TICKS; }
    static double speedCap(double targetInstalledMax) { return SPEED_CAP * targetInstalledMax; }
    static double lostFraction(int launchBlocks, int blocks) { return launchBlocks <= 0 ? 0 : 1 - (double) blocks / launchBlocks; }
    static boolean crippled(int launchBlocks, int blocks, double lift, double mass, int engines) {
        return blocks <= (1 - CRIPPLE_LOSS) * launchBlocks || lift < mass || engines == 0;
    }

    /** The compass bearing from {@code from} to {@code to}, in [0, 360). */
    static double bearing(Vec3 from, Vec3 to) { return Mth.positiveModulo(Math.toDegrees(Math.atan2(to.x - from.x, -(to.z - from.z))), 360); }

    static Command approach(Vec3 pirate, Vec3 target, double cap) {
        return new Command(bearing(pirate, target), target.y + STATION_RISE, cap, Telegraph.STOP);
    }
    /** Station keeping: a parallel course on the side it is on, steering in or out by how far it is abeam and matching speed along. */
    static Command engage(Vec3 pirate, Vec3 target, double targetYaw, double targetSpeed, double cap) {
        Vec3 f = ShipPose.rotate(new Vec3(0, 0, -1), targetYaw), r = ShipPose.rotate(new Vec3(1, 0, 0), targetYaw);
        double side = pirate.subtract(target).dot(r) >= 0 ? 1 : -1;
        Vec3 e = target.add(r.scale(side * STATION)).add(0, STATION_RISE, 0).subtract(pirate);
        double heading = Mth.positiveModulo(targetYaw + Math.clamp(e.dot(r) * LATERAL_GAIN, -MAX_BEAR, MAX_BEAR), 360);
        double speed = Math.clamp(targetSpeed + e.dot(f) * ALONG_GAIN, 0, cap);
        return new Command(heading, target.y + STATION_RISE, speed, Telegraph.STOP);
    }
    static Command grab(Vec3 pirate, Vec3 pod, double ownMax) {
        double distance = pirate.distanceTo(pod);
        return new Command(bearing(pirate, pod), pod.y, Math.clamp(distance * GRAB_GAIN, GRAB_MIN, Math.max(GRAB_MIN, ownMax)), Telegraph.STOP);
    }
    static Command flee(Vec3 pirate, Vec3 threat, double startY) {
        return new Command(bearing(threat, pirate), startY + FLEE_CLIMB, Double.NaN, Telegraph.FLANK);
    }
    static Command clearTerrain(Command c, double probeAltitude) {
        return new Command(c.heading(), Math.max(c.altitude(), probeAltitude), c.cruiseSpeed(), c.telegraph());
    }
    /** The speed factor for the next second: a quarter less while the ground ahead is too steep to climb in time, else full. */
    static double slowing(double factor, boolean mustSlow) { return mustSlow ? Math.max(0, factor - SLOW_STEP) : 1; }
    static Command slowed(Command c, double factor) {
        if (!Double.isNaN(c.cruiseSpeed())) return new Command(c.heading(), c.altitude(), c.cruiseSpeed() * factor, c.telegraph());
        int notches = (int) Math.round((1 - factor) / SLOW_STEP);
        return new Command(c.heading(), c.altitude(), c.cruiseSpeed(), Math.max(Telegraph.STOP, Telegraph.step(c.telegraph(), -notches)));
    }

    /** Writes the command into the ship's holds: the heading lock, the altitude hold, and cruise or the telegraph. Nothing else. */
    static void apply(Ship ship, Command c) {
        ship.headingLock = c.heading();
        ship.holdAltitude = c.altitude();
        if (!Double.isNaN(c.cruiseSpeed())) { ship.cruise = true; ship.cruiseSpeed = c.cruiseSpeed(); ship.telegraph = Telegraph.STOP; }
        else { ship.cruise = false; ship.telegraph = c.telegraph(); }
    }
    /** Applies {@code c} and remembers it, for {@link #resumed}. */
    void issue(Ship ship, Command c) { apply(ship, c); last = c; }
    /** After a collision or fluid pause, which cleared its holds, cruise and telegraph: the last command again, telegraph included. */
    public void resumed(Ship ship) { if (last != null) apply(ship, last); }
}
