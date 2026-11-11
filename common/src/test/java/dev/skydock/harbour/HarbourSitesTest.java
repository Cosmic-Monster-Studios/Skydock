package dev.skydock.harbour;

import dev.skydock.Skydock;
import dev.skydock.cargo.CargoSavedData.TerminalKind;
import dev.skydock.cargo.Offers;
import dev.skydock.cargo.TerminalSites;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class HarbourSitesTest {
    /** The values of data/skydock/worldgen/structure_set/sky_harbours.json. */
    static RandomSpreadStructurePlacement HARBOURS;

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); HARBOURS = new RandomSpreadStructurePlacement(80, 48, RandomSpreadType.LINEAR, 20261104); }

    /** Every chunk within {@code max} blocks on each axis, mapped to its region's potential chunk the way vanilla does, kept when in the band. */
    static Set<ChunkPos> bruteForce(long seed, BlockPos from, int min, int max) {
        Set<ChunkPos> out = new HashSet<>();
        for (int cx = (from.getX() - max) >> 4; cx <= (from.getX() + max) >> 4; cx++)
            for (int cz = (from.getZ() - max) >> 4; cz <= (from.getZ() + max) >> 4; cz++) {
                ChunkPos c = HARBOURS.getPotentialStructureChunk(seed, cx, cz);
                double d = Offers.distance(from, new BlockPos(c.getMiddleBlockX(), from.getY(), c.getMiddleBlockZ()));
                if (d >= min && d <= max) out.add(c);
            }
        return out;
    }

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
    @Test void harbourSitesArePredictedAtTheDeckNotAtSeaLevel() {
        assertEquals(233, TerminalSites.predictedY(TerminalSites.HARBOUR_SITE, 63));
        assertEquals(63, TerminalSites.predictedY(TerminalSites.OUTPOST_SITE, 63));
    }
    @Test void bothKindsAreWalked() {
        assertEquals(List.of(TerminalKind.OUTPOST, TerminalKind.HARBOUR), TerminalSites.SITES.stream().map(TerminalSites.Site::kind).toList());
        assertEquals(Skydock.id("sky_harbour"), TerminalSites.HARBOUR_SITE.structure().location()); assertEquals(Skydock.id("sky_harbours"), TerminalSites.HARBOUR_SITE.set().location());
    }
    @Test void harbourCandidatesMatchVanillaPlacementOverEveryChunk() {
        BlockPos from = new BlockPos(-516, 233, -970);
        for (long seed : new long[]{"skydock-cargo".hashCode(), 0L, -987654321012345L})
            assertEquals(bruteForce(seed, from, 1, 6000), new HashSet<>(TerminalSites.candidateChunks(seed, HARBOURS, from, 1, 6000)), "seed " + seed);
    }
}
