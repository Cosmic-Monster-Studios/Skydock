package dev.skydock.harbour;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class HarbourSitesTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void theDeckSitsAt232AboveTheBalloonUnderside() {
        assertEquals(232, HarbourStructure.DECK_Y); assertEquals(226, HarbourStructure.BOTTOM_Y);
        assertEquals(233, HarbourStructure.STAND_Y); assertEquals(200, HarbourStructure.TERRAIN_MAX);
    }
    @Test void theTerrainTestCoversEveryTurnOfTheFootprint() {
        Set<BlockPos> s = new HashSet<>(HarbourStructure.samples(100, -50, 48));
        assertEquals(13, s.size());
        for (int dx : new int[]{-48, 0, 48}) for (int dz : new int[]{-48, 0, 48}) assertTrue(s.contains(new BlockPos(100 + dx, 0, -50 + dz)), "corner " + dx + " " + dz);
        for (int dx : new int[]{-24, 24}) for (int dz : new int[]{-24, 24}) assertTrue(s.contains(new BlockPos(100 + dx, 0, -50 + dz)), "centre of a turn " + dx + " " + dz);
    }
    @Test void aPeakAbove200AtAnySampleStopsTheHarbour() {
        assertTrue(HarbourStructure.allows((x, z) -> 200, 0, 0, 48), "terrain at exactly 200 is allowed");
        for (BlockPos peak : HarbourStructure.samples(0, 0, 48))
            assertFalse(HarbourStructure.allows((x, z) -> x == peak.getX() && z == peak.getZ() ? 201 : 64, 0, 0, 48), "peak at " + peak);
    }
}
