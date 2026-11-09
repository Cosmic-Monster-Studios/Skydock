package dev.skydock.chart;

import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Telegraph;
import dev.skydock.ship.TerrainProbe;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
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
        assertEquals(Telegraph.SLOW, RouteController.speedStep(Telegraph.HALF, Telegraph.HALF, true, false));   // one step a second
        assertEquals(Telegraph.STOP, RouteController.speedStep(Telegraph.SLOW, Telegraph.HALF, true, false));
        assertEquals(Telegraph.STOP, RouteController.speedStep(Telegraph.STOP, Telegraph.HALF, true, false));
        assertEquals(Telegraph.STOP, RouteController.speedStep(Telegraph.STOP, Telegraph.HALF, false, false));   // stopped and still too low: keep climbing
        assertEquals(Telegraph.HALF, RouteController.speedStep(Telegraph.STOP, Telegraph.HALF, false, true));
        assertEquals(Telegraph.SLOW, RouteController.speedStep(Telegraph.SLOW, Telegraph.HALF, false, false));
        var ridge = List.of(new RouteController.Obstacle(0, -30, 120));
        assertTrue(RouteController.clear(ridge, 129.6)); assertFalse(RouteController.clear(ridge, 129.4));   // altitude hold closes on 130 from below and never reaches it
        assertTrue(RouteController.clear(List.of(), 0));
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
