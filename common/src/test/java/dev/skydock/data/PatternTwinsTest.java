package dev.skydock.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.cargo.Shop;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every turbine design has a steam twin for packs without fuel oil, shown exactly when the original is hidden and unlocked with it. */
class PatternTwinsTest {
    private static final Path PATTERNS = Path.of("src/main/resources/data/skydock/skydock_patterns");
    private static final List<String> FREIGHTERS = List.of("brig_freighter", "cruiser_freighter", "cruiser_freighter_steam", "dreadnought_freighter");

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** What the twin rule reads of a pattern: catalog patterns by their stand-ins, the shipped files by their real ids. */
    private record Entry(String id, DockTier tier, boolean shopOnly, String steamTwinOf, boolean turbine) {}

    private static String text(String name) {
        try { return Files.readString(PATTERNS.resolve(name + ".json")); }
        catch (IOException e) { throw new AssertionError(name + " unreadable", e); }
    }

    private static Entry fromFile(String name) {
        String text = text(name);
        JsonObject json = JsonParser.parseString(text).getAsJsonObject();
        DockTier tier = null;
        for (DockTier t : DockTier.values()) if (t.key().equals(json.get("tier").getAsString())) tier = t;
        return new Entry("skydock:" + name, tier, json.has("unlock") && json.get("unlock").getAsString().equals("shop"),
                json.has("steam_twin_of") ? json.get("steam_twin_of").getAsString() : null, text.contains("skydock:turbine_engine_controls"));
    }

    private static List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (ShipPattern p : ShipPatterns.createTestCatalog())
            entries.add(new Entry(p.id().toString(), p.tier(), p.shopOnly(), p.steamTwinOf() == null ? null : p.steamTwinOf().toString(), BuiltInStandIns.hasTurbine(p)));
        for (String name : FREIGHTERS) entries.add(fromFile(name));
        return entries;
    }

    /** A shipped pattern parsed with vanilla stand-ins for Skydock's unregistered blocks: a lectern for the helm, stone for the rest. */
    static ShipPattern parseShipped(String name) {
        JsonObject json = JsonParser.parseString(text(name)).getAsJsonObject();
        JsonObject palette = json.getAsJsonObject("palette");
        for (String key : palette.keySet()) {
            String state = palette.get(key).getAsString();
            palette.addProperty(key, state.startsWith("skydock:helm") ? state.replace("skydock:helm", "minecraft:lectern")
                    : state.startsWith("skydock:turbine_engine_controls") ? "minecraft:carved_pumpkin"
                    : state.startsWith("skydock:") ? "minecraft:stone" : state);
        }
        return PatternJson.parse(ResourceLocation.parse("skydock:" + name), json, PatternJson::state, state -> state.is(Blocks.LECTERN));
    }

    @Test void aTwinUnlocksWithItsOriginal() {
        ShipPattern twin = parseShipped("cruiser_freighter_steam");
        Predicate<BlockState> turbine = s -> s.is(Blocks.CARVED_PUMPKIN);
        assertTrue(twin.shopOnly());
        assertEquals(ResourceLocation.parse("skydock:cruiser_freighter"), twin.steamTwinOf());
        assertTrue(Shop.visible(Set.of(ResourceLocation.parse("skydock:cruiser_freighter")), twin, turbine, false), "unlocked with its original");
        assertFalse(Shop.visible(Set.of(), twin, turbine, false), "locked until its original is bought");
        assertFalse(Shop.visible(Set.of(ResourceLocation.parse("skydock:cruiser_freighter")), twin, turbine, true), "hidden where fuel oil exists");
        ShipPattern original = parseShipped("cruiser_freighter");
        assertTrue(Shop.visible(Set.of(ResourceLocation.parse("skydock:cruiser_freighter")), original, turbine, true));
        assertFalse(Shop.visible(Set.of(ResourceLocation.parse("skydock:cruiser_freighter")), original, turbine, false));
    }

    @Test void everyTurbinePatternHasATwinWithItsUnlock() {
        List<Entry> entries = entries();
        int turbines = 0;
        for (Entry original : entries) {
            if (!original.turbine()) continue;
            turbines++;
            List<Entry> twins = entries.stream().filter(e -> original.id().equals(e.steamTwinOf())).toList();
            assertEquals(1, twins.size(), original.id() + " twins " + twins);
            Entry twin = twins.getFirst();
            assertFalse(twin.turbine(), twin.id() + " holds turbine controls");
            assertEquals(original.tier(), twin.tier(), twin.id());
            assertEquals(original.shopOnly(), twin.shopOnly(), twin.id());
            assertEquals(original.id() + "_steam", twin.id());
        }
        assertEquals(4, turbines, "the three Cruiser built-ins and the Cruiser freighter");
        for (Entry e : entries) if (e.steamTwinOf() != null)
            assertTrue(entries.stream().anyMatch(o -> o.id().equals(e.steamTwinOf()) && o.turbine()), e.id() + " is a twin of no turbine design");
    }

    @Test void twinsShowOnlyWithoutFuelOil() {
        for (Entry e : entries()) {
            if (e.steamTwinOf() == null) continue;
            Entry original = entries().stream().filter(o -> o.id().equals(e.steamTwinOf())).findFirst().orElseThrow();
            for (boolean oil : new boolean[] {false, true}) {
                boolean twinShown = Shop.fuelVisible(e.turbine(), true, oil), originalShown = Shop.fuelVisible(original.turbine(), false, oil);
                assertEquals(!originalShown, twinShown, e.id() + (oil ? " with" : " without") + " fuel oil");
            }
        }
    }

    @Test void aFreshDockOpensOnAVisiblePattern() {
        Predicate<BlockState> turbine = s -> s.is(Blocks.CARVED_PUMPKIN);
        for (DockTier tier : DockTier.values()) for (boolean oil : new boolean[] {false, true}) {
            List<ShipPattern> tierPatterns = ShipPatterns.createTestCatalog().stream().filter(p -> p.tier() == tier).toList();
            ShipPattern chosen = ShipPatterns.defaultFor(tierPatterns, turbine, oil);
            assertFalse(chosen.shopOnly(), tier.key());
            assertTrue(Shop.fuelVisible(BuiltInStandIns.hasTurbine(chosen), Shop.isTwin(chosen), oil), tier.key() + (oil ? " with" : " without") + " fuel oil: " + chosen.id());
        }
    }
}
