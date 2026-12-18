package dev.skydock.ship;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShipYardParkingTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void ordinaryHullAndStorageCanPark() {
        for (Block block : new Block[]{Blocks.AIR, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_LOG,
                Blocks.SPRUCE_STAIRS, Blocks.GLASS_PANE, Blocks.BARREL, Blocks.CHEST})
            assertTrue(ShipSleep.passive(block.defaultBlockState()), block.toString());
    }

    @Test void automationAndUnrecognizedBlocksStayLive() {
        for (Block block : new Block[]{Blocks.HOPPER, Blocks.REDSTONE_WIRE, Blocks.PISTON,
                Blocks.DISPENSER, Blocks.JUKEBOX, Blocks.WHEAT, Blocks.BREWING_STAND, Blocks.FURNACE})
            assertFalse(ShipSleep.passive(block.defaultBlockState()), block.toString());
        assertFalse(ShipSleep.passive(Blocks.SPRUCE_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true)));
    }
}
