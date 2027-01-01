package dev.skydock.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pattern audit on a small clean hull, and one change per rule that the audit must catch. */
class PatternAuditTest {
    private static final Map<Character, String> PALETTE = Map.of('p', "minecraft:spruce_planks",
            'L', "skydock:lift_cell[down=false,east=false,north=false,south=false,up=false,west=false]", 'h', "skydock:helm[facing=south]",
            'e', "skydock:engine[facing=north]", 'c', "skydock:mooring_clamp[facing=north]", 'l', "skydock:brass_lantern");
    private static final String[][] LAYERS = {{"ppp", "pLp", "ppp"}, {".h.", ".e.", ".c."}, {".l.", "", ""}};
    static final List<Character> LANTERN = List.of('l');

    /** Pads each row with 14 leading dots and prepends three empty rows; name and description reuse the brig freighter's keys. */
    static JsonObject hull(Map<Character, String> palette, List<Character> decorations, String[][] layers) {
        JsonObject json = new JsonObject();
        json.addProperty("name", "pattern.skydock.brig_freighter.name");
        json.addProperty("description", "pattern.skydock.brig_freighter.description");
        json.addProperty("tier", "scout");
        JsonObject entries = new JsonObject();
        for (Map.Entry<Character, String> e : new TreeMap<>(palette).entrySet()) entries.addProperty(e.getKey().toString(), e.getValue());
        json.add("palette", entries);
        JsonArray flagged = new JsonArray();
        for (char c : decorations) flagged.add(String.valueOf(c));
        json.add("decorations", flagged);
        JsonArray out = new JsonArray();
        for (String[] layer : layers) {
            JsonArray rows = new JsonArray();
            for (int i = 0; i < 3; i++) rows.add("");
            for (String row : layer) rows.add(".".repeat(14) + row);
            out.add(rows);
        }
        json.add("layers", out);
        return json;
    }

    static boolean has(PatternAudit.Audit a, String tag) { return a.problems().stream().anyMatch(p -> p.startsWith(tag + ": ")); }

    /** The clean palette with {@code extra} added or replacing entries, audited as "tiny". */
    static PatternAudit.Audit tiny(Map<Character, String> extra, List<Character> decorations, String[][] layers) {
        Map<Character, String> palette = new HashMap<>(PALETTE);
        palette.putAll(extra);
        return PatternAudit.audit("tiny", hull(palette, decorations, layers));
    }

    /** The clean hull with layer 1 replaced, the usual way to drop one block onto the deck at x 14-16. */
    static String[][] deck(String... layer1) { return new String[][] {LAYERS[0], layer1, LAYERS[2]}; }

    @Test void aCleanHullHasNoProblemsAndCountsAsTheDockDoes() {
        PatternAudit.Audit a = PatternAudit.audit("tiny", hull(PALETTE, List.of('l'), LAYERS));
        assertEquals(List.of(), a.problems());
        assertEquals(13, a.cells()); assertEquals(12, a.structural()); assertEquals(195, a.mass()); assertEquals(1000, a.lift());
        assertEquals(1, a.liftSources()); assertEquals(1, a.engines()); assertEquals(1, a.helms()); assertEquals(1, a.clamps());
        assertEquals(List.of(3, 2, 3), List.of(a.width(), a.height(), a.length()));
    }

    @Test void paletteEntriesTheGameCannotReadAreProblems() {
        for (String bad : List.of("skydock:helm[facing=up]", "skydock:no_such_block", "skydock:brass_conduit_glow", "skydock:propeller",
                "minecraft:oak_stairs[facing=sideways]", "minecraft:oak_stairs[waterlogged=true]")) {
            Map<Character, String> palette = new HashMap<>(PALETTE);
            palette.put('x', bad);
            PatternAudit.Audit a = PatternAudit.audit("tiny", hull(palette, List.of('l'), new String[][] {LAYERS[0], {"xh.", ".e.", ".c."}, LAYERS[2]}));
            assertTrue(has(a, "palette"), bad + " -> " + a.problems());
        }
    }

    /** The game reads every palette entry, used or not, and drops the whole file over one it does not know. */
    @Test void aPaletteEntryNothingUsesIsReadToo() {
        for (String bad : List.of("skydock:no_such_block", "minecraft:no_such_block"))
            assertTrue(has(tiny(Map.of('x', bad), LANTERN, LAYERS), "palette"), bad);
        assertEquals(List.of(), tiny(Map.of('x', "minecraft:oak_planks"), LANTERN, LAYERS).problems());
    }

