package dev.skydock.ship;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.TextFilter;
import net.minecraft.util.StringUtil;

import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** What a ship, dock or nameplate may be called: plain text, no codes, cut to {@link #MAX_LENGTH}. */
public final class ShipNames {
    public static final int MAX_LENGTH = 32;
    public static final int RENAME_TICKS = 20;
    /** The bound for saved text, matching the pattern id bound of the dock protocol. */
    private static final int SAVED_LENGTH = 128;

    private ShipNames() {}

    /** Player input: codes and control characters dropped, trimmed, cut to {@link #MAX_LENGTH}. */
    public static String clean(String raw) { return cut(strip(raw).strip(), MAX_LENGTH).strip(); }

    /** Saved text on load: the same stripping, untrimmed, cut to 128. */
    public static String sanitize(String saved) { return cut(strip(saved), SAVED_LENGTH); }

    public static void write(CompoundTag tag, String key, String name) { if (!name.isEmpty()) tag.putString(key, name); }

    public static String read(CompoundTag tag, String key) { return sanitize(tag.getString(key)); }

    /** Runs the player's text through the chat filter and hands the cleaned result to the server thread. */
    public static void filter(ServerPlayer player, String raw, Consumer<String> onServerThread) {
        filter(player.getTextFilter(), player.server, raw, onServerThread);
    }

    static void filter(TextFilter filter, Executor serverThread, String raw, Consumer<String> onServerThread) {
        filter.processStreamMessage(clean(raw)).thenAcceptAsync(t -> onServerThread.accept(clean(t.filteredOrEmpty())), serverThread);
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
