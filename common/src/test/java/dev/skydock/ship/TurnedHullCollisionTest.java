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
}
