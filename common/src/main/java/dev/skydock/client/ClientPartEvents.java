package dev.skydock.client;

import dev.skydock.network.PartNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** When each part event aboard a ship last reached this client, in client game ticks, and the detail it carried; forgotten with the ship. */
public final class ClientPartEvents {
    private record Key(BlockPos cell, int event) {}
    private static final Map<UUID, Map<Key, Long>> STARTED = ClientShipState.map();
    private static final Map<UUID, Map<Key, Integer>> DATA = ClientShipState.map();
    private ClientPartEvents() {}

    public static void receive(PartNetwork.PartEvent e) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        record(e, level.getGameTime());
    }
    /** Keeps {@code e} as the latest of its kind at its cell, reaching this client at game time {@code now}. */
    static void record(PartNetwork.PartEvent e, long now) {
        Key key = new Key(e.cell(), e.event());
        STARTED.computeIfAbsent(e.ship(), id -> new HashMap<>()).put(key, now);
        DATA.computeIfAbsent(e.ship(), id -> new HashMap<>()).put(key, e.data());
    }
    /** The detail the latest {@code event} at {@code cell} aboard {@code ship} carried; 0 when it never happened. */
    public static int data(UUID ship, BlockPos cell, int event) {
        Map<Key, Integer> events = DATA.get(ship);
        return events == null ? 0 : events.getOrDefault(new Key(cell, event), 0);
    }
    /** The client game time {@code event} last happened at {@code cell} aboard {@code ship}; {@link Long#MIN_VALUE} when it never has. */
    public static long started(UUID ship, BlockPos cell, int event) {
        Map<Key, Long> events = STARTED.get(ship);
        if (events == null) return Long.MIN_VALUE;
        return events.getOrDefault(new Key(cell, event), Long.MIN_VALUE);
    }
}
