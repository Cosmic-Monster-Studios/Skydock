package dev.skydock.chart;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The slotless menu behind the chart screen: which table it shows, aboard which ship, and which tiles the player already has. */
public final class ChartMenu extends AbstractContainerMenu {
    /** Written in place of a ship id for a table that is not aboard a launched ship. */
    public static final UUID WORLD = Util.NIL_UUID;

    /** The ship the table rides on, null for a table in the world. */
    public final UUID ship;
    /** The table's ship-local cell aboard a ship, else its world position. */
    public final BlockPos local;
    public final UUID chart;
    private final ServerPlayer player;
    /** Server only: the revision of each tile last sent to this player. */
    final Map<Long, Integer> sent = new HashMap<>();
    /** Server only: the chart instance {@link #sent} refers to; a replaced instance restarts its revisions. */
    ChartData sentFrom;
    /** Server only: the server tick of the last waypoint action taken through this menu. */
    long lastAction = Long.MIN_VALUE;
    private int lastPush;

    public ChartMenu(int id, Inventory inventory, FriendlyByteBuf data) { this(id, inventory, null, data.readUUID(), data.readBlockPos(), data.readUUID()); }
    public ChartMenu(int id, Inventory inventory, ServerPlayer player, UUID ship, BlockPos local, UUID chart) {
        super(SkydockBlocks.CHART_MENU.get(), id);
        this.player = player; this.lastPush = player == null ? 0 : player.server.getTickCount(); this.ship = WORLD.equals(ship) ? null : ship; this.local = local.immutable(); this.chart = chart;
    }

    public static void write(FriendlyByteBuf buffer, UUID ship, BlockPos local, UUID chart) {
        buffer.writeUUID(ship == null ? WORLD : ship); buffer.writeBlockPos(local); buffer.writeUUID(chart);
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) {
        if (ship != null) return true; // Reach and permission aboard a moving ship are enforced by ShipInteractions' remote-menu guard.
        return player.isAlive() && player.level().getBlockState(local).is(SkydockBlocks.CHART_TABLE.get()) && player.distanceToSqr(local.getCenter()) <= 64;
    }
    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (player != null && player.server.getTickCount() - lastPush >= ChartNetwork.PUSH_TICKS) { lastPush = player.server.getTickCount(); ChartNetwork.push(player, this); }
    }
}