    /** A layer, a row or a cell past the dock's size drops the file even where it holds nothing. */
    @Test void nothingReachesPastTheDock() {
        JsonObject tall = hull(PALETTE, LANTERN, LAYERS), lengthy = hull(PALETTE, LANTERN, LAYERS), wide = hull(PALETTE, LANTERN, LAYERS);
        while (tall.getAsJsonArray("layers").size() <= DockTier.SCOUT.height) tall.getAsJsonArray("layers").add(new JsonArray());
        while (lengthy.getAsJsonArray("layers").get(0).getAsJsonArray().size() <= DockTier.SCOUT.length) lengthy.getAsJsonArray("layers").get(0).getAsJsonArray().add("");
        wide.getAsJsonArray("layers").get(0).getAsJsonArray().set(0, new JsonPrimitive(".".repeat(DockTier.SCOUT.width + 1)));
        for (JsonObject json : List.of(tall, lengthy, wide)) assertTrue(has(PatternAudit.audit("tiny", json), "format"));
    }

    @Test void unlockValuesTheLoaderRejectsAreProblems() {
        for (JsonElement value : List.of(new JsonPrimitive("none"), new JsonPrimitive("Shop"), new JsonPrimitive(3))) {
            JsonObject json = hull(PALETTE, LANTERN, LAYERS);
            json.add("unlock", value);
            PatternAudit.Audit a = PatternAudit.audit("tiny", json);
            assertTrue(has(a, "unlock"), value.toString());
            assertEquals(ShipPattern.Unlock.NONE, a.unlock());
        }
        JsonObject prize = hull(PALETTE, LANTERN, LAYERS);
        prize.addProperty("unlock", "prize");
        assertEquals(ShipPattern.Unlock.PRIZE, PatternAudit.audit("tiny", prize).unlock());
        assertEquals(ShipPattern.Unlock.NONE, tiny(Map.of(), LANTERN, LAYERS).unlock());
    }

    @Test void onlyDecorationBlocksMayBeFlagged() {
        assertTrue(has(tiny(Map.of(), List.of('l', 'c'), LAYERS), "decoration flag"));
        assertTrue(has(tiny(Map.of('n', "skydock:rope_net[facing=north]"), List.of('l', 'n'), deck("nh.", ".e.", ".c.")), "decoration flag"), "a rope net is never a decoration");
    }

    @Test void taggedDecorationsWeighNothingEvenWhenUnflagged() {
        PatternAudit.Audit a = tiny(Map.of(), List.of(), LAYERS);
        assertEquals(List.of(), a.problems()); assertEquals(195, a.mass()); assertEquals(12, a.structural());
    }

    @Test void vanillaFencesResolveThroughTheirTags() {
        String fence = "minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]";
        PatternAudit.Audit a = tiny(Map.of('f', fence), LANTERN, deck(".h.", "fe.", ".c."));
        assertEquals(List.of(), a.problems()); assertEquals(195, a.mass()); assertEquals(12, a.structural());
        assertEquals(List.of(), tiny(Map.of('f', fence), List.of('l', 'f'), deck(".h.", "fe.", ".c.")).problems(), "#minecraft:wooden_fences makes it a decoration");
        assertTrue(has(tiny(Map.of('f', fence.replace("north=false", "north=true")), LANTERN, deck(".h.", "fe.", ".c.")), "neighbour"), "an arm into air");
        assertTrue(has(tiny(Map.of('f', fence), LANTERN, deck("ph.", "fe.", ".c.")), "neighbour"), "no arm toward the plank north of it");
        assertFalse(has(tiny(Map.of('f', fence.replace("north=false", "north=true")), LANTERN, deck("ph.", "fe.", ".c.")), "neighbour"));
    }

    @Test void envelopesLiftFromTheMassFile() {
        PatternAudit.Audit a = tiny(Map.of('L', "skydock:aether_envelope"), LANTERN, LAYERS);
        assertEquals(1500, a.lift()); assertEquals(1, a.liftSources()); assertEquals(192, a.mass());
    }

