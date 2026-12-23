package dev.skydock.storage;

import net.minecraft.world.item.ItemStack;

/** One block's items, as a hopper touching one side of it would see them. */
public interface Store {
    int size();
    /** The stack held in {@code slot} itself, to look at and never to change. */
    ItemStack peek(int slot);
    /** How many of {@code slot}'s items would come out now; 0 when the block keeps them. */
    int offers(int slot);
    /** Takes up to {@code count} items out of {@code slot}, at most one normal stack a call, and returns what came out. */
    ItemStack take(int slot, int count);
    /** Puts {@code stack} into {@code slot} and returns what did not fit; {@code stack} itself is left as it was. */
    ItemStack put(int slot, ItemStack stack);
}
