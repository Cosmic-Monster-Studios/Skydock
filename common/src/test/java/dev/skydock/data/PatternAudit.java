package dev.skydock.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.block.EngineTier;
import dev.skydock.block.Era;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.Vectoring;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.NozzleJob;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Audits a shipped pattern file against what the game does with it: the palette the loader reads, the stats the dock counts, where
 * the hull sits in its berth, and whether each block that attaches to its neighbours is attached as the game would resolve it. Each
 * problem starts with its rule's tag and {@code ": "}. Skydock blocks are judged from their text and the shipped resource files, so
 * no Skydock block is registered; the drive networks run the game's own flood over the vanilla stand-ins of {@link BuiltInStandIns}.
 */
final class PatternAudit {
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path PATTERNS = RESOURCES.resolve("data/skydock/skydock_patterns");
    private static final String SKYDOCK = "skydock:";

    record Audit(String id, DockTier tier, ShipPattern.Unlock unlock, int cells, int structural, double mass, double lift, int liftSources,
                 int engines, int helms, int clamps, Map<HullStats.Part, Integer> parts, int width, int height, int length, List<String> problems) {}

    /** A formed engine that passes the {@code engine} rule. */
    record Engine(EngineDesign design, BlockPos controller, Direction facing) {}

    private PatternAudit() {}

    // ---- Public seams ----

    static Audit audit(String id) { return cached(id).audit; }
    static Audit audit(String id, JsonObject json) { return new Hull(id, json).audit; }

    static Map<BlockPos, String> cells(String id) { return cached(id).texts(); }
    static Map<BlockPos, String> cells(String id, JsonObject json) { return new Hull(id, json).texts(); }

    static List<BlockPos> find(String id, String blockState) { return cached(id).find(blockState); }
    static List<BlockPos> find(String id, JsonObject json, String blockState) { return new Hull(id, json).find(blockState); }
    static int count(String id, String blockState) { return find(id, blockState).size(); }
    static int count(String id, JsonObject json, String blockState) { return find(id, json, blockState).size(); }

    static double topSpeed(String id) { return cached(id).topSpeed; }
    static double topSpeed(String id, JsonObject json) { return new Hull(id, json).topSpeed; }
    static List<Engine> engines(String id) { return cached(id).engines; }
    static List<Engine> engines(String id, JsonObject json) { return new Hull(id, json).engines; }
    static Map<NozzleJob, Integer> nozzles(String id) { return cached(id).nozzles; }
    static Map<NozzleJob, Integer> nozzles(String id, JsonObject json) { return new Hull(id, json).nozzles; }
    static double thrust(String id) { return cached(id).thrust; }
    static double thrust(String id, JsonObject json) { return new Hull(id, json).thrust; }
    static String steamTwinOf(String id) { return twinPath(cached(id).json); }
    static String steamTwinOf(String id, JsonObject json) { return twinPath(json); }
    static boolean visible(String id, boolean fuelOil) { return cached(id).visible(fuelOil); }
    static boolean visible(String id, JsonObject json, boolean fuelOil) { return new Hull(id, json).visible(fuelOil); }

    /** The authored value of {@code name} in a block-state text, or null. */
    static String property(String stateText, String name) { return props(stateText).get(name); }

    static void assertValid(Audit a, double podAllowanceKg, ShipPattern.Unlock expected) {
        assertEquals(List.of(), a.problems(), a.id() + " problems");
        assertEquals(1, a.helms(), a.id() + " helms");
        assertTrue(a.engines() >= 1, a.id() + " has " + a.engines() + " engines");
        assertTrue(a.clamps() >= 1, a.id() + " has " + a.clamps() + " mooring clamps");
        assertTrue(a.lift() >= a.mass() + podAllowanceKg, String.format(Locale.ROOT, "%s: lift %.0f kg under mass %.0f kg + %.0f kg of pods",
                a.id(), a.lift(), a.mass(), podAllowanceKg));
        long support = (long) a.liftSources() * MASS.blocksPerCell;
        assertTrue(support >= a.structural(), a.id() + ": " + a.liftSources() + " lift sources carry " + support + " structural blocks, not " + a.structural());
        assertEquals(expected, a.unlock(), a.id() + " unlock");
    }

    /** Within 15% of {@code target}. */
    static void assertNear(double actual, double target, String what) {
        assertTrue(Math.abs(actual - target) <= .15 * Math.abs(target),
                String.format(Locale.ROOT, "%s: %.2f is not within 15%% of %.2f", what, actual, target));
    }

    // ---- File reading and caches ----

    private static final Map<String, Hull> CACHE = new HashMap<>();

    private static synchronized Hull cached(String id) {
        Hull hull = CACHE.get(id);
        if (hull == null) {
            hull = new Hull(id, readPattern(id));
            CACHE.put(id, hull);
        }
        return hull;
    }

    private static JsonObject readPattern(String id) {
        try { return JsonParser.parseString(Files.readString(PATTERNS.resolve(id + ".json"))).getAsJsonObject(); }
        catch (IOException e) { throw new UncheckedIOException(id + " unreadable", e); }
    }

    private static JsonObject readJson(Path path) {
        try { return JsonParser.parseString(Files.readString(path)).getAsJsonObject(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** The mass file's numbers. */
    private record MassFile(Map<String, Double> blocks, double defaultMass, double liftPerCell, Map<String, Double> lift,
                            Map<String, Integer> caps, int blocksPerCell) {
        static MassFile read() {
            JsonObject json = readJson(RESOURCES.resolve("data/skydock/skydock_mass/default.json"));
            Map<String, Double> blocks = new HashMap<>(), lift = new HashMap<>();
            Map<String, Integer> caps = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("blocks").entrySet()) blocks.put(e.getKey(), e.getValue().getAsDouble());
            if (json.has("lift")) for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("lift").entrySet()) lift.put(e.getKey(), e.getValue().getAsDouble());
            if (json.has("dock_caps")) for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("dock_caps").entrySet()) caps.put(e.getKey(), e.getValue().getAsInt());
            return new MassFile(blocks, json.get("default_mass").getAsDouble(), json.get("lift_per_cell").getAsDouble(), lift, caps,
                    json.get("blocks_per_cell").getAsInt());
        }
    }