    @Test void blocksThatCannotLaunchAreProblems() {
        assertTrue(has(tiny(Map.of('t', "skydock:tin_crate"), LANTERN, new String[][] {{"tpp", "pLp", "ppp"}, LAYERS[1], LAYERS[2]}), "launch"));
    }

    @Test void detachedOrSplitHullsAreProblems() {
        assertTrue(has(tiny(Map.of(), LANTERN, new String[][] {LAYERS[0], LAYERS[1], {"", "", "l.."}}), "connectivity"), "a lantern over air");
        assertTrue(has(tiny(Map.of(), LANTERN, new String[][] {LAYERS[0], LAYERS[1], {".l.", "", "..p"}}), "connectivity"), "a lone core cell");
    }

    @Test void offCentreOrLateCoresAreProblems() {
        assertTrue(has(tiny(Map.of(), LANTERN, new String[][] {{".ppp", ".pLp", ".ppp"}, {"..h.", "..e.", "..c."}, {"..l."}}), "placement"), "15 dots");
        assertTrue(has(tiny(Map.of(), LANTERN, new String[][] {{"", "ppp", "pLp", "ppp"}, {"", ".h.", ".e.", ".c."}, {"", ".l."}}), "placement"), "four empty rows");
    }

    @Test void overTheCapIsAProblem() {
        JsonObject json = hull(PALETTE, List.of(), new String[0][]);
        JsonArray layers = new JsonArray();
        for (int y = 0; y < 3; y++) {
            JsonArray rows = new JsonArray();
            for (int z = 0; z < 32; z++) rows.add(z < 3 ? "" : "p".repeat(32));
            layers.add(rows);
        }
        json.add("layers", layers);   // 3 x 29 x 32 = 2,784 planks, over the scout cap of 2,048
        assertTrue(has(PatternAudit.audit("tiny", json), "cap"));
    }

    @Test void liftCellArmsMustMatchTheirNeighbours() {
        String west = PALETTE.get('L').replace("east=false", "east=true"), east = PALETTE.get('L').replace("west=false", "west=true");
        assertTrue(has(tiny(Map.of(), LANTERN, new String[][] {{"ppp", "LLp", "ppp"}, LAYERS[1], LAYERS[2]}), "neighbour"));
        assertFalse(has(tiny(Map.of('L', west, 'M', east), LANTERN, new String[][] {{"ppp", "LMp", "ppp"}, LAYERS[1], LAYERS[2]}), "neighbour"));
    }

    @Test void railingArmsMustMeetSomething() {
        String rail = "skydock:timber_railing[east=false,north=false,south=false,waterlogged=false,west=false]";
        String south = rail.replace("south=false", "south=true"), north = rail.replace("north=false", "north=true");
        assertTrue(has(tiny(Map.of('r', north), LANTERN, deck(".h.", "re.", ".c.")), "neighbour"), "an arm into air");
        assertTrue(has(tiny(Map.of('r', south, 's', rail), LANTERN, deck(".h.", "re.", "sc.")), "neighbour"), "an arm that is not returned");
        assertFalse(has(tiny(Map.of('r', south, 's', north), LANTERN, deck(".h.", "re.", "sc.")), "neighbour"));
    }

    @Test void bedsAndDoorsNeedBothHalves() {
        String foot = "minecraft:red_bed[facing=north,occupied=false,part=foot]", head = foot.replace("part=foot", "part=head");
        assertTrue(has(tiny(Map.of('F', foot), LANTERN, deck(".h.", "Fe.", ".c.")), "pair"), "a lone foot");
        assertFalse(has(tiny(Map.of('F', foot, 'H', head), LANTERN, deck("Hh.", "Fe.", ".c.")), "pair"), "a foot with its head north of it");
        assertTrue(has(tiny(Map.of('F', foot.replace("facing=north", "facing=east"), 'H', head), LANTERN, deck("Hh.", "Fe.", ".c.")), "pair"), "a head whose foot faces east");
        String lower = "minecraft:oak_door[facing=north,half=lower,hinge=left,open=false,powered=false]";
        assertTrue(has(tiny(Map.of('D', lower), LANTERN, deck(".h.", "De.", ".c.")), "pair"), "a lone lower half");
        assertFalse(has(tiny(Map.of('D', lower, 'U', lower.replace("half=lower", "half=upper")), LANTERN, new String[][] {LAYERS[0], {".h.", "De.", ".c."}, {".l.", "U"}}), "pair"), "a door with its upper half");
    }

