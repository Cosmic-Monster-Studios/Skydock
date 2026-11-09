package dev.skydock.part;

import dev.skydock.data.DockTier;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class PodNetsTest {
    static final Predicate<BlockState> NET = s -> s.is(Blocks.COBWEB);
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static Ship ship(double yaw) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = new BlockPos(512, 64, 256);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) ship.blocks.put(new BlockPos(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
        ship.blocks.put(new BlockPos(2, 3, 1), Blocks.COBWEB.defaultBlockState());
        ship.pose = new ShipPose(100.5, 80, -40.5, yaw);
        return ship;
    }

    @Test void aDriftingPodTouchingANetIsCaught() {
        AABB pod = new AABB(0, 0, 0, .9, .9, .9);
        assertTrue(PodNets.catches(pod, List.of(new AABB(.8, 0, 0, 1.8, 1, 1)), true));
        assertFalse(PodNets.catches(pod, List.of(new AABB(.8, 0, 0, 1.8, 1, 1)), false), "landed or already netted");
        assertFalse(PodNets.catches(pod, List.of(new AABB(3, 0, 0, 4, 1, 1)), true)); assertFalse(PodNets.catches(pod, List.of(), true));
    }
    @Test void theNetCellIsFoundOnATurnedShip() {
        Ship ship = ship(90); BlockPos cell = new BlockPos(2, 3, 1);
        Vec3 at = ship.blockToWorld(Vec3.atCenterOf(cell));
        assertEquals(Optional.of(cell), PodNets.find(ship, new AABB(at, at).inflate(.45), NET));
        assertTrue(PodNets.find(ship, new AABB(at, at).inflate(.45).move(0, 4, 0), NET).isEmpty());
    }
    @Test void aPodLetsGoWhenItsNetOrShipIsGone() {
        Ship ship = ship(0); BlockPos cell = new BlockPos(2, 3, 1);
        assertTrue(PodNets.stillNetted(ship, cell, NET));
        assertFalse(PodNets.stillNetted(null, cell, NET), "the ship redocked or is gone");
        ship.blocks.put(cell, Blocks.AIR.defaultBlockState()); assertFalse(PodNets.stillNetted(ship, cell, NET), "the net broke");
    }
}
