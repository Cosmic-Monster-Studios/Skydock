package dev.skydock.part;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * An iron funnel that fills its cell's height. {@link #UP} is true while another smokestack sits directly above; a segment without
 * one is the top and gets the flared cap, even under a roof.
 */
public final class SmokestackBlock extends Block {
    public static final BooleanProperty UP = BlockStateProperties.UP;
    private static final VoxelShape SEGMENT = box(3.4, 0, 3.4, 12.6, 16, 12.6);
    private static final VoxelShape TOP = Shapes.or(box(3.4, 0, 3.4, 12.6, 12, 12.6), box(1, 12, 1, 15, 16, 15));

    public SmokestackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(UP, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(UP); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return resolve(defaultBlockState(), context.getClickedPos(), context.getLevel()::getBlockState);
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return direction == Direction.UP ? state.setValue(UP, isStack(neighbour)) : state;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(UP) ? SEGMENT : TOP;
    }

    /**
     * Re-resolves {@link #UP} from the cell above as {@code at} reads it; any other state comes back unchanged. Public for the shipyard
     * refresh and the pattern builder. Reads no registry supplier, so it runs where Skydock's blocks are not registered.
     */
    public static BlockState resolve(BlockState state, BlockPos pos, Function<BlockPos, BlockState> at) {
        if (!(state.getBlock() instanceof SmokestackBlock)) return state;
        return state.setValue(UP, up(pos, at, SmokestackBlock::isStack));
    }

    /** True when the cell directly above {@code pos} holds a stack; a stack below or beside does not count. */
    static boolean up(BlockPos pos, Function<BlockPos, BlockState> at, Predicate<BlockState> stack) {
        return stack.test(at.apply(pos.above()));
    }

    private static boolean isStack(BlockState state) { return state.getBlock() instanceof SmokestackBlock; }
}
