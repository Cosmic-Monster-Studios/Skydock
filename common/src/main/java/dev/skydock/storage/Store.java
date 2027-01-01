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
    /** Whether {@code slot} says it takes any amount of {@code stack}, since it destroys what does not fit, as a void upgrade does. */
    default boolean voids(int slot, ItemStack stack) { return false; }
    /** How many items that stack to 64 {@code slot} holds; asked only of one that {@link #voids}. */
    default int limit(int slot) { return 0; }
}