    private static final MassFile MASS = MassFile.read();
    private static final Set<String> LANG = readJson(RESOURCES.resolve("assets/skydock/lang/en_us.json")).keySet();

    private static final Map<String, Set<String>> TAGS = new HashMap<>();

    /** The block ids in tag {@code name} ({@code ns:path}): the repo file and every copy on the classpath, nested tags resolved. */
    static synchronized Set<String> tag(String name) {
        Set<String> found = TAGS.get(name);
        if (found == null) {
            found = new HashSet<>();
            resolveTag(name, found, new HashSet<>());
            found = Collections.unmodifiableSet(found);
            TAGS.put(name, found);
        }
        return found;
    }

    private static void resolveTag(String name, Set<String> out, Set<String> seen) {
        if (!seen.add(name)) return;
        ResourceLocation rl = ResourceLocation.parse(name);
        String file = "data/" + rl.getNamespace() + "/tags/block/" + rl.getPath() + ".json";
        List<JsonObject> copies = new ArrayList<>();
        Path repo = RESOURCES.resolve(file);
        if (Files.exists(repo)) copies.add(readJson(repo));
        try {
            Enumeration<URL> urls = PatternAudit.class.getClassLoader().getResources(file);
            while (urls.hasMoreElements()) {
                try (InputStream in = urls.nextElement().openStream()) {
                    copies.add(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
                }
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        for (JsonObject copy : copies) {
            if (!copy.has("values")) continue;
            for (JsonElement v : copy.getAsJsonArray("values")) {
                String entry = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
                if (entry.startsWith("#")) resolveTag(entry.substring(1), out, seen);
                else out.add(entry.contains(":") ? entry : "minecraft:" + entry);
            }
        }
    }

    private static boolean in(String id, String tag) { return tag(tag).contains(id); }

    private static final Map<String, Map<String, Set<String>>> BLOCKSTATES = new HashMap<>();
    private static final Map<String, Set<String>> MISSING = Map.of();

    /** The properties and values a Skydock blockstate file names, or null when the file is missing. */
    private static synchronized Map<String, Set<String>> blockstate(String path) {
        Map<String, Set<String>> props = BLOCKSTATES.get(path);
        if (props == null) {
            Path file = RESOURCES.resolve("assets/skydock/blockstates/" + path + ".json");
            if (!Files.exists(file)) props = MISSING;
            else {
                props = new HashMap<>();
                JsonObject json = readJson(file);
                if (json.has("variants")) for (String key : json.getAsJsonObject("variants").keySet()) {
                    if (key.isEmpty()) continue;
                    for (String kv : key.split(",")) {
                        String[] pair = kv.split("=", 2);
                        props.computeIfAbsent(pair[0].trim(), k -> new HashSet<>()).add(pair.length > 1 ? pair[1].trim() : "");
                    }
                }
                if (json.has("multipart")) for (JsonElement part : json.getAsJsonArray("multipart"))
                    if (part.getAsJsonObject().has("when")) collectWhen(part.getAsJsonObject().get("when"), props);
            }
            BLOCKSTATES.put(path, props);
        }
        return props == MISSING ? null : props;
    }

    private static void collectWhen(JsonElement when, Map<String, Set<String>> props) {
        if (when.isJsonArray()) { for (JsonElement e : when.getAsJsonArray()) collectWhen(e, props); return; }
        for (Map.Entry<String, JsonElement> e : when.getAsJsonObject().entrySet()) {
            if (e.getKey().equals("OR") || e.getKey().equals("AND")) collectWhen(e.getValue(), props);
            else for (String value : e.getValue().getAsString().split("\\|")) props.computeIfAbsent(e.getKey(), k -> new HashSet<>()).add(value);
        }
    }

    // ---- Block-state text ----

    private static String idOf(String text) {
        int bracket = text.indexOf('[');
        return bracket < 0 ? text : text.substring(0, bracket);
    }

    private static Map<String, String> props(String text) {
        Map<String, String> props = new LinkedHashMap<>();
        int bracket = text.indexOf('[');
        if (bracket < 0) return props;
        String inner = text.substring(bracket + 1, text.endsWith("]") ? text.length() - 1 : text.length());
        if (inner.isBlank()) return props;
        for (String kv : inner.split(",")) {
            String[] pair = kv.split("=", 2);
            props.put(pair[0].trim(), pair.length > 1 ? pair[1].trim() : "");
        }
        return props;
    }

    private static boolean matches(Cell cell, String selector) {
        String id = idOf(selector);
        boolean idMatches = id.startsWith("#") ? in(cell.id, id.substring(1)) : cell.id.equals(id);
        if (!idMatches) return false;
        for (Map.Entry<String, String> e : props(selector).entrySet()) if (!e.getValue().equals(cell.props.get(e.getKey()))) return false;
        return true;
    }

    /** {@code steam_twin_of}'s path, or null when absent or not an id. */
    private static String twinPath(JsonObject json) {
        if (!json.has("steam_twin_of") || !json.get("steam_twin_of").isJsonPrimitive()) return null;
        ResourceLocation rl = ResourceLocation.tryParse(json.get("steam_twin_of").getAsString());
        return rl == null ? null : rl.getPath();
    }

    // ---- What blocks are ----

    private static final Map<String, Era> CONTROLLER_ERA = Map.of(SKYDOCK + "steam_engine_controls", Era.STEAM,
            SKYDOCK + "turbine_engine_controls", Era.TURBINE, SKYDOCK + "aether_engine_breech", Era.AETHER);
    private static final Map<String, Era> DUCT_ERA = Map.of(SKYDOCK + "steam_pipe", Era.STEAM, SKYDOCK + "exhaust_trunk", Era.TURBINE,
            SKYDOCK + "aether_conduit", Era.AETHER);
    private static final Map<String, Era> JET_ERA = Map.of(SKYDOCK + "steam_jet", Era.STEAM, SKYDOCK + "exhaust_jet", Era.TURBINE,
            SKYDOCK + "aether_jet", Era.AETHER);
    private static final Map<Era, String> STORE_TAG = Map.of(Era.STEAM, "skydock:fuel_bunkers", Era.TURBINE, "skydock:oil_tanks",
            Era.AETHER, "skydock:crystal_racks");
    /** The old single-block engines' tiers, as {@code EngineTier.from} gives them. */
    private static final Map<String, EngineTier> OLD_ENGINES = Map.of(SKYDOCK + "engine", EngineTier.BRASS, SKYDOCK + "engine_reinforced", EngineTier.COMPOUND,
            SKYDOCK + "engine_turbine", EngineTier.TURBINE, SKYDOCK + "engine_aether", EngineTier.AETHER);
    /** The Skydock blocks whose every face is sturdy, so a rope ladder may hang from them; engine body cells are shaped, so never. */
    private static final Set<String> FULL_CUBES = Set.of(SKYDOCK + "riveted_plating", SKYDOCK + "lift_cell", SKYDOCK + "brass_porthole",
            SKYDOCK + "canopy_glass", SKYDOCK + "engine", SKYDOCK + "engine_reinforced", SKYDOCK + "engine_turbine", SKYDOCK + "engine_aether");
    private static final List<String> CONDUIT_JOIN_TAGS = List.of("skydock:engines", "skydock:fuel_bunkers", "skydock:oil_tanks",
            "skydock:crystal_racks", "skydock:engine_controllers", "skydock:engine_bodies");
    private static final Map<EngineDesign, Block> CONTROLLER_STAND_INS = new HashMap<>();
    static { BuiltInStandIns.CONTROLLERS.forEach((block, design) -> CONTROLLER_STAND_INS.put(design, block)); }

    /** One pattern cell: its palette text, parsed id and authored properties, its flag, and its parsed state for a vanilla block. */
    private record Cell(String text, String id, Map<String, String> props, boolean flagged, BlockState vanilla) {
        boolean skydock() { return id.startsWith(SKYDOCK); }
        Direction facing(Direction fallback) {
            Direction d = Direction.byName(props.getOrDefault("facing", ""));
            return d == null ? fallback : d;
        }
        boolean arm(Direction d) {
            if (vanilla != null) {
                var property = switch (d) {
                    case NORTH -> CrossCollisionBlock.NORTH;
                    case EAST -> CrossCollisionBlock.EAST;
                    case SOUTH -> CrossCollisionBlock.SOUTH;
                    case WEST -> CrossCollisionBlock.WEST;
                    default -> null;
                };
                return property != null && vanilla.hasProperty(property) && vanilla.getValue(property);
            }
            return "true".equals(props.get(d.getSerializedName()));
        }
        EngineDesign body() { return id.startsWith(SKYDOCK) ? EngineDesign.byId(id.substring(SKYDOCK.length())).orElse(null) : null; }
        EngineShape.Cell shapeCell() {
            EngineDesign design = body();
            if (design == null) return null;
            try {
                int index = Integer.parseInt(props.getOrDefault("cell", ""));
                List<EngineShape.Cell> cells = EngineShape.of(design).cells();
                return index >= 0 && index < cells.size() ? cells.get(index) : null;
            } catch (NumberFormatException e) { return null; }
        }
        EngineDesign controllerDesign() {
            Era era = CONTROLLER_ERA.get(id);
            if (era == null) return null;
            try { return EngineDesign.forController(era, Integer.parseInt(props.getOrDefault("formed", "0"))); }
            catch (NumberFormatException e) { return null; }
        }
        boolean pane() {
            return id.equals("minecraft:glass_pane") || id.equals("minecraft:iron_bars") || id.startsWith("minecraft:") && id.endsWith("_stained_glass_pane");
        }
        boolean fence() { return in(id, "minecraft:fences"); }
    }

    // ---- The audit of one pattern ----

    private static final class Hull {
        final String id;
        final JsonObject json;
        final List<String> problems = new ArrayList<>();
        final Map<BlockPos, Cell> cells = new LinkedHashMap<>();
        DockTier tier = DockTier.SCOUT;
        ShipPattern.Unlock unlock = ShipPattern.Unlock.NONE;
        int minX, minY, minZ, maxX = -1, maxY = -1, maxZ = -1;
        List<Engine> engines = List.of();
        final Map<NozzleJob, Integer> nozzles = new EnumMap<>(NozzleJob.class);
        double thrust, topSpeed;
        final Audit audit;

        Hull(String id, JsonObject json) {
            this.id = id;
            this.json = json;
            for (NozzleJob job : NozzleJob.values()) nozzles.put(job, 0);
            parse();
            unlockRule();
            paletteRule();
            decorationRule();
            capRule();
            launchRule();
            core();
            placementRule();
            connectivityRule();
            engineRule();
            accessRule();
            Map<BlockPos, BlockState> standIns = standIns();
            neighbourRule(standIns);
            pairRule();
            supportRule();
            rampRule();
            langRule();
            nozzleRule(standIns);
            fuelRule();
            twinRule();
            audit = count();
        }

        void problem(String tag, String text) { problems.add(tag + ": " + id + " " + text); }

        Map<BlockPos, String> texts() {
            Map<BlockPos, String> out = new LinkedHashMap<>();
            cells.forEach((p, c) -> out.put(p, c.text));
            return Collections.unmodifiableMap(out);
        }

        List<BlockPos> find(String selector) {
            List<BlockPos> found = new ArrayList<>();
            cells.forEach((p, c) -> { if (matches(c, selector)) found.add(p); });
            return found;
        }

        boolean visible(boolean fuelOil) {
            if (unlock != ShipPattern.Unlock.NONE) return false;
            return fuelOil ? !json.has("steam_twin_of") : find(SKYDOCK + "turbine_engine_controls").isEmpty();
        }

        void parse() {
            String tierKey = json.has("tier") && json.get("tier").isJsonPrimitive() ? json.get("tier").getAsString() : null;
            DockTier found = null;
            for (DockTier t : DockTier.values()) if (t.key().equals(tierKey)) found = t;
            if (found == null) problem("format", "has no known tier: " + json.get("tier"));
            else tier = found;
            Map<Character, String> palette = new HashMap<>();
            if (json.has("palette") && json.get("palette").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("palette").entrySet()) {
                    if (e.getKey().length() != 1 || e.getKey().equals(".") || e.getKey().equals(" ") || !e.getValue().isJsonPrimitive())
                        problem("format", "palette entry '" + e.getKey() + "' is not one character naming a state");
                    else palette.put(e.getKey().charAt(0), e.getValue().getAsString());
                }
            } else problem("format", "has no palette object");
            Set<Character> flagged = new HashSet<>();
            if (json.has("decorations")) for (JsonElement e : json.getAsJsonArray("decorations")) {
                String key = e.isJsonPrimitive() ? e.getAsString() : "";
                if (key.length() != 1 || !palette.containsKey(key.charAt(0))) problem("format", "decoration '" + key + "' is not a palette key");
                else flagged.add(key.charAt(0));
            }
            Map<String, BlockState> parsed = new HashMap<>();
            if (!json.has("layers") || !json.get("layers").isJsonArray()) { problem("format", "has no layers"); return; }
            JsonArray layers = json.getAsJsonArray("layers");
            for (int y = 0; y < layers.size(); y++) {
                JsonArray rows = layers.get(y).getAsJsonArray();
                for (int z = 0; z < rows.size(); z++) {
                    String row = rows.get(z).getAsString();
                    for (int x = 0; x < row.length(); x++) {
                        char c = row.charAt(x);
                        if (c == '.' || c == ' ') continue;
                        String text = palette.get(c);
                        if (text == null) { problem("format", "uses unknown palette character '" + c + "' at " + new BlockPos(x, y, z)); continue; }
                        BlockState vanilla = null;
                        if (text.startsWith("minecraft:")) {
                            vanilla = parsed.computeIfAbsent(text, t -> { try { return PatternJson.state(t); } catch (RuntimeException ex) { return Blocks.VOID_AIR.defaultBlockState(); } });
                            if (vanilla.is(Blocks.VOID_AIR)) vanilla = null;
                        }
                        cells.put(new BlockPos(x, y, z), new Cell(text, idOf(text), props(text), flagged.contains(c), vanilla));
                    }
                }
            }
        }

        void unlockRule() {
            if (!json.has("unlock")) return;
            JsonElement value = json.get("unlock");
            String text = value.isJsonPrimitive() ? value.getAsString() : value.toString();
            boolean string = value.isJsonPrimitive() && value.getAsJsonPrimitive().isString();
            if (string && (text.equals("shop") || text.equals("prize") || text.equals("npc"))) unlock = ShipPattern.Unlock.parse(text);
            else problem("unlock", "has unlock " + value + "; the loader takes only \"shop\", \"prize\" or \"npc\" and drops the file");
        }

        void paletteRule() {
            Set<String> seen = new HashSet<>();
            for (Cell cell : cells.values()) {
                if (!seen.add(cell.text)) continue;
                if ("true".equals(cell.props.get("waterlogged"))) problem("palette", cell.text + " is waterlogged");
                if (cell.id.startsWith("minecraft:")) {
                    if (cell.vanilla == null) problem("palette", cell.text + " does not parse");
                    else if (Item.byBlock(cell.vanilla.getBlock()) == Items.AIR) problem("palette", cell.text + " has no item form");
                } else if (cell.skydock()) {
                    String path = cell.id.substring(SKYDOCK.length());
                    Map<String, Set<String>> named = blockstate(path);
                    if (named == null) { problem("palette", cell.text + " has no blockstate file"); continue; }
                    if (!in(cell.id, "skydock:engine_bodies") && !Files.exists(RESOURCES.resolve("assets/skydock/models/item/" + path + ".json")))
                        problem("palette", cell.text + " has no item model, so no item form");
                    for (Map.Entry<String, String> e : cell.props.entrySet()) {
                        if (e.getKey().equals("waterlogged") && e.getValue().equals("false")) continue;
                        Set<String> values = named.get(e.getKey());
                        if (values == null) { problem("palette", cell.text + " names property " + e.getKey() + ", which its blockstate file never names"); continue; }
                        boolean booleans = Set.of("true", "false").containsAll(values);
                        boolean ok = booleans ? e.getValue().equals("true") || e.getValue().equals("false") : values.contains(e.getValue());
                        if (!ok) problem("palette", cell.text + " sets " + e.getKey() + "=" + e.getValue() + ", not one of " + values);
                    }
                } else problem("palette", cell.text + " is neither a minecraft: nor a skydock: block");
            }
        }

        void decorationRule() {
            Set<String> seen = new HashSet<>();
            for (Cell cell : cells.values())
                if (cell.flagged && seen.add(cell.text) && !in(cell.id, "skydock:decorations"))
                    problem("decoration flag", cell.text + " is flagged but is not in #skydock:decorations");
        }

        void capRule() {
            int cap = MASS.caps.getOrDefault(tier.key(), tier.defaultCap);
            if (cells.size() > cap) problem("cap", "has " + cells.size() + " cells, over the " + tier.key() + " cap of " + cap);
        }

        void launchRule() {
            cells.forEach((p, c) -> {
                if (in(c.id, "skydock:forbidden")) problem("launch", c.id + " at " + p + " is in #skydock:forbidden, so the dock refuses to launch");
                if (in(c.id, "skydock:not_ship")) problem("launch", c.id + " at " + p + " is in #skydock:not_ship, so the scan skips it and the hull splits");
            });
        }

        void core() {
            boolean any = false;
            for (Map.Entry<BlockPos, Cell> e : cells.entrySet()) {
                if (e.getValue().flagged) continue;
                BlockPos p = e.getKey();
                if (!any) { minX = maxX = p.getX(); minY = maxY = p.getY(); minZ = maxZ = p.getZ(); any = true; }
                minX = Math.min(minX, p.getX()); minY = Math.min(minY, p.getY()); minZ = Math.min(minZ, p.getZ());
                maxX = Math.max(maxX, p.getX()); maxY = Math.max(maxY, p.getY()); maxZ = Math.max(maxZ, p.getZ());
            }
        }

        boolean hasCore() { return maxX >= minX; }
        AABB coreBounds() { return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1); }

        void placementRule() {
            cells.forEach((p, c) -> {
                if (p.getX() >= tier.width || p.getY() >= tier.height || p.getZ() >= tier.length)
                    problem("placement", c.id + " at " + p + " lies outside the " + tier.key() + " dock interior");
            });
            if (!hasCore()) { problem("placement", "has no unflagged cells"); return; }
            int width = maxX - minX + 1, centred = (tier.width - width) / 2;
            if (minY != 0) problem("placement", "core starts at y " + minY + ", not 0");
            if (minZ != 3) problem("placement", "core starts at z " + minZ + ", not 3");
            if (minX != centred) problem("placement", "core starts at x " + minX + ", not " + centred + " (centred in the " + tier.width + "-wide dock)");
            cells.forEach((p, c) -> {
                if (!c.flagged) return;
                if (p.getX() < minX || p.getX() > maxX || p.getZ() < minZ || p.getZ() > maxZ || p.getY() > maxY + 1)
                    problem("placement", "decoration " + c.id + " at " + p + " lies outside the core's footprint or more than one block above it");
            });
        }

        void connectivityRule() {
            List<BlockPos> helms = find(SKYDOCK + "helm");
            if (helms.size() != 1) problem("connectivity", "has " + helms.size() + " helms, not exactly one");
            for (BlockPos h : helms) if (cells.get(h).flagged) problem("connectivity", "helm at " + h + " is decoration-flagged, so outside the core");
            Set<BlockPos> core = new HashSet<>();
            cells.forEach((p, c) -> { if (!c.flagged) core.add(p); });
            if (!core.isEmpty() && reach(core) != core.size()) problem("connectivity", "core is not face-connected: " + reach(core) + " of " + core.size() + " cells reached");
            if (!cells.isEmpty() && reach(cells.keySet()) != cells.size())
                problem("connectivity", "hull is not face-connected: " + reach(cells.keySet()) + " of " + cells.size() + " cells reached");
        }

        private static int reach(Set<BlockPos> set) {
            BlockPos start = set.iterator().next();
            Set<BlockPos> seen = new HashSet<>(List.of(start));
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                for (Direction d : Direction.values()) {
                    BlockPos n = p.relative(d);
                    if (set.contains(n) && seen.add(n)) queue.add(n);
                }
            }
            return seen.size();
        }

        void engineRule() {
            List<Engine> whole = new ArrayList<>();
            Map<BlockPos, Integer> claims = new HashMap<>();
            for (Map.Entry<BlockPos, Cell> e : cells.entrySet()) {
                Cell c = e.getValue();
                BlockPos at = e.getKey();
                if (in(c.id, "skydock:engine_parts")) problem("engine", c.id + " at " + at + " is an engine part that has not formed");
                if (!in(c.id, "skydock:engine_controllers")) continue;
                int formed;
                try { formed = Integer.parseInt(c.props.getOrDefault("formed", "0")); } catch (NumberFormatException ex) { formed = 0; }
                if (formed <= 0) { problem("engine", c.id + " at " + at + " is not formed"); continue; }
                EngineDesign design = c.controllerDesign();
                if (design == null) { problem("engine", c.id + " at " + at + " formed=" + formed + " is no design"); continue; }
                Direction facing = c.facing(null);
                if (facing == null || !facing.getAxis().isHorizontal()) { problem("engine", c.id + " at " + at + " has no horizontal facing"); continue; }
                boolean ok = true;
                if (c.flagged) { problem("engine", c.id + " at " + at + " is decoration-flagged"); ok = false; }
                EngineShape shape = EngineShape.of(design);
                for (EngineShape.Cell sc : shape.cells()) {
                    if (sc.role() == EngineShape.Role.CONTROLLER) continue;
                    BlockPos pos = shape.world(at, facing, sc);
                    Cell b = cells.get(pos);
                    boolean matches = b != null && b.id.equals(SKYDOCK + design.id()) && String.valueOf(sc.index()).equals(b.props.get("cell"))
                            && facing.getSerializedName().equals(b.props.get("facing"));
                    if (!matches) {
                        problem("engine", design.id() + " at " + at + " lacks cell " + sc.index() + " at " + pos + (b == null ? " (empty)" : " (holds " + b.text + ")"));
                        ok = false;
                        continue;
                    }
                    claims.merge(pos, 1, Integer::sum);
                    if (b.flagged) { problem("engine", design.id() + " cell " + sc.index() + " at " + pos + " is decoration-flagged"); ok = false; }
                }
                if (ok) whole.add(new Engine(design, at.immutable(), facing));
            }
            cells.forEach((p, c) -> {
                if (!in(c.id, "skydock:engine_bodies")) return;
                int n = claims.getOrDefault(p, 0);
                if (n != 1) problem("engine", c.text + " at " + p + " belongs to " + n + " formed engines, not one");
            });
            whole.sort((a, b) -> a.controller().compareTo(b.controller()));
            engines = List.copyOf(whole);
        }

        /** Registry F11, as the built-ins pin it: the crew stand in front of the controller to open its screen and refuel it. */
        void accessRule() {
            for (Engine e : engines) {
                BlockPos front = e.controller().relative(e.facing());
                if (cells.containsKey(front)) problem("access", e.design().id() + " controller at " + e.controller() + " has " + cells.get(front).id + " in front of it at " + front);
                if (cells.containsKey(front.above())) problem("access", e.design().id() + " controller at " + e.controller() + " has no headroom at " + front.above());
                Cell floor = cells.get(front.below());
                if (floor == null || floor.flagged) problem("access", e.design().id() + " controller at " + e.controller() + " has no floor at " + front.below());
            }
        }

        /** Each cell as the drive flood sees it: whole engines' controllers, body cells, ducts and jets as their stand-ins, anything else stone. */
        Map<BlockPos, BlockState> standIns() {
            Map<BlockPos, Engine> controllers = new HashMap<>();
            for (Engine e : engines) controllers.put(e.controller(), e);
            Map<BlockPos, BlockState> out = new HashMap<>();
            cells.forEach((p, c) -> out.put(p, standIn(c, controllers.get(p))));
            return out;
        }

        private static BlockState standIn(Cell c, Engine engine) {
            if (engine != null)
                return CONTROLLER_STAND_INS.get(engine.design()).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, engine.facing());
            EngineShape.Cell shapeCell = c.shapeCell();
            if (shapeCell != null && shapeCell.role() != EngineShape.Role.CONTROLLER)
                return BuiltInStandIns.BODIES.get(c.body().era()).get(shapeCell.role()).defaultBlockState();
            Era era = DUCT_ERA.get(c.id);
            if (era != null) return BuiltInStandIns.DUCTS.get(era).defaultBlockState();
            era = JET_ERA.get(c.id);
            if (era != null) return BuiltInStandIns.JETS.get(era).defaultBlockState().setValue(BlockStateProperties.FACING, c.facing(Direction.NORTH));
            return Blocks.STONE.defaultBlockState();
        }

