package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A carved figure on the bow, facing the way it was placed looking. The model faces north and overhangs toward the bow by up to a block;
 * the overhang is drawn only, the block collides as its one cell. A use changes the design.
 */
public final class FigureheadBlock extends HorizontalDirectionalBlock {
    public static final EnumProperty<FigureheadDesign> DESIGN = EnumProperty.create("design", FigureheadDesign.class);
    private static final MapCodec<FigureheadBlock> CODEC = simpleCodec(FigureheadBlock::new);

    public FigureheadBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(DESIGN, FigureheadDesign.EAGLE));
    }
    @Override protected MapCodec<FigureheadBlock> codec() { return CODEC; }
    /** The way the player looks, so a builder looking out over the bow gets the overhang past it, not over the deck. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, DESIGN); }
    /** Aboard, the use runs in the yard copy through the remote block menu, which refreshes and resyncs the changed state. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) level.setBlock(pos, state.setValue(DESIGN, state.getValue(DESIGN).next()), Block.UPDATE_CLIENTS);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
