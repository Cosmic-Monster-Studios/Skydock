package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Lets a mod's own screen find the ship's blocks through its player's level, for the cells in use only. A hull's blocks live in the
 * shipyard while the crew stands in another level, and a mod's screen looks its block up in the level its player is in, on the server and
 * again on the client. While the server runs a use, a packet or a close in {@link #run}, and while the client holds the stand-ins the
 * server sent ({@link #show}), those cells answer there. Shipyard coordinates coincide with real ones, so the level, the cell and, on
 * the server, the thread must all match; every other lookup is the level's own.
 */
public final class RemoteCells {
    /** Counts only for lookups on {@code level}, in {@code cells}, on the thread that opened it. {@code near} is the mod's question whether the player still reaches a cell. */
    record Scope(Object player, Object level, Set<BlockPos> cells, Function<BlockPos, BlockEntity> entities, Function<BlockPos, BlockState> states, Predicate<BlockPos> near) {}
    private static final class Use {
        final Scope scope; final Thread thread = Thread.currentThread(); boolean found;
        Use(Scope scope) { this.scope = scope; }
    }
    private record StandIns(Object level, Map<BlockPos, BlockEntity> entities, Map<BlockPos, BlockState> states) {}

    /** The two flags every block lookup in the game reads first. The server's thread writes one and the client's the other: in single player both share this class. */
    private static boolean open, shown;
    private static Use current;
    private static StandIns standIns;
    private static boolean aboard;
    private RemoteCells() {}

    /** Runs {@code body} with the scope's cells findable, and says whether a lookup found one. A scope inside a scope counts for itself. */
    static boolean run(Scope scope, Runnable body) {
        Use outer = current, use = new Use(scope);
        current = use; open = true;
        try { body.run(); } finally { current = outer; open = outer != null; }
        return use.found;
    }
    /** Server: {@code player}'s use, packet or close is running in a scope now. */
    static boolean running(Object player) { return current != null && current.scope.player == player; }
    /** Whether no cell of any ship can be found by a lookup. */
    public static boolean idle() { return !open && !shown; }

    @Nullable private static Use using(BlockPos pos) {
        Use use = current;
        return use != null && use.thread == Thread.currentThread() && use.scope.cells.contains(pos) ? use : null;
    }
    /** The block entity aboard at {@code pos}, or null when {@code pos} is not a cell in use on {@code level}. */
    @Nullable public static BlockEntity entity(Object level, BlockPos pos) {
        StandIns shownNow = standIns;
        if (shownNow != null && shownNow.level == level) return shownNow.entities.get(pos);
        Use use = using(pos);
        if (use == null || use.scope.level != level) return null;
        use.found = true;
        return use.scope.entities.apply(pos);
    }
    /** The block aboard at {@code pos}, or null when {@code pos} is not a cell in use on {@code level}. */
    @Nullable public static BlockState state(Object level, BlockPos pos) {
        StandIns shownNow = standIns;
        if (shownNow != null && shownNow.level == level) return shownNow.states.get(pos);
        Use use = using(pos);
        return use == null || use.scope.level != level ? null : use.scope.states.apply(pos);
    }
    /**
     * Whether a cell in use on {@code level} lies in the chunk at {@code x}, {@code z}. Some mods ask whether the place is loaded before
     * they look their block up, and must hear yes: at the shipyard's coordinates the crew's own level mostly has nothing loaded.
     */
    public static boolean covers(Object level, int x, int z) {
        StandIns shownNow = standIns;
        if (shownNow != null && shownNow.level == level) return inChunk(shownNow.states.keySet(), x, z);
        Use use = current;
        return use != null && use.thread == Thread.currentThread() && use.scope.level == level && inChunk(use.scope.cells, x, z);
    }
    private static boolean inChunk(Set<BlockPos> cells, int x, int z) {
        for (BlockPos cell : cells) if (cell.getX() >> 4 == x && cell.getZ() >> 4 == z) return true;
        return false;
    }
    /** Whether {@code player} still reaches the block aboard at {@code pos}, or null when that is not a cell this player is using. */
    @Nullable public static Boolean reach(Object player, BlockPos pos) {
        Use use = using(pos);
        return use == null || use.scope.player != player ? null : (Boolean) use.scope.near.test(pos);
    }

    /** Client: a mod's block aboard is in use, and these stand in for its cells on {@code level}. No cells means its screen will find nothing. */
    public static void show(Object level, Map<BlockPos, BlockEntity> entities, Map<BlockPos, BlockState> states) {
        aboard = true; standIns = entities.isEmpty() ? null : new StandIns(level, Map.copyOf(entities), Map.copyOf(states)); shown = standIns != null;
    }
    /** Client: the use is over, or the world is. */
    public static void clear() { aboard = false; standIns = null; shown = false; }
    /** Client: the block in use is on a ship. */
    public static boolean aboard() { return aboard; }
}
