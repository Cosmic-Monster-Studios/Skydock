package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.Era;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.engine.EngineShape.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One era's building block for one role of its engines: a full cube a controller turns into a body cell when the shape is complete.
 * Placing or breaking one asks every loaded controller within {@link #REACH} blocks to check its shape on its next tick.
 */
public final class EnginePartBlock extends Block {
    /** How far from a controller a part change still asks it to check: the largest engine is 11 blocks across. */
    public static final int REACH = 12;
    private final Era era;
    private final Role role;

    public EnginePartBlock(Era era, Role role, Properties properties) {
        super(properties);
        if (role == Role.CONTROLLER) throw new IllegalArgumentException("a controller is its own block");
        this.era = era;
        this.role = role;
    }

    @Override protected MapCodec<? extends Block> codec() { return MapCodec.unit(this); }

    public Era era() { return era; }
    public Role role() { return role; }

    /** The id of the block that fills {@code role} in an engine of {@code era}; CONTROLLER is the era's controller. */
    public static String idOf(Era era, Role role) {
        return switch (era) {
            case STEAM -> switch (role) {
                case CASING -> "boiler_plating";
                case WORKING -> "steam_cylinder";
                case OUTLET -> "steam_outlet";
                case CONTROLLER -> "steam_engine_controls";
            };
            case TURBINE -> switch (role) {
                case CASING -> "turbine_casing";
                case WORKING -> "turbine_rotor_housing";
                case OUTLET -> "exhaust_outlet";
                case CONTROLLER -> "turbine_engine_controls";
            };
            case AETHER -> switch (role) {
                case CASING -> "aether_frame";
                case WORKING -> "aether_resonator";
                case OUTLET -> "aether_outlet";
                case CONTROLLER -> "aether_engine_breech";
            };
        };
    }

    /** The part block for that era and role; CONTROLLER gives the era's controller, unformed. */
    public static BlockState of(Era era, Role role) {
        Block block = switch (era) {
            case STEAM -> switch (role) {
                case CASING -> SkydockBlocks.BOILER_PLATING.get();
                case WORKING -> SkydockBlocks.STEAM_CYLINDER.get();
                case OUTLET -> SkydockBlocks.STEAM_OUTLET.get();
                case CONTROLLER -> SkydockBlocks.STEAM_ENGINE_CONTROLS.get();
            };
            case TURBINE -> switch (role) {
                case CASING -> SkydockBlocks.TURBINE_CASING.get();
                case WORKING -> SkydockBlocks.TURBINE_ROTOR_HOUSING.get();
                case OUTLET -> SkydockBlocks.EXHAUST_OUTLET.get();
                case CONTROLLER -> SkydockBlocks.TURBINE_ENGINE_CONTROLS.get();
            };
            case AETHER -> switch (role) {
                case CASING -> SkydockBlocks.AETHER_FRAME.get();
                case WORKING -> SkydockBlocks.AETHER_RESONATOR.get();
                case OUTLET -> SkydockBlocks.AETHER_OUTLET.get();
                case CONTROLLER -> SkydockBlocks.AETHER_ENGINE_BREECH.get();
            };
        };
        BlockState state = block.defaultBlockState();
        return state.hasProperty(EngineControllerBlock.FORMED) ? state.setValue(EngineControllerBlock.FORMED, 0) : state;
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this)) askNearbyControllers(level, pos);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this)) askNearbyControllers(level, pos);
        super.onRemove(state, level, pos, next, moved);
    }

    /** Every loaded controller near {@code pos} checks its shape on its next tick (server only). */
    static void askNearbyControllers(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        ControllerIndex.near(level, pos, REACH, controller -> {
            if (level.getBlockEntity(controller) instanceof EngineControllerBlockEntity engine) engine.requestCheck();
        });
    }
}