        /**
         * Arms that assembly places as authored (it places with {@code UPDATE_KNOWN_SHAPE}), so the preview and the first ticks show them
         * as written; railings are left to the refresh, conduits, ducts and smokestacks are judged anyway.
         */
        void neighbourRule(Map<BlockPos, BlockState> standIns) {
            BlockState air = Blocks.AIR.defaultBlockState();
            cells.forEach((p, c) -> {
                if (c.id.equals(SKYDOCK + "lift_cell")) {
                    for (Direction d : Direction.values()) {
                        Cell n = cells.get(p.relative(d));
                        arm(p, c, d, n != null && n.id.equals(SKYDOCK + "lift_cell"));
                    }
                } else if (c.id.equals(SKYDOCK + "brass_conduit")) {
                    for (Direction d : Direction.values()) {
                        Cell n = cells.get(p.relative(d));
                        arm(p, c, d, n != null && (n.id.equals(c.id) || CONDUIT_JOIN_TAGS.stream().anyMatch(t -> in(n.id, t))));
                    }
                } else if (in(c.id, "skydock:ducts")) {
                    for (Direction d : Direction.values())
                        arm(p, c, d, DriveNetworks.joins(standIns.get(p), d, standIns.getOrDefault(p.relative(d), air), BuiltInStandIns.KINDS));
                } else if (c.id.equals(SKYDOCK + "smokestack")) {
                    Cell above = cells.get(p.above());
                    arm(p, c, Direction.UP, above != null && above.id.equals(c.id));
                } else if (c.fence() || c.pane()) fenceArms(p, c);
            });
        }

