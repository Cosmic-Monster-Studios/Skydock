package dev.skydock.harbour;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A harbour's repair gantry: a small portal crane in one cell, its legs east and west of the north working face. It cannot be broken in survival. */
public final class RepairGantryBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<RepairGantryBlock> CODEC = simpleCodec(RepairGantryBlock::new);
    /** The crane as authored facing north (legs spanning x), and turned a quarter for east and west. */
    private static final VoxelShape NORTH_SOUTH = box(.5, 0, 2, 15.5, 16, 14), EAST_WEST = box(2, 0, .5, 14, 16, 15.5);

    public RepairGantryBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }
    @Override protected MapCodec<RepairGantryBlock> codec() { return CODEC; }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? EAST_WEST : NORTH_SOUTH;
    }
    /** Opens the {@link HarbourServiceMenu} screen with its quote (§9.9); nothing is done until its button is pressed. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) HarbourServices.open(serverPlayer, pos, HarbourServices.GANTRY);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
