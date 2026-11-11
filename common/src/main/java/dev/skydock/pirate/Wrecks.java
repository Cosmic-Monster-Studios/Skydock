package dev.skydock.pirate;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Sunk pirate ships. Their containers open to the crews credited with the sinking first, then to anyone, until the wreck is gone. */
public final class Wrecks {
    private Wrecks() {}
    /** How long, in ticks, a wreck's containers can be opened at all: ten minutes. */
    public static final int WINDOW = 12_000;
    /** How long, in ticks, only the credited crews may open them: two minutes. */
    public static final int CREDITED_ONLY = 2_400;
    /** When a ship was wrecked (overworld game time) and the players credited with sinking it. */
    public record Wreck(long wreckedAt, Set<UUID> credited) {}
    private static final Map<UUID, Wreck> WRECKS = new HashMap<>();

    public static void record(UUID ship, long wreckedAt, Set<UUID> credited) { WRECKS.put(ship, new Wreck(wreckedAt, Set.copyOf(credited))); }
    public static void forget(UUID ship) { WRECKS.remove(ship); }
    public static void clear() { WRECKS.clear(); }

    /** Whether {@code player} may open {@code ship}'s containers at {@code now}; false for a ship with no wreck on record. */
    public static boolean mayLoot(UUID player, UUID ship, long now) {
        Wreck wreck = WRECKS.get(ship);
        return wreck != null && mayLoot(now - wreck.wreckedAt(), wreck.credited().contains(player));
    }
    /** Whether {@code ship} is a wreck still in its credited-only window at {@code now}, so others are told to wait rather than refused outright. */
    public static boolean creditedOnly(UUID ship, long now) {
        Wreck wreck = WRECKS.get(ship);
        if (wreck == null) return false;
        long age = now - wreck.wreckedAt();
        return age >= 0 && age < CREDITED_ONLY;
    }
    /** The loot rule on its own: {@code age} ticks after the wreck, by a credited player or not. Time that ran backwards opens nothing. */
    public static boolean mayLoot(long age, boolean credited) {
        if (age < 0 || age >= WINDOW) return false;
        return credited || age >= CREDITED_ONLY;
    }
}
