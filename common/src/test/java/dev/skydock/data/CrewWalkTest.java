package dev.skydock.data;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The body that walks every ship in {@link FleetRules} is stopped by what stops a player, and by nothing else. */
class CrewWalkTest {
    private static final BlockPos HELM = new BlockPos(2, 1, 1), RAMP = new BlockPos(0, 4, 5);
    private static final String WALL = "minecraft:spruce_planks", BARREL = "minecraft:barrel[facing=up,open=false]";

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A deck of planks, 5 wide and 12 long, at y 0, with the helm near its bow. */
    private static Map<BlockPos, String> deck() {
        Map<BlockPos, String> cells = new HashMap<>();
        for (int x = 0; x < 5; x++) for (int z = 0; z < 12; z++) cells.put(new BlockPos(x, 0, z), WALL);
        cells.put(HELM, "skydock:helm[facing=north]");
        return cells;
    }
    private static void wall(Map<BlockPos, String> cells, int z, int high) { for (int x = 0; x < 5; x++) for (int y = 1; y <= high; y++) cells.put(new BlockPos(x, y, z), WALL); }
    private static CrewWalk crew(Map<BlockPos, String> cells) {
        CrewWalk crew = new CrewWalk(cells);
        assertTrue(crew.from(HELM), "somebody stands at the helm");
        return crew;
    }

    @Test void aBarrelIsInReachAcrossTheDeckAndNotBehindAWall() {
        Map<BlockPos, String> cells = deck();
        BlockPos barrel = new BlockPos(2, 1, 9);
        cells.put(barrel, BARREL);
        assertTrue(crew(cells).reaches(barrel, 4.5));
        wall(cells, 6, 3);
        assertFalse(crew(cells).reaches(barrel, 4.5));
    }

    @Test void aLookDoesNotSlipBetweenTwoBlocksThatMeetAtACorner() {
        Map<BlockPos, String> cells = deck();
        BlockPos barrel = new BlockPos(1, 1, 8);
        cells.put(barrel, BARREL);
        for (int x = 0; x < 5; x++) for (int y = 1; y <= 3; y++) cells.put(new BlockPos(x, y, 5 + x), WALL);
        assertFalse(crew(cells).reaches(barrel, 4.5));
    }

    @Test void aDoorWithAPostBehindItLeadsNowhere() {
        Map<BlockPos, String> cells = deck();
        BlockPos door = new BlockPos(2, 1, 6);
        wall(cells, 6, 3);
        cells.put(door, "minecraft:spruce_door[facing=south,half=lower,hinge=left,open=false,powered=false]");
        cells.put(door.above(), "minecraft:spruce_door[facing=south,half=upper,hinge=left,open=false,powered=false]");
        assertTrue(crew(cells).passes(door));
        cells.put(door.south(), "minecraft:spruce_log[axis=y]");
        assertFalse(crew(cells).passes(door));
    }

    @Test void nobodyWalksUnderABeamAtHeadHeight() {
        Map<BlockPos, String> cells = deck();
        BlockPos barrel = new BlockPos(2, 1, 11);
        for (int x = 0; x < 5; x++) cells.put(new BlockPos(x, 2, 5), "minecraft:spruce_slab[type=top,waterlogged=false]");
        cells.put(barrel, BARREL);
        assertFalse(crew(cells).reaches(barrel, 2));
        for (int x = 0; x < 5; x++) { cells.remove(new BlockPos(x, 2, 5)); cells.put(new BlockPos(x, 3, 5), WALL); }
        assertTrue(crew(cells).reaches(barrel, 2));
    }

    @Test void aLadderIsClimbedToADeckTwoBlocksUpAndAFallIsNoWayBack() {
        Map<BlockPos, String> cells = deck();
        BlockPos barrel = new BlockPos(2, 4, 11);
        for (int x = 0; x < 5; x++) for (int z = 8; z < 12; z++) for (int y = 1; y <= 3; y++) cells.put(new BlockPos(x, y, z), WALL);
        cells.put(barrel, BARREL);
        assertFalse(crew(cells).reaches(barrel, 2));
        for (int y = 1; y <= 3; y++) cells.put(new BlockPos(2, y, 7), "minecraft:ladder[facing=north,waterlogged=false]");
        assertTrue(crew(cells).reaches(barrel, 2));
    }

    /** A dock's hull hangs a block over the ground its controller stands on, so a rung a block up is out of a jump's reach. */
    @Test void theGroundIsOneBlockUnderTheHull() {
        Map<BlockPos, String> cells = deck();
        assertFalse(new CrewWalk(cells).boards(HELM), "a bare deck a block and a half over the ground");
        cells.put(new BlockPos(5, 1, 4), "skydock:rope_ladder[facing=east]");
        assertFalse(new CrewWalk(cells).boards(HELM), "a rung beside the deck");
        cells.put(new BlockPos(5, 0, 4), "skydock:rope_ladder[facing=east]");
        assertTrue(new CrewWalk(cells).boards(HELM), "a rung down to the hull's lowest layer");
    }

    /** A deck four blocks up with a boarding ramp in its west side. */
    private static Map<BlockPos, String> rampDeck() {
        Map<BlockPos, String> cells = new HashMap<>();
        deck().forEach((p, text) -> cells.put(p.above(4), text));
        cells.put(RAMP, "skydock:boarding_ramp[extension=0,facing=west]");
        return cells;
    }

    @Test void aBoardingRampIsNoWayAboardInADockBecauseItStaysUpUntilTheShipMoors() {
        Map<BlockPos, String> cells = rampDeck();
        assertFalse(new CrewWalk(cells).boards(HELM.above(4)));
        for (int y = 0; y <= 4; y++) cells.put(new BlockPos(-1, y, 7), "skydock:rope_ladder[facing=west]");
        assertTrue(new CrewWalk(cells).boards(HELM.above(4)), "a rope ladder beside it, from the ground to the deck");
    }

    @Test void aBoardingRampWithARailAcrossItIsNoWayDown() {
        Map<BlockPos, String> cells = rampDeck();
        assertTrue(new CrewWalk(cells).idleRamps(HELM.above(4)).isEmpty(), "an open ramp");
        cells.put(RAMP.above(), WALL);
        assertEquals(List.of(RAMP), new CrewWalk(cells).idleRamps(HELM.above(4)), "a wall on the ramp");
        cells.put(RAMP.above(), "minecraft:oak_fence_gate[facing=west,in_wall=false,open=false,powered=false]");
        assertTrue(new CrewWalk(cells).idleRamps(HELM.above(4)).isEmpty(), "a gate on the ramp");
    }
}
