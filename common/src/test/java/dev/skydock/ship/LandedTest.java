package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class LandedTest {
    static HolderLookup.Provider registries;
    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
    }
    private static Ship hull() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(256, 64, 0);
        ship.pose = new ShipPose(10, 80, -4, 30); ship.previousPose = ship.pose;
        ship.blocks.put(BlockPos.ZERO, Blocks.SPRUCE_PLANKS.defaultBlockState());
        return ship;
    }
    @Test void landedIsSavedOnlyWhenTrueAndOldSavesReadFalse() {
        Ship ship = hull();
        CompoundTag parked = ship.save(registries, true);
        assertFalse(parked.contains("Landed"), "a ship that is not landed writes no key");
        assertFalse(Ship.load(parked, registries).landed);
        ship.landed = true;
        CompoundTag header = ship.save(registries, false);
        assertTrue(header.getBoolean("Landed"), "the hull header carries it to clients");
        assertTrue(Ship.load(header, registries).landed);
    }
    @Test void solidBlocksLeavesOutCellsBrokenToAir() {
        Ship ship = hull();
        ship.blocks.put(new BlockPos(1, 0, 0), Blocks.SPRUCE_PLANKS.defaultBlockState());
        assertEquals(2, ship.solidBlocks());
        // A refresh keeps a broken cell in the hull map as air, as a crash leaves an engine.
        ship.blocks.put(new BlockPos(1, 0, 0), Blocks.AIR.defaultBlockState());
        assertEquals(2, ship.blocks.size());
        assertEquals(1, ship.solidBlocks());
    }
    @Test void installKeepsLanded() {
        Ship before = new Ship(), after = new Ship(); before.landed = true;
        DriveTelemetry.carry(before, after);
        assertTrue(after.landed, "a hull resend must not clear LANDED until the next pose packet");
    }
    @Test void stillLandedWhileAnySkidIsWithinAQuarterBlock() {
        assertEquals(.25, Touchdown.PROBE);
        assertTrue(Touchdown.stillLanded(List.of(.3, .25)));
        assertFalse(Touchdown.stillLanded(List.of(.26, Double.POSITIVE_INFINITY)));
        assertFalse(Touchdown.stillLanded(List.of()), "a ship with no skid left cannot stay landed");
    }
    @Test void aShipSetDownAtANewSpotIsLandedOnlyOnSkidsWithGroundUnderThem() {
        assertTrue(Touchdown.restsOnSkids(true, () -> List.of(0.0, Double.POSITIVE_INFINITY)), "a summoned skid ship resting on grass is landed");
        assertFalse(Touchdown.restsOnSkids(true, () -> List.of(.5)), "one hovering half a block up is not");
        assertFalse(Touchdown.restsOnSkids(false, () -> { throw new AssertionError("a hull with no skids is not probed"); }));
    }
    @Test void clearanceIsTheGapToTheHighestTopBelow() {
        AABB skid = new AABB(0, 64.1, 0, 1, 64.35, 1);
        assertEquals(.1, Touchdown.clearance(skid, List.of(new AABB(0, 63, 0, 1, 64, 1), new AABB(0, 63, 0, 1, 63.5, 1))), 1e-9);
        assertEquals(Double.POSITIVE_INFINITY, Touchdown.clearance(skid, List.of()));
    }
    @Test void skimmingOffALedgeEndsLanded() {
        // Two skids two blocks apart slide east over a plateau whose top is y = 64 for x < 6; beyond it the ground falls away.
        int firstAirborne = -1;
        for (int offset = 0; offset <= 8 && firstAirborne < 0; offset++) {
            List<Double> clearances = new ArrayList<>();
            for (int x : new int[] {offset, offset + 2}) {
                AABB skid = new AABB(x, 64.1, 0, x + 1, 64.35, 1);
                clearances.add(Touchdown.clearance(skid, x < 6 ? List.of(new AABB(x, 63, 0, x + 1, 64, 1)) : List.of()));
            }
            if (!Touchdown.stillLanded(clearances)) firstAirborne = offset;
        }
        assertEquals(6, firstAirborne, "landed holds while either skid is over the plateau, and ends when both are past it");
    }
    @Test void landedShipsSkimAtTwoBlocksASecondAtMost() {
        assertEquals(2, Touchdown.LANDED_SPEED_CAP * 20, 1e-9);
        assertEquals(.1, Touchdown.speedLimit(.624, true), 1e-9);
        assertEquals(.624, Touchdown.speedLimit(.624, false));
        assertEquals(.05, Touchdown.speedLimit(.05, true), "a lower limit still applies");
    }
    @Test void anOverweightLandedShipCannotDrive() {
        assertFalse(Touchdown.thrustAllowed(true, -.01));
        assertTrue(Touchdown.thrustAllowed(true, 0));
        assertTrue(Touchdown.thrustAllowed(false, -.5), "a sinking ship in the air keeps its thrust, as today");
    }
    @Test void anyMotionProbesTheSkids() {
        assertTrue(Touchdown.probes(true, new Vec3(0, .04, 0), 0), "climbing away is probed, so LANDED ends as the skids clear");
        assertTrue(Touchdown.probes(true, new Vec3(.1, 0, 0), 0));
        assertTrue(Touchdown.probes(true, Vec3.ZERO, .5), "pivoting in place swings the skids");
        assertFalse(Touchdown.probes(true, Vec3.ZERO, 0));
        assertFalse(Touchdown.probes(false, new Vec3(.1, 0, 0), .5));
    }
}
