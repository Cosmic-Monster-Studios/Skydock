package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

class ClimbableTest {
    private static final Predicate<BlockState> LADDERS = s -> s.is(Blocks.LADDER);
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A 5 x 5 plank deck at y 6 with a six-block ladder column hanging from its south edge to the hull's floor. */
    private static Ship ship(double yaw) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = BlockPos.ZERO;
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) ship.blocks.put(new BlockPos(x, 6, z), Blocks.OAK_PLANKS.defaultBlockState());
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH);
        for (int y = 0; y <= 5; y++) ship.blocks.put(new BlockPos(2, y, 4), ladder);
        ship.initializePivot();
        ship.pose = new ShipPose(100, 70, -40, yaw);
        return ship;
    }
    /** A 0.6 x 1.8 player box whose feet are at the ship-local point. */
    private static AABB box(Ship ship, double x, double y, double z) {
        Vec3 feet = ship.blockToWorld(new Vec3(x, y, z));
        return new AABB(feet.x - .3, feet.y, feet.z - .3, feet.x + .3, feet.y + 1.8, feet.z + .3);
    }

    @Test void aLadderAtTheFeetIsClimbableAtAnyHeading() {
        for (double yaw : new double[] {0, 90, 217}) {
            Ship ship = ship(yaw);
            assertTrue(ShipCollision.onClimbable(ship, ship.pose, box(ship, 2.5, 1, 4.4), LADDERS), "yaw " + yaw);
            assertFalse(ShipCollision.onClimbable(ship, ship.pose, box(ship, 3.5, 1, 4.4), LADDERS), "the cell beside the ladder, yaw " + yaw);
        }
    }
    @Test void aLadderAtTheBodyCentreCountsBelowTheLastRung() {
        Ship ship = ship(0);
        assertTrue(ShipCollision.onClimbable(ship, ship.pose, box(ship, 2.5, -.5, 4.4), LADDERS), "feet below the ladder, body still on it");
        assertFalse(ShipCollision.onClimbable(ship, ship.pose, box(ship, 2.5, -2, 4.4), LADDERS), "fallen clear");
    }
    @Test void aClimberUnderTheDeckIsHeldThoughNoHullIsUnderfoot() {
        Ship ship = ship(0); AABB box = box(ship, 2.5, 1, 4.4);
        assertFalse(ShipCollision.aboveHull(ship, ship.pose, box), "the ladder plate is outside the inset footprint");
        assertTrue(ShipCollision.holds(ship, ship.pose, box, true, LADDERS));
        assertFalse(ShipCollision.holds(ship, ship.pose, box, false, LADDERS), "an item falling past the ladder is not held");
    }
}
