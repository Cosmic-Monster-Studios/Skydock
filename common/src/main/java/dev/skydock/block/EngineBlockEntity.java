package dev.skydock.block;

import dev.architectury.registry.fuel.FuelRegistry;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import dev.skydock.engine.Burner;
import dev.skydock.engine.FuelStores;
import dev.skydock.menu.EngineMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import java.util.function.IntSupplier;

public final class EngineBlockEntity extends BlockEntity implements Burner, Container, MenuProvider {
    private NonNullList<ItemStack> items = NonNullList.withSize(5, ItemStack.EMPTY);
    private FuelBurner fuel = new FuelBurner();
    public EngineBlockEntity(BlockPos pos, BlockState state) { super(SkydockBlocks.ENGINE_ENTITY.get(), pos, state); }
    /** For tests: an engine on another block entity type, so no registry is needed. */
    EngineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }
    /** Burns fuel in proportion to {@code load} (0..1); false when there is nothing to burn. */
    public boolean burn(double load) { return burn(load, () -> 0); }
    /** As {@link #burn(double)}, drawing raw ticks from {@code bunkers} when this engine's own slots hold no fuel. */
    public boolean burn(double load, IntSupplier bunkers) {
        boolean burned = fuel.burn(load, () -> scaledFuel(this::slotFuel, bunkers, tier().fuelEfficiency));
        if (burned) setChanged();
        return burned;
    }
    /** The ship's engine loop: as {@link #burn(double, IntSupplier)}, drawing on the ship's fuel bunkers. */
    @Override public boolean burn(double load, FuelStores stores) { return burn(load, stores.solid()); }
    @Override public EngineKind kind() { return EngineKind.of(tier()); }
    @Override public double thrust() { return tier().thrustMultiplier; }
    @Override public double maxSpeed() { return tier().maxSpeed; }
    @Override public double fuelEfficiency() { return tier().fuelEfficiency; }
    /** An old engine pushes the hull directly. */
    @Override public boolean direct() { return true; }
    public int burnTicks() { return fuel.remainingTicks(); }
    /** Full-load ticks of lit fuel, not counting the slots. */
    public double burnStore() { return fuel.remaining; }
    /**
     * Tops the lit fuel up to {@code fillTo} full-load ticks, as a harbour pump does, and returns the ticks added (0 when it already holds
     * that much). The slots are never touched, so pumped fuel cannot be taken back out as items.
     */
    public double topUp(double fillTo) {
        double added = Math.max(0, fillTo - fuel.remaining);
        if (added > 0) { fuel.remaining += added; setChanged(); }
        return added;
    }
    /** Sets the lit fuel, in furnace ticks, as for a ship spawned ready to fly. */
    public void presetBurn(double furnaceTicks) { fuel.remaining = Double.isFinite(furnaceTicks) && furnaceTicks > 0 ? furnaceTicks : 0; setChanged(); }
    /** Ticks of full-load burning left: the lit fuel plus every fuel item in the slots, at this engine's efficiency. */
    @Override public double fuelTicks() {
        double total = fuel.remaining;
        for (ItemStack stack : items) total += (double) itemTicks(FuelRegistry.get(stack), tier().fuelEfficiency) * stack.getCount();
        return total;
    }
    static int itemTicks(int burnTime, double efficiency) { return Math.max(0, (int) Math.round(burnTime * efficiency)); }
    /** Raw burn ticks of one slot item, its crafting remainder kept; 0 when the slots hold no fuel. */
    private int slotFuel() { return FuelBurner.takeOne(items, FuelRegistry::get); }
    /** Ticks of the next fuel item at {@code efficiency}: from {@code slots}, else from {@code bunkers}, which is asked only when the slots give 0. */
    static int scaledFuel(IntSupplier slots, IntSupplier bunkers, double efficiency) {
        int raw = slots.getAsInt();
        if (raw <= 0) raw = bunkers.getAsInt();
        return itemTicks(raw, efficiency);
    }
    public EngineTier tier() { return EngineTier.from(getBlockState()); }
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int i) { return items.get(i); }
    @Override public ItemStack removeItem(int i, int n) { ItemStack stack = ContainerHelper.removeItem(items, i, n); setChanged(); return stack; }
    @Override public ItemStack removeItemNoUpdate(int i) { return ContainerHelper.takeItem(items, i); }
    @Override public void setItem(int i, ItemStack stack) { items.set(i, stack); stack.limitSize(getMaxStackSize(stack)); setChanged(); }
    /** Hoppers and other automation may insert only furnace fuel, as the fuel slots accept. */
    @Override public boolean canPlaceItem(int i, ItemStack stack) { return FuelBurner.isFuel(stack); }
    @Override public boolean stillValid(Player p) { return Container.stillValidBlockEntity(this, p); }
    @Override public void clearContent() { items.clear(); setChanged(); }
    @Override public Component getDisplayName() { return Component.translatable(switch (tier()) {
        case BRASS -> "block.skydock.engine";
        case COMPOUND -> "block.skydock.engine_reinforced";
        case TURBINE -> "block.skydock.engine_turbine";
        case AETHER -> "block.skydock.engine_aether";
    }); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new EngineMenu(id, inventory, this); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); ContainerHelper.saveAllItems(tag, items, registries); fuel.save(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); items = NonNullList.withSize(5, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries); fuel = FuelBurner.load(tag);
    }
}
