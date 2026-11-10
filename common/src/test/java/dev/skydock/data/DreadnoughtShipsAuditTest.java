package dev.skydock.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.ship.HullStats;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The free dreadnoughts: each meets its row of the ship table, carries what its design names, and builds without changing on its own. */
class DreadnoughtShipsAuditTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final String ARK = "nomad_ark";
    private static final String LINER = "celestial_liner";

    /** The blocks ShipPartRenderers.init gives a part renderer, less the three engine controllers (counted through ENGINE_PIECES). */
    static final List<String> ANIMATED = List.of("rudder_fin", "stabiliser", "fuel_bunker", "engine_telegraph", "instrument_panel", "searchlight",
            "boarding_ramp", "running_light", "nameplate", "speed_pennant", "ships_bell", "brass_conduit", "steam_jet", "exhaust_jet", "aether_jet",
            "aether_conduit", "aether_cannon").stream().map(id -> "skydock:" + id).toList();
    /** Draws per formed engine (design §8). */
    static final int ENGINE_PIECES = 4;
    /** Mirrors ShipRenderer.MAX_PART_DRAWS: past it, the parts of a frame stop animating. */
    static final int PART_BUDGET = 200;

    /** The part draws a hull asks of one frame (Decision 12). */
    static int partDraws(String id) {
        return ANIMATED.stream().mapToInt(a -> PatternAudit.count(id, a)).sum() + ENGINE_PIECES * PatternAudit.engines(id).size();
    }

    /** What CivilShipsAuditTest.assertTable leaves out for an aether ship: three aether jets pass the drive's whole thrust, and one Crystal Rack feeds it. */
    private static void assertDrive(String id) {
        assertEquals(11.0, PatternAudit.thrust(id), 1e-9, id + " thrust");
        assertEquals(1, PatternAudit.count(id, "skydock:crystal_rack"), id + " crystal racks");
    }

    /** One mooring clamp in the first third of the core and one in the last. */
    private static void assertForeAndAftClamps(String id) {
        List<BlockPos> clamps = PatternAudit.find(id, "skydock:mooring_clamp");
        int length = PatternAudit.audit(id).length();
        assertEquals(2, clamps.size(), id + " mooring clamps");
        assertEquals(1, clamps.stream().filter(c -> c.getZ() - 3 < length / 3.0).count(), id + " has a clamp at the bow");
        assertEquals(1, clamps.stream().filter(c -> c.getZ() - 3 >= length - length / 3.0).count(), id + " has a clamp at the stern");
    }

    private static final Set<String> NEVER = Set.of("minecraft:water", "minecraft:lava", "minecraft:fire", "minecraft:soul_fire", "minecraft:campfire",
            "minecraft:soul_campfire", "minecraft:farmland", "minecraft:cauldron");

    /** Spec deviation 1: nothing in the pattern changes by itself while the dock builds it, since the build cancels on any moved block. */
    private static void assertStaysPut(String id) {
        Map<BlockPos, String> cells = PatternAudit.cells(id);
        Set<BlockPos> decorations = new HashSet<>(PatternAudit.find(id, "#skydock:decorations"));
        cells.forEach((pos, text) -> {
            assertFalse(text.contains("waterlogged=true"), text + " at " + pos + " is waterlogged");
            String block = idOf(text);
            if (block.endsWith("_stairs")) assertEquals(stairShape(cells, pos), PatternAudit.property(text, "shape"),
                    text + " at " + pos + " takes another shape from its neighbours when the hull refreshes, which cancels the build");
            assertFalse(NEVER.contains(block) || block.startsWith("minecraft:") && block.endsWith("_cauldron"), block + " at " + pos + " is never shipped");
            if (!block.startsWith("minecraft:")) return;
            BlockState state = PatternJson.state(text);
            String changes = text + " changes on a random tick while the dock builds it, which cancels the build";
            assertFalse(state.isRandomlyTicking(), changes);
            assertTrue(state.getFluidState().isEmpty(), changes);
            if (block.equals("minecraft:lantern")) {
                boolean hanging = "true".equals(PatternAudit.property(text, "hanging"));
                BlockPos mount = hanging ? pos.above() : pos.below();
                assertTrue(supportsLantern(cells, decorations, mount, hanging ? Direction.DOWN : Direction.UP),
                        id + ": " + text + " at " + pos + " has nothing to hang from or stand on (" + cells.get(mount) + "), so it drops at the first update");
            }
            if (state.getBlock() instanceof FallingBlock) {
                BlockPos below = pos.below();
                String belowText = cells.get(below);
                assertTrue(belowText != null && !decorations.contains(below)
                        && (!belowText.startsWith("minecraft:") || !FallingBlock.isFree(PatternJson.state(belowText))), text + " falls while the dock builds it");
            }
        });
    }

    /**
     * Whether the cell at {@code mount} gives a lantern centre support on {@code face} (LanternBlock.canSurvive). Vanilla blocks are asked
     * for their shape, so carpets, bottom slabs and the like fail; a chain holds a hanging lantern (both are decorations); a Skydock block counts if it is not a decoration.
     */
    private static boolean supportsLantern(Map<BlockPos, String> cells, Set<BlockPos> decorations, BlockPos mount, Direction face) {
        String text = cells.get(mount);
        if (text == null) return false;
        // A chain is a decoration like the lantern it holds, so both are present or both omitted.
        if (face == Direction.DOWN && "minecraft:chain".equals(idOf(text))) return true;
        if (decorations.contains(mount)) return false;
        if (!text.startsWith("minecraft:")) return true;
        return PatternJson.state(text).isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face, SupportType.CENTER);
    }

    private static String idOf(String text) { return text.contains("[") ? text.substring(0, text.indexOf('[')) : text; }

    /** The shape vanilla gives the stairs at {@code pos} from the stairs in front of and behind it (StairBlock.getStairsShape). */
    private static String stairShape(Map<BlockPos, String> cells, BlockPos pos) {
        String text = cells.get(pos);
        Direction facing = Direction.byName(PatternAudit.property(text, "facing"));
        String half = PatternAudit.property(text, "half");
        String front = cells.get(pos.relative(facing));
        if (stairs(front) && half.equals(PatternAudit.property(front, "half"))) {
            Direction d = Direction.byName(PatternAudit.property(front, "facing"));
            if (d.getAxis() != facing.getAxis() && canTakeShape(cells, pos, facing, half, d.getOpposite()))
                return d == facing.getCounterClockWise() ? "outer_left" : "outer_right";
        }
        String back = cells.get(pos.relative(facing.getOpposite()));
        if (stairs(back) && half.equals(PatternAudit.property(back, "half"))) {
            Direction d = Direction.byName(PatternAudit.property(back, "facing"));
            if (d.getAxis() != facing.getAxis() && canTakeShape(cells, pos, facing, half, d))
                return d == facing.getCounterClockWise() ? "inner_left" : "inner_right";
        }
        return "straight";
    }

    private static boolean stairs(String text) { return text != null && idOf(text).endsWith("_stairs"); }

    private static boolean canTakeShape(Map<BlockPos, String> cells, BlockPos pos, Direction facing, String half, Direction side) {
        String n = cells.get(pos.relative(side));
        return !stairs(n) || !facing.getName().equals(PatternAudit.property(n, "facing")) || !half.equals(PatternAudit.property(n, "half"));
    }

    /** Each listed colour of {@code block} is aboard, and every one of its cells has one of them. */
    private static void assertColours(String id, String block, String... colours) {
        int listed = 0;
        for (String colour : colours) {
            int n = PatternAudit.count(id, block + "[color=" + colour + "]");
            assertTrue(n > 0, id + " has no " + colour + " " + block);
            listed += n;
        }
        assertEquals(PatternAudit.count(id, block), listed, id + " has " + block + " outside " + List.of(colours));
    }

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
    }

    // ---- The Nomad Ark ----

    @Test void nomadArkMeetsItsDesign() {
        PatternAudit.Audit a = CivilShipsAuditTest.assertTable(ARK, DockTier.DREADNOUGHT, 35, 24, 57, 13_300, 154_000, 300_000, "aether_engine_large", 1, 3, 4, 4, 11.4, 0);
        assertDrive(ARK);
        CivilShipsAuditTest.assertSideJetsPaired(ARK);
        int envelopes = a.parts().getOrDefault(HullStats.Part.ENVELOPE, 0);
        assertTrue(envelopes > 0 && a.liftSources() > envelopes, "a band of Aether Envelopes plus lift-cell balloons");
        assertForeAndAftClamps(ARK);
    }

    @Test void nomadArkCarriesItsForgesBedsPensRampsAndConduits() {
        assertTrue(PatternAudit.count(ARK, "minecraft:blast_furnace") >= 2);
        assertEquals(1, PatternAudit.count(ARK, "minecraft:smithing_table"));
        assertTrue(PatternAudit.count(ARK, "minecraft:anvil") >= 2);
        assertEquals(12, PatternAudit.count(ARK, "#minecraft:beds"));
        assertEquals(6, PatternAudit.count(ARK, "#minecraft:beds[part=head]"), "six whole beds");
        assertTrue(PatternAudit.count(ARK, "minecraft:oak_fence_gate") >= 2, "two animal pens");
        Map<BlockPos, String> cells = PatternAudit.cells(ARK);
        for (BlockPos gate : PatternAudit.find(ARK, "minecraft:oak_fence_gate")) {
            Direction facing = Direction.byName(PatternAudit.property(cells.get(gate), "facing"));
            for (Direction side : List.of(facing.getClockWise(), facing.getCounterClockWise())) {
                String fence = cells.get(gate.relative(side));
                assertTrue(fence != null && fence.startsWith("minecraft:oak_fence[") && "true".equals(PatternAudit.property(fence, side.getOpposite().getName())),
                        "the pen fence beside the gate at " + gate + " joins it");
            }
        }
        assertEquals(1, PatternAudit.count(ARK, "skydock:boarding_ramp[facing=west]"), "a port ramp");
        assertEquals(1, PatternAudit.count(ARK, "skydock:boarding_ramp[facing=east]"), "a starboard ramp");
        assertEquals(2, PatternAudit.count(ARK, "skydock:boarding_ramp"));
        Set<BlockPos> conduits = Set.copyOf(PatternAudit.find(ARK, "skydock:brass_conduit"));
        assertTrue(conduits.size() >= 16);
        Set<BlockPos> engine = new HashSet<>(PatternAudit.find(ARK, "skydock:aether_engine_large"));
        engine.addAll(PatternAudit.find(ARK, "skydock:aether_engine_breech"));
        assertTrue(conduits.stream().anyMatch(c -> Arrays.stream(Direction.values()).anyMatch(d -> engine.contains(c.relative(d)))), "the brass conduit run reaches the aether drive");
    }

    @Test void everyArkFarmPlotSeesTheSky() {
        Set<BlockPos> hull = PatternAudit.cells(ARK).keySet();
        List<BlockPos> plots = PatternAudit.find(ARK, "minecraft:dirt");
        assertTrue(plots.size() >= 128, "fields of at least 128 plots");
        assertTrue(plots.stream().mapToInt(BlockPos::getY).distinct().count() >= 3, "fields in three terraces");
        for (BlockPos plot : plots) assertTrue(hull.stream().noneMatch(c -> c.getX() == plot.getX() && c.getZ() == plot.getZ() && c.getY() > plot.getY()),
                "plot " + plot + " lies under a deck: crops sown there get no sky light in the shipyard and never grow in flight");
    }

    @Test void arkShipsNothingThatChangesOnItsOwn() { assertStaysPut(ARK); }

    @Test void arkAnimatedPartsStayWithinTheFrameBudget() { assertTrue(partDraws(ARK) <= PART_BUDGET, ARK + " asks " + partDraws(ARK) + " part draws a frame"); }

    @Test void arkDescriptionWarnsThatAnimalsStopTheWarpAnchor() throws IOException {
        assertEquals("Nomad Ark", lang().get("pattern.skydock.nomad_ark.name").getAsString());
        assertTrue(lang().get("pattern.skydock.nomad_ark.description").getAsString().contains("Warp Anchor"), "README: anyone aboard, animals included, stops a warp");
    }

    // ---- The Celestial Liner ----

    @Test void celestialLinerMeetsItsDesign() {
        CivilShipsAuditTest.assertTable(LINER, DockTier.DREADNOUGHT, 29, 22, 67, 12_800, 144_000, 260_000, "aether_engine_large", 1, 3, 2, 0, 12.2, 0);
        assertDrive(LINER);
        CivilShipsAuditTest.assertSideJetsPaired(LINER);
        assertForeAndAftClamps(LINER);
    }

    @Test void celestialLinerCarriesItsPromenadeBallroomAndFittings() {
        int canopy = Stream.of("", "_slab", "_stairs").mapToInt(s -> PatternAudit.count(LINER, "skydock:canopy_glass" + s)).sum();
        assertTrue(canopy >= 200, "a long canopy-glass promenade");
        PatternAudit.assertNear(PatternAudit.count(LINER, "skydock:brass_porthole"), 40, "portholes");
        PatternAudit.assertNear(PatternAudit.count(LINER, "skydock:seat"), 30, "ballroom seats");
        Set<BlockPos> stacks = Set.copyOf(PatternAudit.find(LINER, "skydock:smokestack"));
        assertEquals(3, stacks.stream().filter(p -> !stacks.contains(p.above())).count(), "three smokestacks");
        assertEquals(1, PatternAudit.count(LINER, "skydock:ships_bell"));
        assertEquals(1, PatternAudit.count(LINER, "skydock:nameplate"));
        double centre = 33 + 29 / 2.0;
        for (BlockPos p : PatternAudit.find(LINER, "skydock:running_light[color=red]")) assertTrue(p.getX() + .5 < centre, "red lights to port");
        for (BlockPos p : PatternAudit.find(LINER, "skydock:running_light[color=green]")) assertTrue(p.getX() + .5 > centre, "green lights to starboard");
        assertColours(LINER, "skydock:running_light", "red", "green", "white");
        assertColours(LINER, "skydock:riveted_plating", "white", "teal");
    }

    @Test void linerDrawsOnlyItsMeshAndItsPartsEachFrame() {
        for (String text : PatternAudit.cells(LINER).values()) {
            String block = idOf(text);
            if (block.contains("glass")) assertTrue(block.startsWith("skydock:canopy_glass"), text + ": the Liner's glass is all cutout canopy");
            if (!block.startsWith("minecraft:")) continue;
            BlockState state = PatternJson.state(text);
            assertEquals(RenderShape.MODEL, state.getRenderShape(), text + " is drawn every frame");
            assertTrue(!(state.getBlock() instanceof EntityBlock) || state.is(Blocks.BARREL), text + " has a block entity the ship renderer may draw every frame");
            assertFalse(Set.of("minecraft:ice", "minecraft:slime_block", "minecraft:honey_block").contains(block), text + " is translucent");
        }
        assertTrue(partDraws(LINER) <= PART_BUDGET, LINER + " asks " + partDraws(LINER) + " part draws a frame");
    }

    @Test void linerShipsNothingThatChangesOnItsOwn() { assertStaysPut(LINER); }

    @Test void linerIsNamedAndDescribed() throws IOException {
        assertEquals("Celestial Liner", lang().get("pattern.skydock.celestial_liner.name").getAsString());
        assertTrue(lang().has("pattern.skydock.celestial_liner.description"));
    }
}
