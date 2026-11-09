package dev.skydock.client.part;

import dev.skydock.client.SearchlightBeams;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.part.LightColor;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The running light's renderer: when it spends a draw slot, its halo colours, and where its halo sits. */
class RunningLightRendererTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void itDrawsFromAsFarAsLightsDoAndReachesNoFurtherThanItsCell() {
        RunningLightRenderer renderer = new RunningLightRenderer();
        assertEquals(ShipPartRenderer.RANGE_LIGHT, renderer.range());
        assertEquals(0, renderer.reach(null));
    }
    @Test void aLampSpendsNoDrawSlotUnlessItIsLitAndDark() {
        assertFalse(RunningLightRenderer.idle(0, 15, 1f), "night, on");
        assertFalse(RunningLightRenderer.idle(5, 4, 0f), "under cover by day, on");
        assertTrue(RunningLightRenderer.idle(25, 15, 1f), "night, in the off half-second");
        assertTrue(RunningLightRenderer.idle(0, 15, 0f), "by day in the open");
        assertTrue(RunningLightRenderer.idle(0, 8, .49f), "dusk with sky light above 7");
    }
    @Test void haloColoursAreTheLensColours() {
        assertEquals(0xFF5A46, RunningLightRenderer.rgb(LightColor.RED));
        assertEquals(0x4FE08A, RunningLightRenderer.rgb(LightColor.GREEN));
        assertEquals(0xFFF2D8, RunningLightRenderer.rgb(LightColor.WHITE));
    }
    @Test void aWorldLampsHaloSitsAtTheDomeCentreOnEveryFace() {
        BlockPos pos = new BlockPos(3, 70, -9);
        for (Direction facing : Direction.values()) {
            Vec3 expected = Vec3.atCenterOf(pos).subtract(Vec3.atLowerCornerOf(facing.getNormal()).scale(.125));
            assertEquals(0, expected.distanceTo(RunningLightRenderer.domeCentre(pos, facing)), 1e-6, facing.toString());
        }
    }
    @Test void haloConstants() { assertEquals(128, SearchlightBeams.MAX_HALOS); }
}
