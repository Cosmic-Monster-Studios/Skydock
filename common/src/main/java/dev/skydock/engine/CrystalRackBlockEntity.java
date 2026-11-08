package dev.skydock.engine;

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

/** A Crystal Rack's 18 slots, aether crystals only, which aether drives aboard draw one crystal at a time once their breeches run dry. */
public final class CrystalRackBlockEntity extends BlockEntity implements Container, MenuProvider {
    public static final int SLOTS = 18;
    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);

    public CrystalRackBlockEntity(BlockPos pos, BlockState state) { super(SkydockBlocks.CRYSTAL_RACK_ENTITY.get(), pos, state); }

    /** Whether {@code stack} is an aether crystal, the only thing racks and the aether breech hold. */
    public static boolean isCrystal(ItemStack stack) { return stack.is(SkydockBlocks.AETHER_CRYSTAL.get()); }

    /** Removes one crystal and returns its energy ({@link FuelStores#CRYSTAL_TICKS} furnace ticks), or 0 when the rack holds none. */
    public int take() {
        int ticks = takeOne(items);
        if (ticks > 0) setChanged();
        return ticks;
    }

    /** One crystal out of the first slot holding any: its energy, or 0 when there is none. Anything else is left alone. */
    static int takeOne(NonNullList<ItemStack> items) {
        for (ItemStack stack : items) {
            if (!isCrystal(stack)) continue;
            stack.shrink(1);
            return FuelStores.CRYSTAL_TICKS;
        }
        return 0;
    }

    /** The crystals held. */
    public int crystals() { return count(items); }

    static int count(NonNullList<ItemStack> items) {
        int n = 0;
        for (ItemStack stack : items) if (isCrystal(stack)) n += stack.getCount();
        return n;
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack stack = ContainerHelper.removeItem(items, slot, count);
        if (!stack.isEmpty()) setChanged();
        return stack;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); stack.limitSize(getMaxStackSize(stack)); setChanged(); }
    /** Hoppers and other automation may insert only aether crystals, as the slots accept. */
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return isCrystal(stack); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); setChanged(); }
    @Override public Component getDisplayName() { return Component.translatable("block.skydock.crystal_rack"); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new CrystalRackMenu(id, inventory, this); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
    }
}
