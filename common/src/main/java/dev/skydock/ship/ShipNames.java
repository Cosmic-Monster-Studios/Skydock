package dev.skydock.ship;

import dev.skydock.Skydock;
import dev.skydock.block.DockBlockEntity;
import dev.skydock.menu.DockMenu;
import dev.skydock.network.DockNetwork;
import dev.skydock.network.ShipNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.TextFilter;
import net.minecraft.util.StringUtil;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** What a ship, dock or nameplate may be called: plain text, no codes, cut to {@link #MAX_LENGTH}. */
public final class ShipNames {
    public static final int MAX_LENGTH = 32;
    public static final int RENAME_TICKS = 20;
    /** The bound for saved text, matching the pattern id bound of the dock protocol. */
    private static final int SAVED_LENGTH = 128;

    /** The game time of each player's last accepted rename; entries that no longer hold anyone back are pruned on every request. */
    private static final Map<UUID, Long> LAST_RENAME = new HashMap<>();

    public enum Outcome { SET, CLEARED, REFUSED }

    private ShipNames() {}

    /** Player input: codes and control characters dropped, trimmed, cut to {@link #MAX_LENGTH}. */
    public static String clean(String raw) { return cut(strip(raw).strip(), MAX_LENGTH).strip(); }

    /** Saved text on load: the same stripping, untrimmed, cut to 128. */
    public static String sanitize(String saved) { return cut(strip(saved), SAVED_LENGTH); }

    public static void write(CompoundTag tag, String key, String name) { if (!name.isEmpty()) tag.putString(key, name); }

    public static String read(CompoundTag tag, String key) { return sanitize(tag.getString(key)); }

    /**
     * Runs the player's text through the chat filter and hands the cleaned result to the server thread. Empty text skips the
     * filter. A filter that fails hands on empty text, which {@link #outcome} reads as a refusal, so an unchecked name is never stored.
     */
    public static void filter(ServerPlayer player, String raw, Consumer<String> onServerThread) {
        filter(player.getTextFilter(), player.server, raw, onServerThread);
    }

    static void filter(TextFilter filter, Executor serverThread, String raw, Consumer<String> onServerThread) {
        String cleaned = clean(raw);
        CompletableFuture<String> checked = cleaned.isEmpty() ? CompletableFuture.completedFuture("")
                : filter.processStreamMessage(cleaned).thenApply(t -> clean(t.filteredOrEmpty())).exceptionally(failure -> {
                    Skydock.LOGGER.warn("The text filter failed on a ship name; the name is refused", failure);
                    return "";
                });
        checked.thenAcceptAsync(onServerThread, serverThread);
    }

    /** What a rename does: refused when the filter hid a name the player typed, cleared when nothing was typed, else set. */
    static Outcome outcome(String cleaned, String filtered) {
        if (filtered.isEmpty()) return cleaned.isEmpty() ? Outcome.CLEARED : Outcome.REFUSED;
        return Outcome.SET;
    }

    /** A rename from the dock screen: owner or team only, paced per player, filtered, then applied on the server thread. */
    public static void requestRename(ServerPlayer player, DockBlockEntity dock, String raw) {
        if (!dock.canManage(player)) { ShipManager.tell(player, "message.skydock.dock_not_owner"); return; }
        long now = player.server.overworld().getGameTime();
        LAST_RENAME.values().removeIf(last -> accepts(now, last));
        if (LAST_RENAME.containsKey(player.getUUID())) return;
        LAST_RENAME.put(player.getUUID(), now);
        String cleaned = clean(raw);
        filter(player, raw, filtered -> {
            if (dock.isRemoved()) return;
            switch (outcome(cleaned, filtered)) {
                case REFUSED -> ShipManager.tell(player, "message.skydock.name_refused");
                case SET -> { apply(player.server, dock, filtered); ShipManager.tell(player, "message.skydock.name_set", filtered); }
                case CLEARED -> { apply(player.server, dock, ""); ShipManager.tell(player, "message.skydock.name_cleared"); }
            }
            if (player.containerMenu instanceof DockMenu menu && menu.pos.equals(dock.getBlockPos())) DockNetwork.sendSnapshot(player, menu, dock);
        });
    }

    /** Names the dock and the ship launched from it, if one is out; a ship mid-transfer is not {@code summonable} and keeps its name. */
    public static void apply(MinecraftServer server, DockBlockEntity dock, String name) {
        dock.setShipName(name);
        if (dock.getLevel() == null) return;
        ShipSavedData data = ShipSavedData.get(server);
        Ship ship = data.ships.values().stream()
                .filter(s -> ShipManager.summonable(s, dock.getLevel().dimension(), dock.getBlockPos())).findFirst().orElse(null);
        if (ship == null) return;
        ship.name = dock.shipName(); ship.revision++;
        data.setDirty();
        ShipNetwork.syncPlayers(server);
    }

    static boolean accepts(long now, long last) { return now < last || now - last >= RENAME_TICKS; }

    private static String strip(String text) {
        String stripped = ChatFormatting.stripFormatting(text);
        return StringUtil.filterText(stripped == null ? "" : stripped);
    }

    private static String cut(String text, int max) {
        if (text.length() <= max) return text;
        int end = max;
        if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end);
    }
}
