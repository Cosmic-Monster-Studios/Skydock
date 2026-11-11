package dev.skydock.race;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** The slotless menu behind the gate screen; it pins which gate the player is using, and its button 0 resets a start gate's board. */
public final class GateMenu extends AbstractContainerMenu {
    public final BlockPos gate;
    public GateMenu(int id, Inventory inventory, FriendlyByteBuf data) { this(id, inventory, data.readBlockPos()); }
    public GateMenu(int id, Inventory inventory, BlockPos gate) { super(SkydockBlocks.GATE_MENU.get(), id); this.gate = gate.immutable(); }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) {
        return player.level().getBlockState(gate).getBlock() instanceof GateBlock && player.distanceToSqr(gate.getCenter()) <= 64;
    }
    @Override public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || !(player instanceof ServerPlayer serverPlayer)) return false;
        Races.resetFromMenu(serverPlayer, this);
        return true;
    }
}
