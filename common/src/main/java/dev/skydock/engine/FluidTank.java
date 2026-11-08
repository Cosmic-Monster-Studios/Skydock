package dev.skydock.engine;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * The {@link OilStore} of a turbine controller and an Oil Tank: one fuel oil and its amount in millibuckets. A flowing fluid counts as
 * its source. Saved as {@code Fluid: {Id, Amount}} when not empty; loading an unknown fluid gives an empty tank and an amount above
 * the capacity is clamped, so a save whose oil mod was removed loads empty rather than broken. The tank is read in place, so a
 * capability handed out for it stays bound to the live contents.
 */
public final class FluidTank implements OilStore {
    private final int capacity;
    private final Runnable changed;
    private Fluid fluid = Fluids.EMPTY;
    private int amount;

    public FluidTank(int capacity) { this(capacity, () -> {}); }

    /** A tank of {@code capacity} mB that runs {@code changed} whenever its contents change (not on a simulated fill or drain). */
    public FluidTank(int capacity, Runnable changed) {
        this.capacity = capacity;
        this.changed = changed;
    }

    @Override public int capacity() { return capacity; }
    @Override public int amount() { return amount; }
    @Override public Fluid fluid() { return fluid; }

    @Override public int fill(Fluid fluid, int mb, boolean simulate) {
        Fluid source = source(fluid);
        if (mb <= 0 || source == Fluids.EMPTY || FuelOils.energy(source) <= 0) return 0;
        if (amount > 0 && source != this.fluid) return 0;
        int taken = Math.min(mb, capacity - amount);
        if (taken <= 0 || simulate) return Math.max(0, taken);
        this.fluid = source;
        amount += taken;
        changed.run();
        return taken;
    }

    @Override public int drain(int mb, boolean simulate) {
        int drained = Math.min(Math.max(0, mb), amount);
        if (drained == 0 || simulate) return drained;
        amount -= drained;
        if (amount == 0) fluid = Fluids.EMPTY;
        changed.run();
        return drained;
    }

    /** The still form of a flowing fluid, which buckets and tanks hold. */
    static Fluid source(Fluid fluid) {
        return fluid instanceof FlowingFluid flowing && fluid != Fluids.EMPTY ? flowing.getSource() : fluid;
    }

    /** Writes {@code Fluid: {Id, Amount}} into {@code tag} when the tank holds anything. */
    public void save(CompoundTag tag) {
        if (amount <= 0 || fluid == Fluids.EMPTY) return;
        CompoundTag entry = new CompoundTag();
        entry.putString("Id", BuiltInRegistries.FLUID.getKey(fluid).toString());
        entry.putInt("Amount", amount);
        tag.put("Fluid", entry);
    }

    /** Replaces the contents with {@code tag}'s {@code Fluid}: empty when absent, unknown or not positive; clamped to the capacity. */
    public void read(CompoundTag tag) {
        fluid = Fluids.EMPTY;
        amount = 0;
        if (!tag.contains("Fluid", Tag.TAG_COMPOUND)) return;
        CompoundTag entry = tag.getCompound("Fluid");
        ResourceLocation id = ResourceLocation.tryParse(entry.getString("Id"));
        int stored = entry.getInt("Amount");
        if (id == null || stored <= 0 || !BuiltInRegistries.FLUID.containsKey(id)) return;
        Fluid loaded = source(BuiltInRegistries.FLUID.get(id));
        if (loaded == Fluids.EMPTY) return;
        fluid = loaded;
        amount = Math.min(stored, capacity);
    }

    /** A new tank of {@code capacity} holding {@code tag}'s {@code Fluid}. */
    public static FluidTank load(CompoundTag tag, int capacity) {
        FluidTank tank = new FluidTank(capacity);
        tank.read(tag);
        return tank;
    }
}
