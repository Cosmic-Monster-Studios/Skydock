package dev.skydock.chart;

import dev.skydock.ship.Telegraph;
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
}
