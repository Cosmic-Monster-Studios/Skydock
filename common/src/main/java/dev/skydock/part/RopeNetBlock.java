package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A braided brass-wire net hung as a ladder plate: climbable (it is in {@code #minecraft:climbable}), it needs no support, and a pod
 * caught in it rides with the hull ({@code #skydock:pod_nets}).
 */
public final class RopeNetBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<RopeNetBlock> CODEC = simpleCodec(RopeNetBlock::new);
    private static final VoxelShape NORTH = box(0, 0, 13, 16, 16, 16), EAST = box(0, 0, 0, 3, 16, 16), SOUTH = box(0, 0, 0, 16, 16, 3), WEST = box(13, 0, 0, 16, 16, 16);

    public RopeNetBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<RopeNetBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, RopeLadderBlock.placedFacing(context.getClickedFace(), context.getHorizontalDirection()));
    }
    /** The vanilla ladder plate against the side the rigging faces away from; collision is the same box, so a climber pressing in climbs. */
    static VoxelShape plate(Direction facing) {
        return switch (facing) { case EAST -> EAST; case SOUTH -> SOUTH; case WEST -> WEST; default -> NORTH; };
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return plate(state.getValue(FACING)); }
}
