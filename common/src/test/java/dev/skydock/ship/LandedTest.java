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
import org.junit.jupiter.api.Test;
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
    @Test void installKeepsLanded() {
        Ship before = new Ship(), after = new Ship(); before.landed = true;
        DriveTelemetry.carry(before, after);
        assertTrue(after.landed, "a hull resend must not clear LANDED until the next pose packet");
    }
}
