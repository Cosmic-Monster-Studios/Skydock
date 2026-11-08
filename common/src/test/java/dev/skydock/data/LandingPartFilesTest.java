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
    @Test void theMooringPostShipsItsResources() throws IOException {
        PartFiles.assertWorldBlock("mooring_post", "pickaxe", 1);
        assertTrue(PartFiles.values("data/skydock/tags/block/forbidden.json").contains("skydock:mooring_post"), "mooring_post forbidden aboard");
        PartFiles.assertV2Palette("mooring_post");
        for (String name : new String[] {"post_copper", "post_iron"})
            assertTrue(PartFiles.exists("assets/skydock/textures/block/palette_v2/" + name + ".png"), name + " texture");
    }
    @Test void theHarbourMooringPostIsUnbreakableAndUncrafted() throws IOException {
        String id = "harbour_mooring_post";
        assertEquals(Set.of(""), PartFiles.json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants").keySet(), id + " variants");
        assertEquals("skydock:block/mooring_post", PartFiles.json("assets/skydock/models/item/" + id + ".json").get("parent").getAsString(), id + " item model");
        assertEquals(0, PartFiles.json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools").size(), id + " drops nothing");
        assertFalse(PartFiles.exists("data/skydock/recipe/" + id + ".json"), id + " recipe");
        assertTrue(PartFiles.values("data/skydock/tags/block/forbidden.json").contains("skydock:" + id), id + " forbidden aboard");
        for (String tool : new String[] {"pickaxe", "axe"})
            assertFalse(PartFiles.values("data/minecraft/tags/block/mineable/" + tool + ".json").contains("skydock:" + id), id + " in " + tool);
        assertTrue(PartFiles.json("assets/skydock/lang/en_us.json").has("block.skydock." + id), id + " lang");
    }
}
