package dev.skydock.pirate;

import dev.skydock.Skydock;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.Contract;
import dev.skydock.cargo.PodCargo;
import dev.skydock.cargo.PodEntity;
import dev.skydock.block.SkydockSounds;
import dev.skydock.chart.Route;
import dev.skydock.data.DockTier;
import dev.skydock.gun.AetherShot;
import dev.skydock.gun.CannonAim;
import dev.skydock.network.PartNetwork;
import dev.skydock.ship.Autopilot;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.Handling;
import dev.skydock.ship.NpcShips;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPhysics;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.ShipRaycast;
import dev.skydock.ship.Telegraph;
import dev.skydock.ship.TerrainProbe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a pirate decides: it closes on its target, holds station beside and above it, swings in for a drifting pod, and flees when
 * hurt, hooked or when its target reaches safety. It flies only through the holds a pilot has (heading lock, altitude hold, cruise and
 * the telegraph), so it never has thrust a player's ship could not have.
 */
public final class PirateBrain implements Autopilot.Controller {
    public enum State { APPROACH, ENGAGE, GRAB, FLEE, CRIPPLED }

    /** A target this close to a harbour is safe: the pirate breaks off. */
    public static final double BREAK_OFF_HARBOUR = 192;
    /** It engages within 48 blocks of hull-to-hull gap and chases again only past 64. */
    public static final double ENGAGE_RANGE = 48, DISENGAGE_RANGE = 64;
    /** Its station: 32 blocks of open air abeam, between the two hulls' sides, and 4 above. */
    public static final double STATION = 32, STATION_RISE = 4;
    /** Blocks of open air its station keeps beyond the widest it swings when steering at {@link #MAX_BEAR}. */
    public static final double LANE_MARGIN = 8;
    /** It swings in for a drifting pod within 96 blocks; its grapnel reaches 6 above its hull. */
    public static final double GRAB_RANGE = 96, HOOK_RANGE = 6;
    /**
     * Its grapnel's reach out from its hull, and down below its keel (beyond {@link #HOOK_RANGE}), the same for every tier: a pod under its
     * balloon falls about 1 b/s, a buoyant pirate holding altitude sinks about .5-.7, so the line does the reaching down.
     */
    public static final double GRAPNEL_REACH = 16, GRAPNEL_DROP = 24;
    /** Blocks of open air it keeps between its hull and its target's while it swings in for a pod. */
    public static final double GRAB_CLEARANCE = 4;
    /** A Scout's clearance; a bigger hull's grows with its length, see {@link #sizeAllowance}. */
    /** A target this close to its own berth is home: the pirate breaks off. */
    public static final double BREAK_OFF_BERTH = 192;
    /** Blocks it climbs above where it started to flee. */
    public static final double FLEE_CLIMB = 20;
    /** The share of its target's top speed it may fly at. */
    public static final double SPEED_CAP = .9;
    /** The share of its launch blocks lost that sends it fleeing, and that cripples it. */
    public static final double FLEE_LOSS = .25, CRIPPLE_LOSS = .40;
    /** The share of its launch blocks it must also have lost before having no engine left cripples it: a lone shot into its fuel store leaves it powerless, not sunk. */
    public static final double ENGINE_CRIPPLE_LOSS = .10;
    /** Ticks in a row with no engine after which a pirate is beaten all the same, and wrecked: a minute. */
    public static final int POWERLESS_TICKS = 1_200;
    /** Blocks past which it has lost contact with its target, or with every player. */
    public static final double CONTACT_RANGE = 288;
    /** Ticks a lost-contact, abandoned or escape counter runs before the encounter ends. */
    public static final int END_TICKS = 600;
    /** Ticks a pirate may flee, three minutes, before it is gone whoever is still near it, so it never holds a place in the cap for ever. */
    public static final int FLEE_TICKS = 3_600;
    /** Station keeping: degrees of heading per block abeam, at most {@link #MAX_BEAR}; b/t of speed per block along. */
    public static final double LATERAL_GAIN = 1.5, MAX_BEAR = 30, ALONG_GAIN = .01;
    /** Blocks its station may lie from it while it holds still; further, and with no speed along to close it by (cruise only goes ahead), it turns for it. */
    public static final double STATION_SLACK = 8;
    /** Closing on a pod: b/t of cruise per block it still has to close before the pod is in hook reach, never below {@link #GRAB_MIN}. */
    public static final double GRAB_GAIN = .03, GRAB_MIN = .05;
    /** The furthest ahead, in ticks, it leads a drifting pod. */
    public static final int GRAB_LEAD = 100;
    /** Degrees between the headings it tries when the straight one would close on its target. */
    private static final double STEER_STEP = 10;
    /** Ticks ahead a course is flown out for the open air it keeps from its target, and the ticks between the checks on the way. */
    static final int HORIZON = 80, SAMPLE = 2;
    /** The yaw-rate step a turn builds by, and the share of sideways speed the hull's lateral damping takes, a tick (ShipPhysics, no stabilisers). */
    private static final double TURN_RAMP = .18, LATERAL_DAMPING = .12;
    /** The half-length past which a hull grabs from further off, and the blocks of reach and clearance it adds per block of half-length. */
    static final double SMALL_HALF_LENGTH = 12, REACH_PER_LENGTH = .3;
    /** Ticks it spends backing straight out after touching its target, before it steers again; blocks it eases up or down meanwhile. */
    static final int BACK_OUT_TICKS = 200;
    private static final double BACK_OUT_RISE = 3;
    /** Ticks it backs from a touch on something that is not a ship (a block or the ground), climbing, before it steers again. */
    static final int TERRAIN_BACK_OUT_TICKS = 60;
    /** Times a ship in the way may move its station to the other side of its target in one encounter. */
    static final int SIDE_MOVES = 3;
    /** Blocks of air a course inside the grab clearance may give up, and the air below which it may give up none. */
    static final double CLOSE_SLACK = .3, CLOSE_FLOOR = 1.5;
    /** Ticks between one cannon's shots: five seconds against Mate cargo, else three. */
    public static final int FIRE_MATE = 100, FIRE_OTHER = 60;
    /** Degrees of jitter on each shot's yaw and pitch: a Scout's crew shoots wider. */
    public static final double SPREAD_SCOUT = 3, SPREAD = 1.5;
    /** It fires only while someone is aboard its target or a player is this close to it. */
    public static final double WITNESS_RANGE = 64;
    /** The share of volleys aimed at a pod the cannon can see rather than at the hull. */
    public static final float POD_CHANCE = .6f;
    /** A shot landing this close to a crew member knocks a held pod loose. */
    public static final double KNOCK_RANGE = 2;
    /** Ticks a due cannon waits before trying again when it cannot bear, is out of range or is held by the shot cap; its clock stays. */
    public static final int RETRY = 10;
    /** Ticks a pirate waits to hook again after a stolen pod could not be written to disk, rather than a full write every tick. */
    public static final int STEAL_BACKOFF = 200;
    /** How far out of its cell a pirate cannon's shot leaves, along the aim. */
    private static final double MUZZLE = 1;
    /** Pod cells tried for a line of sight before a cannon settles for the hull centre. */
    private static final int POD_TRIES = 4;
    /** The share of speed each slowing for terrain takes off, and each telegraph notch stands for. */
    private static final double SLOW_STEP = .25;

