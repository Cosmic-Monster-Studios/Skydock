package dev.skydock.harbour;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The slotless menu behind the pump and gantry screens. It pins the service block, its level and which service it is, all fixed on the
 * server when the menu opens; the client's only request is button {@link #service}, refused unless the menu is still valid and the last
 * act was at least {@link HarbourServices#ACT_COOLDOWN} ticks ago.
 */
public final class HarbourServiceMenu extends AbstractContainerMenu {
    public final BlockPos block;
    /** {@link HarbourServices#PUMP} or {@link HarbourServices#GANTRY}. */
    public final int service;
    private final ResourceKey<Level> level;
    private long lastAct = -HarbourServices.ACT_COOLDOWN;

    public HarbourServiceMenu(int id, Inventory inventory, FriendlyByteBuf data) { this(id, inventory, data.readBlockPos(), data.readVarInt()); }
    public HarbourServiceMenu(int id, Inventory inventory, BlockPos block, int service) {
        super(SkydockBlocks.HARBOUR_MENU.get(), id);
        this.block = block.immutable();
        this.service = HarbourServices.bounded(service);
        this.level = inventory.player.level().dimension();
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    /** The block is still this service's, in the level the menu opened in, and within the vanilla menu distance. */
    @Override public boolean stillValid(Player player) { return HarbourServices.mayUse(player, level, block, service); }
    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != service || !(player instanceof ServerPlayer serverPlayer) || !stillValid(player)) return false;
        long now = serverPlayer.server.getTickCount();
        if (!HarbourServices.ready(now, lastAct)) return false;
        lastAct = now;
        HarbourServices.act(serverPlayer, block, service);
        HarbourNetwork.send(serverPlayer, containerId, HarbourServices.quote(serverPlayer, block, service));
        return true;
    }
}
