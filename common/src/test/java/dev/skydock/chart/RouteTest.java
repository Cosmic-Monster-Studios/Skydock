package dev.skydock.chart;

import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Telegraph;
import dev.skydock.ship.TerrainProbe;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RouteTest {
    @Test void waypointAltitudesStayInsideTheWorld() {
        assertEquals(300, Route.clampAltitude(330, -64, 320, 20)); assertEquals(-44, Route.clampAltitude(-80, -64, 320, 20)); assertEquals(150, Route.clampAltitude(150, -64, 320, 20));
        assertEquals(32, Route.clampAltitude(70, 0, 64, 40));   // a world too short for the hull: its middle, never an exception
    }
    @Test void aLegEndsWithin16BlocksAndSkipsWaypointsBunchedTogether() {
        List<BlockPos> w = List.of(new BlockPos(0, 90, -100), new BlockPos(4, 90, -96), new BlockPos(0, 90, -400));
        assertEquals(0, Route.nextLeg(w, 0, .5, -83));    // 16.5 blocks short of the first
        assertEquals(2, Route.nextLeg(w, 0, 0, -85));     // within 16 of the first and the second
        assertEquals(3, Route.nextLeg(w, 2, 0, -395));    // the last: the route is complete
        assertEquals(0, Route.nextLeg(w, -4, 0, 0)); assertEquals(3, Route.nextLeg(w, 7, 0, 0));
        assertEquals(0, Route.nextLeg(List.of(), 2, 0, 0));   // every waypoint deleted mid-route: complete, never an index
    }
    @Test void removingAnEarlierWaypointKeepsTheShipOnTheSameOne() {
        assertEquals(2, Route.legAfterRemove(3, 1)); assertEquals(3, Route.legAfterRemove(3, 3)); assertEquals(3, Route.legAfterRemove(3, 5)); assertEquals(0, Route.legAfterRemove(0, 0));
    }
    @Test void routeSpeedsAreSlowHalfOrFull() {
        assertEquals(Telegraph.SLOW, Route.clampSpeed(Telegraph.ASTERN)); assertEquals(Telegraph.SLOW, Route.clampSpeed(Telegraph.STOP));
        assertEquals(Telegraph.HALF, Route.clampSpeed(Telegraph.HALF)); assertEquals(Telegraph.FULL, Route.clampSpeed(Telegraph.FLANK));
        assertEquals("gui.skydock.chart_speed_full", Route.SPEED_KEYS.get(Telegraph.FULL - Telegraph.SLOW)); assertEquals(3, Route.SPEED_KEYS.size());
    }
    @Test void aWaypointInsideTheTurningCircleCountsAsPassedOnceItIsAbeam() {
        double r = RouteController.turnRadius(.625, .5);           // a heavy hull at FULL turning .5°/tick
        assertEquals(71.6, r, .1);
        assertFalse(RouteController.passed(0, -40, 0, r, true));   // dead ahead (yaw 0 faces -Z)
        assertTrue(RouteController.passed(40, 0, 0, r, true));     // abeam, inside the circle
        assertTrue(RouteController.passed(0, 30, 0, r, true));     // behind
        assertFalse(RouteController.passed(0, 30, 0, r, false));   // behind at the start of a leg: turn for it
        assertFalse(RouteController.passed(0, 200, 0, r, true));   // passed far off: turn back for it
    }
    @Test void highGroundIsHeldUntilItIsBehindTheStern() {
        var ridge = List.of(new RouteController.Obstacle(0, -30, 120));   // seen 30 blocks north of a ship heading north, stern 20 aft
        var held = RouteController.remember(List.of(), ridge, 0, 0, 0, 20);
        assertEquals(1, RouteController.remember(held, List.of(), 0, -59, 0, 20).size());   // 29 behind the pivot: within the stern's clearance
        assertTrue(RouteController.remember(held, List.of(), 0, -61, 0, 20).isEmpty());
        assertEquals(130, TerrainProbe.target(100, 0, RouteController.heights(held)), 1e-9);
        var many = java.util.stream.IntStream.rangeClosed(1, 20).mapToObj(h -> new RouteController.Obstacle(0, -10, h)).toList();
        var kept = RouteController.remember(List.of(), many, 0, 0, 0, 20);
        assertEquals(RouteController.MAX_OBSTACLES, kept.size()); assertEquals(5, java.util.Arrays.stream(RouteController.heights(kept)).min().getAsInt());
    }
    @Test void speedReturnsOnlyOnceTheGroundAheadIsCleared() {
        assertEquals(Telegraph.HALF, RouteController.speedStep(Telegraph.HALF, Telegraph.STOP, true));    // cleared: the route speed at once
        assertEquals(Telegraph.STOP, RouteController.speedStep(Telegraph.HALF, Telegraph.STOP, false));   // stopped and still too low: keep climbing
        assertEquals(Telegraph.SLOW, RouteController.speedStep(Telegraph.HALF, Telegraph.SLOW, false));
        var ridge = List.of(new RouteController.Obstacle(0, -30, 120));
        assertTrue(RouteController.clear(ridge, 129.6)); assertFalse(RouteController.clear(ridge, 129.4));   // altitude hold closes on 130 from below and never reaches it
        assertTrue(RouteController.clear(List.of(), 0));
    }

    private static final double FREIGHTER_RATE = TerrainProbe.climbRate(BUOYANCY_FREIGHTER(), 4, true);
    private static double BUOYANCY_FREIGHTER() { return (124 - 20.3) / 20.3; }

    @Test void aShipThatCannotClimbInTimeDropsStraightToTheFastestSafeStep() {
        double v = .624;
        // Nothing to climb, or a climb made long before the ground is reached: the step it flies.
        assertEquals(Telegraph.FULL, RouteController.safeStep(Telegraph.FULL, v, v, 1, .624, FREIGHTER_RATE, List.of()));
        assertEquals(Telegraph.FULL, RouteController.safeStep(Telegraph.FULL, v, v, 1, .624, FREIGHTER_RATE, List.of(new RouteController.Ahead(70, -5), new RouteController.Ahead(80, 6))));
        // A 35-block wall 64 blocks off: at its engine's speed limit every step flies 12.5 b/s, so only STOP makes it, and at once.
        assertEquals(Telegraph.STOP, RouteController.safeStep(Telegraph.FULL, v, v, 1, .624, FREIGHTER_RATE, List.of(new RouteController.Ahead(64, 27))));
        // Below its limit a lower step flies slower: a scout at FULL .42 of .48 can make a climb at HALF it cannot make at FULL.
        double scoutRate = TerrainProbe.climbRate(17.8, 0, true);
        var hill = List.of(new RouteController.Ahead(60, 20));
        assertEquals(Telegraph.HALF, RouteController.safeStep(Telegraph.FULL, .42, .42, 1, .48, scoutRate, hill));
        assertEquals(Telegraph.HALF, RouteController.safeStep(Telegraph.HALF, .21, .21, .5, .48, scoutRate, hill));   // never faster than it flies
        assertEquals(Telegraph.STOP, RouteController.safeStep(Telegraph.STOP, 0, 0, 0, .48, scoutRate, hill));       // stopped: climb in place until clear
        // Speeding up toward the ground: the next second's speed must still leave room to stop.
        var wall = List.of(new RouteController.Ahead(20, 20));
        assertEquals(Telegraph.STOP, RouteController.safeStep(Telegraph.FULL, .05, .4, .3, .48, scoutRate, wall));
    }

    /** What a flight toward rising ground came to. */
    private record Flight(boolean struck, List<Integer> steps, double lowestSpeed) {}

    /**
     * Flies a ship straight along -Z at {@code routeSpeed} over ground whose first free Y at {@code a} blocks along the track is
     * {@code ground.applyAsInt(a)}, its bow starting at 0 and its keel (the pivot, here) at {@code keel}, for {@code ticks} ticks.
     * Each tick takes ShipPhysics' horizontal and vertical steps (throttle ramp, drag, engine speed limit, altitude hold, the
     * vertical blend); every {@link TerrainProbe#INTERVAL} ticks the route controller looks ahead and sets the telegraph.
     */
    private static Flight fly(double limit, double unclampedTop, double buoyancy, int liftJets, int routeSpeed, double keel,
                              java.util.function.IntUnaryOperator ground, int ticks) {
        double rate = TerrainProbe.climbRate(buoyancy, liftJets, true);
        double x = 0, v = Math.min(limit, unclampedTop * Telegraph.power(routeSpeed)), applied = Telegraph.power(routeSpeed), y = keel, vy = 0, appliedClimb = 0, last = v;
        int current = routeSpeed;
        List<RouteController.Obstacle> held = List.of();
        List<Integer> steps = new ArrayList<>(List.of(current));
        double lowest = v;
        for (int t = 0; t < ticks; t++) {
            if (t % TerrainProbe.INTERVAL == 0) {
                double guard = RouteController.guardSpeed(v, last, limit);
                last = v;
                var probes = TerrainProbe.probe(0, -x, 0, 0, TerrainProbe.reach(guard, applied, rate), (bx, bz) -> ground.applyAsInt(-bz - 1));
                List<RouteController.Obstacle> seen = new ArrayList<>();
                List<RouteController.Ahead> ahead = new ArrayList<>();
                for (var p : probes) { seen.add(new RouteController.Obstacle(p.x(), p.z(), p.height())); ahead.add(RouteController.ahead(p, y)); }
                held = RouteController.remember(held, seen, 0, -x, 0, 50);
                current = RouteController.speedStep(routeSpeed, RouteController.safeStep(current, v, guard, applied, limit, rate, ahead), RouteController.clear(held, y));
                if (current != steps.getLast()) steps.add(current);
            }
            double target = TerrainProbe.target(keel, 0, RouteController.heights(held));
            applied = dev.skydock.ship.FlightDynamics.approach(applied, Telegraph.power(current), dev.skydock.ship.FlightDynamics.THROTTLE_RAMP);
            v = Math.min(limit, v * dev.skydock.ship.FlightDynamics.DRAG + applied * (1 - dev.skydock.ship.FlightDynamics.DRAG) * unclampedTop);
            double hold = dev.skydock.ship.FlightDynamics.moveHoldTarget(target, y, 0);
            appliedClimb = dev.skydock.ship.FlightDynamics.approach(appliedClimb, dev.skydock.ship.FlightDynamics.holdClimb(hold, y, vy), .12);
            vy = vy * .9 * .75 + .25 * dev.skydock.engine.Vectoring.vertical(buoyancy, appliedClimb, new dev.skydock.engine.NozzleState(0, 0, 0, 0, liftJets, 0), true);
            y += vy; x += v;
            lowest = Math.min(lowest, v);
            if (ground.applyAsInt((int) Math.floor(x)) > y) return new Flight(true, steps, lowest);
        }
        return new Flight(false, steps, lowest);
    }

    /** Flat ground at Y 0 and a sheer 35-block hill from 80 blocks ahead to 140. */
    private static int steepHill(int a) { return a >= 80 && a < 140 ? 35 : 0; }

    @Test void aFastHeavyFreighterStopsForAHillItCannotClimbInTime() {
        // The Dreadnought freighter of the in-game check: 20.3 t, 124 t of lift, four lift jets, 11 thrust on its large aether engine
        // (unclamped top .4 × 11 / inertia) held to the engine's .624 blocks a tick, ten blocks over flat ground at FULL.
        double top = .4 * 11 / dev.skydock.ship.FlightDynamics.inertia(20300);
        Flight f = fly(.624, top, BUOYANCY_FREIGHTER(), 4, Telegraph.FULL, 10, RouteTest::steepHill, 1200);
        assertFalse(f.struck(), "struck the hill: " + f.steps());
        assertEquals(List.of(Telegraph.FULL, Telegraph.STOP, Telegraph.FULL), f.steps());   // straight to STOP, and back up once over it
        assertTrue(f.lowestSpeed() < .05);
    }

    @Test void aScoutStillStopsForTheSameHill() {
        double top = .4 * 2 / dev.skydock.ship.FlightDynamics.inertia(5950);
        Flight f = fly(.42, top, 112000.0 / 5950 - 1, 0, Telegraph.FULL, 10, RouteTest::steepHill, 1600);
        assertFalse(f.struck(), "struck the hill: " + f.steps());
        assertEquals(Telegraph.FULL, f.steps().getLast());
    }

    @Test void aGentleHillIsFlownAtSpeed() {
        // A 20-block rise over 80 blocks: the freighter climbs it without touching the telegraph.
        double top = .4 * 11 / dev.skydock.ship.FlightDynamics.inertia(20300);
        Flight f = fly(.624, top, BUOYANCY_FREIGHTER(), 4, Telegraph.FULL, 10, a -> Math.clamp((a - 80) / 4, 0, 20), 800);
        assertFalse(f.struck());
        assertEquals(List.of(Telegraph.FULL), f.steps());
        double scoutTop = .4 * 2 / dev.skydock.ship.FlightDynamics.inertia(5950);
        Flight s = fly(.42, scoutTop, 112000.0 / 5950 - 1, 0, Telegraph.FULL, 10, a -> Math.clamp((a - 80) / 8, 0, 10), 800);
        assertFalse(s.struck());
        assertEquals(List.of(Telegraph.FULL), s.steps());
    }
    @Test void aStopTheRouteDidNotSetEndsTheRoute() {
        assertEquals(Telegraph.HALF, RouteController.adopt(Telegraph.HALF, Telegraph.HALF));
        assertEquals(Telegraph.FULL, RouteController.adopt(Telegraph.HALF, Telegraph.FULL));
        assertEquals(Telegraph.FULL, RouteController.adopt(Telegraph.FULL, Telegraph.FLANK));
        assertEquals(RouteController.END, RouteController.adopt(Telegraph.HALF, Telegraph.STOP));   // fuel ran out or the pilot stopped it
        assertEquals(RouteController.END, RouteController.adopt(Telegraph.SLOW, Telegraph.ASTERN));
        assertEquals("message.skydock.route_no_fuel", RouteController.endKey(Telegraph.HALF, Telegraph.STOP, false));   // a dry ship's telegraph returned to STOP
        assertEquals("message.skydock.route_stopped", RouteController.endKey(Telegraph.HALF, Telegraph.STOP, true));
        assertEquals("message.skydock.route_stopped", RouteController.endKey(Telegraph.STOP, Telegraph.ASTERN, false));   // climbing in place: nothing burns at STOP
    }
    @Test void aSpeedChosenOnTheTableReachesTheRunningRoute() {
        assertEquals(Telegraph.FULL, RouteController.follow(Telegraph.HALF, Telegraph.HALF, Telegraph.FULL));   // at speed: the new speed at once
        assertEquals(Telegraph.STOP, RouteController.follow(Telegraph.STOP, Telegraph.HALF, Telegraph.FULL));   // climbing in place: still until clear
        assertEquals(Telegraph.SLOW, RouteController.follow(Telegraph.HALF, Telegraph.FULL, Telegraph.SLOW));   // slowing, and the new speed is lower still
    }
    @Test void aFinishedRouteKeepsTheHoldItFlew() {
        // The hold it flew, which physics keeps within 8 blocks of the ship: the route keeps the hold as it finds it, never lower.
        assertEquals(130, RouteController.finalHold(130, 101.2), 1e-9);   // raised over a hill at the last waypoint: it does not sink into it
        assertEquals(101, RouteController.finalHold(Double.NaN, 101.2), 1e-9);
    }
    @Test void engagingNeedsAnUnmooredShipWithFuelAndAWaypoint() {
        assertEquals("message.skydock.route_unmoor", RouteController.refusal(true, 2, 600, 3));
        assertEquals("message.skydock.route_no_engine", RouteController.refusal(false, 0, DriveTelemetry.NO_ENGINES, 3));
        assertEquals("message.skydock.route_need_fuel", RouteController.refusal(false, 2, 0, 3));
        assertEquals("message.skydock.route_no_waypoints", RouteController.refusal(false, 2, 600, 0));
        assertEquals("", RouteController.refusal(false, 2, 600, 1));
    }
}
