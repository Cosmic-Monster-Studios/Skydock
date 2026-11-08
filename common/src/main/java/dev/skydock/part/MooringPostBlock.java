package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A copper bollard on an iron foot. A ship whose hull comes within four blocks of one, moving slowly, may secure its mooring clamp. */
public final class MooringPostBlock extends Block implements EntityBlock {
    /** The foot plate and the bollard, as authored. */
    private static final VoxelShape SHAPE = Shapes.or(box(2, 0, 2, 14, 1.5, 14), box(4, 1.5, 4, 12, 16, 12));

    public MooringPostBlock(Properties props) { super(props); }
    @Override protected MapCodec<MooringPostBlock> codec() { return MapCodec.unit(this); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MooringPostBlockEntity(pos, state); }
}
