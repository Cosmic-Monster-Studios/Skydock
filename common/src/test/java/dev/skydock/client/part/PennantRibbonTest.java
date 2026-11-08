package dev.skydock.client.part;

import dev.skydock.client.EffectMath;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** The streamer's cloth ribbon: shared joint vertices, a constant height, no roll, and the fork only at the free end. */
class PennantRibbonTest {
    private static final double[] SPEEDS = {0, 3, 8, 14};
    private static final double[] PHASES = {0, .21, .37, .9 / (2 * Math.PI)};

    private static List<Vec3> joints(Direction facing, double speed, double phase) {
        return EffectMath.pennantPoints(facing, new Vec3(.2, 0, -.15).scale(speed / 14), speed, phase);
    }
    private static Vec3 vertex(PennantRibbon ribbon, int quad, int corner) {
        int at = quad * PennantRibbon.QUAD + corner * PennantRibbon.FLOATS;
        return new Vec3(ribbon.quads[at], ribbon.quads[at + 1], ribbon.quads[at + 2]);
    }
    private static float s(PennantRibbon ribbon, int quad, int corner) { return ribbon.quads[quad * PennantRibbon.QUAD + corner * PennantRibbon.FLOATS + 3]; }
    private static float h(PennantRibbon ribbon, int quad, int corner) { return ribbon.quads[quad * PennantRibbon.QUAD + corner * PennantRibbon.FLOATS + 4]; }
    private static Vec3 bottom(double[] edges, int joint) { return new Vec3(edges[joint * 6], edges[joint * 6 + 1], edges[joint * 6 + 2]); }
    private static Vec3 top(double[] edges, int joint) { return new Vec3(edges[joint * 6 + 3], edges[joint * 6 + 4], edges[joint * 6 + 5]); }

