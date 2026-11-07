package dev.skydock.part;

import dev.skydock.block.FuelBurner;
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

/** The bunker's 3 x 3 fuel grid over the player's inventory, reporting the raw burn time it holds. */
public final class FuelBunkerMenu extends AbstractContainerMenu {
    private static final int SLOTS = FuelBunkerBlockEntity.SLOTS;
    public final Container bunker;
    private final ContainerData data;

    public FuelBunkerMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(SLOTS), new SimpleContainerData(2)); }
    public FuelBunkerMenu(int id, Inventory inventory, FuelBunkerBlockEntity bunker) {
        this(id, inventory, bunker, new ContainerData() {
            @Override public int get(int index) { return FuelSlots.split(bunker.burnTime(), index); }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 2; }
        });
    }
    private FuelBunkerMenu(int id, Inventory inventory, Container bunker, ContainerData data) {
        super(SkydockBlocks.FUEL_BUNKER_MENU.get(), id); this.bunker = bunker; this.data = data;
        checkContainerSize(bunker, SLOTS); checkContainerDataCount(data, 2);
        for (int row = 0; row < 3; row++) for (int column = 0; column < 3; column++) addSlot(new Slot(bunker, column + row * 3, 114 + column * 18, 32 + row * 18) {
            @Override public boolean mayPlace(ItemStack stack) { return FuelBurner.isFuel(stack); }
        });
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column + row * 9 + 9, 60 + column * 18, 105 + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 60 + column * 18, 163));
        addDataSlots(data); bunker.startOpen(inventory.player);
    }
    /** Raw furnace burn ticks the bunker holds. */
    public int burnTime() { return FuelSlots.join(data.get(0), data.get(1)); }
    @Override public boolean stillValid(Player player) { return bunker.stillValid(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) { return FuelSlots.quickMove(slots, index, SLOTS, this::moveItemStackTo); }
    @Override public void removed(Player player) { super.removed(player); bunker.stopOpen(player); }
}
