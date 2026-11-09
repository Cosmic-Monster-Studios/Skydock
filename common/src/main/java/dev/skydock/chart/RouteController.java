package dev.skydock.chart;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.Autopilot;
import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPhysics;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.ShipSavedData;
import dev.skydock.ship.Telegraph;
import dev.skydock.ship.TerrainProbe;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Flies a chart table's route: it steers to each waypoint in turn through the heading lock, holds the waypoint's altitude or
 * {@link TerrainProbe#CLEARANCE} blocks over the highest ground seen ahead, and rings the telegraph straight down to the fastest step
 * that still makes the climb in time (STOP when none does), back up to the route speed once that ground is cleared. It flies through the ordinary holds and the telegraph, so the engines burn as usual.
 */
public final class RouteController implements Autopilot.Controller {
    /** What {@link #adopt} answers for a telegraph step the route must end on. */
    static final int END = Integer.MIN_VALUE, MAX_OBSTACLES = 16;
    /** How far under the clearance a keel may sit and still count as clear: the altitude hold closes on its target and never reaches it. */
    static final double CLEAR_SLACK = .5;
    private static final int UNSET = Integer.MIN_VALUE;

    /** A known ground height, at the column a probe read. */
    record Obstacle(double x, double z, int height) {}

    /**
     * Ground ahead as the speed rule sees it: how far the bow may run before reaching it (the probe's distance less one
     * {@link TerrainProbe#SPACING}, since the rise may start anywhere after the last probe short of it), and how far the keel must
     * climb to pass it with {@link TerrainProbe#MARGIN} to spare.
     */
    record Ahead(double distance, double climb) {}

    private final BlockPos table;
    private int routeSpeed = UNSET, current = UNSET, written = UNSET;
    private List<Obstacle> held = List.of();
    private double trim;
    private boolean approached;
    private BlockPos target;
    private long ticks;
    private double lastSpeed = Double.NaN;

    /** {@code table} is the chart table's cell in the hull; the route speed is read from it on the first loaded tick. */
    public RouteController(BlockPos table) { this.table = table.immutable(); }

    @Override public Autopilot.Mode mode() { return Autopilot.Mode.ROUTE; }

    /** The radius of the circle a ship turning at {@code turnRateDegPerTick} flies at {@code speedBpt}. */
    static double turnRadius(double speedBpt, double turnRateDegPerTick) { return speedBpt / Math.toRadians(turnRateDegPerTick); }

    /**
     * Whether a waypoint the ship cannot reach inside its turning circle counts as passed: it was approached on this leg, it is now
     * abeam or behind, and it lies within two turning radii and the arrival distance. {@code dx, dz} run from the pivot to its centre.
     */
    static boolean passed(double dx, double dz, double yaw, double turnRadius, boolean approached) {
        if (!approached) return false;
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), yaw);
        return dx * forward.x + dz * forward.z <= 0 && Math.hypot(dx, dz) <= 2 * turnRadius + Route.ARRIVAL;
    }

    /** The held and newly seen obstacles not yet behind the stern's clearance, the {@link #MAX_OBSTACLES} highest. */
    static List<Obstacle> remember(List<Obstacle> held, List<Obstacle> seen, double x, double z, double yaw, double sternDistance) {
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), yaw);
        double limit = -(sternDistance + TerrainProbe.CLEARANCE);
        return Stream.concat(held.stream(), seen.stream())
                .filter(o -> (o.x - x) * forward.x + (o.z - z) * forward.z >= limit)
                .distinct()
                .sorted(Comparator.comparingInt(Obstacle::height).reversed())
                .limit(MAX_OBSTACLES)
                .toList();
    }

    static int[] heights(List<Obstacle> held) { return held.stream().mapToInt(Obstacle::height).toArray(); }

    /** Whether the keel clears every held obstacle by {@link TerrainProbe#CLEARANCE}, give or take {@link #CLEAR_SLACK}. */
    static boolean clear(List<Obstacle> held, double keelY) {
        for (Obstacle o : held) if (o.height + TerrainProbe.CLEARANCE - keelY > CLEAR_SLACK) return false;
        return true;
    }

    /** The step to fly for the next second: the route speed once clear, else the fastest step that is safe. */
    static int speedStep(int routeSpeed, int safe, boolean clear) { return clear ? routeSpeed : safe; }

    /** What a probe tells the speed rule, for a keel at {@code keelY}. */
    static Ahead ahead(TerrainProbe.Probe p, double keelY) { return new Ahead(p.distance() - TerrainProbe.SPACING, p.height() + TerrainProbe.MARGIN - keelY); }

    /**
     * The fastest speed the ship may reach by the next look: this speed, plus as much again as it gained since the last
     * ({@code lastSpeed}, NaN on the first look), never past its engines' speed limit {@code limit}.
     */
    static double guardSpeed(double speed, double lastSpeed, double limit) {
        double gained = Double.isNaN(lastSpeed) ? 0 : Math.max(0, speed - lastSpeed);
        return Math.min(speed + gained, Math.max(speed, limit));
    }

    /**
     * The fastest step no faster than {@code current} at which the ship climbs over every ground {@code ahead} before its bow gets
     * there, or STOP when none does. A step must also leave room for STOP at the next look: a second at {@code guard} speed, then the
     * stopping run, still short of the ground before the climb is made. A ship at its engines' speed limit {@code limit} may fly
     * every lower step at that limit too (the limit, not the thrust, holds it there), so its lower steps are taken to fly at its
     * speed; below the limit a step settles at its share of the current step's power. {@code applied} is the applied throttle.
     */
    static int safeStep(int current, double speed, double guard, double applied, double limit, double rate, List<Ahead> ahead) {
        if (current <= Telegraph.STOP) return Telegraph.STOP;
        boolean limited = speed >= .97 * limit;
        for (int step = current; step > Telegraph.STOP; step--) {
            double power = Telegraph.power(step);
            double settle = step == current || limited ? speed : speed * power / Telegraph.power(current);
            int ramp = TerrainProbe.rampTicks(applied, power), stopRamp = TerrainProbe.rampTicks(Math.max(applied, power), 0);
            boolean safe = true;
            for (Ahead a : ahead) {
                double climb = TerrainProbe.climbTicks(a.climb(), rate);
                if (climb == 0) continue;
                if (TerrainProbe.run(speed, settle, ramp, climb) >= a.distance()
                        || guard * TerrainProbe.INTERVAL + TerrainProbe.run(guard, 0, stopRamp, climb) >= a.distance()) { safe = false; break; }
            }
            if (safe) return step;
        }
        return Telegraph.STOP;
    }

    /** The step to fly once the table's speed changes: the new speed at once when at speed, else no faster than it. */
    static int follow(int current, int routeSpeed, int tableSpeed) { return current == routeSpeed ? tableSpeed : Math.min(current, tableSpeed); }

    /** The route speed a telegraph changed under the route becomes, or {@link #END} when it was stopped or put astern. */
    static int adopt(int written, int observed) {
        if (observed == written) return written;
        return observed <= Telegraph.STOP ? END : Route.clampSpeed(observed);
    }

    /** Why a route the telegraph ended stopped: the engines ran dry, or someone stopped it. */
    static String endKey(int written, int observed, boolean powered) {
        return written > Telegraph.STOP && observed == Telegraph.STOP && !powered ? "message.skydock.route_no_fuel" : "message.skydock.route_stopped";
    }

    /** The altitude a finished route holds: the hold it flew (physics keeps it within 8 blocks of the ship), or the ship's own. */
    static double finalHold(double hold, double y) { return Double.isNaN(hold) ? Math.round(y) : hold; }

    /** Why a route cannot be flown, or "" when it can: the ship must be unmoored, have an engine and fuel, and the chart a waypoint. */
    static String refusal(boolean moored, int engines, int endurance, int waypoints) {
        if (moored) return "message.skydock.route_unmoor";
        if (engines == 0) return "message.skydock.route_no_engine";
        if (!DriveTelemetry.fuelled(endurance)) return "message.skydock.route_need_fuel";
        if (waypoints == 0) return "message.skydock.route_no_waypoints";
        return "";
    }

    /**
     * Flies the route charted on the table at hull cell {@code table}, in place of whatever autopilot or cruise flew the ship. The
     * replaced autopilot is ended first, so a glide leaves no held input behind and a route's fields are cleared before these are set.
     */
    public static void engage(ServerPlayer player, Ship ship, BlockPos table, ChartTableBlockEntity be) {
        String refusal = refusal(ship.moored, ship.engines, ship.endurance, be.waypoints().size());
        if (!refusal.isEmpty()) { ShipManager.tell(player, refusal); return; }
        MinecraftServer server = player.server;
        Autopilot.end(server, ship, null);
        ship.cruise = false;
        Autopilot.engage(server, ship, new RouteController(table.immutable()));
        // Set in the same tick as the engage: the controller ends a route whose table is not the ship's.
        ship.routeTable = table.immutable(); ship.routeLeg = 0;
        ShipManager.tell(player, be.waypoints().size() == 1 ? "message.skydock.route_engaged_one" : "message.skydock.route_engaged", be.waypoints().size(),
                Component.translatable(Route.SPEED_KEYS.get(Route.clampSpeed(be.routeSpeed()) - Telegraph.SLOW)));
    }

    /** Whether a route flies {@code ship}. */
    public static boolean flying(Ship ship) { return ship != null && ship.autopilot != null && ship.autopilot.mode() == Autopilot.Mode.ROUTE; }

    /** Stops the ship's route, if a route flies it: the telegraph goes to STOP and {@code player} is told. Otherwise nothing happens. */
    public static void stop(ServerPlayer player, Ship ship) {
        if (!flying(ship)) return;
        ship.telegraph = Telegraph.STOP;
        Autopilot.end(player.server, ship, null);
        ShipManager.tell(player, "message.skydock.route_stopped");
    }

    /** Engages the route again on every active ship that was flying one when the server stopped; its saved table and leg stay. */
    public static void resumeAll(MinecraftServer server) {
        for (Ship ship : List.copyOf(ShipSavedData.get(server).ships.values()))
            if (ship.phase.equals("active") && ship.routeTable != null && ship.autopilot == null)
                Autopilot.engage(server, ship, new RouteController(ship.routeTable));
    }

    @Override public void tick(MinecraftServer server, ServerLevel level, Ship ship) {
        // The table must still be the one the ship flies, and still a chart table in the hull.
        BlockState cell = ship.blocks.get(table);
        if (!table.equals(ship.routeTable) || cell == null || !cell.is(SkydockBlocks.CHART_TABLE.get())) {
            Autopilot.end(server, ship, "message.skydock.route_lost"); return;
        }
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (yard == null || ship.yard == null) return;
        BlockPos pos = ship.yard.offset(table);
        if (!yard.isLoaded(pos)) return;
        if (!(yard.getBlockEntity(pos) instanceof ChartTableBlockEntity be)) { Autopilot.end(server, ship, "message.skydock.route_lost"); return; }

        // 1. The table's speed: taken on the first loaded tick, followed whenever a SPEED press changes it.
        if (routeSpeed == UNSET) routeSpeed = current = be.routeSpeed();
        else if (be.routeSpeed() != routeSpeed) { current = follow(current, routeSpeed, be.routeSpeed()); routeSpeed = be.routeSpeed(); }

        // 2. A telegraph moved under the route: a new speed is adopted, a stop ends the route.
        if (written != UNSET && ship.telegraph != written) {
            int adopted = adopt(written, ship.telegraph);
            if (adopted == END) { Autopilot.end(server, ship, endKey(written, ship.telegraph, ship.powered)); return; }
            routeSpeed = current = adopted; be.routeSpeed(adopted);
        }

        // 3. The leg.
        List<BlockPos> waypoints = be.waypoints();
        double x = ship.pose.x(), z = ship.pose.z(), yaw = ship.pose.yaw();
        AABB hull = ship.hullBounds();
        int leg = Route.nextLeg(waypoints, Math.clamp(ship.routeLeg, 0, waypoints.size()), x, z);
        if (leg < waypoints.size()) {
            BlockPos w = waypoints.get(leg);
            double speed = ship.velocity.horizontalDistance();
            double radius = turnRadius(speed, FlightDynamics.turnRate(ship.mass, Math.max(hull.getXsize(), hull.getZsize())));
            if (passed(w.getX() + .5 - x, w.getZ() + .5 - z, yaw, radius, approached && w.equals(target))) leg++;
        }
        if (leg != ship.routeLeg) ship.routeLeg = leg;
        if (leg >= waypoints.size()) {
            ship.telegraph = Telegraph.STOP;
            ship.holdAltitude = finalHold(ship.holdAltitude, ship.pose.y());
            Autopilot.end(server, ship, "message.skydock.route_complete");
            return;
        }
        BlockPos w = waypoints.get(leg);
        if (!w.equals(target)) { target = w; trim = 0; approached = false; }

        // 4. Steer for the waypoint.
        double dx = w.getX() + .5 - x, dz = w.getZ() + .5 - z;
        Vec3 forward = ShipPose.rotate(new Vec3(0, 0, -1), yaw);
        if (dx * forward.x + dz * forward.z > 0) approached = true;
        ship.headingLock = Navigation.berth(ship.pose, new Vec3(w.getX() + .5, ship.pose.y(), w.getZ() + .5), 0).bearing();
        ship.cruise = false;

        // 5. The leg's altitude and the pilot's trim on it.
        int minBuild = level.getMinBuildHeight(), maxBuild = level.getMaxBuildHeight(), hullHeight = (int) Math.ceil(hull.getYsize());
        int legY = Route.clampAltitude(w.getY(), minBuild, maxBuild, hullHeight);
        int lo = Route.clampAltitude(Integer.MIN_VALUE, minBuild, maxBuild, hullHeight), hi = Route.clampAltitude(Integer.MAX_VALUE, minBuild, maxBuild, hullHeight);
        trim = Math.clamp(legY + trim + ship.climb * .15, lo, hi) - legY;

        // 6. Once a second, look ahead as far as the ship's speed needs and set the speed.
        if (ticks++ % TerrainProbe.INTERVAL == 0 && !level.dimensionType().hasCeiling()) {
            double bottom = ship.pose.y() + hull.minY;
            double buoyancy = ship.mass <= 0 ? 0 : (ship.lift - ship.mass) / ship.mass;
            double rate = TerrainProbe.climbRate(buoyancy, ship.nozzles.lift(), ship.powered);
            double speed = ship.velocity.horizontalDistance(), limit = ShipPhysics.installedMaxSpeed(ship);
            double guard = guardSpeed(speed, lastSpeed, limit);
            lastSpeed = speed;
            List<TerrainProbe.Probe> probes = TerrainProbe.probe(level, ship, TerrainProbe.reach(guard, ship.appliedThrottle, rate));
            List<Obstacle> seen = new ArrayList<>(probes.size());
            List<Ahead> ahead = new ArrayList<>(probes.size());
            for (TerrainProbe.Probe p : probes) if (p.height() != TerrainProbe.UNKNOWN) { seen.add(new Obstacle(p.x(), p.z(), p.height())); ahead.add(ahead(p, bottom)); }
            held = remember(held, seen, x, z, yaw, hull.maxZ);
            current = speedStep(routeSpeed, safeStep(current, speed, guard, ship.appliedThrottle, limit, rate, ahead), clear(held, bottom));
        }

        // 7. Write the hold and the telegraph.
        ship.holdAltitude = Route.clampAltitude((int) Math.ceil(TerrainProbe.target(legY + trim, hull.minY, heights(held))), minBuild, maxBuild, hullHeight);
        ship.telegraph = written = current;
    }
}
