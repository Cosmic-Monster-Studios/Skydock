package dev.skydock.data;

import com.google.gson.*;
import dev.skydock.Skydock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Portable datapack mass rules. Loader-specific data maps never leak into ship physics. */
public final class MassTable extends SimpleJsonResourceReloadListener {
    private static Map<ResourceLocation, Double> masses = Map.of(), lifts = Map.of();
    private static double defaultMass = 10, liftPerCell = 1000;
    private static int blocksPerCell = 128;
    private static Map<String, Integer> caps = Map.of();
    private static CollisionRules collision = CollisionRules.DEFAULT;
    private static Map<ResourceLocation, WeaponRules> weapons = Map.of();
    private static ExplosionRules explosion = ExplosionRules.DEFAULT;
    /** Whether a block id in a rule file names a real block; tests widen it for blocks that are not registered outside the game. */
    static Predicate<ResourceLocation> knownBlock = BuiltInRegistries.BLOCK::containsKey;
    public MassTable() { super(new Gson(), "skydock_mass"); }

    private static final ResourceLocation DEFAULT_FILE = Skydock.id("default");
    private static final String BUNDLED = "/data/skydock/skydock_mass/default.json";

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        apply(files, MassTable::bundledDefault);
    }

    /** The mass file this mod ships, read from its own jar rather than the resource manager, or null when it cannot be read. */
    static JsonElement bundledDefault() {
        try (var in = MassTable.class.getResourceAsStream(BUNDLED)) {
            if (in == null) return null;
            return JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException | RuntimeException ex) {
            Skydock.LOGGER.error("Could not read the bundled Skydock mass rules", ex);
            return null;
        }
    }

    /** A rejected or missing {@code skydock:default} never strips the shipped rules: {@code bundled} takes its place in file order. */
    static void apply(Map<ResourceLocation, JsonElement> files, Supplier<JsonElement> bundled) {
        Map<ResourceLocation, Double> next = new HashMap<>(), nextLifts = new HashMap<>();
        Map<String, Integer> nextCaps = new HashMap<>();
        Map<ResourceLocation, WeaponRules> nextWeapons = new HashMap<>();
        double nextDefault = 10, nextLift = 1000; int nextSlice = 128;
        CollisionRules nextCollision = CollisionRules.DEFAULT;
        ExplosionRules nextExplosion = ExplosionRules.DEFAULT;
        Map<ResourceLocation, JsonElement> ordered = new TreeMap<>(files);
        if (!ordered.containsKey(DEFAULT_FILE)) {
            JsonElement shipped = bundled.get();
            if (shipped != null) {
                Skydock.LOGGER.warn("No {} mass file was loaded; using the rules Skydock ships", DEFAULT_FILE);
                ordered.put(DEFAULT_FILE, shipped);
            }
        }
        for (var file : ordered.entrySet()) {
            JsonElement source = file.getValue();
            boolean fellBack = false;
            while (true) {
                try {
                    JsonObject json = source.getAsJsonObject();
                    // Validate a whole file before committing any of its overrides.
                    Map<ResourceLocation, Double> fileMasses = new HashMap<>(), fileLifts = new HashMap<>();
                    Map<String, Integer> fileCaps = new HashMap<>();
                    double fileDefault = json.has("default_mass") ? positive(json.get("default_mass").getAsDouble()) : nextDefault;
                    double fileLift = json.has("lift_per_cell") ? positive(json.get("lift_per_cell").getAsDouble()) : nextLift;
                    int fileSlice = json.has("blocks_per_cell") ? (int) Math.min(24576, positive(json.get("blocks_per_cell").getAsInt())) : nextSlice;
                    if (json.has("blocks")) for (var e : json.getAsJsonObject("blocks").entrySet()) {
                        ResourceLocation id = ResourceLocation.parse(e.getKey());
                        if (!knownBlock.test(id)) throw new IllegalArgumentException("Unknown block " + id);
                        fileMasses.put(id, positive(e.getValue().getAsDouble()));
                    }
                    if (json.has("lift")) for (var e : json.getAsJsonObject("lift").entrySet()) {
                        ResourceLocation id = ResourceLocation.parse(e.getKey());
                        if (!knownBlock.test(id)) throw new IllegalArgumentException("Unknown block " + id);
                        fileLifts.put(id, positive(e.getValue().getAsDouble()));
                    }
                    CollisionRules fileCollision = json.has("collision") ? CollisionRules.parse(json.getAsJsonObject("collision"), nextCollision) : nextCollision;
                    ExplosionRules fileExplosion = json.has("explosion") ? ExplosionRules.parse(json.getAsJsonObject("explosion"), nextExplosion) : nextExplosion;
                    if (json.has("dock_caps")) for (DockTier tier : DockTier.values()) {
                        if (json.getAsJsonObject("dock_caps").has(tier.key())) fileCaps.put(tier.key(),
                                (int) Math.min(24576, positive(json.getAsJsonObject("dock_caps").get(tier.key()).getAsInt())));
                    }
                    Map<ResourceLocation, WeaponRules> fileWeapons = new HashMap<>();
                    if (json.has("weapons")) for (var e : json.getAsJsonObject("weapons").entrySet()) {
                        ResourceLocation id = ResourceLocation.parse(e.getKey());
                        fileWeapons.put(id, WeaponRules.parse(e.getValue().getAsJsonObject(), nextWeapons.getOrDefault(id, WeaponRules.DEFAULT)));
                    }
                    next.putAll(fileMasses); nextLifts.putAll(fileLifts); nextCaps.putAll(fileCaps); nextWeapons.putAll(fileWeapons);
                    nextDefault = fileDefault; nextLift = fileLift; nextSlice = fileSlice; nextCollision = fileCollision; nextExplosion = fileExplosion;
                    break;
                } catch (RuntimeException ex) {
                    Skydock.LOGGER.error("Invalid Skydock mass rules {}", file.getKey(), ex);
                    JsonElement shipped = file.getKey().equals(DEFAULT_FILE) && !fellBack ? bundled.get() : null;
                    if (shipped == null) break;
                    Skydock.LOGGER.warn("Using the mass rules Skydock ships in place of the rejected {}", file.getKey());
                    source = shipped; fellBack = true;
                }
            }
        }
        masses = Map.copyOf(next); lifts = Map.copyOf(nextLifts); caps = Map.copyOf(nextCaps);
        defaultMass = nextDefault; liftPerCell = nextLift; blocksPerCell = nextSlice; collision = nextCollision;
        weapons = Map.copyOf(nextWeapons); explosion = nextExplosion;
    }
    public static CollisionRules collision() { return collision; }
    public static ExplosionRules explosion() { return explosion; }
    /** The rules of the weapon {@code id} names; a weapon no file lists strikes as the deck cannon does. */
    public static WeaponRules weapon(ResourceLocation id) { return weapons.getOrDefault(id, WeaponRules.DEFAULT); }
    /** The rules of the weapon {@code id} names, or {@code unlisted} when no file lists it. */
    public static WeaponRules weapon(ResourceLocation id, WeaponRules unlisted) { return weapons.getOrDefault(id, unlisted); }
    private static double positive(double value) {
        if (!Double.isFinite(value) || value <= 0 || value > 1e9) throw new IllegalArgumentException("Value must be finite, positive, and at most 1,000,000,000");
        return value;
    }
    /** Decorations still count toward dock caps, but never add mass or structural lift demand. */
    public static double mass(BlockState state) {
        if (state.is(dev.skydock.block.SkydockBlocks.DECORATIONS)) return 0;
        return masses.getOrDefault(BuiltInRegistries.BLOCK.getKey(state.getBlock()), defaultMass);
    }
    public static double liftPerCell() { return liftPerCell; }
    /** Kilograms of lift one block gives: its listed lift, else a lift cell's default, else none. */
    public static double liftOf(BlockState state) {
        return liftOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()), state.is(dev.skydock.block.SkydockBlocks.LIFT_CELLS),
                state.is(dev.skydock.block.SkydockBlocks.DECORATIONS));
    }
    static double liftOf(ResourceLocation id, boolean liftCell, boolean decoration) {
        if (decoration) return 0;
        Double listed = lifts.get(id);
        return listed != null ? listed : liftCell ? liftPerCell : 0;
    }
    public static int blocksPerCell() { return blocksPerCell; }
    public static int cap(DockTier tier) { return caps.getOrDefault(tier.key(), tier.defaultCap); }
}
