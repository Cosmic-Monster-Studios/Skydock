package dev.skydock.storage;

import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;

/** A block's container as a {@link Store}: one with sides shows, gives and takes only what {@code side} allows, any other every slot. */
public record ContainerStore(Container container, Direction side) implements Store {
    private int slot(int index) { return container instanceof WorldlyContainer sided ? sided.getSlotsForFace(side)[index] : index; }
    @Override public int size() { return container instanceof WorldlyContainer sided ? sided.getSlotsForFace(side).length : container.getContainerSize(); }
    @Override public ItemStack peek(int index) { return container.getItem(slot(index)); }
    @Override public int offers(int index) {
        ItemStack held = peek(index);
        return container instanceof WorldlyContainer sided && !sided.canTakeItemThroughFace(slot(index), held, side) ? 0 : held.getCount();
    }
    @Override public ItemStack take(int index, int count) {
        ItemStack taken = container.removeItem(slot(index), Math.min(count, peek(index).getMaxStackSize()));
        if (!taken.isEmpty()) container.setChanged();
        return taken;
    }
    @Override public ItemStack put(int index, ItemStack stack) {
        int slot = slot(index); ItemStack held = container.getItem(slot);
        if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, stack) || !container.canPlaceItem(slot, stack)
                || container instanceof WorldlyContainer sided && !sided.canPlaceItemThroughFace(slot, stack, side)) return stack;
        int moved = Math.min(stack.getCount(), container.getMaxStackSize(stack) - held.getCount());
        if (moved <= 0) return stack;
        if (held.isEmpty()) container.setItem(slot, stack.copyWithCount(moved)); else held.grow(moved);
        container.setChanged();
        return stack.copyWithCount(stack.getCount() - moved);
    }
}
