package dev.skydock.cargo;

import dev.skydock.Skydock;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.UUID;

/**
 * The one path every reward takes: reputation, a pattern unlock, items and a crate. Reputation, the pattern and a queued crate are
 * saved on the player's profile whether or not they are online. Offline, a crate waits in {@link CargoProfile#pendingCrates} for the
 * next terminal visit, and items queue in {@link CargoProfile#pendingItems} (at most {@link #MAX_PENDING_ITEMS} stacks, the excess logged
 * with item ids and counts) for {@link #deliver} at the next login. Online, items and the crate go into the
 * inventory (dropping at the player when it is full). A reward is never applied twice: the profile is changed once, here.
 */
public final class Rewards {
    private Rewards() {}

    /** The most reward item stacks queued for one offline player; more are logged and lost. */
    public static final int MAX_PENDING_ITEMS = 64;

    /** What a reward gives. {@code pattern} and {@code crate} may be null. */
    public record Grant(int reputation, ResourceLocation pattern, List<ItemStack> items, CrateRank crate) {
        public Grant {
            if (reputation < 0) throw new IllegalArgumentException("reputation must not be negative: " + reputation);
            items = List.copyOf(items);
        }
    }

    /**
     * Changes the profile for a grant: reputation gained (saturating), the pattern unlocked (loaded or not), and when offline the crate
     * queued and the items queued (up to the cap). Online, items are ignored (the caller hands them over). Returns whether the saved profile changed.
     */
    static boolean apply(CargoProfile profile, Grant grant, boolean online) {
        boolean changed = false;
        if (grant.reputation() > 0) {
            int before = profile.reputation;
            profile.gain(grant.reputation());
            changed = profile.reputation != before;
        }
        if (grant.pattern() != null && profile.unlocked.add(grant.pattern())) changed = true;
        if (!online && grant.crate() != null) { profile.pendingCrates.add(grant.crate()); changed = true; }
        if (!online) for (ItemStack stack : grant.items()) {
            if (stack.isEmpty()) continue;
            if (profile.pendingItems.size() >= MAX_PENDING_ITEMS) { Skydock.LOGGER.warn("Lost reward item (queue full): {} x{}", BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount()); continue; }
            profile.pendingItems.add(stack.copy()); changed = true;
        }
        return changed;
    }

    /** Hands a player the items queued for them while away, through the same give path (full inventory drops at their feet), and clears the queue. */
    public static void deliver(ServerPlayer player) {
        CargoSavedData data = CargoSavedData.get(player.getServer());
        CargoProfile profile = data.peek(player.getUUID());
        if (profile.pendingItems.isEmpty()) return;
        List<ItemStack> items = List.copyOf(profile.pendingItems); profile.pendingItems.clear();
        data.setDirty();
        for (ItemStack stack : items) CargoService.give(player, stack);
        CargoService.syncInventory(player);
    }

    /** Grants to a player online or off, saving the profile, and when online handing over items and crate, telling {@code messageKey} (if any), announcing a promotion and syncing. */
    public static void grant(MinecraftServer server, UUID player, Grant grant, String messageKey, Object... args) {
        CargoSavedData data = CargoSavedData.get(server);
        CargoProfile profile = data.peek(player); int rankBefore = profile.peakRank();
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        boolean changed = apply(profile, grant, online != null);
        if (changed) { data.keep(player, profile); data.setDirty(); }
        if (online == null) return;
        boolean handed = !grant.items().isEmpty() || grant.crate() != null;
        if (!changed && !handed) return;
        for (ItemStack stack : grant.items()) CargoService.give(online, stack.copy());
        if (grant.crate() != null) CargoService.giveCrate(online, grant.crate());
        if (handed) CargoService.syncInventory(online);
        if (messageKey != null) ShipManager.tell(online, messageKey, args);
        CargoService.announceRankUp(online, profile, rankBefore);
        CargoService.sync(online);
    }
}
