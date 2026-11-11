package dev.skydock.pirate;

import dev.skydock.data.ShipPattern;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** One pirate's hunt for one ship: a spawn still being tried, a pirate in flight, or its wreck. Held in memory only. */
public final class PirateEncounter {
    public enum Phase { PENDING, LIVE, WRECK }

    final UUID id, target;
    final ResourceKey<Level> dimension;
    final int rank;
    /** The pattern the pirate is built from, already resolved for this pack (a steam twin without fuel oil). */
    final ShipPattern pattern;
    Phase phase = Phase.PENDING;
    final Pending pending = new Pending();
    /** The pirate ship, once spawned. */
    UUID pirate;
    PirateBrain.State state = PirateBrain.State.APPROACH;
    /** What the brain saw at its last once-a-second pass; null until its first. */
    PirateBrain.Facts facts;
    /** The altitude it started to flee from. */
    double fleeY;
    int launchBlocks, blocks, lostContactTicks, abandonedTicks, escapeTicks, fleeTicks;
    /** Ticks in a row its pirate has had no engine. */
    int powerlessTicks;
    /** Whether it has hooked a pod: it then runs for home. */
    boolean hooked;
    /** Who broke its cells, for the credit when it sinks. */
    final PirateCredit credit = new PirateCredit();
    /** The overworld game time it was wrecked. */
    long wreckedAt;
    /** Ticks its wreck has had no player near. */
    int aloneTicks;
    /** Whether its wreck has warned that it will break up, and whether it has let its stolen pods go. */
    boolean warned, released;
    /** The operator who called this pirate, told if the spawn fails; null for a pirate the roll sent. */
    UUID requestedBy;

    PirateEncounter(UUID id, UUID target, ResourceKey<Level> dimension, int rank, ShipPattern pattern) {
        this.id = id; this.target = target; this.dimension = dimension; this.rank = rank; this.pattern = pattern;
    }

    /** A spawn being tried: each of {@link PirateDirector#POSITIONS} positions for {@link PirateDirector#TRY_SECONDS} seconds, once a second. */
    static final class Pending {
        enum Step { SPAWNED, RETRY, MOVE, DROP }

        /** The position being tried, or null when the next try picks one. */
        Vec3 at;
        int position, attempts;
        private final Set<ChunkPos> tickets = new LinkedHashSet<>();

        /** Counts one try: SPAWNED when it worked; after the fifth failure at a position, MOVE to the next, or DROP after the last. */
        Step step(boolean spawned) {
            if (spawned) return Step.SPAWNED;
            if (++attempts < PirateDirector.TRY_SECONDS) return Step.RETRY;
            if (position >= PirateDirector.POSITIONS - 1) return Step.DROP;
            at = null; attempts = 0; position++;
            return Step.MOVE;
        }
        void ticket(ChunkPos chunk) { tickets.add(chunk); }
        Set<ChunkPos> tickets() { return Set.copyOf(tickets); }
        /** Every chunk ticketed so far, which the caller removes; the set is emptied. */
        Set<ChunkPos> release() { Set<ChunkPos> out = Set.copyOf(tickets); tickets.clear(); return out; }
    }
}
