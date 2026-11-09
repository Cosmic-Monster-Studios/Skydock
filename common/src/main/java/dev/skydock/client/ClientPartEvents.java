package dev.skydock.client;

import dev.skydock.network.PartNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** When each part event aboard a ship last reached this client, in client game ticks; forgotten with the ship. */
public final class ClientPartEvents {
    private record Key(BlockPos cell, int event) {}
    private static final Map<UUID, Map<Key, Long>> STARTED = ClientShipState.map();
    private ClientPartEvents() {}

    public static void receive(PartNetwork.PartEvent e) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        STARTED.computeIfAbsent(e.ship(), id -> new HashMap<>()).put(new Key(e.cell(), e.event()), level.getGameTime());
    }
    /** The client game time {@code event} last happened at {@code cell} aboard {@code ship}; {@link Long#MIN_VALUE} when it never has. */
    public static long started(UUID ship, BlockPos cell, int event) {
        Map<Key, Long> events = STARTED.get(ship);
        if (events == null) return Long.MIN_VALUE;
        return events.getOrDefault(new Key(cell, event), Long.MIN_VALUE);
    }
}
