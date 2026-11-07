package dev.skydock.part;

import dev.architectury.registry.fuel.FuelRegistry;
import dev.skydock.block.EngineTier;
import dev.skydock.block.FuelBurner;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.function.ToIntFunction;

/** The bunker's nine fuel slots. It holds raw furnace burn time; engines turn that into thrust at their own efficiency. */
public final class FuelBunkerBlockEntity extends BlockEntity implements Container, MenuProvider {
    static final int SLOTS = 9;
    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    public FuelBunkerBlockEntity(BlockPos pos, BlockState state) { super(SkydockBlocks.FUEL_BUNKER_ENTITY.get(), pos, state); }

    /** Removes one fuel item and returns its raw burn ticks, 0 when the bunker holds none. */
    public int draw() {
        int ticks = take(items, FuelRegistry::get);
        if (ticks > 0) setChanged();
        return ticks;
    }
    /** Raw burn ticks of everything held. */
    public int burnTime() { return held(items, FuelRegistry::get); }
    /** Raw burn ticks of every item in {@code items}, capped at {@link Integer#MAX_VALUE}. */
    static int held(NonNullList<ItemStack> items, ToIntFunction<ItemStack> burnTime) {
        long total = 0;
        for (ItemStack stack : items) total += (long) burnTime.applyAsInt(stack) * stack.getCount();
        return (int) Math.min(Integer.MAX_VALUE, total);
    }
    static int take(NonNullList<ItemStack> items, ToIntFunction<ItemStack> burnTime) { return FuelBurner.takeOne(items, burnTime); }
    /**
     * Full-load ticks that {@code rawTicks} of bunker fuel give a ship whose engines share it evenly: each engine burns its share
     * at its own efficiency, so the whole counts at the engines' harmonic mean efficiency. 0 for no engines.
     */
    public static double fullLoadTicks(long rawTicks, List<EngineTier> engines) {
        if (engines.isEmpty()) return 0;
        double inverse = 0;
        for (EngineTier tier : engines) inverse += 1 / tier.fuelEfficiency;
        return rawTicks * engines.size() / inverse;
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int i) { return items.get(i); }
    @Override public ItemStack removeItem(int i, int n) { ItemStack stack = ContainerHelper.removeItem(items, i, n); setChanged(); return stack; }
    @Override public ItemStack removeItemNoUpdate(int i) { return ContainerHelper.takeItem(items, i); }
    @Override public void setItem(int i, ItemStack stack) { items.set(i, stack); stack.limitSize(getMaxStackSize(stack)); setChanged(); }
    /** Hoppers and other automation may insert only furnace fuel, as the slots accept. */
    @Override public boolean canPlaceItem(int i, ItemStack stack) { return FuelBurner.isFuel(stack); }
    @Override public boolean stillValid(Player p) { return Container.stillValidBlockEntity(this, p); }
    @Override public void clearContent() { items.clear(); setChanged(); }
    @Override public Component getDisplayName() { return Component.translatable("block.skydock.fuel_bunker"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new FuelBunkerMenu(id, inventory, this); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); ContainerHelper.saveAllItems(tag, items, registries);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); items = NonNullList.withSize(SLOTS, ItemStack.EMPTY); ContainerHelper.loadAllItems(tag, items, registries);
    }
}
