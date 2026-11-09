package dev.skydock.chart;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;

/** Which charts a world keeps: the 128 most recently used. A chart that falls out is emptied, listed as forgotten and its file deleted at the next start. */
public final class ChartIndex extends SavedData {
    public static final String NAME = "skydock_charts";

    private final LinkedHashMap<UUID, Long> used = new LinkedHashMap<>();
    private final LinkedHashSet<UUID> forgotten = new LinkedHashSet<>();

    public ChartIndex() {}

    public static ChartIndex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ChartIndex::new, ChartIndex::load, null), NAME);
    }

    /** Records a use and un-forgets the chart; past 128 charts the least recently used (the earliest recorded on a tie) is dropped and returned. */
    public Optional<UUID> touch(UUID chart, long now) {
        used.remove(chart); used.put(chart, now); forgotten.remove(chart); setDirty();
        if (used.size() <= ChartTiles.MAX_CHARTS) return Optional.empty();
        UUID oldest = null; long least = Long.MAX_VALUE;
        for (Map.Entry<UUID, Long> e : used.entrySet()) if (oldest == null || e.getValue() < least) { oldest = e.getKey(); least = e.getValue(); }
        used.remove(oldest); forgotten.add(oldest);
        return Optional.of(oldest);
    }

    /** Touches the chart at the overworld's game time and empties any chart that drops out. */
    public static void use(MinecraftServer server, UUID chart) {
        get(server).touch(chart, server.overworld().getGameTime()).ifPresent(dropped -> ChartData.forget(server, dropped));
    }

    public int size() { return used.size(); }
    public boolean contains(UUID chart) { return used.containsKey(chart); }
    public Set<UUID> forgotten() { return Collections.unmodifiableSet(forgotten); }

    /** Deletes the files of forgotten charts; one that cannot be deleted stays listed for the next start. */
    public static void sweep(MinecraftServer server) {
        get(server).sweepFiles(server.getWorldPath(LevelResource.ROOT).resolve("data"));
    }
    void sweepFiles(java.nio.file.Path dataDir) {
        boolean removed = false;
        for (UUID id : new ArrayList<>(forgotten)) {
            try {
                Files.deleteIfExists(dataDir.resolve(ChartData.PREFIX + id + ".dat"));
                forgotten.remove(id); removed = true;
            } catch (IOException ex) { dev.skydock.Skydock.LOGGER.warn("Could not delete the file of forgotten chart {}", id, ex); }
        }
        if (removed) setDirty();
    }

    static ChartIndex load(CompoundTag tag, HolderLookup.Provider registries) {
        ChartIndex index = new ChartIndex();
        List<Map.Entry<UUID, Long>> entries = new ArrayList<>();
        for (Tag t : tag.getList("Charts", Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) t;
            if (!saved.hasUUID("Id")) continue;
            entries.add(Map.entry(saved.getUUID("Id"), saved.getLong("Used")));
        }
        entries.sort(Map.Entry.comparingByValue());   // stable: ties keep their saved order
        int cut = Math.max(0, entries.size() - ChartTiles.MAX_CHARTS);
        for (Map.Entry<UUID, Long> e : entries.subList(cut, entries.size())) {
            index.used.remove(e.getKey()); index.used.put(e.getKey(), e.getValue());
        }
        // Charts past the cap are forgotten too, so the sweep deletes their files.
        for (Map.Entry<UUID, Long> e : entries.subList(0, cut)) if (!index.used.containsKey(e.getKey())) index.forgotten.add(e.getKey());
        for (Tag t : tag.getList("Forgotten", Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) t;
            if (saved.hasUUID("Id") && !index.used.containsKey(saved.getUUID("Id"))) index.forgotten.add(saved.getUUID("Id"));
        }
        return index;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag charts = new ListTag();
        for (Map.Entry<UUID, Long> e : used.entrySet()) { CompoundTag c = new CompoundTag(); c.putUUID("Id", e.getKey()); c.putLong("Used", e.getValue()); charts.add(c); }
        tag.put("Charts", charts);
        if (!forgotten.isEmpty()) {
            ListTag list = new ListTag();
            for (UUID id : forgotten) { CompoundTag c = new CompoundTag(); c.putUUID("Id", id); list.add(c); }
            tag.put("Forgotten", list);
        }
        return tag;
    }
}
