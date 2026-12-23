package dev.skydock.network;

import net.minecraft.core.BlockPos;
import java.util.*;

/** Decides whether a player gets a hull change as a delta or a whole hull, and what that delta holds. */
public final class HullDiff {
    public enum Send { NONE, DELTA, FULL }
    private HullDiff() {}

    /** Cells whose value differs between the two hulls; a cell missing from {@code after} maps to {@code removed}. */
    public static <S> Map<BlockPos, S> diff(Map<BlockPos, S> before, Map<BlockPos, S> after, S removed) {
        Map<BlockPos, S> changed = new LinkedHashMap<>();
        after.forEach((pos, state) -> { if (!Objects.equals(before.get(pos), state)) changed.put(pos, state); });
        before.forEach((pos, state) -> { if (!after.containsKey(pos) && !Objects.equals(state, removed)) changed.put(pos, removed); });
        return changed;
    }
    /** {@code changed}, and beside it the cells of {@code touched} that {@code states} still holds: they show something new in the same state. */
    public static <S> Map<BlockPos, S> with(Map<BlockPos, S> changed, Set<BlockPos> touched, Map<BlockPos, S> states) {
        if (touched.isEmpty()) return changed;
        Map<BlockPos, S> all = new LinkedHashMap<>(changed);
        for (BlockPos pos : touched) if (states.containsKey(pos)) all.put(pos, states.get(pos));
        return all;
    }
    /** A delta needs the player's copy at the previous revision and at most a quarter of the hull changed. */
    public static Send plan(Integer seenRevision, int previousRevision, int currentRevision, int changed, int hullSize) {
        if (seenRevision != null && seenRevision == currentRevision) return Send.NONE;
        if (seenRevision != null && seenRevision == previousRevision && changed * 4 <= hullSize) return Send.DELTA;
        return Send.FULL;
    }
    /** How many 256-cell parts carry {@code cells} cells: never none, so a revision that changed only the header still reaches clients. */
    public static int parts(int cells) { return Math.max(1, (cells + 255) / 256); }
    /**
     * A delta as the client starts it: the delta's header (name, pose, revision) over every cell and block entity of the copy it
     * had, before the delta's own cells are laid on top.
     */
    public static dev.skydock.ship.Ship onto(dev.skydock.ship.Ship header, dev.skydock.ship.Ship base) {
        header.blocks.putAll(base.blocks); header.blockEntities.putAll(base.blockEntities);
        return header;
    }
}
