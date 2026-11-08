package dev.skydock.data;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The landing-gear parts ship every resource a block needs. */
class LandingPartFilesTest {
    @Test void theLandingSkidShipsItsResources() throws IOException {
        PartFiles.assertPart("landing_skid", Set.of("axis=x", "axis=z"), "pickaxe", "skids", 30.0, 2);
        PartFiles.assertV2Palette("landing_skid");
        for (String name : new String[] {"skid_iron", "skid_brass"})
            assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/" + name + ".png"), name + " texture");
    }
}
