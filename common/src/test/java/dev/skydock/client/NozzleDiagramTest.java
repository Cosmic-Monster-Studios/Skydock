package dev.skydock.client;

import dev.skydock.engine.NozzleState;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The helm's nozzle diagram: which jobs show, dim while fitted and lit while live. */
class NozzleDiagramTest {
    @Test void marksShowFittedDimAndLiveLit() {
        NozzleState fitted = new NozzleState(4, 0, 2, 2, 4, 0);
        assertArrayEquals(new int[] {1, 0, 1, 1, 0}, NozzleDiagram.marks(fitted, NozzleState.NONE));
        assertArrayEquals(new int[] {2, 0, 2, 2, 0}, NozzleDiagram.marks(fitted, fitted));
        assertArrayEquals(new int[] {0, 0, 0, 0, 0}, NozzleDiagram.marks(NozzleState.NONE, NozzleState.NONE), "nothing fitted, nothing drawn");
    }

    @Test void onlySideJetsThatSlideStillShowTheSideMark() {
        // Side jets near the middle slide but do not turn; they still show.
        assertArrayEquals(new int[] {0, 0, 1, 0, 0}, NozzleDiagram.marks(new NozzleState(0, 0, 0, 2, 0, 0), NozzleState.NONE));
    }

    @Test void theClientShowsEveryFittedJobLiveWhilePowered() {
        NozzleState fitted = new NozzleState(4, 2, 0, 0, 0, 1);
        assertSame(fitted, NozzleDiagram.live(fitted, true));
        assertSame(NozzleState.NONE, NozzleDiagram.live(fitted, false));
    }
}
