package dev.skydock.chart;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import java.util.UUID;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.*;

/** One chart's file: up to sixteen explored tiles, least recently charted first. */
public final class ChartData extends SavedData {
    public static final String PREFIX = "skydock_chart_";

    private final LinkedHashMap<Long, byte[]> tiles = new LinkedHashMap<>();
    private final Map<Long, Integer> revisions = new HashMap<>();

    public ChartData() {}

    public static ChartData get(MinecraftServer server, UUID chart) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ChartData::new, ChartData::load, null), PREFIX + chart);
    }
    /** Empties a dropped chart without reading its file: a new empty instance replaces the cached one and is queued for saving. */
    public static void forget(MinecraftServer server, UUID chart) {
        ChartData empty = new ChartData(); empty.setDirty();
        server.overworld().getDataStorage().set(PREFIX + chart, empty);
    }

    /**
     * Charts one pixel. The tile becomes the most recently charted; only a changed byte bumps the revision and dirties the file.
     * Unexplored (0) never makes a tile.
     */
    public boolean set(int blockX, int blockZ, byte colour) {
        long key = key(blockX, blockZ);
        byte[] tile = tiles.remove(key);
        if (tile == null) {
            if (colour == 0) return false;
            tile = new byte[ChartTiles.TILE_BYTES];
        }
        tiles.put(key, tile);
        boolean changed = false;
        int index = ChartTiles.index(blockX, blockZ);
        if (tile[index] != colour) { tile[index] = colour; changed = true; revisions.merge(key, 1, Integer::sum); }
        boolean dropped = false;
        while (tiles.size() > ChartTiles.MAX_TILES) {
            Long oldest = tiles.keySet().iterator().next();
            tiles.remove(oldest); revisions.remove(oldest); dropped = true;
        }
        if (changed || dropped) setDirty();
        return changed;
    }
    private static long key(int blockX, int blockZ) { return ChartTiles.key(ChartTiles.tileOf(blockX), ChartTiles.tileOf(blockZ)); }

    /** The live array of a tile or null; callers never write to it. */
    public byte[] tile(long key) { return tiles.get(key); }
    /** The tile keys, least recently charted first. */
    public List<Long> keys() { return new ArrayList<>(tiles.keySet()); }
    /** How often the tile changed since this instance loaded; 0 when absent. */
    public int revision(long key) { return tiles.containsKey(key) ? revisions.getOrDefault(key, 0) : 0; }
    void clear() { tiles.clear(); revisions.clear(); setDirty(); }

    static ChartData load(CompoundTag tag, HolderLookup.Provider registries) {
        ChartData data = new ChartData();
        for (Tag t : tag.getList("Tiles", Tag.TAG_COMPOUND)) {
            try {
                CompoundTag saved = (CompoundTag) t;
                byte[] colours = saved.getByteArray("Colors");
                if (colours.length != ChartTiles.TILE_BYTES) throw new IllegalArgumentException("a tile holds " + colours.length + " bytes");
                long key = ChartTiles.key(saved.getInt("X"), saved.getInt("Z"));
                data.tiles.remove(key); data.tiles.put(key, colours);
            } catch (RuntimeException ex) { dev.skydock.Skydock.LOGGER.warn("Skipping unreadable chart tile: {}", t, ex); }
        }
        LinkedHashMap<Long, byte[]> ordered = new LinkedHashMap<>();
        for (long key : tag.getLongArray("Order")) { byte[] colours = data.tiles.get(key); if (colours != null) { ordered.remove(key); ordered.put(key, colours); } }
        data.tiles.forEach(ordered::putIfAbsent);
        data.tiles.clear(); data.tiles.putAll(ordered);
        while (data.tiles.size() > ChartTiles.MAX_TILES) data.tiles.remove(data.tiles.keySet().iterator().next());
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        long[] order = new long[tiles.size()]; int i = 0;
        for (Map.Entry<Long, byte[]> e : tiles.entrySet()) {
            CompoundTag c = new CompoundTag(); c.putInt("X", ChartTiles.tileX(e.getKey())); c.putInt("Z", ChartTiles.tileZ(e.getKey()));
            c.putByteArray("Colors", e.getValue()); list.add(c); order[i++] = e.getKey();
        }
        tag.put("Tiles", list); tag.putLongArray("Order", order);
        return tag;
    }
}
