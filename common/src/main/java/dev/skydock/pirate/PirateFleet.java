package dev.skydock.pirate;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import dev.skydock.data.DockTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;

/**
 * Loads {@code data/skydock/pirates/fleet.json} (which pirates hunt cargo of each rank) and {@code rewards.json} (what sinking one pays).
 * Each file is checked whole: an invalid one is logged and the defaults are kept.
 */
public final class PirateFleet extends SimpleJsonResourceReloadListener {
    /** One pattern a rank may send, and its weight among that rank's entries. */
    public record Entry(ResourceLocation pattern, int weight) {}
    /** The pattern a player's first sinking unlocks, and the reputation each tier of pirate pays. */
    public record Bounty(ResourceLocation firstSinking, Map<DockTier, Integer> reputation) {}

    static final int MIN_RANK = 2, MAX_RANK = 5, MAX_WEIGHT = 1_000, MAX_REPUTATION = 1_000_000;
    static final String DEFAULT_FLEET = """
            {"ranks": {"2": [{"pattern": "skydock:pirate_magpie", "weight": 1}], "3": [{"pattern": "skydock:pirate_black_kestrel", "weight": 1}], \
            "4": [{"pattern": "skydock:pirate_grim_albatross", "weight": 1}], \
            "5": [{"pattern": "skydock:pirate_grim_albatross", "weight": 7}, {"pattern": "skydock:pirate_leviathan", "weight": 3}]}}""";
    static final String DEFAULT_REWARDS = """
            {"first_sinking": "skydock:corsair", "reputation": {"scout": 30, "brig": 80, "cruiser": 200, "dreadnought": 500}}""";

    private static volatile Map<Integer, List<Entry>> fleet = parseFleet(JsonParser.parseString(DEFAULT_FLEET).getAsJsonObject());
    private static volatile Bounty bounty = parseRewards(JsonParser.parseString(DEFAULT_REWARDS).getAsJsonObject());

