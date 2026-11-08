package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.block.FuelBurner;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.BiConsumer;
import java.util.stream.IntStream;

/**
 * The block entity of all three engine controllers. It holds the era's fuel store (steam 5 fuel slots, aether 6 crystal slots, the
 * turbine none) and the energy drawn but not yet burned ({@code Burn}). Hoppers reach the slots through every face but the engine's
 * south face, here and through the formed engine's body cells.
 */
public final class EngineControllerBlockEntity extends BlockEntity implements WorldlyContainer {
    /**
     * Called for every cell whose block changes when an engine forms or unforms, which swaps blocks without block entities and so
     * without the loader noticing; the loader module sets it to refresh what pipes see there.
     */
    public static BiConsumer<ServerLevel, BlockPos> capabilitiesChanged = (level, pos) -> {};
    private static final int[] NONE = {};
    private NonNullList<ItemStack> items;
    private double burn;
    private boolean checkRequested;

    public EngineControllerBlockEntity(BlockPos pos, BlockState state) {
        super(SkydockBlocks.ENGINE_CONTROLLER_ENTITY.get(), pos, state);
        items = NonNullList.withSize(slots(era(state)), ItemStack.EMPTY);
    }

    /** The number of item slots a controller of {@code era} has. */
    static int slots(Era era) {
        return switch (era) {
            case STEAM -> 5;
            case TURBINE -> 0;
            case AETHER -> 6;
        };
    }

    private static Era era(BlockState state) {
        return state.getBlock() instanceof EngineControllerBlock controller ? controller.era() : Era.STEAM;
    }

    public Era era() { return era(getBlockState()); }

    /** Furnace ticks of energy drawn into the engine and not yet burned. */
    public double burn() { return burn; }

    /** Asks for a shape check on the next server tick; any number of requests in one tick make one check. */
    public void requestCheck() { checkRequested = true; }

    /** Whether a shape check is waiting, clearing the request. */
    boolean takeCheckRequest() {
        boolean requested = checkRequested;
        checkRequested = false;
        return requested;
    }

    /** One server tick: at most one shape check, however many parts changed nearby. */
    void serverTick() {
        takeCheckRequest();
    }

    @Override public void setLevel(Level level) {
        super.setLevel(level);
        if (!level.isClientSide) ControllerIndex.add(level, worldPosition);
    }

    @Override public void setRemoved() {
        if (level != null && !level.isClientSide) ControllerIndex.remove(level, worldPosition);
        super.setRemoved();
    }

    @Override public void clearRemoved() {
        super.clearRemoved();
        if (level != null && !level.isClientSide) ControllerIndex.add(level, worldPosition);
    }

    // Container: the era's slots.
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack stack = ContainerHelper.removeItem(items, slot, count);
        if (!stack.isEmpty()) setChanged();
        return stack;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        setChanged();
    }
    /** Steam slots take furnace fuel; the aether breech takes nothing until crystals exist. */
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return era() == Era.STEAM && FuelBurner.isFuel(stack); }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); setChanged(); }

    // WorldlyContainer: every face but the engine's south face.
    @Override public int[] getSlotsForFace(Direction side) {
        if (items.isEmpty() || side == getBlockState().getValue(EngineControllerBlock.FACING)) return NONE;
        return IntStream.range(0, items.size()).toArray();
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return canPlaceItem(slot, stack); }
    /** Automation takes out only what is not fuel, such as the empty bucket a lava bucket leaves. */
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return !canPlaceItem(slot, stack); }

    // NBT, §9.1: Items (when the era has slots) and Burn (when above zero).
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!items.isEmpty()) ContainerHelper.saveAllItems(tag, items, registries);
        if (burn > 0) tag.putDouble("Burn", burn);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(slots(era()), ItemStack.EMPTY);
        if (!items.isEmpty()) ContainerHelper.loadAllItems(tag, items, registries);
        burn = loadBurn(tag);
    }

    /** {@code Burn}, never negative and never NaN; absent is zero. */
    static double loadBurn(CompoundTag tag) {
        double value = tag.getDouble("Burn");
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    /** Clients see only what the sight glass and the screen show; inventories never travel. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (burn > 0) tag.putDouble("Burn", burn);
        return tag;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
