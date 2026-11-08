package dev.skydock.neoforge;

import com.mojang.serialization.MapCodec;
import dev.skydock.Skydock;
import dev.skydock.block.Era;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.engine.EngineBodyBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.FuelOils;
import dev.skydock.engine.OilStore;
import dev.skydock.engine.OilTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Fuel on NeoForge: the fluid capability of the turbine controller, the formed turbine's body cells and the Oil Tank, each adapting
 * the common {@link OilStore}; the item capability of the engine controllers, every formed engine's body cells and the Crystal Rack,
 * so item pipes feed them as hoppers do; and the recipe condition {@code skydock:fuel_oil_available}, true while the fluid tag
 * {@code #skydock:fuel_oil} has any member.
 */
public final class SkydockFluids {
    private static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS = DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, Skydock.ID);

    static {
        CONDITIONS.register("fuel_oil_available", () -> FuelOilAvailable.CODEC);
    }

    private SkydockFluids() {}

    public static void init(IEventBus bus) {
        CONDITIONS.register(bus);
        bus.addListener(SkydockFluids::capabilities);
        // Forming and unforming swap blocks without block entities, which the capability caches do not notice by themselves.
        EngineControllerBlockEntity.capabilitiesChanged = (level, pos) -> level.invalidateCapabilities(pos);
    }

    /**
     * Each provider answers null only for what never changes for that block: a controller of another era, or the engine's south face.
     * Everything that can change (the engine forming, its controller's chunk loading, an assembly or redock placing the controller
     * after its cells) is left to the handler, which looks its tank up on every call and reads an absent one as empty: a null here
     * would be cached by every pipe beside it until something invalidated that very cell.
     */
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SkydockBlocks.ENGINE_CONTROLLER_ENTITY.get(),
                (engine, side) -> engine.era() == Era.TURBINE && side != engine.facing() ? new OilHandler(() -> engine.oilStore(side)) : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SkydockBlocks.OIL_TANK_ENTITY.get(),
                (tank, side) -> new OilHandler(() -> tank.isRemoved() ? null : tank.oilStore()));
        // A formed turbine's body cells reach its controller's tank. Only the turbine bodies carry one; the other three never do.
        event.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, entity, side) -> side != state.getValue(EngineBodyBlock.FACING)
                        ? new OilHandler(() -> EngineBodyBlock.oilStore(level, pos, side)) : null,
                SkydockBlocks.TURBINE_ENGINE_MEDIUM.get(), SkydockBlocks.TURBINE_ENGINE_LARGE.get());

        // Items, on the same terms: the controller's slots through every face but the engine's south face (a turbine has none), the
        // formed engine's body cells reaching their controller's, and the rack's slots from any side.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SkydockBlocks.ENGINE_CONTROLLER_ENTITY.get(),
                (engine, side) -> engine.era() != Era.TURBINE && side != engine.facing()
                        ? new LiveItems(() -> engine.isRemoved() ? null : new SidedInvWrapper(engine, side)) : null);
        event.registerBlock(Capabilities.ItemHandler.BLOCK,
                (level, pos, state, entity, side) -> side != state.getValue(EngineBodyBlock.FACING) ? new LiveItems(() -> bodyItems(level, pos, side)) : null,
                SkydockBlocks.STEAM_ENGINE_SMALL.get(), SkydockBlocks.STEAM_ENGINE_MEDIUM.get(), SkydockBlocks.TURBINE_ENGINE_MEDIUM.get(),
                SkydockBlocks.TURBINE_ENGINE_LARGE.get(), SkydockBlocks.AETHER_ENGINE_LARGE.get());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SkydockBlocks.CRYSTAL_RACK_ENTITY.get(),
                (rack, side) -> new LiveItems(() -> rack.isRemoved() ? null : new InvWrapper(rack)));
    }

    /** The slots of the controller standing formed over the body cell at {@code pos}, as {@code side} reaches them, found afresh; null for none. */
    private static @Nullable IItemHandler bodyItems(Level level, BlockPos pos, @Nullable Direction side) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof EngineBodyBlock body)) return null;
        WorldlyContainer controller = body.getContainer(state, level, pos);
        return controller == null ? null : new SidedInvWrapper(controller, side);
    }

    /**
     * Slots found again on every call (null reads as no slots at all), so a pipe holding this handler follows the engine forming,
     * unforming and its controller's chunk loading without the capability being invalidated.
     */
    private record LiveItems(Supplier<@Nullable IItemHandler> items) implements IItemHandler {
        @Override public int getSlots() {
            IItemHandler h = items.get();
            return h == null ? 0 : h.getSlots();
        }

        @Override public ItemStack getStackInSlot(int slot) {
            IItemHandler h = items.get();
            return h == null || slot < 0 || slot >= h.getSlots() ? ItemStack.EMPTY : h.getStackInSlot(slot);
        }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            IItemHandler h = items.get();
            return h == null || slot < 0 || slot >= h.getSlots() ? stack : h.insertItem(slot, stack, simulate);
        }

        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            IItemHandler h = items.get();
            return h == null || slot < 0 || slot >= h.getSlots() ? ItemStack.EMPTY : h.extractItem(slot, amount, simulate);
        }

        @Override public int getSlotLimit(int slot) {
            IItemHandler h = items.get();
            return h == null || slot < 0 || slot >= h.getSlots() ? 0 : h.getSlotLimit(slot);
        }

        @Override public boolean isItemValid(int slot, ItemStack stack) {
            IItemHandler h = items.get();
            return h != null && slot >= 0 && slot < h.getSlots() && h.isItemValid(slot, stack);
        }
    }

    /**
     * One tank over an {@link OilStore} found again on every call (null reads as an empty tank that takes nothing). Data components on
     * a fluid stack are ignored: the store holds plain fluids.
     */
    private record OilHandler(Supplier<@Nullable OilStore> store) implements IFluidHandler {
        @Override public int getTanks() { return 1; }

        @Override public FluidStack getFluidInTank(int tank) {
            OilStore s = store.get();
            return s == null || s.amount() <= 0 ? FluidStack.EMPTY : new FluidStack(s.fluid(), s.amount());
        }

        @Override public int getTankCapacity(int tank) {
            OilStore s = store.get();
            return s == null ? 0 : s.capacity();
        }

        @Override public boolean isFluidValid(int tank, FluidStack stack) { return FuelOils.energy(stack.getFluid()) > 0; }

        @Override public int fill(FluidStack resource, FluidAction action) {
            OilStore s = store.get();
            if (s == null || resource.isEmpty()) return 0;
            return s.fill(resource.getFluid(), resource.getAmount(), action.simulate());
        }

        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            OilStore s = store.get();
            if (s == null || resource.isEmpty() || s.amount() <= 0 || !resource.getFluid().isSame(s.fluid())) return FluidStack.EMPTY;
            return drain(s, resource.getAmount(), action);
        }

        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            OilStore s = store.get();
            return s == null || s.amount() <= 0 ? FluidStack.EMPTY : drain(s, maxDrain, action);
        }

        private static FluidStack drain(OilStore s, int mb, FluidAction action) {
            Fluid fluid = s.fluid();
            int drained = s.drain(mb, action.simulate());
            return drained <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, drained);
        }
    }

    /** The recipe condition: some fluid is in {@code #skydock:fuel_oil} as the recipes load. */
    private enum FuelOilAvailable implements ICondition {
        INSTANCE;
        static final MapCodec<FuelOilAvailable> CODEC = MapCodec.unit(INSTANCE);

        @Override public boolean test(IContext context) { return !context.getTag(FuelOils.TAG).isEmpty(); }

        @Override public MapCodec<? extends ICondition> codec() { return CODEC; }
    }
}