    /**
     * What the brain knows once a second. {@code targetDistance} is between the two ships' pose points (for contact);
     * {@code targetGap} is the open air between the two hulls (for range), see {@link #gap}.
     */
    public record Facts(boolean targetPresent, double targetDistance, double targetGap, boolean targetMoored, boolean targetLanded, double berthDistance,
                        boolean nearHarbour, double lostFraction, boolean podNear, boolean hooked) {}

    /**
     * A hull's horizontal half-extents about its pivot: the larger side of each axis, so the box it stands for holds the hull.
     * {@code halfBeam} is across (local x), {@code halfLength} fore and aft (local z).
     */
    public record Hull(double halfBeam, double halfLength) {
        public static final Hull POINT = new Hull(0, 0);
        static Hull of(Ship ship) {
            AABB b = ship.hullBounds();
            return new Hull(Math.max(-b.minX, b.maxX), Math.max(-b.minZ, b.maxZ));
        }
        /** How far the hull reaches from its pivot along the horizontal world direction {@code dir}, the ship at {@code yaw}. */
        double reach(double yaw, Vec3 dir) {
            Vec3 local = ShipPose.rotate(new Vec3(dir.x, 0, dir.z), -yaw);
            double length = Math.sqrt(local.x * local.x + local.z * local.z);
            return length < 1e-9 ? 0 : (Math.abs(local.x) * halfBeam + Math.abs(local.z) * halfLength) / length;
        }
    }

    /**
     * The open air between two hulls, horizontally: the pivot distance less how far each box reaches toward the other along the line
     * between them. A positive gap means the boxes cannot touch; at or below 0 they may.
     */
    static double gap(Vec3 a, double yawA, Hull hullA, Vec3 b, double yawB, Hull hullB) {
        Vec3 d = new Vec3(b.x - a.x, 0, b.z - a.z);
        return d.length() - hullA.reach(yawA, d) - hullB.reach(yawB, d.scale(-1));
    }

    /** A ship as a grab sees it: its pivot, yaw, hull and velocity in b/t. */
    /**
     * A ship as the steering sees it: pivot, yaw, hull, velocity (b/t), yaw rate (°/t), and how it answers: its top turn rate (°/t) and
     * how fast its speed along the hull can change (b/t a tick).
     */
    public record Body(Vec3 pivot, double yaw, Hull hull, Vec3 velocity, double yawRate, double turnRate, double accel) {
        /** A nimble body: it turns at the top rate any ship may, and makes .5 b/t, reaching it quickly. */
        Body(Vec3 pivot, double yaw, Hull hull, Vec3 velocity) { this(pivot, yaw, hull, velocity, 0); }
        Body(Vec3 pivot, double yaw, Hull hull, Vec3 velocity, double yawRate) { this(pivot, yaw, hull, velocity, yawRate, Handling.MAX_TURN, .015); }
        /** The speed its acceleration holds against drag: the top speed it would make with the telegraph open. */
        double topSpeed() { return accel / (1 - FlightDynamics.DRAG); }
        static Body of(Ship ship) {
            AABB hull = ship.hullBounds();
            // ShipPhysics: the lock's steering is divided by the turn factor the turn then multiplies back, so it turns at the bare rate
            // unless the factor would carry it past the cap
            double factor = Handling.turnFactor(ship.handling().fins(), Handling.airflow(ship.velocity.horizontalDistance()), ship.nozzles.turnSide());
            double turn = Math.min(Handling.MAX_TURN, FlightDynamics.turnRate(ship.mass, Math.max(hull.getXsize(), hull.getZsize())) * factor) / factor;
            // ShipPhysics: a top speed v holds .97 drag against thrust, so the thrust a tick is (1 - .97) v
            double accel = (1 - FlightDynamics.DRAG) * ShipPhysics.installedMaxSpeed(ship);
            return new Body(PirateDirector.centre(ship), ship.pose.yaw(), Hull.of(ship), ship.velocity, ship.yawVelocity, turn, accel);
        }
    }

    /**
     * The open air between two hull boxes, horizontally, by separating axes: the widest gap their shadows leave along either hull's beam
     * or length. Never more than the true distance between the boxes; at or below 0 they overlap. Unlike {@link #gap}, which measures
     * only along the line between the pivots, it reads two hulls side by side but out of line as apart.
     */
    static double clearance(Vec3 a, double yawA, Hull hullA, Vec3 b, double yawB, Hull hullB) {
        return clearance(a.x, a.z, yawA, hullA, b.x, b.z, yawB, hullB);
    }
    /** {@link #clearance} on bare coordinates, allocating nothing: it runs many times a tick while a grab steers close in. */
    private static double clearance(double ax, double az, double yawA, Hull hullA, double bx, double bz, double yawB, Hull hullB) {
        double dx = bx - ax, dz = bz - az;
        double a = Math.toRadians(yawA), ca = Math.cos(a), sa = Math.sin(a), b = Math.toRadians(yawB), cb = Math.cos(b), sb = Math.sin(b);
        // each hull's beam axis is (cos, sin) and its length axis (-sin, cos), as ShipPose.rotate turns +x and +z
        double best = separation(dx, dz, ca, sa, ca, sa, hullA, cb, sb, hullB);
        best = Math.max(best, separation(dx, dz, -sa, ca, ca, sa, hullA, cb, sb, hullB));
        best = Math.max(best, separation(dx, dz, cb, sb, ca, sa, hullA, cb, sb, hullB));
        return Math.max(best, separation(dx, dz, -sb, cb, ca, sa, hullA, cb, sb, hullB));
    }
    /** The gap two hulls' shadows leave along the unit axis (ux, uz). */
    private static double separation(double dx, double dz, double ux, double uz, double ca, double sa, Hull hullA, double cb, double sb, Hull hullB) {
        double extentA = Math.abs(ux * ca + uz * sa) * hullA.halfBeam() + Math.abs(-ux * sa + uz * ca) * hullA.halfLength();
        double extentB = Math.abs(ux * cb + uz * sb) * hullB.halfBeam() + Math.abs(-ux * sb + uz * cb) * hullB.halfLength();
        return Math.abs(dx * ux + dz * uz) - extentA - extentB;
    }

    /** The holds to fly: a heading in [0, 360) (0 north, 90 east), an altitude, and a cruise speed, or NaN when the telegraph drives. */
    public record Command(double heading, double altitude, double cruiseSpeed, int telegraph) {}

