package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.client.ShipPartRenderers;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A jet's north-authored glow turns as the jet blockstate turns its model, in all six facings. */
class NozzleRendererTest {
    private static Vector3f turned(Direction facing, float x, float y, float z) {
        PoseStack poses = new PoseStack();
        NozzleRenderer.faceFrame(poses, facing);
        return poses.last().pose().transformPosition(x, y, z, new Vector3f());
    }

    private static void near(Vector3f expected, Vector3f actual, String what) {
        assertEquals(expected.x, actual.x, 1e-5, what + " x");
        assertEquals(expected.y, actual.y, 1e-5, what + " y");
        assertEquals(expected.z, actual.z, 1e-5, what + " z");
    }

    /** The blockstate's rotation of a model point about the cell centre: x first, then y, as {@code rotateYXZ(-y, -x, 0)}. */
    private static Vector3f blockstate(int xDegrees, int yDegrees, float x, float y, float z) {
        PoseStack poses = new PoseStack();
        poses.translate(.5, .5, .5);
        poses.mulPose(Axis.YP.rotationDegrees(-yDegrees));
        poses.mulPose(Axis.XP.rotationDegrees(-xDegrees));
        poses.translate(-.5, -.5, -.5);
        return poses.last().pose().transformPosition(x, y, z, new Vector3f());
    }

    @Test void upTurnsTheNorthMouthUpAndDownTurnsItDown() {
        // The mouth of a north-authored jet is its north face centre.
        near(new Vector3f(.5f, 1, .5f), turned(Direction.UP, .5f, .5f, 0), "up");
        near(new Vector3f(.5f, 0, .5f), turned(Direction.DOWN, .5f, .5f, 0), "down");
    }

    @Test void everyFacingMatchesTheBlockstateTable() {
        // steam_jet.json: north none, east y90, south y180, west y270, up x270, down x90.
        int[][] table = {{0, 0}, {0, 90}, {0, 180}, {0, 270}, {270, 0}, {90, 0}};
        Direction[] facings = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};
        float[][] points = {{.5f, .5f, 0}, {.1f, .9f, .2f}, {.8f, .3f, .7f}};
        for (int i = 0; i < facings.length; i++) for (float[] p : points)
            near(blockstate(table[i][0], table[i][1], p[0], p[1], p[2]), turned(facings[i], p[0], p[1], p[2]), facings[i].toString());
    }

    @Test void horizontalFacingsTurnAsFaceNorthFrame() {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            PoseStack poses = new PoseStack();
            ShipPartRenderers.faceNorthFrame(poses, d);
            near(poses.last().pose().transformPosition(.2f, .4f, .1f, new Vector3f()), turned(d, .2f, .4f, .1f), d.toString());
        }
    }

    @Test void theGlowBrightensWithOutput() {
        assertEquals(.25, NozzleRenderer.brightness(0), 1e-6);
        assertEquals(1, NozzleRenderer.brightness(-1), 1e-6);
        assertEquals(.625, NozzleRenderer.brightness(.5), 1e-6);
    }
}
