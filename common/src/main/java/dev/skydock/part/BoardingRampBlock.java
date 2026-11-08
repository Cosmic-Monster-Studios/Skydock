package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.PartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A folded hatch whose gangway of {@link #EXTENSION} treads runs out the way it faces; a part renderer draws the treads. */
public final class BoardingRampBlock extends HorizontalDirectionalBlock implements EntityBlock {
    /** How many treads are down: 0 while stowed, at most {@link RampGeometry#MAX}. */
    public static final IntegerProperty EXTENSION = IntegerProperty.create("extension", 0, RampGeometry.MAX);

    public BoardingRampBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(EXTENSION, 0));
    }
    @Override protected MapCodec<BoardingRampBlock> codec() { return MapCodec.unit(this); }
    /** The gangway runs out the way the placer looks. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection()).setValue(EXTENSION, 0);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, EXTENSION); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PartBlockEntity(pos, state); }
}
