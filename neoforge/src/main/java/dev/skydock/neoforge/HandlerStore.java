package dev.skydock.neoforge;

import dev.skydock.storage.Store;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Another mod's item handler as a {@link Store}: the same handler that mod gives a hopper on that side. */
record HandlerStore(IItemHandler handler) implements Store {
    @Override public int size() { return handler.getSlots(); }
    @Override public ItemStack peek(int slot) { return handler.getStackInSlot(slot); }
    @Override public int offers(int slot) { return handler.extractItem(slot, 1, true).isEmpty() ? 0 : handler.getStackInSlot(slot).getCount(); }
    @Override public ItemStack take(int slot, int count) { return handler.extractItem(slot, Math.min(count, handler.getStackInSlot(slot).getMaxStackSize()), false); }
    @Override public ItemStack put(int slot, ItemStack stack) { return handler.insertItem(slot, stack, false); }
}