    /** The encounter it flies for; null for a brain that only holds commands. */
    private final PirateEncounter encounter;
    private Command last;
    private int ticks;
    /** From the last second's look ahead: the altitude that clears the ground, and the speed factor. */
    private double probeAltitude = Double.NEGATIVE_INFINITY, slowFactor = 1;
    /** The drifting pod it swings in for, from the last second's scan. */
    private PodEntity pod;
    /** Each cannon's last shot, by cell; cleared whenever Engage begins, which starts every clock. */
    private final Map<BlockPos, Long> fired = new HashMap<>();
    /** The game time before which a due cannon that could not fire last time does not try again, by cell; cleared with {@link #fired}. */
    private final Map<BlockPos, Long> retry = new HashMap<>();
    /** The game time Engage last began, or -1 outside it. */
    private long engagedAt = -1;
    /** Whether, at the last second's look, someone was aboard the target or near it. */
    private boolean witnessed;
    /** Ticks left backing out after a touch, and the way it backs (0 not chosen yet). */
    private int backOutTicks, backOutSign;
    /** Touches in a row while backing out, so a wedged hull climbs or sinks further each time. */
    private int touches;
    /** Whether the touch it is backing from was on no ship within its clearance (a block or the ground). */
    private boolean terrainTouch;
    /** The side of its target it keeps station on (1 starboard, -1 port, 0 the side it is on), and how often a ship in the way moved it. */
    private int stationSide, sideMoves;
    /** The end of its target it rounds to reach a station moved to the other side: 1 the bow, -1 the stern, away from the ship in the way. */
    private int crossEnd = 1;
    /** The game time before which it does not try to hook a pod again, after a steal whose write failed. */
    private long hookAgainAt = Long.MIN_VALUE;

    PirateBrain() { this(null); }
    PirateBrain(PirateEncounter encounter) { this.encounter = encounter; }