    public PirateFleet() { super(new Gson(), "pirates"); }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<Integer, List<Entry>> nextFleet = parseFleet(JsonParser.parseString(DEFAULT_FLEET).getAsJsonObject());
        Bounty nextBounty = parseRewards(JsonParser.parseString(DEFAULT_REWARDS).getAsJsonObject());
        JsonElement fleetFile = files.get(Skydock.id("fleet")), rewardsFile = files.get(Skydock.id("rewards"));
        if (fleetFile != null) {
            try { nextFleet = parseFleet(object(fleetFile, "the fleet file")); }
            catch (RuntimeException ex) { Skydock.LOGGER.error("Invalid Skydock pirate fleet", ex); }
        }
        if (rewardsFile != null) {
            try { nextBounty = parseRewards(object(rewardsFile, "the rewards file")); }
            catch (RuntimeException ex) { Skydock.LOGGER.error("Invalid Skydock pirate rewards", ex); }
        }
        setData(nextFleet, nextBounty);
    }

    static void setData(Map<Integer, List<Entry>> nextFleet, Bounty nextBounty) { fleet = nextFleet; bounty = nextBounty; }
    public static Bounty bounty() { return bounty; }

    /**
     * {@code {"ranks": {"2": [{"pattern": id, "weight": n}, ...], ...}}}: rank keys are whole numbers 2 to 5 and weights whole numbers
     * 1 to 1,000. A rank left out has no pirates.
     */
    static Map<Integer, List<Entry>> parseFleet(JsonObject json) {
        JsonObject ranks = object(json.get("ranks"), "ranks");
        Map<Integer, List<Entry>> out = new TreeMap<>();
        for (Map.Entry<String, JsonElement> rank : ranks.entrySet()) {
            int level;
            try { level = Integer.parseInt(rank.getKey()); }
            catch (NumberFormatException e) { throw new IllegalArgumentException("Rank '" + rank.getKey() + "' is not a whole number"); }
            if (level < MIN_RANK || level > MAX_RANK || !rank.getKey().equals(Integer.toString(level)))
                throw new IllegalArgumentException("Rank " + rank.getKey() + " is outside " + MIN_RANK + ".." + MAX_RANK);
            if (rank.getValue() == null || !rank.getValue().isJsonArray()) throw new IllegalArgumentException("Rank " + level + " is not a list");
            List<Entry> entries = new ArrayList<>();
            for (JsonElement e : rank.getValue().getAsJsonArray()) {
                JsonObject entry = object(e, "a rank " + level + " entry");
                entries.add(new Entry(id(entry.get("pattern"), "rank " + level + " pattern"), whole(entry.get("weight"), 1, MAX_WEIGHT, "rank " + level + " weight")));
            }
            out.put(level, List.copyOf(entries));
        }
        return Collections.unmodifiableMap(out);
    }

    /** {@code {"first_sinking": id, "reputation": {"scout": n, "brig": n, "cruiser": n, "dreadnought": n}}}: every tier, 0 to 1,000,000. */
    static Bounty parseRewards(JsonObject json) {
        ResourceLocation first = id(json.get("first_sinking"), "first_sinking");
        JsonObject reputation = object(json.get("reputation"), "reputation");
        Map<DockTier, Integer> pay = new EnumMap<>(DockTier.class);
        for (DockTier tier : DockTier.values()) {
            if (!reputation.has(tier.key())) throw new IllegalArgumentException("Reputation for " + tier.key() + " is missing");
            pay.put(tier, whole(reputation.get(tier.key()), 0, MAX_REPUTATION, tier.key() + " reputation"));
        }
        for (String key : reputation.keySet())
            if (Arrays.stream(DockTier.values()).noneMatch(t -> t.key().equals(key))) throw new IllegalArgumentException("Unknown tier '" + key + "' in reputation");
        return new Bounty(first, Collections.unmodifiableMap(pay));
    }

    /** {@code picked} as it flies in this pack: without fuel oil, its steam twin when it has one. */
    static ResourceLocation resolve(ResourceLocation picked, boolean fuelOil, Function<ResourceLocation, ResourceLocation> twinOf) {
        if (fuelOil) return picked;
        ResourceLocation twin = twinOf.apply(picked);
        return twin != null ? twin : picked;
    }

    /**
     * A weighted pick among the entries for {@code rank} (ranks above 5 use 5's) whose tier, by {@code tierOf}, is at or below {@code cap};
     * an entry whose tier is null is not loaded and is skipped. When none qualify, each lower rank is tried in turn. Ranks below 2 give empty.
     */
    public static Optional<ResourceLocation> pick(int rank, DockTier cap, Function<ResourceLocation, DockTier> tierOf, RandomSource random) {
        Map<Integer, List<Entry>> current = fleet;
        for (int level = Math.min(rank, MAX_RANK); level >= MIN_RANK; level--) {
            List<Entry> fits = new ArrayList<>(); int total = 0;
            for (Entry entry : current.getOrDefault(level, List.of())) {
                DockTier tier = tierOf.apply(entry.pattern());
                if (tier != null && tier.compareTo(cap) <= 0) { fits.add(entry); total += entry.weight(); }
            }
            if (fits.isEmpty()) continue;
            int roll = random.nextInt(total);
            for (Entry entry : fits) { roll -= entry.weight(); if (roll < 0) return Optional.of(entry.pattern()); }
        }
        return Optional.empty();
    }

    /** The first entry, ranks ascending and entries in file order, whose tier by {@code tierOf} is {@code tier}; an unloaded one (null) is skipped. */
    static Optional<ResourceLocation> firstOfTier(DockTier tier, Function<ResourceLocation, DockTier> tierOf) {
        for (List<Entry> entries : new TreeMap<>(fleet).values())
            for (Entry entry : entries) if (tier == tierOf.apply(entry.pattern())) return Optional.of(entry.pattern());
        return Optional.empty();
    }

    private static JsonObject object(JsonElement e, String what) {
        if (e == null || !e.isJsonObject()) throw new IllegalArgumentException(what + " is not an object");
        return e.getAsJsonObject();
    }
    private static ResourceLocation id(JsonElement e, String what) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new IllegalArgumentException(what + " is not a string");
        ResourceLocation id = ResourceLocation.tryParse(e.getAsString());
        if (id == null) throw new IllegalArgumentException(what + " '" + e.getAsString() + "' is not a resource id");
        return id;
    }
    /** A whole number read exactly (so a huge value cannot wrap into range nor a fraction truncate), refused if fractional or outside {@code min..max}. */
    private static int whole(JsonElement e, long min, long max, String what) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException(what + " is not a number");
        BigDecimal value = e.getAsBigDecimal();
        if (value.signum() != 0 && value.stripTrailingZeros().scale() > 0) throw new IllegalArgumentException(what + " " + value + " is not a whole number");
        if (value.compareTo(BigDecimal.valueOf(min)) < 0 || value.compareTo(BigDecimal.valueOf(max)) > 0)
            throw new IllegalArgumentException(what + " " + value + " is outside " + min + ".." + max);
        return value.intValueExact();
    }
}
