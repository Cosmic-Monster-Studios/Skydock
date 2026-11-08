package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.client.EffectMath;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** The pennant segment's pose and the streamer's per-frame flutter clock. */
class SpeedPennantRendererTest {
    /** The segment model's joint and next joint, in blocks. */
    private static final Vec3 JOINT = new Vec3(.5, .5, 0), NEXT = new Vec3(.5, .5, .2);

    private static Vec3 point(PoseStack poses, Vec3 local) {
        Vector3f p = poses.last().pose().transformPosition(new Vector3f((float) local.x, (float) local.y, (float) local.z));
        return new Vec3(p.x, p.y, p.z);
    }
    private static Vec3 axis(PoseStack poses, float x, float y, float z) {
        Vector3f d = poses.last().pose().transformDirection(new Vector3f(x, y, z));
        return new Vec3(d.x, d.y, d.z);
    }
    private static void assertNear(Vec3 expected, Vec3 actual, String message) {
        assertTrue(expected.distanceTo(actual) < 1e-5, () -> message + ": expected " + expected + " but was " + actual);
    }

    @Test void eachSegmentRunsFromItsJointToTheNextAndTheJointsMeet() {
        for (double speed : new double[] {0, 3, 8, 14}) {
            List<Vec3> joints = EffectMath.pennantPoints(Direction.WEST, new Vec3(.2, 0, -.15), speed, .37);
            for (int i = 0; i + 1 < joints.size(); i++) {
                PoseStack poses = new PoseStack();
                assertTrue(SpeedPennantRenderer.segmentPose(poses, joints.get(i), joints.get(i + 1)));
                assertNear(joints.get(i), point(poses, JOINT), "the model's joint lands on joint " + i);
                assertNear(joints.get(i + 1), point(poses, NEXT), "the model's next joint lands on joint " + (i + 1) + ", where the next segment starts");
                Vec3 step = joints.get(i + 1).subtract(joints.get(i)).normalize();
                assertNear(step, axis(poses, 0, 0, 1).normalize(), "+Z points along the step");
            }
        }
    }
    @Test void theClothStaysUprightAtLevelFlightAndAtFullDroop() {
        for (double speed : new double[] {8, 0}) {
            for (Direction facing : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                // At this phase joint 1 has no sideways sway, so the first step droops exactly as the streamer does.
                List<Vec3> joints = EffectMath.pennantPoints(facing, Vec3.ZERO, speed, .9 / (2 * Math.PI));
                PoseStack poses = new PoseStack();
                SpeedPennantRenderer.segmentPose(poses, joints.get(0), joints.get(1));
                assertEquals(0, axis(poses, 1, 0, 0).y, 1e-6, "the cloth's thickness stays horizontal: no roll (" + facing + ", " + speed + " b/s)");
                Vec3 up = axis(poses, 0, 1, 0);
                assertTrue(up.y > 0, "the cloth's height points up");
                if (speed == 8) assertNear(new Vec3(0, 1, 0), up, "flying level the cloth's height is straight up");
                else assertEquals(Math.cos(Math.toRadians(60)), up.y, 1e-5, "drooped 60° the cloth's height leans with it");
            }
        }
    }
    @Test void aStepTooShortToAimDrawsNothing() {
        PoseStack poses = new PoseStack();
        assertFalse(SpeedPennantRenderer.segmentPose(poses, new Vec3(.5, .9, .5), new Vec3(.5, .9, .5)));
        assertNear(new Vec3(1, 2, 3), point(poses, new Vec3(1, 2, 3)), "the pose is untouched");
    }
    @Test void theFlutterAdvancesOncePerFrameFromItsSecondFrame() {
        SpeedPennantRenderer.Flutter flutter = new SpeedPennantRenderer.Flutter();
        assertEquals(0, flutter.advance(100, 6), "the first frame only stores the time");
        assertEquals(.6, flutter.advance(102, 6), 1e-9, "two ticks at 6 Hz");
        assertEquals(.6, flutter.advance(102, 6), 1e-9, "a second part in the same frame adds nothing");
        assertEquals(1.6, flutter.advance(10_000, 1), 1e-9, "a hitch or a pause adds at most one second");
        assertEquals(1.6, flutter.advance(50, 6), 1e-9, "a clock that steps back adds nothing");
        assertEquals(1.65, flutter.advance(51, 1), 1e-9, "and it carries on from there");
    }
}
