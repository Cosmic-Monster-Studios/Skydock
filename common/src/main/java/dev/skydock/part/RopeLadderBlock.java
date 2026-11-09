package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Two brass-wire cables with spruce rungs, climbable (it is in {@code #minecraft:climbable}). It hangs from a rope ladder above, from
 * the underside of a block, or against the wall behind it; left with none of them it falls away, as a vanilla ladder does.
 */
public final class RopeLadderBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<RopeLadderBlock> CODEC = simpleCodec(RopeLadderBlock::new);

    public RopeLadderBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<RopeLadderBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }

    /** A rope ladder holds if any of these holds it: a rope ladder above, a block above to hang from, or a wall behind. */
    static boolean supported(boolean ladderAbove, boolean ceilingAbove, boolean wallBehind) { return ladderAbove || ceilingAbove || wallBehind; }
    /** Hung on a block's side it faces away from that side; hung under or set on a block it faces the player. */
    static Direction placedFacing(Direction clickedFace, Direction looking) {
        return clickedFace.getAxis().isHorizontal() ? clickedFace : looking.getOpposite();
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, placedFacing(context.getClickedFace(), context.getHorizontalDirection()));
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }
    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos above = pos.above(), behind = pos.relative(state.getValue(FACING).getOpposite());
        BlockState over = level.getBlockState(above);
        return supported(over.getBlock() instanceof RopeLadderBlock, over.isFaceSturdy(level, above, Direction.DOWN),
                level.getBlockState(behind).isFaceSturdy(level, behind, state.getValue(FACING)));
    }
    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.canSurvive(level, pos) ? super.updateShape(state, direction, neighbor, level, pos, neighborPos) : Blocks.AIR.defaultBlockState();
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return RopeNetBlock.plate(state.getValue(FACING)); }
}
