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
    /** Some handlers fill their other slots too and destroy what overflows there, so this gives no more than they first say they take. */
    @Override public ItemStack put(int slot, ItemStack stack) {
        int fits = stack.getCount() - handler.insertItem(slot, stack, true).getCount();
        return fits <= 0 ? stack : stack.copyWithCount(stack.getCount() - fits + handler.insertItem(slot, stack.copyWithCount(fits), false).getCount());
    }
    /** No slot but a bottomless one holds a billion, so one that would take them all destroys what does not fit. */
    @Override public boolean voids(int slot, ItemStack stack) { return handler.getSlotLimit(slot) < 1 << 30 && handler.insertItem(slot, stack.copyWithCount(1 << 30), true).isEmpty(); }
    @Override public int limit(int slot) { return handler.getSlotLimit(slot); }
}
