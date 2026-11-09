package dev.skydock.client;

import dev.skydock.chart.ChartNetwork;
import dev.skydock.chart.ChartTiles;
import net.minecraft.nbt.CompoundTag;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The tiles of the last chart the server sent and the newest chart state. The server sends only tiles that changed,
 * so the tiles stay across screen opens until another chart's tiles arrive or the player leaves the world.
 */
public final class ClientCharts {
    private static UUID chart;
    /** Held tiles, oldest first; at most {@link ChartTiles#MAX_TILES}. */
    private static final LinkedHashMap<Long, byte[]> tiles = new LinkedHashMap<>();
    /** A per-tile count bumped each time the tile arrives, so a drawn copy knows when to refill. */
    private static final Map<Long, Integer> revisions = new HashMap<>();
    private static int containerId = -1;
    private static CompoundTag state;
    private static int version, nextRevision;
    private ClientCharts() {}

    /** Tiles of another chart replace every held tile; the oldest tile goes once more than {@link ChartTiles#MAX_TILES} are held. */
    public static void receiveTiles(ChartNetwork.Tiles packet) {
        if (!packet.chart().equals(chart)) { chart = packet.chart(); tiles.clear(); revisions.clear(); }
        for (ChartNetwork.Tile t : packet.tiles()) {
            long key = ChartTiles.key(t.x(), t.z());
            tiles.remove(key);
            tiles.put(key, t.colors());
            revisions.put(key, ++nextRevision);
        }
        while (tiles.size() > ChartTiles.MAX_TILES) { long oldest = tiles.keySet().iterator().next(); tiles.remove(oldest); revisions.remove(oldest); }
        version++;
    }

    /** Only the newest container's state is held. */
    public static void receiveState(ChartNetwork.State packet) { containerId = packet.containerId(); state = packet.state(); version++; }

    public static UUID chart() { return chart; }
    public static byte[] tile(UUID chart, long key) { return chart.equals(ClientCharts.chart) ? tiles.get(key) : null; }
    public static Set<Long> keys(UUID chart) { return chart.equals(ClientCharts.chart) ? Set.copyOf(tiles.keySet()) : Set.of(); }
    /** The tile's arrival count, 0 when it is not held. */
    public static int revision(UUID chart, long key) { return chart.equals(ClientCharts.chart) ? revisions.getOrDefault(key, 0) : 0; }
    /** The state the server last sent for {@code containerId}, or null when none. */
    public static CompoundTag state(int containerId) { return containerId == ClientCharts.containerId ? state : null; }
    /** Bumped on every receive. */
    public static int version() { return version; }

    /** Back to the state before any chart arrived, for leaving a world. */
    public static void clear() { chart = null; tiles.clear(); revisions.clear(); containerId = -1; state = null; version++; }
}
