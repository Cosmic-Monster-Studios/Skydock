package dev.skydock.part;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Marks a Mooring Post so a ship can find the posts near it from loaded chunks. It saves nothing and sends nothing beyond its presence. */
public final class MooringPostBlockEntity extends BlockEntity {
    public MooringPostBlockEntity(BlockPos pos, BlockState state) { super(SkydockBlocks.MOORING_POST_ENTITY.get(), pos, state); }
}
