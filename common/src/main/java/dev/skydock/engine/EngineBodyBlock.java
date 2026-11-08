package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.skydock.Skydock;
import dev.skydock.assembly.AssemblyManager;
import dev.skydock.ship.ShipTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One formed engine: every cell but the controller becomes a state of this block, {@code cell} naming the slice of the engine model
 * it draws and {@code FACING} the controller's facing. A cell collides, outlines and is aimed at as its own slice (a cell holding only
 * moving or glowing pieces as a whole cell), drops the part of its role, cannot be pushed, and lets hoppers (and pipes, a turbine's
 * tank) reach the controller through every face but the engine's south face.
 */
public final class EngineBodyBlock extends Block implements WorldlyContainerHolder {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final Map<String, IntegerProperty> CELLS = new ConcurrentHashMap<>();
    /** The design being built: the vanilla constructor defines the block's states before this class's fields are set. */
    private static final ThreadLocal<EngineDesign> BUILDING = new ThreadLocal<>();
    private final EngineDesign design;
    private final IntegerProperty cell;
    private final Map<BlockState, VoxelShape> collisions = new ConcurrentHashMap<>(), selections = new ConcurrentHashMap<>();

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
        return collisions.computeIfAbsent(state, s -> shape(collision(cellOf(s), s.getValue(FACING))));
    }

    /**
     * The outline and the aim are the cell itself, never the whole engine: the server refuses a use whose hit point lies more than a
     * block from the clicked cell's centre, so a shape reaching beyond the cell would drop clicks.
     */
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return selections.computeIfAbsent(state, s -> shape(selection(cellOf(s), s.getValue(FACING))));
    }

    private static VoxelShape shape(List<AABB> boxes) {
        VoxelShape shape = Shapes.empty();
        for (AABB box : boxes) shape = Shapes.or(shape, Shapes.create(box));
        return shape.optimize();
    }

    /** Players, explosions and a shattered hull all drop the part this cell was built from, never the body itself. */
    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(drop(design, state.getValue(cell))))));
    }

    /** The id of the part a broken {@code cell} of {@code design} drops: the part of the cell's role in the design's era. */
    static String drop(EngineDesign design, int cell) {
        return Skydock.id(EnginePartBlock.idOf(design.era(), EngineShape.of(design).cells().get(cell).role())).toString();
    }

    /** The registered body block of {@code design}. */
    static EngineBodyBlock of(EngineDesign design) {
        if (BuiltInRegistries.BLOCK.get(Skydock.id(design.id())) instanceof EngineBodyBlock body) return body;
        throw new IllegalStateException("skydock:" + design.id() + " is not an engine body");
    }

    /** The body state {@code design} puts in {@code cell} for a controller facing {@code facing}. */
    static BlockState state(EngineDesign design, int cell, Direction facing) {
        EngineBodyBlock body = of(design);
        return body.defaultBlockState().setValue(body.cell, cell).setValue(FACING, facing);
    }

    /** Whether {@code state} is still the body {@code design} put in {@code cell} for a controller facing {@code facing}. */
    static boolean holds(BlockState state, EngineDesign design, EngineShape.Cell cell, Direction facing) {
        return state.getBlock() instanceof EngineBodyBlock body && body.design.equals(design)
                && state.getValue(body.cell) == cell.index() && state.getValue(FACING) == facing;
    }

    /**
     * A cell taken out by anything but the engine's own swaps, a hull transfer or a cancelled assembly turns the rest of the engine back
     * into parts. Inside a running assembly it is left alone: the assembly finds the mismatch and takes every cell back as itself, so
     * it never finishes a formed controller over a mix of bodies and parts.
     */
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && level instanceof ServerLevel server && !EngineControllerBlockEntity.changing && !ShipTransfer.changing
                && !AssemblyManager.rollingBack && !AssemblyManager.protects(server, pos)) {
            EngineControllerBlockEntity.cellLost(server, pos, design, cellOf(state), state.getValue(FACING));
        }
        super.onRemove(state, level, pos, next, moved);
    }

    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, turned(state.getValue(FACING), rotation));
    }

    /** Engines are built one way round, and nothing in Skydock mirrors a hull, so a mirror keeps the cell as it is. */
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state; }

    /** The formed controller's slots, for hoppers; the engine's south face refuses them, as the controller's own does. */
    @Override public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        return controller(level, pos, state);
    }

    /** The block entity of the controller standing formed over the body cell {@code state} at {@code pos}, or null. */
    private @Nullable EngineControllerBlockEntity controller(BlockGetter level, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(FACING);
        BlockPos controller = pos.subtract(cellOf(state).offset().rotate(EngineShape.rotation(facing)));
        // Never load a chunk to find it.
        if (level instanceof net.minecraft.world.level.LevelReader reader && !reader.hasChunkAt(controller)) return null;
        BlockState controllerState = level.getBlockState(controller);
        if (EngineControllerBlock.design(controllerState) != design || controllerState.getValue(EngineControllerBlock.FACING) != facing) return null;
        return level.getBlockEntity(controller) instanceof EngineControllerBlockEntity engine && !engine.isRemoved() ? engine : null;
    }

    /**
     * The formed turbine's oil tank as a pipe on {@code side} of the body cell at {@code pos} reaches it, read afresh on every call:
     * null when the cell is no body cell of a formed turbine any more, or on the engine's south face.
     */
    public static @Nullable OilStore oilStore(BlockGetter level, BlockPos pos, @Nullable Direction side) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof EngineBodyBlock body) || body.design.era() != dev.skydock.block.Era.TURBINE) return null;
        EngineControllerBlockEntity engine = body.controller(level, pos, state);
        return engine == null ? null : engine.oilStore(side);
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

    /** A cell's outline and aim: its collision boxes, or the whole cell when it has none, so every cell can be aimed at and broken. */
    static List<AABB> selection(EngineShape.Cell cell, Direction facing) {
        List<AABB> boxes = collision(cell, facing);
        return boxes.isEmpty() ? List.of(new AABB(0, 0, 0, 1, 1, 1)) : boxes;
    }
}