    /** The state after {@code state}, given {@code f}. */
    static State next(State state, Facts f) {
        if (state == State.FLEE || state == State.CRIPPLED) return state;
        if (f.hooked() || f.lostFraction() >= FLEE_LOSS || breaksOff(f)) return State.FLEE;
        if (f.podNear()) return State.GRAB;
        return switch (state) {
            case APPROACH -> f.targetGap() <= ENGAGE_RANGE ? State.ENGAGE : State.APPROACH;
            case ENGAGE -> f.targetGap() > DISENGAGE_RANGE ? State.APPROACH : State.ENGAGE;
            case GRAB -> f.targetGap() <= ENGAGE_RANGE ? State.ENGAGE : State.APPROACH;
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
    static boolean ends(int lostContact, int abandoned, int escape, int fleeing) {
        return lostContact >= END_TICKS || abandoned >= END_TICKS || escape >= END_TICKS || fleeing >= FLEE_TICKS;
    }
    static double speedCap(double targetInstalledMax) { return SPEED_CAP * targetInstalledMax; }
    static double lostFraction(int launchBlocks, int blocks) { return launchBlocks <= 0 ? 0 : 1 - (double) blocks / launchBlocks; }
    /** Crippled: 40% of its launch blocks lost, its lift short of its mass, or no engine left once it has also lost 10% of them. */
    static boolean crippled(int launchBlocks, int blocks, double lift, double mass, int engines) {
        return blocks <= (1 - CRIPPLE_LOSS) * launchBlocks || lift < mass || engines == 0 && blocks <= (1 - ENGINE_CRIPPLE_LOSS) * launchBlocks;
    }

    /** Whether a pirate that has had no engine for {@code powerlessTicks} in a row is wrecked. */
    static boolean beatenPowerless(int powerlessTicks) { return powerlessTicks >= POWERLESS_TICKS; }

    /** The compass bearing from {@code from} to {@code to}, in [0, 360). */
    static double bearing(Vec3 from, Vec3 to) { return Mth.positiveModulo(Math.toDegrees(Math.atan2(to.x - from.x, -(to.z - from.z))), 360); }

    static Command approach(Vec3 pirate, Vec3 target, double cap) {
        return new Command(bearing(pirate, target), target.y + STATION_RISE, cap, Telegraph.STOP);
    }
    /**
     * The lane: how far abeam of the target's pivot the pirate's pivot must be before its hull, swung {@link #MAX_BEAR} off a
     * parallel course, clears the target's side.
     */
    static double lane(Hull pirate, Hull target) {
        double a = Math.toRadians(MAX_BEAR);
        return target.halfBeam() + pirate.halfLength() * Math.sin(a) + pirate.halfBeam() * Math.cos(a);
    }
    /** The station's offset abeam, pivot to pivot: {@link #STATION} of open air between the sides, and always clear of the lane. */
    static double station(Hull pirate, Hull target) {
        return Math.max(STATION + pirate.halfBeam() + target.halfBeam(), lane(pirate, target) + LANE_MARGIN);
    }
    /**
     * Station keeping: a parallel course on the side it is on, steering in or out by how far it is abeam and matching speed along.
     * Still in the target's lane (ahead or astern of it), it steps sideways instead: at full cap, turned just far enough off the
     * target's course that it keeps pace and never closes on it along.
     */
    static Command engage(Vec3 pirate, Hull pirateHull, Vec3 target, Hull targetHull, double targetYaw, double targetSpeed, double cap) {
        return engage(pirate, pirateHull, target, targetHull, targetYaw, targetSpeed, cap, 0, 1);
    }
    /**
     * The same with its station on side {@code stationSide} of the target (1 starboard, -1 port, 0 the side it is on). On the other side
     * and outside the lane, it first rounds the target's bow ({@code crossEnd} 1) or stern (-1; always, for a moving target), a station's
     * distance beyond it, rather than flying straight across through whatever stood on its old station. Short of that end it first runs
     * along at the distance abeam it has, so the line never cuts inboard across the ship in the way.
     */
    static Command engage(Vec3 pirate, Hull pirateHull, Vec3 target, Hull targetHull, double targetYaw, double targetSpeed, double cap, int stationSide, int crossEnd) {
        Vec3 f = ShipPose.rotate(new Vec3(0, 0, -1), targetYaw), r = ShipPose.rotate(new Vec3(1, 0, 0), targetYaw);
        double abeam = pirate.subtract(target).dot(r);
        double side = stationSide != 0 ? stationSide : abeam >= 0 ? 1 : -1;
        if (abeam * side < 0 && Math.abs(abeam) >= lane(pirateHull, targetHull) && cap > 0) {
            // a moving target is rounded astern: at most 90% of its speed, it could never get round the bow
            int end = targetSpeed > GRAB_MIN ? -1 : crossEnd;
            double beyond = targetHull.halfLength() + station(pirateHull, targetHull);
            Vec3 round = target.add(f.scale(end * beyond)).add(0, STATION_RISE, 0);
            // short of that end, it keeps out where it is abeam and runs along until past it: the ship in the way lies inboard
            if (pirate.subtract(target).dot(f) * end < beyond - STATION_SLACK) round = round.add(r.scale(abeam));
            return new Command(bearing(pirate, round), round.y, Math.clamp(Math.max(targetSpeed, 0) + Math.hypot(round.x - pirate.x, round.z - pirate.z) * ALONG_GAIN, GRAB_MIN, cap),
                    Telegraph.STOP);
        }
        if (Math.abs(abeam) < lane(pirateHull, targetHull) && cap > 0) {
            double bear = Math.max(MAX_BEAR, Math.toDegrees(Math.acos(Math.clamp(targetSpeed / cap, 0, 1))));
            return new Command(Mth.positiveModulo(targetYaw + side * bear, 360), target.y + STATION_RISE, cap, Telegraph.STOP);
        }
        Vec3 e = target.add(r.scale(side * station(pirateHull, targetHull))).add(0, STATION_RISE, 0).subtract(pirate);
        double heading = Mth.positiveModulo(targetYaw + Math.clamp(e.dot(r) * LATERAL_GAIN, -MAX_BEAR, MAX_BEAR), 360);
        double speed = Math.clamp(targetSpeed + e.dot(f) * ALONG_GAIN, 0, cap);
        // its station well off (astern or abeam) and too little speed along to steer in by: it turns and flies to it
        if (speed < GRAB_MIN && Math.hypot(e.x, e.z) > STATION_SLACK) {
            Vec3 at = pirate.add(e);
            return new Command(bearing(pirate, at), at.y, Math.clamp(Math.hypot(e.x, e.z) * ALONG_GAIN, GRAB_MIN, cap), Telegraph.STOP);
        }
        return new Command(heading, target.y + STATION_RISE, speed, Telegraph.STOP);
    }
    /**
     * How much open air a pirate keeps from its target while grabbing: it grows by {@link #REACH_PER_LENGTH} for each block of half-length
     * past {@link #SMALL_HALF_LENGTH}, so a big hull, slow to turn and to stop, stands further off.
     */
    static double sizeAllowance(Hull hull) { return Math.max(0, hull.halfLength() - SMALL_HALF_LENGTH) * REACH_PER_LENGTH; }
    static double grabClearance(Hull hull) { return GRAB_CLEARANCE + sizeAllowance(hull); }
    /**
     * The box its grapnel reaches round a hull box: {@link #GRAPNEL_REACH} out, {@link #HOOK_RANGE} up and that plus {@link #GRAPNEL_DROP}
     * down. Round the ship-local hull box it is the grapnel's true reach; round the world box of a turned hull, only the broad search.
     */
    static AABB grapnelBox(AABB hull) { return hull.inflate(GRAPNEL_REACH, HOOK_RANGE, GRAPNEL_REACH).expandTowards(0, -GRAPNEL_DROP, 0); }
    /**
     * Whether a ship at {@code pose}, its pivot-local hull box {@code hull}, can hook a pod at {@code pod}: the pod lies in its
     * {@link #grapnelBox} measured in the ship's own frame, and the line to it from the nearest point of its hull does not pass through its
     * target's hull box ({@code targetHull} in the frame of {@code targetPose}; both null for no target), so it never hooks through the
     * ship it robs.
     */
    static boolean hooks(ShipPose pose, AABB hull, Vec3 pod, ShipPose targetPose, AABB targetHull) {
        Vec3 local = pose.toLocal(pod);
        if (!grapnelBox(hull).contains(local)) return false;
        if (targetPose == null || targetHull == null) return true;
        Vec3 from = pose.toWorld(new Vec3(Math.clamp(local.x, hull.minX, hull.maxX), Math.clamp(local.y, hull.minY, hull.maxY), Math.clamp(local.z, hull.minZ, hull.maxZ)));
        Vec3 a = targetPose.toLocal(from), b = targetPose.toLocal(pod);
        return !targetHull.contains(a) && !targetHull.contains(b) && targetHull.clip(a, b).isEmpty();
    }
    /** Where a pod drifting at {@code velocity} b/t will be once a pirate at {@code speed} has closed the horizontal distance, at most {@link #GRAB_LEAD} ticks on. */
    static Vec3 lead(Vec3 pirate, Vec3 pod, Vec3 velocity, double speed) {
        double ticks = Math.min(GRAB_LEAD, Math.hypot(pod.x - pirate.x, pod.z - pirate.z) / Math.max(GRAB_MIN, speed));
        return pod.add(velocity.scale(ticks));
    }
    /**
     * Swinging in for a pod: it steers for where the pod will be, its keel ({@code keelDepth} below its pivot) at the pod's height, fast
     * until the pod is nearly in hook reach. Against a {@code target} (null for none) it keeps {@link #grabClearance} of open air from it,
     * slowing or braking if it must, see {@link #clearHeading}, so it never runs into the ship it robs.
     */
    static Command grab(Body pirate, double keelDepth, Vec3 pod, Vec3 podVelocity, double ownMax, Body target) {
        double fast = Math.max(GRAB_MIN, ownMax);
        Vec3 aim = lead(pirate.pivot(), pod, podVelocity, fast), to = new Vec3(aim.x - pirate.pivot().x, 0, aim.z - pirate.pivot().z);
        // how far the pod lies outside its hull box, measured in its own frame, less the grapnel's reach
        Vec3 local = ShipPose.rotate(to, -pirate.yaw());
        double closing = Math.max(0, Math.hypot(Math.max(0, Math.abs(local.x) - pirate.hull().halfBeam()), Math.max(0, Math.abs(local.z) - pirate.hull().halfLength())) - GRAPNEL_REACH);
        double speed = Math.clamp(closing * GRAB_GAIN + podVelocity.horizontalDistance(), GRAB_MIN, fast);
        double heading = to.lengthSqr() < 1e-6 ? Mth.positiveModulo(pirate.yaw(), 360) : bearing(pirate.pivot(), aim);
        if (target == null) return new Command(heading, aim.y + keelDepth, speed, Telegraph.STOP);
        Steer steer = clearHeading(pirate, heading, speed, target);
        return new Command(steer.heading(), aim.y + keelDepth, steer.speed(), Telegraph.STOP);
    }
    /** A heading and a cruise speed that keep clear of the target. */
    record Steer(double heading, double speed) {}
    /**
     * The heading nearest {@code wanted}, flown at {@code speed} or else braking to a stop, that keeps {@link #grabClearance} of open
     * air ({@link #clearance}) from {@code target} (already closer, it may lose {@link #CLOSE_SLACK} of what is left, but never go below
     * {@link #CLOSE_FLOOR}, and inside that it loses none) over the next {@link #HORIZON}
     * ticks, flown as the ship would fly it: its turn building and settling at its own rate, the way it carries on past the turn and
     * its speed changing at its own pace (see {@link #flies}), the target held to its course and turn. With none, it brakes on the
     * heading that keeps the most air. Far enough off that nothing it does in that time could close the hulls, the wanted course stands.
     */
    static Steer clearHeading(Body pirate, double wanted, double speed, Body target) {
        double now = clearance(pirate.pivot(), pirate.yaw(), pirate.hull(), target.pivot(), target.yaw(), target.hull());
        double margin = grabClearance(pirate.hull());
        double run = Math.max(speed, pirate.velocity().horizontalDistance()), drift = target.velocity().horizontalDistance();
        if (now > margin + pirate.hull().halfBeam() + pirate.hull().halfLength() + (run + drift) * HORIZON) return new Steer(Mth.positiveModulo(wanted, 360), speed);
        // inside the margin it may give up a little air to run on, never below the floor; inside the floor it gives up none
        double need = Math.max(Math.min(margin, now) - CLOSE_SLACK, Math.min(now, CLOSE_FLOOR)) - 1e-6;
        double away = Mth.wrapDegrees(wanted - bearing(pirate.pivot(), target.pivot())) >= 0 ? 1 : -1;
        double bestHeading = pirate.yaw(), bestAir = Double.NEGATIVE_INFINITY;
        for (double pace : speed > 0 ? new double[] {speed, 0} : new double[] {0})
            for (int k = 0; k * STEER_STEP <= 180; k++)
                for (int j = 0; j < (k == 0 || k * STEER_STEP == 180 ? 1 : 2); j++) {
                    double heading = Mth.positiveModulo(wanted + (j == 0 ? away : -away) * k * STEER_STEP, 360);
                    double air = flies(pirate, heading, pace, target, need);
                    if (air >= need) return new Steer(heading, pace);
                    if (pace == 0 && air > bestAir) { bestAir = air; bestHeading = heading; }
                }
        return new Steer(Mth.positiveModulo(bestHeading, 360), 0);
    }
    /**
     * Any command flown near its target: its heading (and, if it must, its speed) goes through {@link #clearHeading}, so the turn onto it
     * never swings the hull into the target, fresh from a grab or stepping out of the lane. A telegraph command is flown at the ship's top
     * speed for the check; if only braking keeps clear, it becomes a cruise to a stop.
     */
    static Command steered(Command c, Body pirate, Body target) {
        if (c == null || target == null) return c;
        boolean telegraph = Double.isNaN(c.cruiseSpeed());
        Steer steer = clearHeading(pirate, c.heading(), telegraph ? pirate.topSpeed() : c.cruiseSpeed(), target);
        if (telegraph && steer.speed() == 0 && pirate.topSpeed() > 0) return new Command(steer.heading(), c.altitude(), 0, Telegraph.STOP);
        return new Command(steer.heading(), c.altitude(), telegraph ? Double.NaN : steer.speed(), c.telegraph());
    }
    /**
     * The least open air between the hulls over {@link #HORIZON} ticks of the pirate flying a heading lock on {@code heading} at a cruise
     * of {@code speed}, checked every {@link #SAMPLE} ticks; it stops looking once that drops below {@code need}. The flight follows
     * {@link dev.skydock.ship.ShipPhysics}: the lock asks {@code clamp(error / 15 − yaw rate / 2, ±1)} of the ship's turn rate, which the
     * yaw rate approaches .18°/t a tick (.28 when settling); speed along the hull changes by at most its acceleration a tick (and drag
     * besides when slowing); sideways speed, what a turn leaves of the old course, dies by the lateral damping and drag.
     */
    static double flies(Body pirate, double heading, double speed, Body target, double need) {
        Vec3 p = pirate.pivot(), v = pirate.velocity(), t = target.pivot(), tv = target.velocity();
        double x = p.x, z = p.z, yaw = pirate.yaw(), rate = pirate.yawRate(), vx = v.x, vz = v.z;
        double least = clearance(x, z, yaw, pirate.hull(), t.x, t.z, target.yaw(), target.hull());
        for (int tick = 1; tick <= HORIZON && least >= need; tick++) {
            double steer = Math.clamp(Mth.wrapDegrees(heading - yaw) / 15 - rate / 2, -1, 1), desired = steer * pirate.turnRate();
            rate += Math.clamp(desired - rate, -TURN_RAMP, TURN_RAMP);
            yaw += rate;
            double a = Math.toRadians(yaw), fx = Math.sin(a), fz = -Math.cos(a);
            double along = vx * fx + vz * fz, sideX = vx - fx * along, sideZ = vz - fz * along;
            along += speed > along ? Math.min(pirate.accel(), speed - along) : -Math.min(along - speed, pirate.accel() * .5 + along * (1 - FlightDynamics.DRAG));
            double keep = FlightDynamics.DRAG * (1 - LATERAL_DAMPING);
            vx = fx * along + sideX * keep; vz = fz * along + sideZ * keep;
            x += vx; z += vz;
            if (tick % SAMPLE == 0)
                least = Math.min(least, clearance(x, z, yaw, pirate.hull(), t.x + tv.x * tick, t.z + tv.z * tick, target.yaw() + target.yawRate() * tick, target.hull()));
        }
        return least;
    }
    /**
     * Once it has touched its target, the way out: no turn (its heading held where it points, so nothing swings), straight along its own
     * length away from the target ({@code sign} 1 ahead, -1 astern, 0 to choose by which end is nearer the target), easing up or down
     * away from it. Null once it has {@link #grabClearance} of open air again.
     */
    static Command backOut(Body pirate, Body target, int sign) { return backOut(pirate, target, sign, 0); }
    /** The same after {@code touches} touches in a row while backing out: each eases it a further {@link #BACK_OUT_RISE} up or down. */
    static Command backOut(Body pirate, Body target, int sign, int touches) {
        if (clearance(pirate.pivot(), pirate.yaw(), pirate.hull(), target.pivot(), target.yaw(), target.hull()) >= grabClearance(pirate.hull())) return null;
        int way = sign != 0 ? sign : backOutSign(pirate, target);
        double rise = (pirate.pivot().y >= target.pivot().y ? BACK_OUT_RISE : -BACK_OUT_RISE) * (1 + touches);
        return new Command(Mth.positiveModulo(pirate.yaw(), 360), pirate.pivot().y + rise, Double.NaN, way > 0 ? Telegraph.HALF : Telegraph.ASTERN);
    }
    /** Of {@code ships}, the one whose hull is nearest the pirate's, or null for none. */
    static Body nearest(Body pirate, List<Body> ships) {
        Body best = null; double air = Double.POSITIVE_INFINITY;
        for (Body b : ships) {
            double c = clearance(pirate.pivot(), pirate.yaw(), pirate.hull(), b.pivot(), b.yaw(), b.hull());
            if (c < air) { air = c; best = b; }
        }
        return best;
    }
    /** Its target and every other ship whose hull box lies within its grab clearance (and a block) of its own: what it may have touched. */
    private static List<Body> touching(ServerLevel level, Ship ship, Ship target) {
        AABB near = ship.hullWorldBounds().inflate(grabClearance(Hull.of(ship)) + 1);
        List<Body> ships = new ArrayList<>();
        if (target != null) ships.add(Body.of(target));
        for (Ship other : ShipManager.ships(level))
            if (other != ship && other != target && other.dimension.equals(ship.dimension) && near.intersects(other.hullWorldBounds())) ships.add(Body.of(other));
        return ships;
    }
    /** Ahead (1) when the target lies astern of the pirate's pivot, else astern (-1). */
    /**
     * Backing from a touch on no ship (a block or the ground): its heading held, astern unless it touched backing that way ({@code sign}
     * -1 or 0 astern, 1 ahead), climbing {@link #BACK_OUT_RISE} more for each touch in a row.
     */
    static Command terrainBackOut(Body pirate, int sign, int touches) {
        return new Command(Mth.positiveModulo(pirate.yaw(), 360), pirate.pivot().y + BACK_OUT_RISE * (1 + touches), Double.NaN, sign > 0 ? Telegraph.HALF : Telegraph.ASTERN);
    }
    /**
     * After a touch on a ship other than its target, the side to keep station on: the side of the target away from that ship, so a ship
     * parked on its station does not draw it back into the same touch. After {@link #SIDE_MOVES} moves (both sides in the way) it keeps
     * the side it has.
     */
    int awayFrom(Vec3 bystander, Ship target) {
        if (sideMoves >= SIDE_MOVES) return stationSide;
        sideMoves++;
        crossEnd = endAway(bystander, PirateDirector.centre(target), target.pose.yaw());
        return sideAway(bystander, PirateDirector.centre(target), target.pose.yaw());
    }
    /** The side of a target at {@code target}, heading {@code yaw}, away from a ship at {@code bystander}: 1 starboard, -1 port. */
    static int sideAway(Vec3 bystander, Vec3 target, double yaw) {
        return bystander.subtract(target).dot(ShipPose.rotate(new Vec3(1, 0, 0), yaw)) >= 0 ? -1 : 1;
    }
    /** The end of a target at {@code target}, heading {@code yaw}, away from a ship at {@code bystander}: 1 the bow, -1 the stern. */
    static int endAway(Vec3 bystander, Vec3 target, double yaw) {
        return bystander.subtract(target).dot(ShipPose.rotate(new Vec3(0, 0, -1), yaw)) > 0 ? -1 : 1;
    }
    static int backOutSign(Body pirate, Body target) {
        double a = Math.toRadians(pirate.yaw());
        double along = (pirate.pivot().x - target.pivot().x) * Math.sin(a) - (pirate.pivot().z - target.pivot().z) * Math.cos(a);
        return along >= 0 ? 1 : -1;
    }
    static Command flee(Vec3 pirate, Vec3 threat, double startY) {
        return new Command(bearing(threat, pirate), startY + FLEE_CLIMB, Double.NaN, Telegraph.FLANK);
    }
    /**
     * Whether the ground ahead is too steep to climb over in time at {@code speed}, climbing at {@code rate} b/t. Each entry of
     * {@code ahead} is {distance to it less one probe spacing, its height plus the margin less the keel's}.
     */
    static boolean mustSlow(double speed, double rate, List<double[]> ahead) {
        for (double[] a : ahead) {
            double climb = TerrainProbe.climbTicks(a[1], rate);
            if (climb > 0 && TerrainProbe.run(speed, speed, 0, climb) >= a[0]) return true;
        }
        return false;
    }
    static int fireInterval(int rank) { return rank == 2 ? FIRE_MATE : FIRE_OTHER; }
    static double spread(DockTier tier) { return tier == DockTier.SCOUT ? SPREAD_SCOUT : SPREAD; }
    /** Whether it may fire on its target: only with crew aboard it or a player within {@link #WITNESS_RANGE}, never on an empty hull. */
    static boolean mayFire(boolean crewAboardTarget, boolean playerNearTarget) { return crewAboardTarget || playerNearTarget; }
    static boolean prefersPod(RandomSource random) { return random.nextFloat() < POD_CHANCE; }
    /**
     * The look {yaw, pitch} a shot at the ship-local {@code local} leaves on, with its crew's jitter, held to a player cannon's arc, so a
     * shot at the arc's edge never leaves it.
     */
    static float[] jittered(Direction facing, Vec3 local, double yawJitter, double pitchJitter) {
        return new float[] {CannonAim.holdYaw(facing, (float) (CannonAim.yawOf(local) + yawJitter)), CannonAim.holdPitch((float) (CannonAim.pitchOf(local) + pitchJitter))};
    }
    /** Whether a cannon facing {@code facing} can bear on the ship-local (north-frame) aim, by a player cannon's arc. */
    static boolean bears(Direction facing, Vec3 localAim) { return CannonAim.inArc(facing, CannonAim.yawOf(localAim), CannonAim.pitchOf(localAim)); }
    /** Whether a shot {@code distance} from a crew member holding a pod knocks it loose: only when the hull holds no pod of its own to aim at. */
    static boolean knocksPod(double distance, boolean holdsPod, int hullPods) { return distance <= KNOCK_RANGE && holdsPod && hullPods == 0; }
    /** The ticks a cannon waits between shots: its crew's interval, never less than a player cannon's reload. */
    static int gap(int interval) { return Math.max(interval, CannonAim.RELOAD); }
    static boolean reloaded(long now, long last, int interval) { return CannonAim.ready(now, last, gap(interval)); }
    /** Whether a cannon tries to fire this tick: reloaded, and past any retry wait from a try that could not fire. */
    static boolean due(long now, long last, int interval, long retryAt) { return now >= retryAt && reloaded(now, last, interval); }
    /** When a cannon that could not fire at {@code now} tries again: a short wait, never sooner than its reload. */
    static long retryAt(long now, long last, int interval) { return Math.max(now + RETRY, last + gap(interval)); }
    /** Whether it may try to hook a pod at {@code now}, past any wait from a steal whose write failed. */
    static boolean mayHook(long now, long hookAgainAt) { return now >= hookAgainAt; }
    /** When it tries to hook again after a steal whose write failed at {@code now}. */
    static long hookBackoff(long now) { return now + STEAL_BACKOFF; }
    /** Whether an aim point lies within a shot's flight. */
    static boolean inRange(double distance) { return distance <= CannonAim.RANGE; }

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
    public void resumed(Ship ship) {
        if (last != null) apply(ship, last);
        // a stop is a touch (a hull or the ground): it backs out before it steers again, the other way if it touched while backing
        touches = backOutTicks > 0 ? touches + 1 : 0;
        backOutSign = backOutTicks > 0 ? -backOutSign : 0;
        backOutTicks = BACK_OUT_TICKS;
    }

    @Override public Autopilot.Mode mode() { return Autopilot.Mode.NPC; }

    @Override public void tick(MinecraftServer server, ServerLevel level, Ship ship) {
        if (encounter == null) return;
        Ship target = ShipManager.get(server, encounter.target);
        if (target != null && (!target.phase.equals("active") || !target.dimension.equals(ship.dimension))) target = null;
        Vec3 me = PirateDirector.centre(ship);
        if (ticks++ % TerrainProbe.INTERVAL == 0) second(server, level, ship, target, me);
        if (encounter.state == State.GRAB) hook(server, level, ship);
        if (encounter.state == State.ENGAGE && target != null) gunnery(level, ship, target);
        else { engagedAt = -1; fired.clear(); retry.clear(); }
        if (backOutTicks > 0) {
            boolean first = backOutTicks == BACK_OUT_TICKS;
            backOutTicks--;
            // away from whichever hull it touched, its target or any other ship; with none inside its clearance it touched a block
            Body self = Body.of(ship), touched = nearest(self, touching(level, ship, target));
            Command fromShip = touched == null ? null : backOut(self, touched, backOutSign, touches);
            if (first) {
                terrainTouch = fromShip == null;
                if (!terrainTouch && target != null && !touched.pivot().equals(Body.of(target).pivot())) stationSide = awayFrom(touched.pivot(), target);
            }
            Command out = !terrainTouch ? fromShip
                    : BACK_OUT_TICKS - backOutTicks <= TERRAIN_BACK_OUT_TICKS ? terrainBackOut(self, backOutSign, touches) : null;
            if (out != null) {
                if (backOutSign == 0) backOutSign = terrainTouch ? -1 : backOutSign(self, touched);
                issue(ship, new Command(out.heading(), Math.max(out.altitude(), probeAltitude), out.cruiseSpeed(), out.telegraph()));
                return;
            }
            backOutTicks = 0;
        }
        Command c = command(level, ship, target, me);
        if (c == null) return;
        c = slowed(clearTerrain(c, probeAltitude), slowFactor);
        // a hold outside the build height would stop the hull against the ceiling over and over
        int hullHeight = (int) Math.ceil(ship.hullBounds().getYsize());
        double altitude = Route.clampAltitude((int) Math.ceil(c.altitude()), level.getMinBuildHeight(), level.getMaxBuildHeight(), hullHeight);
        issue(ship, new Command(c.heading(), altitude, c.cruiseSpeed(), c.telegraph()));
    }

    /** The command for the encounter's state, or null when there is none to give this tick. */
    private Command command(ServerLevel level, Ship ship, Ship target, Vec3 me) {
        Command c = unsteered(level, ship, target, me);
        return encounter.state == State.GRAB || target == null ? c : steered(c, Body.of(ship), Body.of(target));
    }
    private Command unsteered(ServerLevel level, Ship ship, Ship target, Vec3 me) {
        return switch (encounter.state) {
            case APPROACH -> target == null ? null : approach(me, PirateDirector.centre(target), speedCap(ShipPhysics.installedMaxSpeed(target)));
            case ENGAGE -> {
                if (target == null) yield null;
                Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), target.pose.yaw());
                yield engage(me, Hull.of(ship), PirateDirector.centre(target), Hull.of(target), target.pose.yaw(), target.velocity.dot(forward),
                        speedCap(ShipPhysics.installedMaxSpeed(target)), stationSide, crossEnd);
            }
            // with the pod gone (hooked, landed, netted or caught) it keeps its last holds, which were steered clear of the target, until
            // the next look moves its state on; heading at the target's centre from 4 blocks off would ram it
            case GRAB -> pod != null && !pod.isRemoved() && pod.drifting()
                    ? grab(Body.of(ship), -ship.hullBounds().minY, pod.position(), pod.getDeltaMovement(), ShipPhysics.installedMaxSpeed(ship),
                            target == null ? null : Body.of(target))
                    : null;
            case FLEE -> {
                ServerPlayer nearest = PirateDirector.nearestPlayer(level, me);
                Vec3 threat = nearest != null ? nearest.position() : target != null ? PirateDirector.centre(target)
                        : me.subtract(ShipPose.rotate(new Vec3(0, 0, -1), ship.pose.yaw()));
                yield flee(me, threat, encounter.fleeY);
            }
            case CRIPPLED -> null;
        };
    }

