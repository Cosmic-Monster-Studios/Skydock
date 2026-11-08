package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * An aether crystal cluster growing out of the face of a budding aether block: {@code FACING} points away from the block it grows on,
 * {@code STAGE} is small (0), medium (1) or large (2). It glows faintly by stage, needs a sturdy face behind it, and has no item: only
 * a large cluster drops crystals, by its loot table.
 */
public final class AetherClusterBlock extends DirectionalBlock {
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, AetherGrowth.LARGE);
    /** Height and side inset of each stage's shape, in pixels, from the stage models. */
    private static final int[][] SIZES = {{5, 5}, {9, 4}, {14, 4}};
    private static final VoxelShape[][] SHAPES = shapes();

    public AetherClusterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(STAGE, 0));
    }

    /** The light a cluster gives at {@code stage}: 2, 4, 6. */
    public static int light(int stage) { return 2 + 2 * stage; }

    private static VoxelShape[][] shapes() {
        VoxelShape[][] out = new VoxelShape[SIZES.length][];
        for (int stage = 0; stage < SIZES.length; stage++) {
            double h = SIZES[stage][0], i = SIZES[stage][1], j = 16 - i;
            Map<Direction, VoxelShape> by = new EnumMap<>(Direction.class);
            by.put(Direction.UP, Block.box(i, 0, i, j, h, j));
            by.put(Direction.DOWN, Block.box(i, 16 - h, i, j, 16, j));
            by.put(Direction.NORTH, Block.box(i, i, 16 - h, j, j, 16));
            by.put(Direction.SOUTH, Block.box(i, i, 0, j, j, h));
            by.put(Direction.EAST, Block.box(0, i, i, h, j, j));
            by.put(Direction.WEST, Block.box(16 - h, i, i, 16, j, j));
            out[stage] = new VoxelShape[Direction.values().length];
            for (Direction d : Direction.values()) out[stage][d.ordinal()] = by.get(d);
        }
        return out;
    }

    @Override protected MapCodec<AetherClusterBlock> codec() { return simpleCodec(AetherClusterBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, STAGE); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(STAGE)][state.getValue(FACING).ordinal()];
    }

    /** A cluster stands only on a sturdy face of the block behind it. */
    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos behind = pos.relative(facing.getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, facing);
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
}
