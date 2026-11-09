package dev.skydock.part;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Running lights: the shared blink, when it is dark enough to glow, the colour cycle, and the cup's shape on each face. */
class RunningLightsTest {
    @Test void lightsAreOnForOneSecondThenOffForHalfASecond() {
        for (long t = 0; t < 20; t++) assertTrue(RunningLights.lit(t), "on at " + t);
        for (long t = 20; t < 30; t++) assertFalse(RunningLights.lit(t), "off at " + t);
        assertTrue(RunningLights.lit(30));
    }
    @Test void thePhaseComesFromGameTimeAlone() {
        for (long t = 0; t < 30; t++) assertEquals(RunningLights.lit(t), RunningLights.lit(t + 30L * 1_000_003));
        assertFalse(RunningLights.lit(-1)); assertTrue(RunningLights.lit(-11));
    }
    @Test void darkMeansNightOrSkyLightOfSevenOrLess() {
        assertFalse(RunningLights.dark(15, 0f)); assertFalse(RunningLights.dark(8, .49f));
        assertTrue(RunningLights.dark(7, 0f)); assertTrue(RunningLights.dark(0, 0f));
        assertTrue(RunningLights.dark(15, .5f)); assertTrue(RunningLights.dark(15, 1f));
    }
    @Test void theColourCyclesRedGreenWhite() {
        assertEquals(LightColor.GREEN, LightColor.RED.next()); assertEquals(LightColor.WHITE, LightColor.GREEN.next()); assertEquals(LightColor.RED, LightColor.WHITE.next());
        assertEquals(List.of("red", "green", "white"), Arrays.stream(LightColor.values()).map(LightColor::getSerializedName).toList());
    }
    @Test void theCupSitsAgainstTheFaceItHangsOn() {
        for (Direction facing : Direction.values()) {
            AABB box = RunningLightBlock.shape(facing).bounds();
            Direction back = facing.getOpposite();
            double against = back.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? box.min(back.getAxis()) : box.max(back.getAxis());
            assertEquals(back.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? 0 : 1, against, 1e-9, facing + " touches its " + back + " face");
            assertEquals(7 / 16.0, box.max(facing.getAxis()) - box.min(facing.getAxis()), 1e-9, facing + " depth");
            for (Direction.Axis other : Direction.Axis.values()) if (other != facing.getAxis())
                assertEquals(6 / 16.0, box.max(other) - box.min(other), 1e-9, facing + " width along " + other);
        }
        assertEquals(new AABB(5 / 16.0, 0, 5 / 16.0, 11 / 16.0, 7 / 16.0, 11 / 16.0), RunningLightBlock.shape(Direction.UP).bounds());
    }
}
