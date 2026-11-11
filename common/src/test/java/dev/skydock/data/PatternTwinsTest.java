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
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every turbine design has a steam twin for packs without fuel oil, shown exactly when the original is hidden and unlocked with it. */
class PatternTwinsTest {
    private static final Path PATTERNS = Path.of("src/main/resources/data/skydock/skydock_patterns");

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

    /** Every pattern file the mod ships, by name. */
    private static List<String> shipped() {
        try (Stream<Path> files = Files.list(PATTERNS)) {
            return files.map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.replace(".json", "")).sorted().toList();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        for (ShipPattern p : ShipPatterns.createTestCatalog())
            entries.add(new Entry(p.id().toString(), p.tier(), p.shopOnly(), p.steamTwinOf() == null ? null : p.steamTwinOf().toString(), BuiltInStandIns.hasTurbine(p)));
        for (String name : shipped()) entries.add(fromFile(name));
        return entries;
    }

    @Test void aTwinUnlocksWithItsOriginal() {
        ShipPattern twin = BuiltInStandIns.parseShipped("cruiser_freighter_steam");
        Predicate<BlockState> turbine = s -> s.is(Blocks.CARVED_PUMPKIN);
        assertTrue(twin.shopOnly());
        assertEquals(ResourceLocation.parse("skydock:cruiser_freighter"), twin.steamTwinOf());
        assertTrue(Shop.visible(Set.of(ResourceLocation.parse("skydock:cruiser_freighter")), twin, turbine, false), "unlocked with its original");
        assertFalse(Shop.visible(Set.of(), twin, turbine, false), "locked until its original is bought");
        assertFalse(Shop.visible(Set.of(ResourceLocation.parse("skydock:cruiser_freighter")), twin, turbine, true), "hidden where fuel oil exists");
        ShipPattern original = BuiltInStandIns.parseShipped("cruiser_freighter");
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
        long shippedTurbines = shipped().stream().filter(n -> text(n).contains("skydock:turbine_engine_controls")).count();
        assertEquals(11, turbines, "turbine designs with a steam twin: the three Cruiser built-ins and eight shipped; a new one must raise this count");
        assertEquals(8, shippedTurbines, "shipped turbine designs (Cruiser Freighter, Zephyr Yacht, Lifeline Tender, Horizon Surveyor, Ironclad Monitor, Bastion, Dragonfly, Grim Albatross): " + shipped());
        for (Entry e : entries) if (e.steamTwinOf() != null)
            assertTrue(entries.stream().anyMatch(o -> o.id().equals(e.steamTwinOf()) && o.turbine()), e.id() + " is a twin of no turbine design");
    }

    /** A twin is its original by name, marked as the steam build: "Meridian Clipper (Steam)". */
    @Test void aTwinCarriesItsShipsOwnName() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
        for (Entry e : entries()) {
            if (e.steamTwinOf() == null) continue;
            String original = lang.get("pattern.skydock." + e.steamTwinOf().substring("skydock:".length()) + ".name").getAsString();
            assertEquals(original + " (Steam)", lang.get("pattern.skydock." + e.id().substring("skydock:".length()) + ".name").getAsString(), e.id());
        }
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
            ShipPattern chosen = ShipPatterns.defaultFor(tierPatterns, p -> Shop.hasTurbine(p, turbine), oil);
            assertFalse(chosen.shopOnly(), tier.key());
            assertTrue(Shop.fuelVisible(BuiltInStandIns.hasTurbine(chosen), Shop.isTwin(chosen), oil), tier.key() + (oil ? " with" : " without") + " fuel oil: " + chosen.id());
        }
    }
}
