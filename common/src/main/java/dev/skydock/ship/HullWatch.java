package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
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
 * What a storage block shows without a change of state (its wood, or the item and count on its front) is watched here too, at most once
 * every {@link #LOOK_WINDOW} ticks per ship, and goes out only if it differs from what was last sent.
 */
public final class HullWatch {
    /** The cells gathered per shipyard region per tick. */
    static final int CAP = 256;
    /** The fewest ticks between two revisions this watch moves on one ship. */
    static final int WINDOW = 4;
    /** The server's watch, fed by the shipyard level. */
    public static final HullWatch SERVER = new HullWatch();
    /** The fewest ticks between two times one ship's looks are read. */
    static final int LOOK_WINDOW = 20;
    private final Map<Integer, Set<BlockPos>> dirty = new HashMap<>(), looks = new HashMap<>();
    /** The tick each ship's revision last moved here, while that ship's window is open. */
    private final Map<java.util.UUID, Long> moved = new HashMap<>();
    /** The tick each ship's looks were last read, while that ship's look window is open. */
    private final Map<java.util.UUID, Long> seen = new HashMap<>();

    /** A block state changed at {@code yardPos} in the shipyard. */
    public void changed(BlockPos yardPos) { gather(dirty, yardPos); }
    /** The storage block at {@code yardPos} was used, or asked to be drawn again: it may show something else in the same state. */
    public void look(BlockPos yardPos) { gather(looks, yardPos); }
    private static void gather(Map<Integer, Set<BlockPos>> into, BlockPos yardPos) {
        Set<BlockPos> cells = into.computeIfAbsent(ShipSavedData.regionOf(yardPos), k -> new LinkedHashSet<>());
        if (cells.size() < CAP) cells.add(yardPos.immutable());
    }
    int pending(int region) { return dirty.getOrDefault(region, Set.of()).size() + looks.getOrDefault(region, Set.of()).size(); }
    public List<Ship> apply(Collection<Ship> ships, Function<BlockPos, BlockState> yardState, long now) { return apply(ships, yardState, at -> null, now); }
    /**
     * Writes the gathered cells into the hulls of the active, awake ships that own them at tick {@code now}. Each ship whose hull
     * changed moves its revision once, however many of its cells changed; those ships are returned. A ship whose revision moved here
     * less than {@link #WINDOW} ticks ago keeps its cells for a later tick, and one whose looks were read less than {@link #LOOK_WINDOW}
     * ticks ago keeps those; every other cell is used or dropped, and the watch forgets it. {@code yardLook}: what a block shows, as its
     * block entity tells clients, or null.
     */
    public List<Ship> apply(Collection<Ship> ships, Function<BlockPos, BlockState> yardState, Function<BlockPos, CompoundTag> yardLook, long now) {
        moved.values().removeIf(at -> now - at >= WINDOW || now < at); seen.values().removeIf(at -> now - at >= LOOK_WINDOW || now < at);
        if (dirty.isEmpty() && looks.isEmpty()) return List.of();
        List<Ship> changedShips = new ArrayList<>(); Set<Integer> waiting = new java.util.HashSet<>(), unseen = new java.util.HashSet<>();
        for (Ship ship : ships) {
            if (ship.yard == null) continue;
            int region = ShipSavedData.regionOf(ship.yard);
            Set<BlockPos> cells = dirty.getOrDefault(region, Set.of()), asked = looks.getOrDefault(region, Set.of());
            if (cells.isEmpty() && asked.isEmpty() || !ship.phase.equals("active") || ship.dormant || ship.yardLost) continue;
            if (moved.containsKey(ship.id)) { waiting.add(region); unseen.add(region); continue; }
            boolean changed = false;
            if (seen.containsKey(ship.id)) unseen.add(region);
            else if (!asked.isEmpty()) {
                seen.put(ship.id, now);
                for (BlockPos at : asked) changed |= looksNew(ship, at.subtract(ship.yard), yardState.apply(at), yardLook.apply(at));
            }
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
        dirty.keySet().retainAll(waiting); looks.keySet().retainAll(unseen);
        return changedShips;
    }
    /** Notes what the hull's block at {@code local} shows, if it differs from what was last sent. A copy is kept: a block may go on writing the tag it handed out. */
    private static boolean looksNew(Ship ship, BlockPos local, BlockState state, CompoundTag look) {
        if (!ship.blocks.containsKey(local) || state == null || state.isAir() || look == null || look.equals(ship.looks.get(local))) return false;
        ship.looks.put(local, look.copy()); ship.touched.add(local); return true;
    }
}