    @Test void consecutiveQuadsShareTheirJointVerticesExactly() {
        for (Direction facing : Direction.Plane.HORIZONTAL) for (double speed : SPEEDS) for (double phase : PHASES) {
            PennantRibbon ribbon = new PennantRibbon();
            List<Vec3> joints = joints(facing, speed, phase);
            int quads = ribbon.build(joints);
            int plain = joints.size() - 2;
            assertEquals(plain + 4, quads, "one quad per plain segment and four for the forked one");
            for (int q = 0; q + 1 < plain; q++) {
                // A plain quad runs bottom-start, bottom-end, top-end, top-start: its end edge is the next quad's start edge.
                assertEquals(vertex(ribbon, q, 1), vertex(ribbon, q + 1, 0), "bottom vertex shared at joint " + (q + 1));
                assertEquals(vertex(ribbon, q, 2), vertex(ribbon, q + 1, 3), "top vertex shared at joint " + (q + 1));
            }
            // The last plain quad ends where both of the forked segment's fan quads start.
            assertEquals(vertex(ribbon, plain - 1, 1), vertex(ribbon, plain, 0), "the fork's bottom start is the last plain quad's bottom end");
            assertEquals(vertex(ribbon, plain - 1, 1), vertex(ribbon, plain + 1, 0));
            assertEquals(vertex(ribbon, plain - 1, 2), vertex(ribbon, plain + 1, 3), "the fork's top start is the last plain quad's top end");
            // Every vertex on the fork line is shared exactly between the body and the prongs: no T-junction anywhere.
            assertEquals(vertex(ribbon, plain, 1), vertex(ribbon, plain + 3, 0), "bottom of the fork line");
            assertEquals(vertex(ribbon, plain, 2), vertex(ribbon, plain + 3, 3), "top of the lower prong");
            assertEquals(vertex(ribbon, plain, 3), vertex(ribbon, plain + 1, 1), "bottom of the upper prong, on both fan quads");
            assertEquals(vertex(ribbon, plain, 3), vertex(ribbon, plain + 2, 0));
            assertEquals(vertex(ribbon, plain + 1, 2), vertex(ribbon, plain + 2, 3), "top of the fork line");
        }
    }
    @Test void theClothIsAQuarterBlockTallAtEveryJointAndCentredOnIt() {
        for (Direction facing : Direction.Plane.HORIZONTAL) for (double speed : SPEEDS) for (double phase : PHASES) {
            List<Vec3> joints = joints(facing, speed, phase);
            double[] edges = new double[joints.size() * 6];
            PennantRibbon.edges(joints, edges);
            for (int i = 0; i < joints.size(); i++) {
                assertEquals(.25, top(edges, i).distanceTo(bottom(edges, i)), 1e-9, "height at joint " + i);
                assertTrue(top(edges, i).add(bottom(edges, i)).scale(.5).distanceTo(joints.get(i)) < 1e-9, "centred on joint " + i);
                assertTrue(top(edges, i).y > bottom(edges, i).y, "the top edge is above the bottom edge");
            }
        }
    }
    @Test void theClothNeverRollsAndDroopsWithTheStreamer() {
        for (Direction facing : Direction.Plane.HORIZONTAL) for (double speed : new double[] {8, 0}) for (double phase : PHASES) {
            List<Vec3> joints = joints(facing, speed, phase);
            double[] edges = new double[joints.size() * 6];
            PennantRibbon.edges(joints, edges);
            for (int i = 0; i < joints.size(); i++) {
                Vec3 up = top(edges, i).subtract(bottom(edges, i)).normalize();
                // The streamer's direction at a joint: the mean of the unit steps either side of it.
                Vec3 tangent = Vec3.ZERO;
                if (i > 0) tangent = tangent.add(joints.get(i).subtract(joints.get(i - 1)).normalize());
                if (i + 1 < joints.size()) tangent = tangent.add(joints.get(i + 1).subtract(joints.get(i)).normalize());
                tangent = tangent.normalize();
                assertEquals(0, up.dot(tangent), 1e-9, "the height is square to the streamer at joint " + i);
                assertEquals(0, tangent.cross(up).y, 1e-9, "the cloth's side stays horizontal: no roll (" + facing + ", " + speed + " b/s, joint " + i + ")");
                if (speed == 8) assertEquals(1, up.y, 1e-6, "flying level the height is straight up");
            }
            if (speed == 0 && phase == PHASES[3]) {
                // At this phase joint 1 has no sideways sway, so the first step droops exactly as the streamer does.
                Vec3 up = top(edges, 0).subtract(bottom(edges, 0)).normalize();
                assertEquals(Math.cos(Math.toRadians(60)), up.y, 1e-6, "drooped 60° the height leans with the streamer (" + facing + ")");
            }
        }
    }
    @Test void theProngsSitOnlyInTheLastQuarterOfTheLastSegment() {
        PennantRibbon ribbon = new PennantRibbon();
        List<Vec3> joints = joints(Direction.EAST, 8, .37);
        int quads = ribbon.build(joints), plain = joints.size() - 2;
        for (int q = 0; q < quads; q++) for (int c = 0; c < 4; c++) {
            float h = h(ribbon, q, c), s = s(ribbon, q, c);
            if (q < plain) assertTrue(h == 0 || h == 1, "a plain segment spans the full height");
            if (h != 0 && h != 1) assertTrue(q >= plain && s >= .75f, "split heights only on the forked segment's fork line and prongs");
        }
        // The notch: no quad of the forked segment covers the middle of the height beyond the fork line.
        for (int q = plain; q < quads; q++) {
            float minS = 1, maxS = 0, minH = 1, maxH = 0;
            for (int c = 0; c < 4; c++) {
                minS = Math.min(minS, s(ribbon, q, c)); maxS = Math.max(maxS, s(ribbon, q, c));
                minH = Math.min(minH, h(ribbon, q, c)); maxH = Math.max(maxH, h(ribbon, q, c));
            }
            if (maxS > .75f) assertTrue(minS == .75f && (maxH <= .375f || minH >= .625f), "quad " + q + " beyond the fork line is a prong");
        }
        // The prong tips reach the last joint.
        Vec3 tip = joints.get(joints.size() - 1);
        Vec3 upperTipMid = vertex(ribbon, plain + 2, 1).add(vertex(ribbon, plain + 2, 2)).scale(.5);
        Vec3 lowerTipMid = vertex(ribbon, plain + 3, 1).add(vertex(ribbon, plain + 3, 2)).scale(.5);
        assertEquals(tip.distanceTo(upperTipMid), tip.distanceTo(lowerTipMid), 1e-6, "the prongs sit symmetric about the streamer's line");
    }
    @Test void aRibbonNeedsTwoJoints() {
        assertEquals(0, new PennantRibbon().build(List.of(new Vec3(.5, .9, .5))));
    }
}
