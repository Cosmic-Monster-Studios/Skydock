package dev.skydock.race;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** One course's ghosts: each player's fastest run per tier, at most {@link #MAX}, the least recently improved evicted first. */
public final class RaceGhosts extends SavedData {
    public static final int MAX = 64;
    /** 1,200 packed samples of two ints each. */
    public static final int MAX_SAMPLE_INTS = GhostTrack.MAX_SAMPLES * 2;
    /** 5 laps of 33 passages (32 ring gates and the start). */
    public static final int MAX_SPLITS = Courses.MAX_LAPS * (Courses.MAX_NUMBER + 1);

    /** A run's track ({@link GhostTrack#pack}) and its time at each gate passage, in centiseconds. */
    public record Ghost(UUID player, String tier, int time, int[] samples, int[] splits) {}

    private final List<Ghost> ghosts = new ArrayList<>();

    public RaceGhosts() {}

    public static String name(UUID course) { return "skydock_race_" + course; }

    private static Factory<RaceGhosts> factory() { return new Factory<>(RaceGhosts::new, RaceGhosts::load, null); }

    /** The course's ghost file, created when there is none. */
    public static RaceGhosts get(MinecraftServer server, UUID course) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), name(course));
    }

    /** The course's ghost file, or null when it has none. */
    public static RaceGhosts peek(MinecraftServer server, UUID course) {
        return server.overworld().getDataStorage().get(factory(), name(course));
    }

    public Optional<Ghost> best(UUID player, String tier) {
        for (Ghost g : ghosts) if (g.player().equals(player) && g.tier().equals(tier)) return Optional.of(g);
        return Optional.empty();
    }

    /** Keeps the run when it beats the player's ghost for its tier (or there is none), moving it to the end; true when kept. */
    public boolean offer(Ghost ghost) {
        Optional<Ghost> held = best(ghost.player(), ghost.tier());
        if (held.isPresent() && held.get().time() <= ghost.time()) return false;
        held.ifPresent(ghosts::remove);
        ghosts.add(ghost);
        while (ghosts.size() > MAX) ghosts.removeFirst();
        setDirty();
        return true;
    }

    public void clear() {
        ghosts.clear();
        setDirty();
    }

    public List<Ghost> ghosts() { return Collections.unmodifiableList(ghosts); }

    /** Loads each ghost on its own, dropping damaged or oversized ones, and keeps at most the last {@link #MAX}. */
    public static RaceGhosts load(CompoundTag tag, HolderLookup.Provider registries) {
        RaceGhosts data = new RaceGhosts();
        RaceSavedData.each(tag.getList("Ghosts", Tag.TAG_COMPOUND), "ghost", saved -> {
            int[] samples = saved.getIntArray("Samples"), splits = saved.getIntArray("Splits");
            if (!saved.contains("Time", Tag.TAG_INT)) throw new IllegalArgumentException("no time");
            if (samples.length % 2 != 0 || samples.length > MAX_SAMPLE_INTS || splits.length > MAX_SPLITS) throw new IllegalArgumentException("track too long or odd");
            Ghost g = new Ghost(saved.getUUID("Player"), saved.getString("Tier"), Math.max(1, saved.getInt("Time")), samples, splits);
            data.best(g.player(), g.tier()).ifPresent(data.ghosts::remove);
            data.ghosts.add(g);
        });
        while (data.ghosts.size() > MAX) data.ghosts.removeFirst();
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Ghost g : ghosts) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Player", g.player()); c.putString("Tier", g.tier()); c.putInt("Time", g.time());
            c.putIntArray("Samples", g.samples()); c.putIntArray("Splits", g.splits());
            list.add(c);
        }
        tag.put("Ghosts", list);
        return tag;
    }
}
