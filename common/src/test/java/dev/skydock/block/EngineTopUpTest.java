package dev.skydock.block;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EngineTopUpTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void thePumpFillsTheBurnStoreAndNoSlot() {
        EngineBlockEntity engine = new EngineBlockEntity(BlockEntityType.FURNACE, BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
        engine.setItem(0, new ItemStack(Items.COAL, 3));
        assertEquals(24000, engine.topUp(24000), 1e-9); assertEquals(24000, engine.burnStore(), 1e-9);
        assertEquals(3, engine.getItem(0).getCount(), "slots are never filled or emptied, so pumped fuel cannot be taken out");
        assertEquals(0, engine.topUp(24000), 1e-9);
    }
}
