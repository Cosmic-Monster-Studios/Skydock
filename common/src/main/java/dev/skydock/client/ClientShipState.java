package dev.skydock.client;

import java.util.*;

/** Per-ship client state keyed by ship id, forgotten when a ship leaves the manifest and when the player leaves the world. */
public final class ClientShipState {
    private static final List<Map<UUID, ?>> MAPS = new ArrayList<>();
    private ClientShipState() {}

    public static <V> Map<UUID, V> map() { Map<UUID, V> map = new HashMap<>(); MAPS.add(map); return map; }
    public static void retain(Set<UUID> ships) { for (Map<UUID, ?> map : MAPS) map.keySet().retainAll(ships); }
    public static void clear() { MAPS.forEach(Map::clear); }
}
