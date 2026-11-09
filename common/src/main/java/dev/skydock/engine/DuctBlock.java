package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.Era;
import dev.skydock.block.FaceConnections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Function;

/**
 * One era's duct: a steam pipe, an exhaust trunk or an aether conduit. It carries its engine's drive from an outlet to that era's jets,
 * and shows an arm on each face it joins ({@link DriveNetworks#joins}): its era's ducts, outlets and jets, never another era's.
 */
public final class DuctBlock extends Block {
    /** Faces in arm order: N, E, S, W, UP, DOWN. */
    private static final Direction[] FACES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};
    private static final BooleanProperty[] SIDES = new BooleanProperty[6];
    static { for (int i = 0; i < 6; i++) SIDES[i] = PipeBlock.PROPERTY_BY_DIRECTION.get(FACES[i]); }
    /** The outline of each of the 64 arm masks, bit i set when face i joins: a 6 px duct, and a 10 px one for the exhaust trunk. */
    private static final VoxelShape[] SLIM = shapes(3), WIDE = shapes(5);

    public final Era era;
    private final VoxelShape[] shapes;

    public DuctBlock(Era era) {
        super(BlockBehaviour.Properties.of().strength(2).sound(SoundType.METAL).noOcclusion());
        this.era = era;
        this.shapes = era == Era.TURBINE ? WIDE : SLIM;
        BlockState state = stateDefinition.any();
        for (BooleanProperty side : SIDES) state = state.setValue(side, false);
        registerDefaultState(state);
    }

    /** A core {@code 2 × half} px across with an arm of the same section out to each joined face. */
    private static VoxelShape[] shapes(int half) {
        double lo = 8 - half, hi = 8 + half;
        VoxelShape core = box(lo, lo, lo, hi, hi, hi);
        VoxelShape[] arms = {box(lo, lo, 0, hi, hi, lo), box(hi, lo, lo, 16, hi, hi), box(lo, lo, hi, hi, hi, 16),
                box(0, lo, lo, lo, hi, hi), box(lo, hi, lo, hi, 16, hi), box(lo, 0, lo, hi, lo, hi)};
        VoxelShape[] out = new VoxelShape[64];
        for (int mask = 0; mask < 64; mask++) {
            VoxelShape shape = core;
            for (int i = 0; i < 6; i++) if ((mask & (1 << i)) != 0) shape = Shapes.or(shape, arms[i]);
            out[mask] = shape.optimize();
        }
        return out;
    }

    @Override protected MapCodec<? extends Block> codec() { return MapCodec.unit(this); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(SIDES); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return resolve(defaultBlockState(), context.getClickedPos(), context.getLevel()::getBlockState);
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), DriveNetworks.joins(state, direction, neighbour, DriveNetworks.Kinds.TAGS));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (int i = 0; i < 6; i++) if (state.getValue(SIDES[i])) mask |= 1 << i;
        return shapes[mask];
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return withArms(state, turned(arms(state), rotation)); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return withArms(state, mirrored(arms(state), mirror)); }

    /**
     * Re-joins a duct to its neighbours as {@code at} reads them; any other state comes back unchanged. Public for the shipyard refresh
     * and the pattern builder, which resolve connections outside normal placement updates. Reads no registry supplier.
     */
    public static BlockState resolve(BlockState state, BlockPos pos, Function<BlockPos, BlockState> at) {
        if (!(state.getBlock() instanceof DuctBlock)) return state;
        for (int i = 0; i < 6; i++) state = state.setValue(SIDES[i], DriveNetworks.joins(state, FACES[i], at.apply(pos.relative(FACES[i])), DriveNetworks.Kinds.TAGS));
        return state;
    }

    /** Turns the four horizontal arms (N, E, S, W, UP, DOWN order); up and down stay. */
    public static boolean[] turned(boolean[] arms, Rotation rotation) { return withVertical(FaceConnections.rotate(arms, rotation), arms); }
    /** Mirrors the four horizontal arms; up and down stay. */
    public static boolean[] mirrored(boolean[] arms, Mirror mirror) { return withVertical(FaceConnections.mirror(arms, mirror), arms); }

    private static boolean[] withVertical(boolean[] nesw, boolean[] arms) {
        return new boolean[]{nesw[0], nesw[1], nesw[2], nesw[3], arms[4], arms[5]};
    }
    private static boolean[] arms(BlockState state) {
        boolean[] out = new boolean[6];
        for (int i = 0; i < 6; i++) out[i] = state.getValue(SIDES[i]);
        return out;
    }
    private static BlockState withArms(BlockState state, boolean[] arms) {
        for (int i = 0; i < 6; i++) state = state.setValue(SIDES[i], arms[i]);
        return state;
    }
}