        private void arm(BlockPos p, Cell c, Direction d, boolean expected) {
            if (c.arm(d) != expected) problem("neighbour", c.id + " at " + p + " has " + d.getSerializedName() + "=" + c.arm(d) + ", expected " + expected);
        }

        private void fenceArms(BlockPos p, Cell c) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Cell n = cells.get(p.relative(d));
                boolean arm = c.arm(d);
                if (n == null) {
                    if (arm) problem("neighbour", c.id + " at " + p + " arms " + d.getSerializedName() + " into an empty cell");
                    continue;
                }
                boolean paired = c.pane() && n.pane() || c.fence() && n.fence() && in(c.id, "minecraft:wooden_fences") == in(n.id, "minecraft:wooden_fences");
                if (paired) {
                    if (!arm) problem("neighbour", c.id + " at " + p + " does not arm " + d.getSerializedName() + " toward " + n.id);
                    continue;
                }
                if (c.vanilla == null || n.vanilla == null) continue;   // a railing's other arms, and arms toward Skydock blocks, are not judged
                Direction face = d.getOpposite();
                boolean sturdy = n.vanilla.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face);
                boolean expected = c.vanilla.getBlock() instanceof FenceBlock fence ? fence.connectsTo(n.vanilla, sturdy, face)
                        : c.vanilla.getBlock() instanceof IronBarsBlock bars && bars.attachsTo(n.vanilla, sturdy);
                if (arm != expected) problem("neighbour", c.id + " at " + p + " has " + d.getSerializedName() + "=" + arm + " toward " + n.text + ", vanilla resolves " + expected);
            }
        }

        void pairRule() {
            cells.forEach((p, c) -> {
                if (c.vanilla == null) return;
                if (c.vanilla.getBlock() instanceof BedBlock) {
                    Direction facing = c.vanilla.getValue(BedBlock.FACING);
                    boolean foot = c.vanilla.getValue(BedBlock.PART) == BedPart.FOOT;
                    BlockPos other = foot ? p.relative(facing) : p.relative(facing.getOpposite());
                    Cell o = cells.get(other);
                    boolean ok = o != null && o.vanilla != null && o.vanilla.is(c.vanilla.getBlock()) && o.vanilla.getValue(BedBlock.FACING) == facing
                            && o.vanilla.getValue(BedBlock.PART) == (foot ? BedPart.HEAD : BedPart.FOOT);
                    if (!ok) problem("pair", c.text + " at " + p + " has no " + (foot ? "head" : "foot") + " at " + other);
                } else if (c.vanilla.getBlock() instanceof DoorBlock) {
                    boolean lower = c.vanilla.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
                    BlockPos other = lower ? p.above() : p.below();
                    Cell o = cells.get(other);
                    boolean ok = o != null && o.vanilla != null && o.vanilla.is(c.vanilla.getBlock())
                            && o.vanilla.getValue(DoorBlock.FACING) == c.vanilla.getValue(DoorBlock.FACING)
                            && o.vanilla.getValue(DoorBlock.HINGE) == c.vanilla.getValue(DoorBlock.HINGE)
                            && o.vanilla.getValue(DoorBlock.HALF) == (lower ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
                    if (!ok) problem("pair", c.text + " at " + p + " has no matching " + (lower ? "upper" : "lower") + " half at " + other);
                }
            });
        }

        private boolean sturdy(Cell c, Direction face) {
            if (c == null) return false;
            if (c.vanilla != null) return c.vanilla.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face);
            return FULL_CUBES.contains(c.id);
        }

        /** Registry F12: a rope ladder hangs from a ladder above or a sturdy face, as {@code RopeLadderBlock.canSurvive}; a carpet needs a block below. */
        void supportRule() {
            cells.forEach((p, c) -> {
                if (c.id.equals(SKYDOCK + "rope_ladder")) {
                    Direction facing = c.facing(Direction.NORTH);
                    Cell above = cells.get(p.above()), behind = cells.get(p.relative(facing.getOpposite()));
                    boolean ok = above != null && above.id.equals(c.id) || sturdy(above, Direction.DOWN) || sturdy(behind, facing);
                    if (!ok) problem("support", "rope ladder at " + p + " hangs from no ladder and no sturdy face, so it drops at the first update");
                } else if (in(c.id, "minecraft:wool_carpets") && !cells.containsKey(p.below()))
                    problem("support", c.id + " at " + p + " lies over air, so it pops off at the first update");
            });
        }

        void rampRule() {
            cells.forEach((p, c) -> {
                if (!c.id.equals(SKYDOCK + "boarding_ramp")) return;
                Direction facing = c.facing(Direction.NORTH);
                for (int k = 1; k <= 12; k++) {
                    BlockPos tread = p.relative(facing, k).below(k / 2);
                    if (cells.containsKey(tread)) { problem("ramp", "boarding ramp at " + p + " meets its own hull at tread " + k + " (" + tread + ")"); return; }
                }
            });
        }

        void langRule() {
            for (String key : List.of("name", "description")) {
                String value = json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : null;
                if (value == null || !LANG.contains(value)) problem("lang", key + " " + value + " is not a key in en_us.json");
            }
        }

        void nozzleRule(Map<BlockPos, BlockState> standIns) {
            DriveNetworks networks = hasCore() ? DriveNetworks.build(standIns, p -> standIns.getOrDefault(p, Blocks.AIR.defaultBlockState()),
                    coreBounds(), BuiltInStandIns.KINDS) : DriveNetworks.NONE;
            Map<BlockPos, DriveNetworks.Nozzle> reached = new HashMap<>();
            for (DriveNetworks.Network n : networks.networks()) for (DriveNetworks.Nozzle z : n.nozzles()) reached.put(z.cell(), z);
            Set<BlockPos> passing = new HashSet<>();
            cells.forEach((p, c) -> {
                if (!in(c.id, "skydock:nozzles")) return;
                Direction facing = c.facing(Direction.NORTH);
                boolean ok = true;
                if (c.flagged) { problem("nozzle", c.id + " at " + p + " is decoration-flagged"); ok = false; }
                for (int k = 1; ; k++) {
                    BlockPos q = p.relative(facing, k);
                    if (q.getX() < -1 || q.getY() < -1 || q.getZ() < -1 || q.getX() > tier.width || q.getY() > tier.height || q.getZ() > tier.length) break;
                    if (cells.containsKey(q)) {
                        problem("nozzle", c.id + " at " + p + " blows " + facing.getSerializedName() + " into " + cells.get(q).id + " at " + q + ", not open air");
                        ok = false;
                        break;
                    }
                }
                DriveNetworks.Nozzle z = reached.get(p);
                if (z == null) { problem("nozzle", c.id + " at " + p + " is reached by no duct from a formed engine of its era"); ok = false; }
                else if (z.job() == NozzleJob.SIDE && !z.offCentre()) {
                    problem("nozzle", c.id + " at " + p + " is a side jet less than a quarter of the length from the core's middle row");
                    ok = false;
                }
                if (ok) {
                    passing.add(p.immutable());
                    nozzles.merge(NozzleJob.of(facing), 1, Integer::sum);
                }
            });
            Map<BlockPos, EngineDesign> designs = new HashMap<>();
            for (Engine e : engines) designs.put(e.controller(), e.design());
            double multiblock = 0;
            for (DriveNetworks.Network n : networks.networks()) {
                double engineThrust = 0, capacity = 0;
                for (BlockPos e : n.engines()) engineThrust += designs.get(e).thrust();
                for (DriveNetworks.Nozzle z : n.nozzles()) if (z.job() == NozzleJob.MAIN && passing.contains(z.cell())) capacity += z.capacity();
                multiblock += Vectoring.forward(engineThrust, capacity);
            }
            double old = 0, best = 0;
            for (Cell c : cells.values()) {
                if (in(c.id, "skydock:engines")) {
                    EngineTier t = OLD_ENGINES.getOrDefault(c.id, EngineTier.BRASS);
                    old += t.thrustMultiplier;
                    best = Math.max(best, t.maxSpeed);
                }
                EngineDesign design = c.controllerDesign();
                if (design != null) best = Math.max(best, design.maxSpeed());
            }
            thrust = old + multiblock;
            topSpeed = 20 * Vectoring.topSpeed(old, multiblock, best, mass());
        }

        void fuelRule() {
            Set<Era> eras = new HashSet<>();
            for (Engine e : engines) eras.add(e.design().era());
            for (Era era : eras) {
                boolean aboard = cells.values().stream().anyMatch(c -> !c.flagged && in(c.id, STORE_TAG.get(era)));
                if (!aboard) problem("fuel store", "has a formed " + era.name().toLowerCase(Locale.ROOT) + " engine but no #" + STORE_TAG.get(era) + " cell");
            }
        }

        void twinRule() {
            if (!find(SKYDOCK + "turbine_engine_controls").isEmpty() && json.has("steam_twin_of"))
                problem("twin", "is a steam twin but carries a turbine engine controller");
            if (!json.has("steam_twin_of")) return;
            JsonElement value = json.get("steam_twin_of");
            ResourceLocation original = value.isJsonPrimitive() ? ResourceLocation.tryParse(value.getAsString()) : null;
            if (original == null || !original.getNamespace().equals("skydock")) {
                problem("twin", "steam_twin_of " + value + " is not a skydock: pattern id");
                return;
            }
            if (!id.equals(original.getPath() + "_steam")) problem("twin", "is not named " + original.getPath() + "_steam after its original");
            Path file = PATTERNS.resolve(original.getPath() + ".json");
            if (!Files.exists(file)) { problem("twin", "names " + original + ", which has no pattern file"); return; }
            JsonObject other = readJson(file);
            if (!String.valueOf(other.get("tier")).equals(String.valueOf(json.get("tier")))) problem("twin", "tier differs from " + original + "'s " + other.get("tier"));
            if (!String.valueOf(other.get("unlock")).equals(String.valueOf(json.get("unlock")))) problem("twin", "unlock differs from " + original + "'s " + other.get("unlock"));
            if (new Hull(original.getPath(), other, true).find(SKYDOCK + "turbine_engine_controls").isEmpty())
                problem("twin", "names " + original + ", which carries no turbine engine controller to replace");
        }

        /** Parses only, for the twin rule's look at the original. */
        private Hull(String id, JsonObject json, boolean parseOnly) {
            this.id = id;
            this.json = json;
            parse();
            audit = null;
        }

        private boolean decorative(Cell c) { return c.flagged || in(c.id, "skydock:decorations"); }

        double mass() {
            double mass = 0;
            for (Cell c : cells.values()) if (!decorative(c)) mass += MASS.blocks.getOrDefault(c.id, MASS.defaultMass);
            return mass;
        }

        Audit count() {
            int structural = 0, liftSources = 0, engineCount = 0, helms = 0, clamps = 0;
            double mass = 0, lift = 0;
            Map<HullStats.Part, Integer> parts = new EnumMap<>(HullStats.Part.class);
            for (HullStats.Part part : HullStats.Part.values()) parts.put(part, 0);
            for (Cell c : cells.values()) {
                if (c.id.equals(SKYDOCK + "helm")) helms++;
                if (c.id.equals(SKYDOCK + "mooring_clamp")) clamps++;
                EngineDesign design = c.controllerDesign();
                if (in(c.id, "skydock:engines") || design != null) engineCount++;
                if (decorative(c)) continue;
                mass += MASS.blocks.getOrDefault(c.id, MASS.defaultMass);
                double cellLift = MASS.lift.containsKey(c.id) ? MASS.lift.get(c.id) : in(c.id, "skydock:lift_cells") ? MASS.liftPerCell : 0;
                lift += cellLift;
                if (cellLift > 0) liftSources++;
                if (in(c.id, "skydock:engine_bodies") || design != null) continue;
                structural++;
                for (HullStats.Part part : HullStats.Part.values())
                    if (in(c.id, part.tag().location().toString())) parts.merge(part, 1, Integer::sum);
            }
            int width = hasCore() ? maxX - minX + 1 : 0, height = hasCore() ? maxY - minY + 1 : 0, length = hasCore() ? maxZ - minZ + 1 : 0;
            return new Audit(id, tier, unlock, cells.size(), structural, mass, lift, liftSources, engineCount, helms, clamps,
                    Collections.unmodifiableMap(parts), width, height, length, List.copyOf(problems));
        }
    }
}