    private static boolean playerWithin(ServerLevel level, Vec3 at, double range) {
        for (ServerPlayer player : level.players()) if (!player.isSpectator() && player.position().distanceToSqr(at) <= range * range) return true;
        return false;
    }

    /**
     * In Engage, every tick: each cannon whose own clock is due fires on the target when someone is aboard or near it, at a pod it can
     * see or at the hull centre, led for the target's motion, inside the arc and range a player's cannon has. It needs no charge. A
     * cannon held by the shot cap stays due and tries again next tick.
     */
    private void gunnery(ServerLevel level, Ship ship, Ship target) {
        long now = level.getGameTime();
        if (engagedAt < 0) { engagedAt = now; fired.clear(); retry.clear(); }
        if (!witnessed) return;
        int interval = fireInterval(encounter.rank);
        double spread = spread(encounter.pattern.tier());
        RandomSource random = level.getRandom();
        Vec3 centre = target.hullWorldBounds().getCenter(), relative = target.velocity.subtract(ship.velocity);
        for (BlockPos cell : ship.cannonPositions()) {
            long last = fired.getOrDefault(cell, engagedAt);
            if (!due(now, last, interval, retry.getOrDefault(cell, Long.MIN_VALUE))) continue;
            Direction facing = ship.state(cell).getOptionalValue(HorizontalDirectionalBlock.FACING).orElse(null);
            if (facing == null) continue;
            Vec3 from = ship.blockToWorld(Vec3.atCenterOf(cell));
            // the hull centre first: a cannon that cannot bear on it waits without spending a pod search
            Vec3 local = localAim(ship, from, centre, relative, facing);
            if (local == null) { retry.put(cell, retryAt(now, last, interval)); continue; }
            Vec3 pod = prefersPod(random) ? visibleCell(level, ship, target, from, podCells(target), random) : null;
            Vec3 atPod = pod == null ? null : localAim(ship, from, pod, relative, facing);
            if (atPod != null) local = atPod;
            else {
                // the hull centre may be open air (the rigging under an envelope): a block of the hull it can see instead
                Vec3 block = visibleBlock(level, ship, target, from, centre, random);
                Vec3 atBlock = block == null ? null : localAim(ship, from, block, relative, facing);
                if (atBlock != null) local = atBlock;
            }
            float[] look = jittered(facing, local, (random.nextDouble() * 2 - 1) * spread, (random.nextDouble() * 2 - 1) * spread);
            Vec3 dir = ShipPose.rotate(Vec3.directionFromRotation(look[1], look[0]), ship.pose.yaw());
            Vec3 muzzle = from.add(dir.scale(MUZZLE));
            if (AetherShot.fire(level, muzzle, dir, ship.velocity, ship.id, null, target.id, AetherShot.CANNON) == null) { retry.put(cell, retryAt(now, last, interval)); continue; }
            fired.put(cell, now);
            retry.remove(cell);
            level.playSound(null, muzzle.x, muzzle.y, muzzle.z, SkydockSounds.CANNON_FIRE.get(), SoundSource.NEUTRAL, 1f, .9f + random.nextFloat() * .2f);
            PartNetwork.send(level.getServer(), ship, cell, PartNetwork.CANNON_FIRE, 0);
        }
    }
    /** The ship-local aim at {@code aim}, led for the relative motion, or null when it is out of range or outside the cannon's arc. */
    private static Vec3 localAim(Ship ship, Vec3 from, Vec3 aim, Vec3 relative, Direction facing) {
        Vec3 world = CannonAim.lead(from, aim, relative, CannonAim.SPEED).subtract(from);
        if (!inRange(world.length())) return null;
        Vec3 local = ShipPose.rotate(world, -ship.pose.yaw());
        return bears(facing, local) ? local : null;
    }
    /** The target's cargo pod cells, cached on its hull revision. */
    static List<BlockPos> podCells(Ship target) { return target.podPositions(); }
    /**
     * The world centre of a block of {@code target} the cannon at {@code from} sees: the one its line through the hull centre strikes
     * first, else a random block it sees first along its line, or null.
     */
    private static Vec3 visibleBlock(ServerLevel level, Ship ship, Ship target, Vec3 from, Vec3 centre, RandomSource random) {
        Vec3 past = centre.add(centre.subtract(from).normalize().scale(target.hullWorldBounds().getSize()));
        var hit = ShipRaycast.clip(level, from, past, s -> !s.id.equals(ship.id));
        if (hit.isPresent() && hit.get().ship() == target) return target.blockToWorld(Vec3.atCenterOf(hit.get().cell()));
        List<BlockPos> solid = target.blocks.entrySet().stream().filter(e -> !e.getValue().isAir()).map(Map.Entry::getKey).toList();
        return visibleCell(level, ship, target, from, solid, random);
    }
    /** The world centre of a random one of {@code cells} of {@code target} the cannon at {@code from} sees first along its line, or null. */
    private static Vec3 visibleCell(ServerLevel level, Ship ship, Ship target, Vec3 from, List<BlockPos> cells, RandomSource random) {
        if (cells.isEmpty()) return null;
        List<BlockPos> order = new ArrayList<>(cells);
        for (int i = 0; i < Math.min(POD_TRIES, order.size()); i++) {
            Collections.swap(order, i, i + random.nextInt(order.size() - i));     // a partial shuffle: only the cells it tries
            BlockPos cell = order.get(i);
            Vec3 at = target.blockToWorld(Vec3.atCenterOf(cell));
            Vec3 past = at.add(at.subtract(from).normalize());
            var hit = ShipRaycast.clip(level, from, past, s -> !s.id.equals(ship.id));
            if (hit.isPresent() && hit.get().ship() == target && hit.get().cell().equals(cell)) return at;
        }
        return null;
    }