    @Test void ropeLaddersNeedSomethingToHangFrom() {
        assertTrue(has(tiny(Map.of('a', "skydock:rope_ladder[facing=north]"), LANTERN, deck(".h.", "ae.", ".c.")), "support"), "air above it and behind it");
        assertFalse(has(tiny(Map.of('a', "skydock:rope_ladder[facing=west]"), LANTERN, deck(".h.", "ae.", ".c.")), "support"), "hung against the engine");
        String fence = "minecraft:oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]";
        assertTrue(has(tiny(Map.of('a', "skydock:rope_ladder[facing=north]", 'f', fence), LANTERN,
                new String[][] {LAYERS[0], {".h.", "ae.", ".c."}, {".l.", "f"}}), "support"), "a fence post has no sturdy underside");
        assertFalse(has(tiny(Map.of('a', "skydock:rope_ladder[facing=north]"), LANTERN,
                new String[][] {LAYERS[0], {".h.", "ae.", ".c."}, {".l.", "p"}}), "support"), "a plank above it");
    }

    @Test void carpetsNeedACellBelow() {
        Map<Character, String> carpet = Map.of('w', "minecraft:white_carpet");
        assertFalse(has(tiny(carpet, LANTERN, deck("wh.", ".e.", ".c.")), "support"), "a carpet on the deck");
        assertTrue(has(tiny(carpet, LANTERN, new String[][] {LAYERS[0], LAYERS[1], {".l.", "", "w.."}}), "support"), "a carpet over air");
    }

    @Test void rampsNeedAClearGangway() {
        Map<Character, String> ramp = Map.of('r', "skydock:boarding_ramp[facing=north]");
        assertFalse(has(tiny(ramp, LANTERN, deck("rh.", ".e.", ".c.")), "ramp"), "a bow ramp lowers over air");
        assertTrue(has(tiny(ramp, LANTERN, deck("ph.", "re.", ".c.")), "ramp"), "a plank in front of it");
        assertTrue(has(tiny(ramp, LANTERN, deck(".h.", ".e.", "rc.")), "ramp"), "the deck plank two out and one down, under tread 2");
    }

    @Test void missingLangKeysAreProblems() {
        JsonObject json = hull(PALETTE, LANTERN, LAYERS);
        json.addProperty("name", "pattern.skydock.nope.name");
        assertTrue(has(PatternAudit.audit("tiny", json), "lang"));
    }

    @Test void selectorsMatchIdsTagsAndAuthoredProperties() {
        JsonObject json = hull(PALETTE, LANTERN, LAYERS);
        assertEquals(List.of(new BlockPos(15, 1, 3)), PatternAudit.find("tiny", json, "skydock:helm[facing=south]"));
        assertEquals(0, PatternAudit.count("tiny", json, "skydock:helm[facing=north]"));
        assertEquals(1, PatternAudit.count("tiny", json, "#skydock:engines"));
        assertEquals(8, PatternAudit.count("tiny", json, "minecraft:spruce_planks"));
        assertEquals("south", PatternAudit.property("skydock:helm[facing=south]", "facing"));
        assertEquals(null, PatternAudit.property("skydock:helm[facing=south]", "lit"));
        assertEquals("skydock:engine[facing=north]", PatternAudit.cells("tiny", json).get(new BlockPos(15, 1, 4)));
    }

    // ---- The engine hull: a 9 x 6 x 9 scout core at x 11-19, z 3-11 with one formed engine, its pipes and jets. ----

    static final BlockPos CONTROLLER = new BlockPos(15, 1, 4);
    private static final String PIPE = "skydock:steam_pipe";
    private static final String CHARACTERS = characters();

    private static String characters() {
        StringBuilder text = new StringBuilder("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789");
        for (char c = 0xC0; c <= 0x1FFF; c++) if (Character.isLetter(c)) text.append(c);
        return text.toString();
    }

