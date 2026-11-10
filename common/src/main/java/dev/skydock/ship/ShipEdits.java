package dev.skydock.ship;

import dev.skydock.cargo.PodLoading;
import dev.skydock.network.ShipNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * The one way to change the state of an existing hull cell aboard a launched ship. It never adds a cell to the hull and never touches
 * the blueprint, so a repair still restores the planned block.
 */
public final class ShipEdits {
    private ShipEdits() {}

    /** Whether the ship's hull may be edited now: it is aboard in the {@code active} phase and its shipyard blocks still exist. */
    public static boolean editable(Ship ship) { return "active".equals(ship.phase) && !ship.yardLost; }

    /** Sets one hull cell; true when the cell changed. */
    public static boolean setState(MinecraftServer server, Ship ship, BlockPos local, BlockState state) {
        return setStates(server, ship, Map.of(local, state)) > 0;
    }

    /**
     * As {@link #setState}, but leaves the hull refresh and the sync to players to the caller; a cannon strike batches them for the
     * next server tick. The cell and the revision change at once.
     */
    static boolean setStateLater(MinecraftServer server, Ship ship, BlockPos local, BlockState state) {
        return !changeStates(server, ship, Map.of(local, state), false).isEmpty();
    }

    /** Sets several hull cells in one revision bump and returns how many changed. Cells the hull does not already have are ignored. */
    public static int setStates(MinecraftServer server, Ship ship, Map<BlockPos, BlockState> changes) { return changeStates(server, ship, changes).size(); }

    /** As {@link #setStates}, but returns the cells that actually changed. */
    public static Set<BlockPos> changeStates(MinecraftServer server, Ship ship, Map<BlockPos, BlockState> changes) { return changeStates(server, ship, changes, true); }
    private static Set<BlockPos> changeStates(MinecraftServer server, Ship ship, Map<BlockPos, BlockState> changes, boolean refresh) {
        if (!editable(ship)) return Set.of();
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD); if (yard == null) return Set.of();
        ShipManager.wake(server, ship);
        Map<BlockPos, BlockState> done = new LinkedHashMap<>();
        for (var entry : accepted(ship.blocks, changes).entrySet()) {
            BlockPos at = ship.yard.offset(entry.getKey()); BlockState state = entry.getValue();
            if (!replaceable(yard.getBlockEntity(at) != null, yard.getBlockState(at), state)) continue;
            if (yard.setBlock(at, state, PodLoading.FLAGS)) done.put(entry.getKey(), state);
        }
        for (var entry : done.entrySet()) yard.updateNeighborsAt(ship.yard.offset(entry.getKey()), entry.getValue().getBlock());
        record(ship, done);
        if (done.isEmpty()) return Set.of();
        if (refresh) { ShipManager.refresh(server, ship); ShipNetwork.syncPlayers(server); }
        return done.keySet();
    }

    /** Whether a cell may change: replacing a block entity's block would drop its contents, so only the same block (another state) may. */
    static boolean replaceable(boolean hasBlockEntity, BlockState from, BlockState to) { return !hasBlockEntity || from.is(to.getBlock()); }

    /** The changes that name a cell the hull already has and differ from its state, in the order of {@code changes}. */
    static Map<BlockPos, BlockState> accepted(Map<BlockPos, BlockState> blocks, Map<BlockPos, BlockState> changes) {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        for (var entry : changes.entrySet()) {
            BlockState now = blocks.get(entry.getKey());
            if (now != null && !now.equals(entry.getValue())) out.put(entry.getKey(), entry.getValue());
        }
        return out;
    }

    /** Writes the accepted states into the live hull with a single revision bump; the blueprint is left alone. */
    static void record(Ship ship, Map<BlockPos, BlockState> accepted) {
        if (accepted.isEmpty()) return;
        for (var entry : accepted.entrySet()) ship.blocks.put(entry.getKey(), entry.getValue());
        ship.revision++;
    }
}
