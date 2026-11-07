package dev.skydock.menu;

import dev.skydock.block.*;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class EngineMenu extends AbstractContainerMenu {
    public final Container engine;
    private final ContainerData data;

    public EngineMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainer(5), new SimpleContainerData(4)); }
    public EngineMenu(int id, Inventory inventory, EngineBlockEntity engine) {
        this(id, inventory, engine, data(engine, bunkersAboard(engine)));
    }
    /** The bunkers on the engine's ship, counted once at open; 0 off a shipyard hull. */
    private static int bunkersAboard(EngineBlockEntity engine) {
        if (!(engine.getLevel() instanceof ServerLevel level) || !level.dimension().equals(ShipManager.SHIPYARD)) return 0;
        Ship ship = ShipManager.byYard(level.getServer(), engine.getBlockPos());
        if (ship == null) return 0;
        int bunkers = 0;
        for (var cell : ship.bunkerPositions()) if (level.getBlockEntity(ship.yard.offset(cell)) instanceof dev.skydock.part.FuelBunkerBlockEntity) bunkers++;
        return bunkers;
    }
    private static ContainerData data(EngineBlockEntity engine, int bunkers) {
        return new ContainerData() {
            @Override public int get(int index) { return switch (index) { case 0, 1 -> FuelSlots.split(engine.burnTicks(), index); case 2 -> engine.tier().ordinal(); default -> bunkers; }; }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return 4; }
        };
    }
    private EngineMenu(int id, Inventory inventory, Container engine, ContainerData data) {
        super(SkydockBlocks.ENGINE_MENU.get(), id); this.engine = engine; this.data = data;
        checkContainerSize(engine, 5); checkContainerDataCount(data, 4);
        for (int slot = 0; slot < 5; slot++) addSlot(new Slot(engine, slot, 96 + slot * 18, 68) {
            @Override public boolean mayPlace(ItemStack stack) { return FuelBurner.isFuel(stack); }
        });
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column + row * 9 + 9, 60 + column * 18, 105 + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 60 + column * 18, 163));
        addDataSlots(data); engine.startOpen(inventory.player);
    }
    public int burnTicks() { return FuelSlots.join(data.get(0), data.get(1)); }
    public EngineTier tier() { return EngineTier.values()[Math.clamp(data.get(2), 0, EngineTier.values().length - 1)]; }
    /** How many fuel bunkers the engine's ship carries, as of opening the screen. */
    public int bunkers() { return data.get(3); }
    @Override public boolean stillValid(Player player) { return engine.stillValid(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) { return FuelSlots.quickMove(slots, index, 5, this::moveItemStackTo); }
    @Override public void removed(Player player) { super.removed(player); engine.stopOpen(player); }
}
