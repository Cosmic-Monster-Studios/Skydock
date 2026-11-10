package dev.skydock.gun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each cannon reloads on its own clock, and a player's fire input is heard at most every other tick. */
class FireRateTest {
    @Test void eachCannonReloadsInFortyTicks() {
        assertTrue(CannonAim.ready(100, 60, CannonAim.RELOAD)); assertFalse(CannonAim.ready(99, 60, CannonAim.RELOAD));
        assertTrue(CannonAim.ready(0, Long.MIN_VALUE / 2, CannonAim.RELOAD), "a cannon that never fired is ready");
    }
    @Test void aPlayerIsHeardAtMostOnceEveryTwoTicks() {
        assertFalse(CannonAim.ready(61, 60, CannonAim.INPUT_GAP)); assertTrue(CannonAim.ready(62, 60, CannonAim.INPUT_GAP));
    }
    @Test void pilotFireUsesEveryUnmannedCannonThatBears() {
        BlockPos a = new BlockPos(1, 1, 1), b = new BlockPos(2, 1, 1), c = new BlockPos(3, 1, 1);
        Map<BlockPos, Direction> guns = new LinkedHashMap<>();
        guns.put(a, Direction.NORTH); guns.put(b, Direction.EAST); guns.put(c, Direction.NORTH);
        assertEquals(List.of(a), PilotFire.bearing(guns, Set.of(c), 180, 0), "c is manned, b faces away");
        assertEquals(List.of(b), PilotFire.bearing(guns, Set.of(c), 270, 0));
        assertEquals(List.of(a, b), PilotFire.bearing(guns, Set.of(c), 225, 0), "north-east is the edge of both arcs");
        assertEquals(List.of(), PilotFire.bearing(guns, Set.of(), 180, -40), "above every arc");
    }
    @Test void onlyEmptyCannonsSayNoChargesAreLoaded() {
        assertTrue(PilotFire.tellsEmpty(List.of(PilotFire.Shot.EMPTY, PilotFire.Shot.NONE)));
        assertFalse(PilotFire.tellsEmpty(List.of(PilotFire.Shot.NONE)), "a cannon that could not be found may not be empty, so it says nothing");
        assertFalse(PilotFire.tellsEmpty(List.of(PilotFire.Shot.EMPTY, PilotFire.Shot.FIRED)));
        assertFalse(PilotFire.tellsEmpty(List.of(PilotFire.Shot.EMPTY, PilotFire.Shot.RELOADING)), "a reloading gun still holds charges");
        assertFalse(PilotFire.tellsEmpty(List.of()));
    }
}
