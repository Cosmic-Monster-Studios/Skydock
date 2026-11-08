package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One formed engine: every cell but the controller becomes a state of this block, {@code cell} naming the slice of the engine model
 * it draws and {@code FACING} the controller's facing. A cell collides as its slice, outlines as the whole engine, drops the part of
 * its role, cannot be pushed, and lets hoppers reach the controller through every face but the engine's south face.
 */
public final class EngineBodyBlock extends Block implements WorldlyContainerHolder {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final Map<String, IntegerProperty> CELLS = new ConcurrentHashMap<>();
    /** The design being built: the vanilla constructor defines the block's states before this class's fields are set. */
    private static final ThreadLocal<EngineDesign> BUILDING = new ThreadLocal<>();
    private final EngineDesign design;
    private final IntegerProperty cell;
    private final Map<BlockState, VoxelShape> collisions = new ConcurrentHashMap<>(), outlines = new ConcurrentHashMap<>();

    public EngineBodyBlock(EngineDesign design, Properties properties) {
        super(building(design, properties));
        BUILDING.remove();
        this.design = design;
        this.cell = cellProperty(design);
        registerDefaultState(stateDefinition.any().setValue(cell, 0).setValue(FACING, Direction.SOUTH));
    }

    /** The body block of {@code design}. */
    public static EngineBodyBlock create(EngineDesign design, Properties properties) {
        return new EngineBodyBlock(design, properties);
    }

    private static Properties building(EngineDesign design, Properties properties) {
        BUILDING.set(design);
        return properties;
    }

    /** The {@code cell} property of a design's body block, 0 to cells − 1; the same instance every call. */
    public static IntegerProperty cellProperty(EngineDesign design) {
        return CELLS.computeIfAbsent(design.id(), id -> IntegerProperty.create("cell", 0, design.cells() - 1));
    }

    public EngineDesign design() { return design; }

    @Override protected MapCodec<? extends Block> codec() { return MapCodec.unit(this); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        EngineDesign building = BUILDING.get();
        if (building == null) throw new IllegalStateException("an engine body is built through its design");
        builder.add(cellProperty(building), FACING);
    }

    /** The shape cell a state of this block is. */
    public EngineShape.Cell cellOf(BlockState state) {
        return EngineShape.of(design).cells().get(state.getValue(cell));
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return collisions.computeIfAbsent(state, s -> {
            VoxelShape shape = Shapes.empty();
            for (AABB box : collision(cellOf(s), s.getValue(FACING))) shape = Shapes.or(shape, Shapes.create(box));
            return shape.optimize();
        });
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return outlines.computeIfAbsent(state, s -> Shapes.create(outline(EngineShape.of(design), cellOf(s), s.getValue(FACING))));
    }

    /** Players, explosions and a shattered hull all drop the part this cell was built from, never the body itself. */
    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(EnginePartBlock.of(design.era(), cellOf(state).role()).getBlock()));
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, turned(state.getValue(FACING), rotation));
    }

    /** Engines are built one way round, and nothing in Skydock mirrors a hull, so a mirror keeps the cell as it is. */
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state; }

    /** The formed controller's slots, for hoppers; the engine's south face refuses them, as the controller's own does. */
    @Override public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos controller = pos.subtract(cellOf(state).offset().rotate(EngineShape.rotation(facing)));
        BlockState controllerState = level.getBlockState(controller);
        if (EngineControllerBlock.design(controllerState) != design || controllerState.getValue(EngineControllerBlock.FACING) != facing) return null;
        return level.getBlockEntity(controller) instanceof EngineControllerBlockEntity engine ? engine : null;
    }

    /** A cell's facing after its hull turns by {@code rotation}, as a controller's turns. */
    static Direction turned(Direction facing, Rotation rotation) {
        return rotation.rotate(facing);
    }

    /** A box within a cell turned about the cell's vertical axis, the way {@link BlockPos#rotate} turns positions. */
    static AABB turn(AABB box, Rotation rotation) {
        return switch (rotation) {
            case NONE -> box;
            case CLOCKWISE_90 -> new AABB(1 - box.maxZ, box.minY, box.minX, 1 - box.minZ, box.maxY, box.maxX);
            case CLOCKWISE_180 -> new AABB(1 - box.maxX, box.minY, 1 - box.maxZ, 1 - box.minX, box.maxY, 1 - box.minZ);
            case COUNTERCLOCKWISE_90 -> new AABB(box.minZ, box.minY, 1 - box.maxX, box.maxZ, box.maxY, 1 - box.minX);
        };
    }

    /** A cell's collision boxes for a controller facing {@code facing}. */
    static List<AABB> collision(EngineShape.Cell cell, Direction facing) {
        Rotation rotation = EngineShape.rotation(facing);
        List<AABB> boxes = new ArrayList<>(cell.boxes().size());
        for (AABB box : cell.boxes()) boxes.add(turn(box, rotation));
        return boxes;
    }

    /** The whole engine's box relative to {@code cell}, for a controller facing {@code facing}: every cell outlines the same engine. */
    static AABB outline(EngineShape shape, EngineShape.Cell cell, Direction facing) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (EngineShape.Cell c : shape.cells()) {
            BlockPos p = shape.world(BlockPos.ZERO, facing, c);
            minX = Math.min(minX, p.getX()); minY = Math.min(minY, p.getY()); minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX()); maxY = Math.max(maxY, p.getY()); maxZ = Math.max(maxZ, p.getZ());
        }
        BlockPos at = shape.world(BlockPos.ZERO, facing, cell);
        return new AABB(minX - at.getX(), minY - at.getY(), minZ - at.getZ(), maxX + 1 - at.getX(), maxY + 1 - at.getY(), maxZ + 1 - at.getZ());
    }
}
