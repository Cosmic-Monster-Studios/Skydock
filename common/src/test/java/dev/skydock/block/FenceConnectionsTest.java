package dev.skydock.block;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FenceConnectionsTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A railing aboard is linked from the hull's own blocks: to the next railing, to a sturdy side, and never to open air. */
    @Test void aRailingJoinsRailingsAndSturdySidesOnly() {
        BlockState fence = Blocks.OAK_FENCE.defaultBlockState();
        Map<BlockPos, BlockState> cells = Map.of(BlockPos.ZERO, fence, BlockPos.ZERO.east(), fence, BlockPos.ZERO.north(), Blocks.STONE.defaultBlockState());
        BlockState resolved = FenceConnections.resolve(fence, BlockPos.ZERO, p -> cells.getOrDefault(p, Blocks.AIR.defaultBlockState()), EmptyBlockGetter.INSTANCE);
        assertTrue(resolved.getValue(CrossCollisionBlock.EAST), "railing joins the railing east");
        assertTrue(resolved.getValue(CrossCollisionBlock.NORTH), "railing joins the sturdy stone north");
        assertFalse(resolved.getValue(CrossCollisionBlock.SOUTH) || resolved.getValue(CrossCollisionBlock.WEST), "no arm toward air");
    }
}
