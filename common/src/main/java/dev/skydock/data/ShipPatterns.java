package dev.skydock.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import dev.skydock.cargo.Shop;
import dev.skydock.engine.FuelOils;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The shipyard catalog: the built-in ships, then every other ship a data pack or the mod's own data adds. Coordinates are dock-local: the
 * bow faces the controller at low z and every hull starts three blocks behind it.
 *
 * <p>Decorations are a second layer of a ship. Omitting that layer changes the preview and bill of materials without changing structural
 * mass, lift demand, or the connected launchable core.</p>
 */
public final class ShipPatterns {
    /**
     * The built-in ships in the order a dock lists them, three free designs a tier, each the pattern file of that name in the mod's own
     * data. Each turbine design is followed by its steam twin, which a pack without fuel oil shows in its place.
     */
    static final List<String> BUILT_IN = List.of("scout_cutter", "scout_twinhull", "scout_hauler", "brig_cutter", "brig_twinhull", "brig_hauler",
            "cruiser_cutter", "cruiser_cutter_steam", "cruiser_twinhull", "cruiser_twinhull_steam", "cruiser_hauler", "cruiser_hauler_steam",
            "dreadnought_cutter", "dreadnought_twinhull", "dreadnought_hauler");

    private ShipPatterns() {}

    /** Built-ins merged with datapack patterns; swapped whole by {@link #setData} so readers never see a partial reload. */
    private static volatile Merged merged;

    private record Merged(List<ShipPattern> all, Map<ResourceLocation, ShipPattern> byId, Map<DockTier, List<ShipPattern>> byTier) {
        static Merged of(List<ShipPattern> patterns) { return new Merged(patterns, indexById(patterns), indexByTier(patterns)); }
    }

    private static Merged merged() {
        Merged current = merged;
        if (current == null) merged = current = Merged.of(Catalog.ALL);
        return current;
    }

    public static List<ShipPattern> all() { return merged().all(); }

    public static List<ShipPattern> forTier(DockTier tier) {
        return merged().byTier().getOrDefault(tier, List.of());
    }

    public static Optional<ShipPattern> get(ResourceLocation id) {
        return Optional.ofNullable(merged().byId().get(id));
    }

    /** The loaded steam twin of {@code original}: the first pattern whose {@code steamTwinOf} names it. */
    public static Optional<ShipPattern> steamTwin(ResourceLocation original) { return steamTwin(all(), original); }

    static Optional<ShipPattern> steamTwin(List<ShipPattern> patterns, ResourceLocation original) {
        for (ShipPattern pattern : patterns) if (original.equals(pattern.steamTwinOf())) return Optional.of(pattern);
        return Optional.empty();
    }

    /**
     * Replaces the datapack patterns. A data pattern whose id matches a built-in of the same tier takes the
     * built-in's place in the list; the rest follow the built-ins in id order.
     */
    public static void setData(Map<ResourceLocation, ShipPattern> patterns) {
        merged = Merged.of(merge(Catalog.ALL, patterns));
    }

    static List<ShipPattern> merge(List<ShipPattern> builtIns, Map<ResourceLocation, ShipPattern> data) {
        Map<ResourceLocation, ShipPattern> remaining = new java.util.TreeMap<>(data);
        List<ShipPattern> result = new ArrayList<>(builtIns.size() + data.size());
        for (ShipPattern builtIn : builtIns) {
            ShipPattern replacement = remaining.remove(builtIn.id());
            // Keeping the tier keeps every tier stocked, so a dock always has a default pattern.
            if (replacement != null && replacement.tier() != builtIn.tier()) {
                Skydock.LOGGER.error("Ship pattern {} replaces a {} built-in and must keep its tier; ignoring it", builtIn.id(), builtIn.tier().key());
                replacement = null;
            }
            result.add(replacement != null ? replacement : builtIn);
        }
        result.addAll(remaining.values());
        return List.copyOf(result);
    }

    /**
     * The pattern a fresh dock of {@code tier} opens on: the first that is free to everyone and shown in this pack (a turbine design only
     * with fuel oil, a steam twin only without), else the tier's first.
     */
    public static ShipPattern defaultFor(DockTier tier) {
        List<ShipPattern> patterns = forTier(tier);
        if (patterns.isEmpty()) throw new IllegalArgumentException("No pattern for " + tier);
        return defaultFor(patterns, Shop::hasTurbine, FuelOils.available());
    }

    static ShipPattern defaultFor(List<ShipPattern> patterns, java.util.function.Predicate<ShipPattern> turbine, boolean oilAvailable) {
        for (ShipPattern pattern : patterns)
            if (!pattern.shopOnly() && Shop.fuelVisible(turbine.test(pattern), Shop.isTwin(pattern), oilAvailable)) return pattern;
        return patterns.getFirst();
    }

    private static final class Catalog {
        private static final List<ShipPattern> ALL = read(BUILT_IN, name -> PatternJson.parse(Skydock.id(name), bundled(name), PatternJson::state));
    }

    /** The ships {@code parse} makes of {@code names}, in order. One it cannot read is logged and left out, as a data pack's is, so every other still loads. */
    static List<ShipPattern> read(List<String> names, Function<String, ShipPattern> parse) {
        List<ShipPattern> read = new ArrayList<>();
        for (String name : names) {
            try { read.add(parse.apply(name)); }
            catch (RuntimeException ex) { Skydock.LOGGER.error("Invalid built-in Skydock ship {}", name, ex); }
        }
        return List.copyOf(read);
    }

    /**
     * A built-in's file as the mod's own jar holds it, not as the loaded data packs do: a dock always has its built-ins, before any pack
     * has loaded, under a pack whose copy of one is broken, and on a client whose server never sends it the files.
     */
    static JsonObject bundled(String name) {
        String file = "/data/skydock/skydock_patterns/" + name + ".json";
        try (InputStream in = ShipPatterns.class.getResourceAsStream(file)) {
            if (in == null) throw new IllegalStateException("The mod's jar lacks " + file);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException ex) { throw new UncheckedIOException("Could not read " + file, ex); }
    }

    private static Map<ResourceLocation, ShipPattern> indexById(List<ShipPattern> patterns) {
        Map<ResourceLocation, ShipPattern> result = new LinkedHashMap<>();
        for (ShipPattern pattern : patterns) {
            if (result.put(pattern.id(), pattern) != null) throw new IllegalStateException("Duplicate ship pattern id " + pattern.id());
        }
        return Collections.unmodifiableMap(result);
    }

    private static Map<DockTier, List<ShipPattern>> indexByTier(List<ShipPattern> patterns) {
        Map<DockTier, List<ShipPattern>> result = new EnumMap<>(DockTier.class);
        for (DockTier tier : DockTier.values())
            result.put(tier, patterns.stream().filter(pattern -> pattern.tier() == tier).toList());
        return Collections.unmodifiableMap(result);
    }
}
