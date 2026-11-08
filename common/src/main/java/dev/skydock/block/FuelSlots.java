package dev.skydock.block;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.function.Predicate;

/** What the engine, fuel bunker and crystal rack menus share: shift-clicking into slots that take one kind of item, and a burn time sent as two 16-bit data slots. */
public final class FuelSlots {
    private FuelSlots() {}

    /** A menu's {@code moveItemStackTo}, which is protected, so each menu hands its own in. */
    @FunctionalInterface public interface Mover { boolean move(ItemStack stack, int from, int to, boolean backwards); }

    /**
     * Shift-click for a menu whose first {@code fuelSlots} slots take furnace fuel and the rest are the player's inventory:
     * a fuel slot empties into the inventory, fuel from the inventory goes into the fuel slots, and anything else stays put.
     */
    public static ItemStack quickMove(List<Slot> slots, int index, int fuelSlots, Mover mover) {
        return quickMove(slots, index, fuelSlots, FuelBurner::isFuel, mover);
    }
    /** As {@link #quickMove(List, int, int, Mover)}, for slots that take what {@code accepts}. */
    public static ItemStack quickMove(List<Slot> slots, int index, int fuelSlots, Predicate<ItemStack> accepts, Mover mover) {
        Slot slot = slots.get(index); if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack source = slot.getItem(), copy = source.copy();
        if (index < fuelSlots) { if (!mover.move(source, fuelSlots, slots.size(), true)) return ItemStack.EMPTY; }
        else if (accepts.test(source)) { if (!mover.move(source, 0, fuelSlots, false)) return ItemStack.EMPTY; }
        else return ItemStack.EMPTY;
        if (source.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }
    /** The low ({@code half} 0) or high ({@code half} 1) 16 bits of a non-negative burn time, as a menu data slot carries it. */
    public static int split(int ticks, int half) { return half == 0 ? ticks & 0xffff : ticks >>> 16; }
    /** The burn time {@link #split} sent as two data slots. */
    public static int join(int low, int high) { return ((high & 0xffff) << 16) | (low & 0xffff); }
}
