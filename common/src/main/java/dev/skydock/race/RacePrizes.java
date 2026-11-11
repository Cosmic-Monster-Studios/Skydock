package dev.skydock.race;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.skydock.Skydock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import java.util.Map;

/** Loads {@code data/<ns>/races/prizes.json}: the pattern a player's first gold medal unlocks. An invalid file is logged and the default kept. */
public final class RacePrizes extends SimpleJsonResourceReloadListener {
    public static final ResourceLocation DEFAULT_FIRST_GOLD = Skydock.id("dragonfly");
    private static volatile ResourceLocation firstGold = DEFAULT_FIRST_GOLD;

    public RacePrizes() { super(new Gson(), "races"); }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        ResourceLocation next = DEFAULT_FIRST_GOLD;
        JsonElement file = files.get(Skydock.id("prizes"));
        if (file != null) {
            try { next = parse(file.getAsJsonObject()); }
            catch (RuntimeException ex) { Skydock.LOGGER.error("Invalid Skydock race prizes", ex); }
        }
        firstGold = next;
    }

    /** {@code first_gold} must be a string naming a valid resource location. */
    static ResourceLocation parse(JsonObject json) {
        JsonElement value = json.get("first_gold");
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("first_gold must be a pattern id string");
        ResourceLocation id = ResourceLocation.tryParse(value.getAsString());
        if (id == null) throw new IllegalArgumentException("first_gold is not a valid id: " + value.getAsString());
        return id;
    }

    /** The pattern a first gold unlocks; {@code skydock:dragonfly} unless a datapack names another. */
    public static ResourceLocation firstGold() { return firstGold; }
}
