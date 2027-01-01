package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TurnedHullCollisionTest {
    private static final double[] HEADINGS = {0, 17, 30, 45, 60, 90, 217};
    private static final double STEP = .6;
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A 7 x 7 plank deck at y 0 with a stone wall two high across z 3, open only at x 3, and a carpet before the gap. */
    private static Ship ship(double yaw) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = BlockPos.ZERO;
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) ship.blocks.put(new BlockPos(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
        for (int x = 0; x < 7; x++) if (x != 3) for (int y = 1; y <= 2; y++) ship.blocks.put(new BlockPos(x, y, 3), Blocks.STONE.defaultBlockState());
        ship.blocks.put(new BlockPos(3, 1, 2), Blocks.CYAN_CARPET.defaultBlockState());
        ship.initializePivot();
        ship.pose = new ShipPose(100.3, 70, -40.7, yaw);
        return ship;
    }
    private static AABB player(Vec3 feet) { return new AABB(feet.x - .3, feet.y, feet.z - .3, feet.x + .3, feet.y + 1.8, feet.z + .3); }
    /** Walks a player from the ship-local {@code from} along the hull's own +z for {@code ticks}, and returns where its feet end, ship-local. */
    private static Vec3 walk(Ship ship, Vec3 from, int ticks) {
        Vec3 feet = ship.blockToWorld(from), stride = ShipPose.rotate(new Vec3(0, -.08, .2), ship.pose.yaw());
        for (int i = 0; i < ticks; i++) {
            AABB box = player(feet);
            AABB query = ShipCollision.localBox(ship.transform(), box).inflate(2);
            List<ShipCollision.Frame> frames = List.of(new ShipCollision.Frame(ship.transform(), ShipCollision.localShapes(ship, query), false));
            feet = feet.add(ShipCollision.resolveFrames(box, stride, frames, List.of(), STEP, true));
        }
        return ship.pose.toLocal(feet).add(ship.center().x, 0, ship.center().z);
    }

    @Test void aOneBlockDoorwayLetsAPlayerThroughAtAnyHeading() {
        for (double yaw : HEADINGS) {
            Vec3 end = walk(ship(yaw), new Vec3(3.5, 1, 1.5), 20);
            assertTrue(end.z > 4.5, "through the gap at yaw " + yaw + ", stopped at " + end);
            assertEquals(1, end.y, 1e-6, "back on the deck past the carpet, yaw " + yaw);
        }
    }
    @Test void aPlayerBrushingTheJambStillFits() {
        for (double yaw : HEADINGS) assertTrue(walk(ship(yaw), new Vec3(3.31, 1, 1.5), 20).z > 4.5, "yaw " + yaw);
    }
    @Test void theWallStopsAPlayerAtItsFace() {
        for (double yaw : HEADINGS) assertEquals(2.7, walk(ship(yaw), new Vec3(1.5, 1, 1.5), 20).z, 1e-6, "yaw " + yaw);
    }
    @Test void aPlayerStandsToTheDecksTrueEdge() {
        for (double yaw : HEADINGS) {
            Ship ship = ship(yaw);
            assertTrue(ShipCollision.supported(ship, ship.pose, player(ship.blockToWorld(new Vec3(.5, 1, 6.9)))), "on the deck, yaw " + yaw);
            assertFalse(ShipCollision.supported(ship, ship.pose, player(ship.blockToWorld(new Vec3(.5, 1, 7.4)))), "past the edge, yaw " + yaw);
        }
    }
    @Test void terrainStillStopsAPlayerOnATurnedDeck() {
        Ship ship = ship(30);
        Vec3 feet = ship.blockToWorld(new Vec3(3.5, 1, 5.5));
        AABB box = player(feet);
        VoxelShape post = Shapes.create(new AABB(box.maxX + .05, feet.y, box.minZ - 1, box.maxX + 1, feet.y + 2, box.maxZ + 1));
        List<ShipCollision.Frame> frames = List.of(new ShipCollision.Frame(ship.transform(), ShipCollision.localShapes(ship, ShipCollision.localBox(ship.transform(), box).inflate(2)), false));
        Vec3 moved = ShipCollision.resolveFrames(box, new Vec3(.2, -.08, 0), frames, List.of(post), STEP, true);
        assertEquals(.05, moved.x, 1e-6);
        assertEquals(0, moved.y, 1e-6, "still on the deck");
    }
    private static ShipCollision.Frame frame(Ship ship, AABB box) {
        return new ShipCollision.Frame(ship.transform(), ShipCollision.localShapes(ship, ShipCollision.localBox(ship.transform(), box).inflate(2)), false);
    }
    /** A solid hull 7 x 3 x 15 whose starboard side ({@code side} -1) or port side (1) runs from close to (0, 0) out along its own heading. */
    private static Ship flank(int side, double yaw) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = BlockPos.ZERO;
        for (int x = 0; x < 7; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 15; z++) ship.blocks.put(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
        ship.initializePivot();
        Vec3 at = ShipPose.rotate(new Vec3(side * 3.6, 0, 7.5), yaw);
        ship.pose = new ShipPose(at.x, 70, at.z, yaw);
        return ship;
    }
    /** Two hulls moored at an angle leave a wedge between their sides. Each side turns a stride along itself and so into the other. */
    @Test void aPlayerPushingIntoTheWedgeBetweenTwoHullsEndsInsideNeither() {
        for (double angle : new double[] {10, 30, 45, 60, 75}) for (double yaw : HEADINGS) {
            List<Ship> hulls = List.of(flank(-1, yaw + angle / 2), flank(1, yaw - angle / 2));
            Vec3 feet = ShipPose.rotate(new Vec3(0, 0, 11), yaw).add(0, 70, 0);
            for (int tick = 0; tick < 240; tick++) {
                AABB box = player(feet);
                Vec3 push = ShipPose.rotate(new Vec3(0, 0, -.1), yaw + (tick / 40 % 2 == 0 ? 20 : -20));
                feet = feet.add(ShipCollision.resolveFrames(box, push, hulls.stream().map(hull -> frame(hull, box)).toList(), List.of(), STEP, true));
                for (Ship hull : hulls) assertFalse(ShipCollision.localBox(hull.transform(), player(feet)).deflate(1e-3).intersects(hull.hullBounds()),
                        "inside a hull after " + tick + " ticks, hulls " + angle + " degrees apart, heading " + yaw);
            }
            assertTrue(feet.subtract(0, 70, 0).length() < 9, "still walks in as far as there is room, hulls " + angle + " degrees apart: " + feet);
        }
    }
    /** Beside a parked hull, looking exactly along an axis: the hull's frame gives the stride back with a rounding error, which is no wall. */
    @Test void aPlayerOnTheGroundWalksStraightPastAParkedHull() {
        List<VoxelShape> ground = List.of(Shapes.create(new AABB(80, 69, -60, 120, 70, -20)));
        for (double yaw : new double[] {0, 90, 180, 270}) for (Vec3 stride : List.of(new Vec3(.2, -.08, 0), new Vec3(-.2, -.08, 0), new Vec3(0, -.08, .2), new Vec3(0, -.08, -.2))) {
            Ship ship = ship(yaw);
            AABB box = player(ship.blockToWorld(new Vec3(9, 0, 3.5)));
            List<VoxelShape> hull = ShipCollision.localShapes(ship, ShipCollision.localBox(ship.transform(), box).inflate(2));
            assertFalse(hull.isEmpty(), "the hull is near");
            Vec3 moved = ShipCollision.resolveFrames(box, stride, List.of(new ShipCollision.Frame(ship.transform(), hull, false)), ground, STEP, true);
            assertEquals(0, moved.distanceTo(new Vec3(stride.x, 0, stride.z)), 1e-6, "a stride of " + stride + " beside a hull at yaw " + yaw + " went " + moved);
        }
    }
}
