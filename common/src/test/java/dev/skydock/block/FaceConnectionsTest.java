package dev.skydock.block;

import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The N/E/S/W permutation six-way connected blocks share; their rotate and mirror overrides only wrap it. Index order is N, E, S, W. */
class FaceConnectionsTest {
    private static boolean[] bits(int n) { return new boolean[]{(n & 1) != 0, (n & 2) != 0, (n & 4) != 0, (n & 8) != 0}; }

    @Test void clockwiseTurnsEastSouthIntoSouthWest() {
        assertArrayEquals(new boolean[]{false, false, true, true},
                FaceConnections.rotate(new boolean[]{false, true, true, false}, Rotation.CLOCKWISE_90));
    }

    @Test void fourQuarterTurnsAreTheIdentityForEveryCombination() {
        for (int n = 0; n < 16; n++) {
            boolean[] r = bits(n);
            for (int i = 0; i < 4; i++) r = FaceConnections.rotate(r, Rotation.CLOCKWISE_90);
            assertArrayEquals(bits(n), r, "bits " + n);
        }
    }

    @Test void clockwiseThenCounterclockwiseIsTheIdentityAndHalfTurnIsTwoQuarters() {
        for (int n = 0; n < 16; n++) {
            boolean[] cw = FaceConnections.rotate(bits(n), Rotation.CLOCKWISE_90);
            assertArrayEquals(bits(n), FaceConnections.rotate(cw, Rotation.COUNTERCLOCKWISE_90), "bits " + n);
            assertArrayEquals(FaceConnections.rotate(bits(n), Rotation.CLOCKWISE_180), FaceConnections.rotate(cw, Rotation.CLOCKWISE_90));
            assertArrayEquals(bits(n), FaceConnections.rotate(bits(n), Rotation.NONE));
        }
    }

    @Test void mirrorsSwapTheMatchingAxis() {
        boolean[] northEast = {true, true, false, false};
        assertArrayEquals(new boolean[]{false, true, true, false}, FaceConnections.mirror(northEast, Mirror.LEFT_RIGHT));
        assertArrayEquals(new boolean[]{true, false, false, true}, FaceConnections.mirror(northEast, Mirror.FRONT_BACK));
        assertArrayEquals(northEast, FaceConnections.mirror(northEast, Mirror.NONE));
    }
}
