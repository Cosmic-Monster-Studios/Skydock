package dev.skydock.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A device whose moving pieces a part renderer draws, so it carries a {@link PartBlockEntity}; the other devices have no block entity. */
public final class PartDeviceBlock extends DeviceBlock implements EntityBlock {
    public PartDeviceBlock(Kind kind, Properties props) { super(kind, props); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PartBlockEntity(pos, state); }
    /** A part event (a bell rung) reaches the block entity on every client that sees the block, as {@code BaseEntityBlock} forwards it. */
    @Override protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        super.triggerEvent(state, level, pos, id, param);
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, param);
    }
}
