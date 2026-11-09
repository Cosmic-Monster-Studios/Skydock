package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Block-state changes inside the shipyard, gathered as the level makes them and written into each launched hull once a tick, so a
 * change that follows a use (a lamp a lever stops powering goes out on a scheduled tick) reaches players on the next tick rather than
 * with the once-a-second refresh. Only the changed cells are read, at most {@link #CAP} per ship per tick; the rest, and any cell
 * turned to air, are left to that refresh.
 */
public final class HullWatch {
    /** The cells gathered per shipyard region per tick. */
    static final int CAP = 256;
    /** The server's watch, fed by the shipyard level. */
    public static final HullWatch SERVER = new HullWatch();
    private final Map<Integer, Set<BlockPos>> dirty = new HashMap<>();

    /** A block state changed at {@code yardPos} in the shipyard. */
    public void changed(BlockPos yardPos) {
        Set<BlockPos> cells = dirty.computeIfAbsent(ShipSavedData.regionOf(yardPos), k -> new LinkedHashSet<>());
        if (cells.size() < CAP) cells.add(yardPos.immutable());
    }
    int pending(int region) { Set<BlockPos> cells = dirty.get(region); return cells == null ? 0 : cells.size(); }
    /**
     * Writes the gathered cells into the hulls of the active, awake ships that own them and empties the watch. Each ship whose hull
     * changed moves its revision once, however many of its cells changed; those ships are returned.
     */
    public List<Ship> apply(Collection<Ship> ships, Function<BlockPos, BlockState> yardState) {
        if (dirty.isEmpty()) return List.of();
        List<Ship> moved = new ArrayList<>();
        for (Ship ship : ships) {
            if (ship.yard == null) continue;
            Set<BlockPos> cells = dirty.get(ShipSavedData.regionOf(ship.yard));
            if (cells == null || !ship.phase.equals("active") || ship.dormant || ship.yardLost) continue;
            boolean changed = false;
            for (BlockPos at : cells) {
                BlockPos local = at.subtract(ship.yard);
                BlockState held = ship.blocks.get(local);
                if (held == null) continue;
                BlockState now = yardState.apply(at);
                if (now == null || now == held || now.isAir()) continue;
                ship.blocks.put(local, now); changed = true;
            }
            if (changed) { ship.revision++; moved.add(ship); }
        }
        dirty.clear();
        return moved;
    }
}
