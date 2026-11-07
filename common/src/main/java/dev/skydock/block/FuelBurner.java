package dev.skydock.block;

import dev.architectury.registry.fuel.FuelRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

/** Fuel tank measured in full-load ticks; a tick at load L burns L of it. */
public final class FuelBurner {
    private static final double EPS = 1e-9;
    public double remaining;
    /** Burns {@code load} ticks of fuel, pulling a new item from {@code nextFuel} (scaled burn ticks, 0 when none) if short. */
    public boolean burn(double load, IntSupplier nextFuel) {
        if (load <= 0) return false;
        if (remaining < load - EPS) remaining += Math.max(0, nextFuel.getAsInt());
        if (remaining < load - EPS) return false;
        remaining -= load;
        // Repeated fractional subtraction leaves float dust; snap it so an empty tank reads empty.
        if (remaining < EPS) remaining = 0;
        return true;
    }
    /**
     * Removes one item from the first slot holding fuel, leaving its crafting remainder (a lava bucket's bucket) when the stack runs out.
     * Returns that item's raw burn ticks, 0 when no slot holds fuel; non-fuel is skipped, never consumed.
     */
    public static int takeOne(NonNullList<ItemStack> items, ToIntFunction<ItemStack> burnTime) {
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i); int time = burnTime.applyAsInt(stack);
            if (time > 0) {
                ItemStack remainder = stack.getItem().hasCraftingRemainingItem() ? new ItemStack(stack.getItem().getCraftingRemainingItem()) : ItemStack.EMPTY;
                stack.shrink(1); if (stack.isEmpty()) items.set(i, remainder);
                return time;
            }
        }
        return 0;
    }
    /** Whether {@code stack} is furnace fuel, the only thing engine and bunker slots take. */
    public static boolean isFuel(ItemStack stack) { return FuelRegistry.get(stack) > 0; }
    public int remainingTicks() { return (int) Math.round(remaining); }
    /** Reads {@code Fuel}, falling back to the integer {@code BurnTicks} written by 0.1 saves. */
    public static FuelBurner load(CompoundTag tag) {
        FuelBurner b = new FuelBurner();
        b.remaining = Math.max(0, tag.contains("Fuel") ? tag.getDouble("Fuel") : tag.getInt("BurnTicks"));
        return b;
    }
    public void save(CompoundTag tag) { tag.putDouble("Fuel", remaining); }
}
