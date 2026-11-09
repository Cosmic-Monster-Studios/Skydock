package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.Era;
import dev.skydock.block.PartBlockEntity;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * One era's jet: a steam jet, an exhaust jet or an aether jet. It blows toward {@code FACING}, pushing the ship the other way, and passes
 * at most {@link #capacity} of its network's thrust. It is fed through any face but its mouth; its glow is a piece the part renderer draws.
 */
public final class NozzleBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public final Era era;

    public NozzleBlock(Era era) {
        super(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.METAL).noOcclusion());
        this.era = era;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** The thrust one jet of {@code era} passes at most: steam 2, turbine 3, aether 4. */
    public static double capacity(Era era) {
        return switch (era) {
            case STEAM -> 2.0;
            case TURBINE -> 3.0;
            case AETHER -> 4.0;
        };
    }

    /** The glow piece a jet of {@code era} draws while it blows. */
    public static Block glow(Era era) {
        return switch (era) {
            case STEAM -> SkydockBlocks.STEAM_JET_GLOW.get();
            case TURBINE -> SkydockBlocks.EXHAUST_JET_GLOW.get();
            case AETHER -> SkydockBlocks.AETHER_JET_GLOW.get();
        };
    }

    @Override protected MapCodec<? extends Block> codec() { return MapCodec.unit(this); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }

    /** Placed against a hull, a jet blows out of the face it was set on, away from the block clicked. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PartBlockEntity(pos, state); }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, turned(state.getValue(FACING), rotation)); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.setValue(FACING, mirrored(state.getValue(FACING), mirror)); }

    /** The way a jet blows after its hull turns by {@code rotation}; up and down stay. */
    public static Direction turned(Direction facing, Rotation rotation) { return rotation.rotate(facing); }
    /** The way a jet blows after its hull is mirrored; up and down stay. */
    public static Direction mirrored(Direction facing, Mirror mirror) { return mirror.mirror(facing); }
}