    /** The hull as pattern JSON, one palette character per distinct state; {@code edit} changes the cells first. */
    static JsonObject engineHull(Consumer<Map<BlockPos, String>> edit) {
        Map<BlockPos, String> cells = new LinkedHashMap<>();
        for (int x = 11; x <= 19; x++) for (int z = 3; z <= 11; z++) cells.put(new BlockPos(x, 0, z), "minecraft:spruce_planks");
        cells.put(new BlockPos(19, 0, 11), "skydock:lift_cell[down=false,east=false,north=false,south=false,up=false,west=false]");
        cells.put(new BlockPos(11, 1, 3), "skydock:helm[facing=south]");
        cells.put(new BlockPos(19, 1, 3), "skydock:mooring_clamp[facing=north]");
        cells.put(new BlockPos(11, 1, 8), "skydock:fuel_bunker");
        fit(cells, "steam_engine_small", 10);
        edit.accept(cells);
        return write(cells);
    }

    private static JsonObject write(Map<BlockPos, String> cells) {
        Map<String, Character> keys = new LinkedHashMap<>();
        int maxX = 0, maxY = 0, maxZ = 0;
        for (Map.Entry<BlockPos, String> e : cells.entrySet()) {
            keys.computeIfAbsent(e.getValue(), t -> CHARACTERS.charAt(keys.size()));
            maxX = Math.max(maxX, e.getKey().getX()); maxY = Math.max(maxY, e.getKey().getY()); maxZ = Math.max(maxZ, e.getKey().getZ());
        }
        JsonObject json = new JsonObject();
        json.addProperty("name", "pattern.skydock.brig_freighter.name");
        json.addProperty("description", "pattern.skydock.brig_freighter.description");
        json.addProperty("tier", "scout");
        JsonObject palette = new JsonObject();
        for (Map.Entry<String, Character> e : keys.entrySet()) palette.addProperty(e.getValue().toString(), e.getKey());
        json.add("palette", palette);
        JsonArray layers = new JsonArray();
        for (int y = 0; y <= maxY; y++) {
            JsonArray rows = new JsonArray();
            for (int z = 0; z <= maxZ; z++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x <= maxX; x++) {
                    String t = cells.get(new BlockPos(x, y, z));
                    row.append(t == null ? '.' : keys.get(t));
                }
                rows.add(row.toString());
            }
            layers.add(rows);
        }
        json.add("layers", layers);
        return json;
    }

    /** Every cell of {@code design} at {@code controller}, the controller formed and unlit. */
    static void stamp(Map<BlockPos, String> cells, EngineDesign design, BlockPos controller, Direction facing) {
        EngineShape shape = EngineShape.of(design);
        String f = facing.getSerializedName();
        for (EngineShape.Cell cell : shape.cells()) {
            BlockPos pos = shape.world(controller, facing, cell);
            cells.put(pos, cell.role() == EngineShape.Role.CONTROLLER ? "skydock:steam_engine_controls[facing=" + f + ",formed=" + design.formed() + ",lit=false]"
                    : "skydock:" + design.id() + "[cell=" + cell.index() + ",facing=" + f + "]");
        }
    }

    /**
     * Clears the engine, pipes and jets and lays them again: {@code design} at {@link #CONTROLLER}, a pipe from its first outlet aft to a
     * stern jet at z = 11, and a branch across the hull at {@code sideZ} to a jet on each side face.
     */
    static void fit(Map<BlockPos, String> cells, String design, int sideZ) {
        cells.entrySet().removeIf(e -> e.getKey().getY() > 0 && (e.getValue().startsWith("skydock:steam_")));
        EngineDesign d = EngineDesign.byId(design).orElseThrow();
        stamp(cells, d, CONTROLLER, Direction.NORTH);
        EngineShape shape = EngineShape.of(d);
        BlockPos outlet = shape.cells().stream().filter(c -> c.role() == EngineShape.Role.OUTLET).map(c -> shape.world(CONTROLLER, Direction.NORTH, c))
                .findFirst().orElseThrow();
        for (BlockPos p = outlet.south(); p.getZ() < 11; p = p.south()) cells.put(p, PIPE);
        cells.put(new BlockPos(outlet.getX(), outlet.getY(), 11), "skydock:steam_jet[facing=south]");
        for (int x = 12; x <= 18; x++) cells.putIfAbsent(new BlockPos(x, 1, sideZ), PIPE);
        cells.put(new BlockPos(11, 1, sideZ), "skydock:steam_jet[facing=west]");
        cells.put(new BlockPos(19, 1, sideZ), "skydock:steam_jet[facing=east]");
        resolvePipes(cells);
    }

    /** Sets each pipe's arms toward pipes, the steam engine's outlet cells and steam jets not blowing at it. */
    static void resolvePipes(Map<BlockPos, String> cells) {
        for (Map.Entry<BlockPos, String> e : cells.entrySet()) {
            if (!e.getValue().startsWith(PIPE)) continue;
            List<String> arms = new ArrayList<>();
            for (Direction d : List.of(Direction.DOWN, Direction.EAST, Direction.NORTH, Direction.SOUTH, Direction.UP, Direction.WEST)) {
                String n = cells.get(e.getKey().relative(d));
                boolean joins = n != null && (n.startsWith(PIPE) || outlet(n)
                        || n.startsWith("skydock:steam_jet[") && !n.contains("facing=" + d.getOpposite().getSerializedName() + "]"));
                arms.add(d.getSerializedName() + "=" + joins);
            }
            e.setValue(PIPE + "[" + String.join(",", arms) + "]");
        }
    }

    private static boolean outlet(String text) {
        if (!text.startsWith("skydock:steam_engine_s") && !text.startsWith("skydock:steam_engine_m")) return false;
        EngineDesign design = EngineDesign.byId(text.substring("skydock:".length(), text.indexOf('['))).orElseThrow();
        int index = Integer.parseInt(PatternAudit.property(text, "cell"));
        return EngineShape.of(design).cells().get(index).role() == EngineShape.Role.OUTLET;
    }

    static void moveSideJets(Map<BlockPos, String> cells, int z) {
        String design = cells.values().stream().filter(t -> t.startsWith("skydock:steam_engine_s") || t.startsWith("skydock:steam_engine_m"))
                .map(t -> t.substring("skydock:".length(), t.indexOf('['))).findFirst().orElseThrow();
        fit(cells, design, z);
    }

    static void restamp(Map<BlockPos, String> cells, String design) { fit(cells, design, 10); }

    /** A second stern jet beside the first, fed from the side branch at z = 10. */
    static void addAftJet(Map<BlockPos, String> cells) {
        BlockPos first = cells.entrySet().stream().filter(e -> e.getValue().equals("skydock:steam_jet[facing=south]")).map(Map.Entry::getKey).findFirst().orElseThrow();
        cells.put(first.east(), "skydock:steam_jet[facing=south]");
        resolvePipes(cells);
    }

    @Test void aFormedEngineCountsOnceAndWeighsItsDesign() {
        JsonObject json = engineHull(cells -> {});
        PatternAudit.Audit a = PatternAudit.audit("tiny", json);
        assertEquals(List.of(), a.problems());
        assertEquals(1, a.engines());
        assertEquals(List.of("steam_engine_small"), PatternAudit.engines("tiny", json).stream().map(e -> e.design().id()).toList());
        // The rest: 80 planks 800, a lift cell 5, the helm 20, the clamp 10, the bunker 60, 10 pipes 200 and 3 jets 180.
        double rest = 800 + 5 + 20 + 10 + 60 + 200 + 180;
        assertEquals(2_400, a.mass() - rest, 24, "the engine weighs its design mass within 1%: " + a.mass());
        assertEquals(Map.of(NozzleJob.MAIN, 1, NozzleJob.REVERSE, 0, NozzleJob.SIDE, 2, NozzleJob.LIFT, 0, NozzleJob.TRIM, 0), PatternAudit.nozzles("tiny", json));
        assertEquals(2.0, PatternAudit.thrust("tiny", json), 1e-9, "one steam jet passes the small engine's whole 2.0");
        assertEquals(9.6, PatternAudit.topSpeed("tiny", json), 1e-9, "the steam small's limit, .48 x 20");
    }

    @Test void anEngineMustBeWholeAndFormed() {
        EngineShape shape = EngineShape.of(EngineDesign.byId("steam_engine_small").orElseThrow());
        BlockPos body = shape.world(CONTROLLER, Direction.NORTH, shape.cells().get(5));
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.remove(body))), "engine"), "a missing body cell");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(body, c.get(body).replace("cell=", "cell=1")))), "engine"), "a wrong cell index");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(CONTROLLER, c.get(CONTROLLER).replace("formed=1", "formed=0")))), "engine"), "an unformed controller");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(body, "skydock:boiler_plating"))), "engine"), "a loose part block");
        assertEquals(0, PatternAudit.engines("tiny", engineHull(c -> c.remove(body))).size(), "a broken engine does not count");
    }

    @Test void theCrewMustReachTheController() {
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(CONTROLLER.north(), "minecraft:spruce_planks"))), "access"), "a plank in front");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(CONTROLLER.north().above(), "skydock:brass_lantern"))), "access"), "no headroom");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.remove(CONTROLLER.north().below()))), "access"), "no floor");
    }

    @Test void jetsMustBlowOutsideAndReachAnEngine() {
        BlockPos aft = new BlockPos(15, 1, 11);
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(aft.south(2), "minecraft:spruce_planks"))), "nozzle"), "a plank on its line, two out");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(aft, c.get(aft).replace("facing=south", "facing=north")))), "nozzle"), "blowing into its own hull");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.put(aft, "skydock:exhaust_jet[facing=south]"))), "nozzle"), "an exhaust jet on a steam pipe");
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.replaceAll((p, t) -> t.startsWith("skydock:steam_pipe") ? "minecraft:spruce_planks" : t))), "nozzle"), "no pipe to an engine");
        assertEquals(0, PatternAudit.nozzles("tiny", engineHull(c -> c.put(aft, c.get(aft).replace("facing=south", "facing=north")))).get(NozzleJob.MAIN));
    }

    @Test void sideJetsAmidshipsAreProblems() {
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> moveSideJets(c, 7))), "nozzle"), "z = 7 is the core's middle row");
    }

    @Test void aMainJetCapsTheEnginesThrust() {
        JsonObject medium = engineHull(c -> restamp(c, "steam_engine_medium"));
        assertEquals(List.of(), PatternAudit.audit("tiny", medium).problems());
        assertEquals(2.0, PatternAudit.thrust("tiny", medium), 1e-9, "a 3.5 engine through one 2.0 jet");
        assertEquals(3.5, PatternAudit.thrust("tiny", engineHull(c -> { restamp(c, "steam_engine_medium"); addAftJet(c); })), 1e-9, "two jets, 4.0, pass all of it");
    }

    @Test void eachEraNeedsItsFuelStore() {
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.replaceAll((p, t) -> t.equals("skydock:fuel_bunker") ? "minecraft:spruce_planks" : t))), "fuel store"));
        assertTrue(has(PatternAudit.audit("tiny", engineHull(c -> c.replaceAll((p, t) -> t.equals("skydock:fuel_bunker") ? "skydock:oil_tank[facing=north]" : t))), "fuel store"), "an oil tank does not feed steam");
    }

    @Test void aSteamTwinMustNameATurbineOriginal() {
        JsonObject twin = engineHull(c -> {});
        twin.addProperty("steam_twin_of", "skydock:brig_freighter");
        assertTrue(has(PatternAudit.audit("brig_freighter_steam", twin), "twin"), "the brig freighter has no turbine to replace");
        assertTrue(has(PatternAudit.audit("tiny", twin), "twin"), "a twin's id is its original's plus _steam");
        JsonObject missing = engineHull(c -> {});
        missing.addProperty("steam_twin_of", "skydock:no_such_ship");
        assertTrue(has(PatternAudit.audit("no_such_ship_steam", missing), "twin"));
        JsonObject bare = engineHull(c -> {});
        bare.addProperty("steam_twin_of", "brig_freighter");
        assertTrue(has(PatternAudit.audit("brig_freighter_steam", bare), "twin"), "a bare id reads as minecraft:brig_freighter");
        assertEquals("brig_freighter", PatternAudit.steamTwinOf("brig_freighter_steam", twin));
        assertEquals(null, PatternAudit.steamTwinOf("tiny", engineHull(c -> {})));
    }

    @Test void visibilityFollowsTheFuelOilGate() {
        JsonObject steam = engineHull(c -> {});
        assertTrue(PatternAudit.visible("tiny", steam, true)); assertTrue(PatternAudit.visible("tiny", steam, false));
        JsonObject twin = engineHull(c -> {});
        twin.addProperty("steam_twin_of", "skydock:x");
        assertFalse(PatternAudit.visible("x_steam", twin, true)); assertTrue(PatternAudit.visible("x_steam", twin, false));
        JsonObject shop = engineHull(c -> {});
        shop.addProperty("unlock", "shop");
        assertFalse(PatternAudit.visible("tiny", shop, true));
    }
}
