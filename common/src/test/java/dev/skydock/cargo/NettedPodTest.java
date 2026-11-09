package dev.skydock.cargo;

import dev.skydock.data.DockTier;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NettedPodTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static Ship ship(double yaw) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.yard = new BlockPos(512, 64, 256);
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) ship.blocks.put(new BlockPos(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState());
        ship.blocks.put(new BlockPos(2, 3, 1), Blocks.COBWEB.defaultBlockState());
        ship.pose = new ShipPose(100.5, 80, -40.5, yaw);
        return ship;
    }

    @Test void theNetSurvivesSaveAndLoad() {
        CompoundTag tag = new CompoundTag(); PodEntity.Net net = new PodEntity.Net(new UUID(5, 6), new BlockPos(3, 1, -2)); net.write(tag);
        assertEquals(net, PodEntity.Net.read(tag).orElseThrow());
        assertTrue(PodEntity.Net.read(new CompoundTag()).isEmpty(), "a free pod saves no net");
    }
    @Test void aHalfWrittenNetLoadsAsFree() {
        CompoundTag noCell = new CompoundTag(); noCell.putUUID("NetShip", new UUID(5, 6)); assertTrue(PodEntity.Net.read(noCell).isEmpty());
        CompoundTag badShip = new CompoundTag(); badShip.putString("NetShip", "x"); badShip.putLong("NetCell", 7); assertTrue(PodEntity.Net.read(badShip).isEmpty());
    }
    @Test void aNettedPodHangsAtItsNetCellWhereverTheShipTurns() {
        Ship ship = ship(90); BlockPos cell = new BlockPos(2, 3, 1);
        Vec3 expected = ship.blockToWorld(Vec3.atCenterOf(cell)).subtract(0, .45, 0);
        assertTrue(expected.distanceTo(PodEntity.hangPoint(ship, ship.pose, cell, .9)) < 1e-9);
    }
}
