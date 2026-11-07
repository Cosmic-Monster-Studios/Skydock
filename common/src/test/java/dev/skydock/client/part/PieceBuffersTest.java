package dev.skydock.client.part;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The per-frame piece batch keeps its own copy of each pose and reuses its matrices from frame to frame. */
class PieceBuffersTest {
    @Test void batchCopiesPosesAndReusesThemAfterReset() {
        PieceBuffers.Batch<String> batch = new PieceBuffers.Batch<>();
        Matrix4f pose = new Matrix4f().translate(1, 2, 3);
        batch.add("vane", pose);
        pose.translate(10, 0, 0);
        batch.add("gyro", pose);
        assertEquals(2, batch.size());
        assertEquals("vane", batch.value(0));
        assertEquals(new Matrix4f().translate(1, 2, 3), batch.pose(0), "a later change to the caller's pose does not reach the batch");
        assertEquals(new Matrix4f().translate(11, 2, 3), batch.pose(1));
        Matrix4f kept = batch.pose(0);
        batch.reset();
        assertEquals(0, batch.size());
        batch.add("needle", new Matrix4f().rotateY(1));
        assertSame(kept, batch.pose(0), "the next frame writes into the same matrix");
        assertEquals(new Matrix4f().rotateY(1), batch.pose(0));
    }
}
