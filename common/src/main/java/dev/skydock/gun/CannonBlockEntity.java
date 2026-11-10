package dev.skydock.gun;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** The cannon's one slot of Aether Charges: a hand or a hopper loads it, each shot spends one. */
public final class CannonBlockEntity extends BlockEntity implements Container {
    private NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    /** The game tick of the last shot; not saved, so a reloaded cannon is ready at once. */
    public long lastFired = Long.MIN_VALUE / 2;
    /** On the client, whether the server last said the cannon holds a charge; on the server, what it last told. Its barrel glows while loaded. */
    private boolean shownLoaded;

    public CannonBlockEntity(BlockPos pos, BlockState state) { this(SkydockBlocks.CANNON_ENTITY.get(), pos, state); }
    CannonBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** How many charges the cannon holds. */
    public int charges() { return items.get(0).getCount(); }
    /** Whether the cannon holds a charge: its own slot on the server, the last update the server sent on a client. */
    public boolean loaded() { return level != null && level.isClientSide ? shownLoaded : charges() > 0; }
    /** The cells of {@code cannons} whose cannon holds at least one charge, by {@code charges}. */
    public static Set<BlockPos> loaded(List<BlockPos> cannons, ToIntFunction<BlockPos> charges) { return loaded(cannons, charges, null); }
    /**
     * As {@link #loaded(List, ToIntFunction)}, but returns {@code previous} itself when the loaded cells are the same, so the
     * every-other-tick scan allocates nothing while no cannon is loaded or emptied.
     */
    public static Set<BlockPos> loaded(List<BlockPos> cannons, ToIntFunction<BlockPos> charges, Set<BlockPos> previous) {
        if (previous != null) {
            int matched = 0; boolean same = true;
            for (BlockPos cell : cannons) {
                boolean has = charges.applyAsInt(cell) > 0;
                if (has != previous.contains(cell)) { same = false; break; }
                if (has) matched++;
            }
            if (same && matched == previous.size()) return previous;
        }
        if (cannons.isEmpty()) return Set.of();
        Set<BlockPos> loaded = new HashSet<>();
        for (BlockPos cell : cannons) if (charges.applyAsInt(cell) > 0) loaded.add(cell);
        return Set.copyOf(loaded);
    }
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
        shownLoaded = tag.contains("Loaded") ? tag.getBoolean("Loaded") : charges() > 0;
    }
    /** A change between empty and loaded tells the clients watching a cannon in the world, so its barrel's glow follows. */
    @Override public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide && (charges() > 0) != shownLoaded) {
            shownLoaded = charges() > 0;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }
    /** Clients learn only whether the cannon is loaded from chunk data; the charge count comes from the device menu. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Loaded", charges() > 0);
        return tag;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
