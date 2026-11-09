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
 * turned to air, are left to that refresh. A ship's revision moves here at most once every {@link #WINDOW} ticks, so a redstone clock
 * aboard rebuilds a hull's revision-keyed state at most five times a second; changes inside the window are kept and go out when it ends.
 */
public final class HullWatch {
    /** The cells gathered per shipyard region per tick. */
    static final int CAP = 256;
    /** The fewest ticks between two revisions this watch moves on one ship. */
    static final int WINDOW = 4;
    /** The server's watch, fed by the shipyard level. */
    public static final HullWatch SERVER = new HullWatch();
    private final Map<Integer, Set<BlockPos>> dirty = new HashMap<>();
    /** The tick each ship's revision last moved here, while that ship's window is open. */
    private final Map<java.util.UUID, Long> moved = new HashMap<>();

    /** A block state changed at {@code yardPos} in the shipyard. */
    public void changed(BlockPos yardPos) {
        Set<BlockPos> cells = dirty.computeIfAbsent(ShipSavedData.regionOf(yardPos), k -> new LinkedHashSet<>());
        if (cells.size() < CAP) cells.add(yardPos.immutable());
    }
    int pending(int region) { Set<BlockPos> cells = dirty.get(region); return cells == null ? 0 : cells.size(); }
    /**
     * Writes the gathered cells into the hulls of the active, awake ships that own them at tick {@code now}. Each ship whose hull
     * changed moves its revision once, however many of its cells changed; those ships are returned. A ship whose revision moved here
     * less than {@link #WINDOW} ticks ago keeps its cells for a later tick; every other cell is used or dropped, and the watch forgets it.
     */
    public List<Ship> apply(Collection<Ship> ships, Function<BlockPos, BlockState> yardState, long now) {
        moved.values().removeIf(at -> now - at >= WINDOW || now < at);
        if (dirty.isEmpty()) return List.of();
        List<Ship> changedShips = new ArrayList<>(); Set<Integer> waiting = new java.util.HashSet<>();
        for (Ship ship : ships) {
            if (ship.yard == null) continue;
            Set<BlockPos> cells = dirty.get(ShipSavedData.regionOf(ship.yard));
            if (cells == null || !ship.phase.equals("active") || ship.dormant || ship.yardLost) continue;
            if (moved.containsKey(ship.id)) { waiting.add(ShipSavedData.regionOf(ship.yard)); continue; }
            boolean changed = false;
            for (BlockPos at : cells) {
                BlockPos local = at.subtract(ship.yard);
                BlockState held = ship.blocks.get(local);
                if (held == null) continue;
                BlockState state = yardState.apply(at);
                if (state == null || state == held || state.isAir()) continue;
                ship.blocks.put(local, state); changed = true;
            }
            if (changed) { ship.revision++; changedShips.add(ship); moved.put(ship.id, now); }
        }
        dirty.keySet().retainAll(waiting);
        return changedShips;
    }
}
