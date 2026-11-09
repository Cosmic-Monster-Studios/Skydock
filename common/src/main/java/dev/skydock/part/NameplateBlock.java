package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A brass plate on the side of a wall that shows its ship's name. */
public final class NameplateBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final MapCodec<NameplateBlock> CODEC = simpleCodec(NameplateBlock::new);
    private static final VoxelShape NORTH = box(1, 4, 15, 15, 12, 16), EAST = box(0, 4, 1, 1, 12, 15), SOUTH = box(1, 4, 0, 15, 12, 1), WEST = box(15, 4, 1, 16, 12, 15);

    public NameplateBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<NameplateBlock> codec() { return CODEC; }
    /** The plate faces the side it was placed on, or back at the player when placed on a floor or ceiling. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        return defaultBlockState().setValue(FACING, clicked.getAxis().isHorizontal() ? clicked : context.getHorizontalDirection().getOpposite());
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) { case EAST -> EAST; case SOUTH -> SOUTH; case WEST -> WEST; default -> NORTH; };
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new NameplateBlockEntity(pos, state); }
}
