package dev.skydock.engine;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.skydock.Skydock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Fuel oils from other mods: the {@code skydock_fuel_oils} table of furnace ticks per millibucket ({@code {"fluids": {"<fluid id>":
 * ticks}}}, every file merged in id order) and the fluid tag {@code #skydock:fuel_oil}. An entry counts only while its fluid is
 * registered (checked at load, so an absent mod's entries are skipped silently) and in the tag (checked when used, since tags bind
 * after data listeners apply). A non-positive or non-numeric value rejects its whole file, as the mass rules do. Without any usable
 * oil, turbines never burn and their recipes are disabled.
 */
public final class FuelOils extends SimpleJsonResourceReloadListener {
    public static final TagKey<Fluid> TAG = TagKey.create(Registries.FLUID, Skydock.id("fuel_oil"));
    /** Whether a fluid is in {@link #TAG}; tests swap it, since unit tests bind no tags. */
    static Predicate<Fluid> tagged = f -> f.is(TAG);
    private static Map<ResourceLocation, Double> table = Map.of();
    /** Tagged fluids already warned about for lacking a table entry, since the last reload. */
    private static final Set<ResourceLocation> warned = new HashSet<>();
    private static boolean tagChecked;
    /** {@link #available()} as worked out this server tick, or null until asked; cleared every tick and on every reload. */
    private static volatile Boolean availableNow;

    public FuelOils() { super(new Gson(), "skydock_fuel_oils"); }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        use(parse(files, BuiltInRegistries.FLUID::containsKey));
    }

    /** Makes {@code parsed} the table in use. */
    static synchronized void use(Map<ResourceLocation, Double> parsed) {
        table = Map.copyOf(parsed);
        warned.clear();
        tagChecked = false;
        availableNow = null;
    }

    /** A new server tick: {@link #available()} is worked out again on its first call, so a tag reload shows within a tick. */
    public static void newTick() { availableNow = null; }

    /** The table {@code files} give, keeping the entries whose fluid id is {@code usable}; a bad file is logged and skipped. */
    static Map<ResourceLocation, Double> parse(Map<ResourceLocation, JsonElement> files, Predicate<ResourceLocation> usable) {
        return parse(files, usable, (file, error) -> Skydock.LOGGER.error("Invalid Skydock fuel oils {}", file, error));
    }

    static Map<ResourceLocation, Double> parse(Map<ResourceLocation, JsonElement> files, Predicate<ResourceLocation> usable,
                                               BiConsumer<ResourceLocation, Exception> rejected) {
        Map<ResourceLocation, Double> merged = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
            try {
                JsonObject fluids = file.getValue().getAsJsonObject().get("fluids").getAsJsonObject();
                // Validate the whole file before keeping any of it.
                Map<ResourceLocation, Double> entries = new HashMap<>();
                for (Map.Entry<String, JsonElement> e : fluids.entrySet()) {
                    ResourceLocation id = ResourceLocation.parse(e.getKey());
                    double ticks = positive(e.getValue());
                    if (usable.test(id)) entries.put(id, ticks);
                }
                merged.putAll(entries);
            } catch (RuntimeException ex) {
                rejected.accept(file.getKey(), ex);
            }
        }
        return merged;
    }

    private static double positive(JsonElement value) {
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) throw new IllegalArgumentException("Not a number: " + value);
        double ticks = primitive.getAsDouble();
        if (!Double.isFinite(ticks) || ticks <= 0 || ticks > 1e9) throw new IllegalArgumentException("Ticks per mB must be finite, positive and at most 1,000,000,000: " + value);
        return ticks;
    }

    /** Furnace ticks one millibucket of {@code fluid} gives: its table value while it is tagged, else 0. */
    public static double energy(Fluid fluid) {
        Fluid source = FluidTank.source(fluid);
        if (source == Fluids.EMPTY) return 0;
        Double ticks = table.get(BuiltInRegistries.FLUID.getKey(source));
        return ticks != null && tagged.test(source) ? ticks : 0;
    }

    /**
     * Whether the pack has any usable fuel oil: a table entry whose fluid is tagged. Every turbine asks several times a tick, so the
     * answer is worked out once per server tick (and again after a reload).
     */
    public static boolean available() {
        Boolean known = availableNow;
        if (known != null) return known;
        checkTag();
        boolean any = false;
        for (ResourceLocation id : table.keySet()) if (usable(id)) { any = true; break; }
        availableNow = any;
        return any;
    }

    /** The usable fuel oil giving the most energy, ties going to the lower registry id; empty when the pack has none. */
    public static Optional<Fluid> best() {
        ResourceLocation best = null;
        double most = 0;
        for (Map.Entry<ResourceLocation, Double> e : new TreeMap<>(table).entrySet()) {
            if (e.getValue() > most && usable(e.getKey())) { best = e.getKey(); most = e.getValue(); }
        }
        return best == null ? Optional.empty() : Optional.of(BuiltInRegistries.FLUID.get(best));
    }

    private static boolean usable(ResourceLocation id) {
        Optional<Fluid> fluid = BuiltInRegistries.FLUID.getOptional(id);
        return fluid.isPresent() && fluid.get() != Fluids.EMPTY && tagged.test(fluid.get());
    }

    /** Once per reload, warns about each tagged fluid with no table entry: it passes the recipe condition but never burns. */
    private static synchronized void checkTag() {
        if (tagChecked) return;
        tagChecked = true;
        try {
            BuiltInRegistries.FLUID.getTag(TAG).ifPresent(members -> {
                for (Holder<Fluid> holder : members) {
                    ResourceLocation id = BuiltInRegistries.FLUID.getKey(FluidTank.source(holder.value()));
                    if (!table.containsKey(id) && warned.add(id))
                        Skydock.LOGGER.warn("Fluid {} is in #{} but has no skydock_fuel_oils entry, so turbines will not burn it", id, TAG.location());
                }
            });
        } catch (RuntimeException ex) {
            // Tags not bound yet: look again after the next reload.
        }
    }

    /** The tooltip lines of a turbine block and the Oil Tank, read against the client's own copy of the fuel-oil tag. */
    public static void tooltip(List<Component> lines) {
        lines.add(Component.translatable("tooltip.skydock.engine_burns_fuel_oil").withStyle(ChatFormatting.GRAY));
        boolean none;
        try {
            none = BuiltInRegistries.FLUID.getTag(TAG).map(members -> members.size() == 0).orElse(true);
        } catch (RuntimeException ex) {
            none = true;
        }
        if (none) lines.add(Component.translatable("gui.skydock.engine_no_fuel_oil").withStyle(ChatFormatting.RED));
    }
}
