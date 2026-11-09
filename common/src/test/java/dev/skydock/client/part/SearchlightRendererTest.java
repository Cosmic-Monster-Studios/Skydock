package dev.skydock.client.part;

import dev.skydock.part.SearchlightAim;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The searchlight's aim in its cell's frame, and the yaw and pitch that turn its north-authored pieces to it. */
class SearchlightRendererTest {
    private static void near(Vec3 expected, Vec3 actual) { assertEquals(0, expected.distanceTo(actual), 1e-9, expected + " vs " + actual); }
    private static Vec3 pitched(double degreesDown, Vec3 horizontal) {
        double r = Math.toRadians(degreesDown); return horizontal.scale(Math.cos(r)).add(0, -Math.sin(r), 0);
    }

    @Test void withNoPilotLookTheLampRestsOnItsIdleBeam() {
        near(SearchlightAim.idle(Direction.SOUTH), SearchlightRenderer.direction(Direction.SOUTH, null, 37));
    }
    @Test void thePilotsLookIsTurnedIntoTheShipsFrame() {
        // At yaw 90 the ship's north points to world east, so a look east and down is a look north and down in the cell frame.
        near(pitched(30, new Vec3(0, 0, -1)), SearchlightRenderer.direction(Direction.NORTH, pitched(30, new Vec3(1, 0, 0)), 90));
        near(pitched(30, new Vec3(0, 0, -1)), SearchlightRenderer.direction(Direction.NORTH, pitched(30, new Vec3(0, 0, -1)), 0));
    }
    @Test void theYawAndPitchCarryNorthOntoTheAim() {
        for (Vec3 d : new Vec3[] {pitched(20, new Vec3(0, 0, -1)), pitched(-10, new Vec3(1, 0, 0)), pitched(35, new Vec3(-.6, 0, .8)), pitched(5, new Vec3(0, 0, 1))}) {
            double yaw = SearchlightRenderer.yaw(d), pitch = SearchlightRenderer.pitch(d);
            // XP(pitch) then YP(yaw), applied to the authored forward (0, 0, -1), as the pose stack applies them.
            Vec3 pitchedForward = new Vec3(0, Math.sin(pitch), -Math.cos(pitch));
            Vec3 turned = new Vec3(pitchedForward.x * Math.cos(yaw) + pitchedForward.z * Math.sin(yaw), pitchedForward.y,
                    -pitchedForward.x * Math.sin(yaw) + pitchedForward.z * Math.cos(yaw));
            near(d, turned);
        }
    }
}
