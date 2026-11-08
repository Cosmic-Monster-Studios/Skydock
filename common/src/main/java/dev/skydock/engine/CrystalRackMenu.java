package dev.skydock.engine;

import dev.skydock.block.FuelSlots;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The rack's two rows of nine crystal slots over the player's inventory, reporting the crystals it holds. */
public final class CrystalRackMenu extends AbstractContainerMenu {
    private static final int SLOTS = CrystalRackBlockEntity.SLOTS;
    public final Container rack;
    private final ContainerData data;

    public CrystalRackMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(SLOTS), new SimpleContainerData(1)); }
    public CrystalRackMenu(int id, Inventory inventory, CrystalRackBlockEntity rack) {
        this(id, inventory, rack, new ContainerData() {
            @Override public int get(int index) { return rack.crystals(); }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 1; }
        });
    }
    private CrystalRackMenu(int id, Inventory inventory, Container rack, ContainerData data) {
        super(SkydockBlocks.CRYSTAL_RACK_MENU.get(), id);
        this.rack = rack;
        this.data = data;
        checkContainerSize(rack, SLOTS);
        checkContainerDataCount(data, 1);
        for (int row = 0; row < 2; row++) for (int column = 0; column < 9; column++) addSlot(new Slot(rack, column + row * 9, 60 + column * 18, 50 + row * 18) {
            @Override public boolean mayPlace(ItemStack stack) { return CrystalRackBlockEntity.isCrystal(stack); }
        });
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column + row * 9 + 9, 60 + column * 18, 105 + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 60 + column * 18, 163));
        addDataSlots(data);
        rack.startOpen(inventory.player);
    }

    /** The crystals the rack holds (at most 18 stacks of 64, so one 16-bit data slot carries it). */
    public int crystals() { return data.get(0) & 0xffff; }
    @Override public boolean stillValid(Player player) { return rack.stillValid(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        return FuelSlots.quickMove(slots, index, SLOTS, CrystalRackBlockEntity::isCrystal, this::moveItemStackTo);
    }
    @Override public void removed(Player player) { super.removed(player); rack.stopOpen(player); }
}