    /** Once a second: what it sees, its next state, the ground ahead and the pods adrift near it. */
    private void second(MinecraftServer server, ServerLevel level, Ship ship, Ship target, Vec3 me) {
        AABB hull = ship.hullWorldBounds();
        List<PodEntity> pods = level.getEntitiesOfClass(PodEntity.class, hull.inflate(GRAB_RANGE), p -> p.drifting() && p.cargo() != null);
        pod = null; double best = Double.POSITIVE_INFINITY;
        for (PodEntity p : pods) { double d = p.position().distanceToSqr(me); if (d < best) { best = d; pod = p; } }
        boolean present = target != null;
        Vec3 aim = present ? PirateDirector.centre(target) : null;
        witnessed = present && mayFire(!PirateDirector.crew(server, target).isEmpty(), playerWithin(level, aim, WITNESS_RANGE));
        encounter.facts = new Facts(present, present ? me.distanceTo(aim) : Double.POSITIVE_INFINITY,
                present ? gap(me, ship.pose.yaw(), Hull.of(ship), aim, target.pose.yaw(), Hull.of(target)) : Double.POSITIVE_INFINITY, present && target.moored, present && target.landed,
                present ? aim.distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(target.dock)) : Double.POSITIVE_INFINITY,
                present && PirateDirector.harbourWithin.within(level, aim, BREAK_OFF_HARBOUR),
                lostFraction(encounter.launchBlocks, PirateDirector.cells(ship)), pod != null, encounter.hooked);
        State was = encounter.state;
        encounter.state = next(was, encounter.facts);
        if (encounter.state == State.FLEE && was != State.FLEE) encounter.fleeY = ship.pose.y();
        // the ground ahead, read from loaded columns only: an unloaded one counts as nothing, as a route's look ahead does
        if (level.dimensionType().hasCeiling()) { probeAltitude = Double.NEGATIVE_INFINITY; slowFactor = 1; return; }
        double buoyancy = ship.mass <= 0 ? 0 : (ship.lift - ship.mass) / ship.mass;
        double rate = TerrainProbe.climbRate(buoyancy, ship.nozzles.lift(), ship.powered), speed = ship.velocity.horizontalDistance();
        double keel = ship.pose.y() + ship.hullBounds().minY;
        List<TerrainProbe.Probe> probes = TerrainProbe.probe(level, ship, TerrainProbe.reach(speed, ship.appliedThrottle, rate));
        List<Integer> heights = new ArrayList<>(); List<double[]> ahead = new ArrayList<>();
        for (TerrainProbe.Probe p : probes) if (p.height() != TerrainProbe.UNKNOWN) {
            heights.add(p.height());
            ahead.add(new double[] {p.distance() - TerrainProbe.SPACING, p.height() + TerrainProbe.MARGIN - keel});
        }
        probeAltitude = TerrainProbe.target(Double.NEGATIVE_INFINITY, ship.hullBounds().minY, heights.stream().mapToInt(Integer::intValue).toArray());
        slowFactor = slowing(slowFactor, mustSlow(speed, rate, ahead));
    }

    /** In GRAB, every tick: a drifting pod its grapnel reaches ({@link #hooks}) is taken aboard, and the pirate runs with it. */
    private void hook(MinecraftServer server, ServerLevel level, Ship ship) {
        long now = level.getGameTime();
        if (encounter.hooked || !mayHook(now, hookAgainAt)) return;
        Ship target = ShipManager.get(server, encounter.target);
        ShipPose targetPose = target == null ? null : target.pose;
        AABB hull = ship.hullBounds(), targetHull = target == null ? null : target.hullBounds();
        for (PodEntity p : level.getEntitiesOfClass(PodEntity.class, grapnelBox(ship.hullWorldBounds()),
                p -> p.drifting() && p.cargo() != null && hooks(ship.pose, hull, p.position(), targetPose, targetHull))) {
            PodCargo cargo = p.cargo();
            try { if (!NpcShips.steal(server, ship.id, cargo)) return; }
            catch (RuntimeException e) {
                Skydock.LOGGER.error("Pirate ship {} could not hold a stolen pod; it stays adrift and the pirate waits before trying again", ship.id, e);
                hookAgainAt = hookBackoff(now);
                return;
            }
            p.discard();
            Map.Entry<UUID, Contract> holder = CargoSavedData.get(server).findContract(cargo.tag().contract());
            ServerPlayer online = holder == null ? null : server.getPlayerList().getPlayer(holder.getKey());
            if (online != null) ShipManager.tell(online, "message.skydock.pirate_took_cargo");
            encounter.hooked = true;
            return;
        }
    }
}
