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
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * Fuel oil on NeoForge: the fluid capability of the turbine controller, the formed turbine's body cells and the Oil Tank, each adapting
 * the common {@link OilStore}, and the recipe condition {@code skydock:fuel_oil_available}, true while the fluid tag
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
