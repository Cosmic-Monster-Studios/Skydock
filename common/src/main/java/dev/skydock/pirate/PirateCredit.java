package dev.skydock.pirate;

import dev.skydock.cargo.Rewards;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who sank a pirate: every crew whose hits broke at least {@link #SHARE} of the cells it lost in the last {@link #WINDOW} ticks. Each
 * credited crew is paid in full; nothing is split.
 */
public final class PirateCredit {
    /** Ticks of history that count: two minutes. */
    public static final int WINDOW = 2_400;
    /** The share of recent losses a crew must have broken. */
    public static final double SHARE = .05;

    private record Lost(long tick, int cells) {}
    private record Hit(long tick, UUID player, int cells) {}
    private final Deque<Lost> lost = new ArrayDeque<>();
    private final Deque<Hit> hits = new ArrayDeque<>();

    /** The pirate lost {@code cells} cells at {@code tick}, to anything. */
    public void lost(long tick, int cells) { if (cells > 0) lost.add(new Lost(tick, cells)); }
    /** {@code player}'s shot or ram broke {@code cells} of the pirate's cells at {@code tick}. */
    public void hit(long tick, UUID player, int cells) { if (cells > 0 && player != null) hits.add(new Hit(tick, player, cells)); }

    /** The players whose hits in {@code [now - WINDOW, now]} add up to {@link #SHARE} of the losses then; none when nothing was lost. Older events are dropped. */
    public Set<UUID> credited(long now) {
        long from = now - WINDOW;
        lost.removeIf(l -> l.tick() < from);
        hits.removeIf(h -> h.tick() < from);
        int total = 0;
        for (Lost l : lost) if (l.tick() <= now) total += l.cells();
        if (total <= 0) return Set.of();
        Map<UUID, Integer> broke = new HashMap<>();
        for (Hit h : hits) if (h.tick() <= now) broke.merge(h.player(), h.cells(), Integer::sum);
        Set<UUID> out = new HashSet<>();
        for (Map.Entry<UUID, Integer> e : broke.entrySet()) if (e.getValue() >= total * SHARE - 1e-9) out.add(e.getKey());
        return Set.copyOf(out);
    }

    /** What a credited player is paid: the tier's reputation, and the first-sinking pattern only when they have not unlocked it yet. */
    public static Rewards.Grant grant(int reputation, ResourceLocation firstSinking, Set<ResourceLocation> unlocked) {
        ResourceLocation pattern = firstSinking != null && !unlocked.contains(firstSinking) ? firstSinking : null;
        return new Rewards.Grant(reputation, pattern, List.of(), null);
    }
}
