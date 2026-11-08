package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Twin iron runners on brass struts, laid along one horizontal axis. Their undersides are at y = 0, the hull's lowest contact. */
public final class LandingSkidBlock extends Block {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** Runners, the thin struts and the mounting plate, as authored; the runners lie along Z. */
    private static final VoxelShape ALONG_Z = Shapes.or(
            box(2, 0, 0, 6, 3.5, 16), box(10, 0, 0, 14, 3.5, 16),
            box(3.25, 3.5, 3, 4.75, 14, 5), box(3.25, 3.5, 11, 4.75, 14, 13),
            box(11.25, 3.5, 3, 12.75, 14, 5), box(11.25, 3.5, 11, 12.75, 14, 13),
            box(1, 14, 1, 15, 16, 15));
    private static final VoxelShape ALONG_X = Shapes.or(
            box(0, 0, 2, 16, 3.5, 6), box(0, 0, 10, 16, 3.5, 14),
            box(3, 3.5, 3.25, 5, 14, 4.75), box(11, 3.5, 3.25, 13, 14, 4.75),
            box(3, 3.5, 11.25, 5, 14, 12.75), box(11, 3.5, 11.25, 13, 14, 12.75),
            box(1, 14, 1, 15, 16, 15));

    public LandingSkidBlock(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z)); }
    @Override protected MapCodec<LandingSkidBlock> codec() { return MapCodec.unit(this); }

    /** Quarter turns swap the runners' axis; half turns and none keep it. */
    public static Direction.Axis rotateAxis(Direction.Axis axis, Rotation rotation) {
        return switch (rotation) {
            case CLOCKWISE_90, COUNTERCLOCKWISE_90 -> axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
            default -> axis;
        };
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis()); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AXIS); }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(AXIS, rotateAxis(state.getValue(AXIS), rotation)); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.Z ? ALONG_Z : ALONG_X;
    }
}
