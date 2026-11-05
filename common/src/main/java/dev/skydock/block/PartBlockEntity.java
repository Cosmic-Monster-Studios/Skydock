package dev.skydock.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The shared block entity of plain animated parts. It saves nothing; it remembers the last block event for the part renderer. */
public final class PartBlockEntity extends BlockEntity {
    public long eventTime = Long.MIN_VALUE;
    public int eventId, eventData;

    public PartBlockEntity(BlockPos pos, BlockState state) { this(SkydockBlocks.PART_ENTITY.get(), pos, state); }
    PartBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public boolean triggerEvent(int id, int data) {
        eventId = id; eventData = data; eventTime = level == null ? 0 : level.getGameTime();
        return true;
    }
}
