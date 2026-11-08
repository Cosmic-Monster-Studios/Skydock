package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

class TouchdownTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    static final BlockState SKID = Blocks.IRON_BARS.defaultBlockState(), PLANKS = Blocks.SPRUCE_PLANKS.defaultBlockState();
    static final Predicate<BlockState> IS_SKID = s -> s.is(Blocks.IRON_BARS);

    @Test void skidsAloneAtLandingSpeedsTouchDown() { assertTrue(Touchdown.touchdown(List.of(SKID, SKID), IS_SKID, 3.2, 1, false)); }
    @Test void theSpeedLimitsAreInclusive() {
        assertEquals(5, Touchdown.MAX_VERTICAL_BPS); assertEquals(2, Touchdown.MAX_HORIZONTAL_BPS);
        assertTrue(Touchdown.touchdown(List.of(SKID), IS_SKID, 5, 2, false));
        assertFalse(Touchdown.touchdown(List.of(SKID), IS_SKID, 5.01, 0, false));
        assertFalse(Touchdown.touchdown(List.of(SKID), IS_SKID, 0, 2.01, false));
        assertFalse(Touchdown.touchdown(List.of(SKID), IS_SKID, Double.NaN, 0, false));
    }
    @Test void anyOtherBlockTouchingIsACrash() { assertFalse(Touchdown.touchdown(List.of(SKID, PLANKS, SKID), IS_SKID, 1, 0, false)); }
    @Test void touchingAnotherShipIsACrash() { assertFalse(Touchdown.touchdown(List.of(SKID), IS_SKID, 1, 0, true)); }
    @Test void noContactIsNotATouchdown() {
        assertFalse(Touchdown.touchdown(List.of(), IS_SKID, 1, 0, false), "the world floor, build limit and border stop a hull with no contact cell");
    }
    @Test void aSkidOnlySideContactWithNothingBelowIsACollision() {
        assertFalse(Touchdown.landsOn(true, List.of(Double.POSITIVE_INFINITY)), "a runner grazing a cliff face in mid-air");
        assertTrue(Touchdown.landsOn(true, List.of(.1)));
        assertFalse(Touchdown.landsOn(false, List.of(.1)), "ground below does not excuse a crash");
    }
}
