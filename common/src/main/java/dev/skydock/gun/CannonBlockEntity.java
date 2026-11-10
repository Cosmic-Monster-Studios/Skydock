package dev.skydock.gun;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The cannon's one slot of Aether Charges: a hand or a hopper loads it, each shot spends one. */
public final class CannonBlockEntity extends BlockEntity implements Container {
    private NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    /** The game tick of the last shot; not saved, so a reloaded cannon is ready at once. */
    public long lastFired = Long.MIN_VALUE / 2;

    public CannonBlockEntity(BlockPos pos, BlockState state) { this(SkydockBlocks.CANNON_ENTITY.get(), pos, state); }
    CannonBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** How many charges the cannon holds. */
    public int charges() { return items.get(0).getCount(); }
    /** Spends one charge; false when the cannon holds none. */
    public boolean takeCharge() {
        if (items.get(0).isEmpty()) return false;
        items.get(0).shrink(1); setChanged(); return true;
    }
    /** Moves as many charges from {@code held} as the slot takes, shrinking {@code held} unless {@code creative}; returns how many. */
    public int load(ItemStack held, boolean creative) {
        if (!canPlaceItem(0, held)) return 0;
        ItemStack inside = items.get(0);
        int moved = loadable(held.getCount(), inside.getCount(), Math.min(getMaxStackSize(), held.getMaxStackSize()));
        if (moved == 0) return 0;
        if (inside.isEmpty()) items.set(0, held.copyWithCount(moved)); else inside.grow(moved);
        if (!creative) held.shrink(moved);
        setChanged();
        return moved;
    }
    /** Charges that move from a hand holding {@code inHand} into a cannon holding {@code inCannon}, at most one stack of {@code maxStack}. */
    static int loadable(int inHand, int inCannon, int maxStack) { return Math.max(0, Math.min(inHand, maxStack - inCannon)); }

    @Override public int getContainerSize() { return 1; }
    @Override public boolean isEmpty() { return items.get(0).isEmpty(); }
    @Override public ItemStack getItem(int i) { return items.get(i); }
    @Override public ItemStack removeItem(int i, int n) { ItemStack stack = ContainerHelper.removeItem(items, i, n); setChanged(); return stack; }
    @Override public ItemStack removeItemNoUpdate(int i) { return ContainerHelper.takeItem(items, i); }
    @Override public void setItem(int i, ItemStack stack) { items.set(i, stack); stack.limitSize(getMaxStackSize(stack)); setChanged(); }
    /** Hoppers and other automation may insert only Aether Charges. */
    @Override public boolean canPlaceItem(int i, ItemStack stack) { return stack.is(SkydockBlocks.AETHER_CHARGE.get()); }
    @Override public boolean stillValid(Player p) { return Container.stillValidBlockEntity(this, p); }
    @Override public void clearContent() { items.clear(); setChanged(); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); ContainerHelper.saveAllItems(tag, items, registries);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); items = NonNullList.withSize(1, ItemStack.EMPTY); ContainerHelper.loadAllItems(tag, items, registries);
    }
    /** Clients learn the charge count from the device menu, never from chunk data. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return new CompoundTag(); }
}
