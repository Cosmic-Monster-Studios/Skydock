package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.architectury.registry.menu.MenuRegistry;
import dev.skydock.block.Era;
import dev.skydock.assembly.AssemblyManager;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.ShipTransfer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.function.BiConsumer;

/**
 * An engine's controls: the block that checks its era's shapes and, once formed, stands for the whole engine. {@code FACING} is the
 * engine's south face, the working face turned toward the builder; {@code FORMED} is the design formed here (0 while unformed);
 * {@code LIT} lights it by era.
 */
public final class EngineControllerBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty FORMED = IntegerProperty.create("formed", 0, 2);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** The client's build-guide hook: an empty-hand use on a controller at {@code pos}, sneaking or not. Set by the client. */
    public static BiConsumer<BlockPos, Boolean> clientGhost = (pos, sneaking) -> {};
    private final Era era;

    public EngineControllerBlock(Era era) {
        super(SkydockBlocks.props().lightLevel(s -> s.getValue(LIT) ? light(era) : 0));
        this.era = era;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(FORMED, 0).setValue(LIT, false));
    }

    /** The light a lit controller gives: steam 12, turbine 10, aether 14. */
    public static int light(Era era) {
        return switch (era) {
            case STEAM -> 12;
            case TURBINE -> 10;
            case AETHER -> 14;
        };
    }

    public Era era() { return era; }

    /** The design a controller state has formed, or null for an unformed controller or any other block. */
    public static EngineDesign design(BlockState state) {
        return state.getBlock() instanceof EngineControllerBlock controller ? EngineDesign.forController(controller.era, state.getValue(FORMED)) : null;
    }

    /**
     * {@code state} as a pattern keeps it: an engine controller unlit, since whether it is lit follows the fuel its block entity holds,
     * which a pattern never carries; any other block as it is.
     */
    public static BlockState unlit(BlockState state) {
        return unlit(state, s -> s.getBlock() instanceof EngineControllerBlock);
    }

    static BlockState unlit(BlockState state, java.util.function.Predicate<BlockState> controller) {
        return controller.test(state) && state.hasProperty(LIT) ? state.setValue(LIT, false) : state;
    }

    /**
     * Whether the block standing in a cell is the one planned there: the same state, except that an engine controller's {@code LIT} is
     * not compared, as its fuel check may have changed it since it was placed, and that a rail counts whichever way it lies, as it turns
     * toward each rail that is placed beside it.
     */
    public static boolean sameCell(BlockState actual, BlockState planned) {
        return sameCell(actual, planned, s -> s.getBlock() instanceof EngineControllerBlock);
    }

    static boolean sameCell(BlockState actual, BlockState planned, java.util.function.Predicate<BlockState> controller) {
        if (actual.equals(planned) || planned.getBlock() instanceof BaseRailBlock && actual.is(planned.getBlock())) return true;
        return controller.test(planned) && actual.getBlock() == planned.getBlock() && unlit(actual, controller).equals(unlit(planned, controller));
    }

    @Override protected MapCodec<EngineControllerBlock> codec() { return MapCodec.unit(this); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, FORMED, LIT); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new EngineControllerBlockEntity(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != SkydockBlocks.ENGINE_CONTROLLER_ENTITY.get()) return null;
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof EngineControllerBlockEntity engine) engine.serverTick();
        };
    }

    /**
     * A removed controller drops its slots (a turbine's oil is lost) and, when formed, turns its engine back into parts, except while a hull
     * transfer or a cancelled assembly takes the whole engine away cell by cell, or inside a running assembly, which takes its cells
     * back itself.
     */
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock())) {
            if (level.getBlockEntity(pos) instanceof EngineControllerBlockEntity engine) Containers.dropContents(level, pos, engine);
            EngineDesign design = design(state);
            if (design != null && level instanceof ServerLevel server && !EngineControllerBlockEntity.changing && !ShipTransfer.changing
                    && !AssemblyManager.rollingBack && !AssemblyManager.protects(server, pos)) {
                EngineControllerBlockEntity.unformShape(server, pos, state.getValue(FACING), design, null, null);
            }
        }
        super.onRemove(state, level, pos, next, moved);
    }

    /**
     * An empty-hand use (both hands empty when sneaking, as vanilla only then calls this). On the client an unformed controller's use
     * toggles the build guide and a sneak-use cycles its size; a formed controller shows none. The server opens the engine screen
     * ({@link #opensMenu}) with the era's opening sound ({@link #openCue}).
     */
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        boolean formed = state.getValue(FORMED) > 0, sneaking = player.isSecondaryUseActive();
        if (player instanceof ServerPlayer server && opensMenu(formed, sneaking) && level.getBlockEntity(pos) instanceof EngineControllerBlockEntity engine) {
            EngineDesign design = design(state);
            Component title = design != null ? EngineControllerBlockEntity.name(design) : getName();
            MenuRegistry.openExtendedMenu(server, new SimpleMenuProvider((id, inventory, ignored) -> new EngineControlsMenu(id, inventory, engine), title),
                    buffer -> {
                        buffer.writeBlockPos(pos);
                        buffer.writeVarInt(era.ordinal());
                    });
            dev.skydock.block.SkydockSounds.byId(openCue(era)).ifPresent(engine::playSound);
        }
        return useResult(pos, formed, sneaking, level.isClientSide);
    }

    /** The sound id of the era's controls opening: the steam engine's furnace door, the turbine's valve wheel, the aether drive's breech lock. */
    static String openCue(Era era) {
        return switch (era) {
            case STEAM -> "engine.steam.furnace_door";
            case TURBINE -> "engine.turbine.valve_wheel";
            case AETHER -> "engine.aether.breech_lock";
        };
    }

    /** Whether a use opens the engine screen on the server: always on a formed controller; on an unformed one unless sneaking, which only cycles the guide. */
    static boolean opensMenu(boolean formed, boolean sneaking) {
        return formed || !sneaking;
    }

    /** The use's result and its client-side guide call, free of any level. */
    static InteractionResult useResult(BlockPos pos, boolean formed, boolean sneaking, boolean client) {
        if (client && !formed) clientGhost.accept(pos, sneaking);
        return InteractionResult.sidedSuccess(client);
    }

    /** A turbine's controls say they burn fuel oil, and when the pack has none. */
    @Override public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> tooltip,
                                          net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (era == Era.TURBINE) FuelOils.tooltip(tooltip);
    }

    /**
     * A bucket pours fuel oil into a turbine's tank or takes it out; aether crystals go into the breech's slots as far as they fit; the
     * Shipwright Hammer checks the shape now and says whether the engine formed or what it still lacks.
     */
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                        InteractionHand hand, BlockHitResult hit) {
        if (era == Era.TURBINE && stack.getItem() instanceof net.minecraft.world.item.BucketItem) {
            OilStore tank = level.getBlockEntity(pos) instanceof EngineControllerBlockEntity engine ? engine.oilStore() : null;
            return OilTankBlock.useBucket(tank, stack, level, pos, player, hand);
        }
        if (era == Era.AETHER && CrystalRackBlockEntity.isCrystal(stack)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof EngineControllerBlockEntity engine) {
                // Creative players keep their crystals, as they keep anything they place.
                ItemStack given = player.getAbilities().instabuild ? stack.copy() : stack;
                engine.insertCrystals(given);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!stack.is(SkydockBlocks.SHIPWRIGHT_HAMMER.get())) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof EngineControllerBlockEntity engine) engine.report(player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
