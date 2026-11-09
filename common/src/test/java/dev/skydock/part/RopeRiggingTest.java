package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A rope ladder hangs from the ladder above, a ceiling or a wall; rigging faces away from the face it was hung on. */
class RopeRiggingTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aRopeLadderHangsFromAboveOrAgainstAWall() {
        assertTrue(RopeLadderBlock.supported(true, false, false)); assertTrue(RopeLadderBlock.supported(false, true, false));
        assertTrue(RopeLadderBlock.supported(false, false, true)); assertFalse(RopeLadderBlock.supported(false, false, false));
    }
    @Test void riggingFacesAwayFromTheFaceItWasHungOn() {
        assertEquals(Direction.EAST, RopeLadderBlock.placedFacing(Direction.EAST, Direction.NORTH));
        assertEquals(Direction.SOUTH, RopeLadderBlock.placedFacing(Direction.DOWN, Direction.NORTH), "hung under a block, it faces the player");
    }
}
