package dev.skydock.part;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.PartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.EnumMap;
import java.util.Map;

/**
 * A small domed lamp in a brass cup, hung on the face it was placed against and pointing away from it. A use steps its colour through
 * red, green and white. Its glow is drawn by a part renderer, never a block light, so blinking never changes the block state.
 */
public final class RunningLightBlock extends DirectionalBlock implements EntityBlock {
    public static final EnumProperty<LightColor> COLOR = EnumProperty.create("color", LightColor.class);
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Map.of(
            Direction.UP, box(5, 0, 5, 11, 7, 11), Direction.DOWN, box(5, 9, 5, 11, 16, 11),
            Direction.NORTH, box(5, 5, 9, 11, 11, 16), Direction.SOUTH, box(5, 5, 0, 11, 11, 7),
            Direction.EAST, box(0, 5, 5, 7, 11, 11), Direction.WEST, box(9, 5, 5, 16, 11, 11)));

    public RunningLightBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(COLOR, LightColor.RED));
    }
    /** The cup against the face a light pointing {@code facing} hangs on. */
    static VoxelShape shape(Direction facing) { return SHAPES.get(facing); }

    @Override protected MapCodec<RunningLightBlock> codec() { return MapCodec.unit(this); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, COLOR); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getClickedFace()); }
    /** Pattern assembly places {@code state.rotate(frame.rotation())}, so the facing turns with the frame. */
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return shape(state.getValue(FACING)); }
    /** Aboard, the use runs in the yard copy and the changed state is sent to every client at once. */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) level.setBlock(pos, state.setValue(COLOR, state.getValue(COLOR).next()), Block.UPDATE_ALL);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PartBlockEntity(pos, state); }
}
