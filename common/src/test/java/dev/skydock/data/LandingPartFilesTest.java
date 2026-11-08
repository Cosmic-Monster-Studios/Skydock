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
    @Test void theBoardingRampShipsItsResources() throws IOException {
        PartFiles.assertVariantBlock("boarding_ramp", Set.of("facing=north", "facing=east", "facing=south", "facing=west"), "axe", 1, 30.0);
        PartFiles.assertPiece("boarding_ramp_tread");
        PartFiles.assertV2Palette("boarding_ramp");
        PartFiles.assertV2Palette("boarding_ramp_tread");
    }
}
