package dev.skydock.part;

import dev.skydock.block.FaceConnections;
import dev.skydock.block.PartBlockEntity;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.tags.TagKey;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A slim brass pipe that joins other conduits and the engines and fuel stores beside it on all six faces. It is a decoration and carries
 * nothing: it never joins a duct or a nozzle. Its glow sleeve is a piece the part renderer draws while the drive runs.
 */
public final class BrassConduitBlock extends Block implements EntityBlock {
    /** Faces in link order: N, E, S, W, UP, DOWN. */
    private static final Direction[] FACES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};
    private static final BooleanProperty[] PROPERTIES = {BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH,
            BlockStateProperties.WEST, BlockStateProperties.UP, BlockStateProperties.DOWN};
    private static final VoxelShape CORE = box(5, 5, 5, 11, 11, 11);
    private static final VoxelShape[] ARMS = {box(6, 6, 0, 10, 10, 5), box(11, 6, 6, 16, 10, 10), box(6, 6, 11, 10, 10, 16),
            box(0, 6, 6, 5, 10, 10), box(6, 11, 6, 10, 16, 10), box(6, 0, 6, 10, 5, 10)};
    /** The outline for each of the 64 link masks, bit i set when face i links. */
    private static final VoxelShape[] SHAPES = new VoxelShape[64];
    static {
        for (int mask = 0; mask < 64; mask++) {
            VoxelShape shape = CORE;
            for (int i = 0; i < 6; i++) if ((mask & (1 << i)) != 0) shape = Shapes.or(shape, ARMS[i]);
            SHAPES[mask] = shape;
        }
    }

    public BrassConduitBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (BooleanProperty property : PROPERTIES) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(PROPERTIES); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PartBlockEntity(pos, state); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withLinks(defaultBlockState(), links(context.getClickedPos(), context.getLevel()::getBlockState, BrassConduitBlock::joins));
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        for (int i = 0; i < 6; i++) if (FACES[i] == direction) return state.setValue(PROPERTIES[i], joins(neighbour));
        return state;
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return withLinks(state, rotate(links(state), rotation)); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return withLinks(state, mirror(links(state), mirror)); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (int i = 0; i < 6; i++) if (state.getValue(PROPERTIES[i])) mask |= 1 << i;
        return SHAPES[mask];
    }

    /**
     * Re-links a conduit from its neighbours as {@code at} reads them; any other state comes back unchanged. Public for the shipyard
     * refresh and the pattern builder, which resolve connections outside normal placement updates. Reads no registry supplier, so it
     * runs where Skydock's blocks are not registered.
     */
    public static BlockState resolve(BlockState state, BlockPos pos, Function<BlockPos, BlockState> at) {
        if (!(state.getBlock() instanceof BrassConduitBlock)) return state;
        return withLinks(state, links(pos, at, BrassConduitBlock::joins));
    }

    /**
     * The block tags a conduit links to besides other conduits: engines, fuel bunkers, oil tanks, crystal racks, and the multiblock
     * engines' controllers and body cells. Never ducts or nozzles.
     */
    static final List<TagKey<Block>> JOINED_TAGS = List.of(SkydockBlocks.ENGINES, SkydockBlocks.FUEL_BUNKERS, SkydockBlocks.OIL_TANKS, SkydockBlocks.CRYSTAL_RACKS,
            SkydockBlocks.ENGINE_CONTROLLERS, SkydockBlocks.ENGINE_BODIES);

    /** What a conduit links to: another conduit, or a block in one of {@link #JOINED_TAGS}. */
    static boolean joins(BlockState neighbour) {
        if (neighbour.getBlock() instanceof BrassConduitBlock) return true;
        for (TagKey<Block> tag : JOINED_TAGS) if (neighbour.is(tag)) return true;
        return false;
    }

    /** Which faces of the cell at {@code pos} link, in order N, E, S, W, UP, DOWN. */
    static boolean[] links(BlockPos pos, Function<BlockPos, BlockState> at, Predicate<BlockState> joins) {
        boolean[] out = new boolean[6];
        for (int i = 0; i < 6; i++) out[i] = joins.test(at.apply(pos.relative(FACES[i])));
        return out;
    }

    /** Turns the four horizontal links; UP and DOWN stay. */
    static boolean[] rotate(boolean[] links, Rotation rotation) { return withVertical(FaceConnections.rotate(links, rotation), links); }
    /** Mirrors the four horizontal links; UP and DOWN stay. */
    static boolean[] mirror(boolean[] links, Mirror mirror) { return withVertical(FaceConnections.mirror(links, mirror), links); }

    private static boolean[] withVertical(boolean[] nesw, boolean[] links) {
        return new boolean[]{nesw[0], nesw[1], nesw[2], nesw[3], links[4], links[5]};
    }
    private static boolean[] links(BlockState state) {
        boolean[] out = new boolean[6];
        for (int i = 0; i < 6; i++) out[i] = state.getValue(PROPERTIES[i]);
        return out;
    }
    private static BlockState withLinks(BlockState state, boolean[] links) {
        for (int i = 0; i < 6; i++) state = state.setValue(PROPERTIES[i], links[i]);
        return state;
    }
}
