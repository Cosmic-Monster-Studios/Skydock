package dev.skydock.data;

import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.HullStats;
import dev.skydock.ship.NozzleJob;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static dev.skydock.ship.StandIns.CLASSIFIER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipPatternsTest {
    @BeforeAll static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<ShipPattern> catalog() { return BuiltInStandIns.catalog(); }

    @Test void patternTurnAndClimbFollowTheFlightModel() {
        assertEquals(36.0, ShipPattern.turnRate(4000, 16, 0, 0), 1e-9);             // 1.8°/tick
        assertEquals(57.6, ShipPattern.turnRate(4000, 16, 4, 0), 1e-9);             // four fins at full airflow
        assertEquals(46.8, ShipPattern.turnRate(4000, 16, 0, 2), 1e-9);             // two side nozzles
        assertEquals(FlightDynamics.turnRate(300_000, 96) * 20, ShipPattern.turnRate(300_000, 96, 0, 0), 0);
        assertEquals(.923077, ShipPattern.climbRate(1000, 2000, 0, true), 1e-6);   // buoyancy 1: .06 x .25 / .325 x 20
        assertEquals(-.923077, ShipPattern.climbRate(2000, 1000, 0, true), 1e-6);  // overweight: sinks
        assertEquals(.538462, ShipPattern.climbRate(0, 0, 0, false), 1e-6);
    }

    @Test void catalogFiguresCarryTurnClimbAndNoGuns() {
        for (ShipPattern pattern : catalog()) {
            ShipPattern.Stats s = pattern.stats(false);
            assertEquals(ShipPattern.turnRate(s.mass(), Math.max(s.width(), s.length()), 0, 0), s.turnRate(), 0, pattern.name());
            assertEquals(ShipPattern.climbRate(s.mass(), s.lift(), 0, s.engines() > 0), s.climbRate(), 0, pattern.name());
            assertEquals(0, s.guns()); assertEquals(0, s.armour());
        }
    }

    /** The jar holds every built-in's file, and the mod reads it as it was written: a dock has its ships before any data pack has loaded. */
    @Test void everyBuiltInIsReadFromTheJar() throws java.io.IOException {
        for (String name : ShipPatterns.BUILT_IN)
            assertEquals(JsonParser.parseString(java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/data/skydock/skydock_patterns/" + name + ".json"))),
                    ShipPatterns.bundled(name), name);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> ShipPatterns.bundled("no_such_ship"));
    }

    /** A built-in whose file the game cannot read costs that ship alone: the others still load, and so do the data packs. */
    @Test void aBuiltInThatCannotBeReadIsLeftOut() {
        List<ShipPattern> read = ShipPatterns.read(List.of("scout_cutter", "scout_twinhull", "scout_hauler"), name -> {
            if (name.equals("scout_twinhull")) throw new IllegalArgumentException("Palette entry 'q': unknown block state skydock:no_such_block");
            return BuiltInStandIns.parseShipped(name);
        });
        assertEquals(List.of("scout_cutter", "scout_hauler"), read.stream().map(pattern -> pattern.id().getPath()).toList());
    }

    @Test void catalogHasThreeStableAndDistinctChoicesPerTier() {
        List<ShipPattern> catalog = catalog();
        assertEquals(List.of("scout_cutter", "scout_twinhull", "scout_hauler", "brig_cutter", "brig_twinhull", "brig_hauler",
                "cruiser_cutter", "cruiser_cutter_steam", "cruiser_twinhull", "cruiser_twinhull_steam", "cruiser_hauler", "cruiser_hauler_steam",
                "dreadnought_cutter", "dreadnought_twinhull", "dreadnought_hauler"), catalog.stream().map(pattern -> pattern.id().getPath()).toList());
        assertEquals(15, catalog.stream().map(ShipPattern::id).distinct().count());
        assertEquals(15, catalog.stream().map(ShipPattern::name).distinct().count());
        for (DockTier tier : DockTier.values()) for (boolean oil : new boolean[] {false, true}) {
            List<ShipPattern> tierPatterns = catalog.stream().filter(pattern -> pattern.tier() == tier && !pattern.shopOnly()
                    && dev.skydock.cargo.Shop.fuelVisible(BuiltInStandIns.hasTurbine(pattern), dev.skydock.cargo.Shop.isTwin(pattern), oil)).toList();
            String report = tier.key() + (oil ? " with" : " without") + " fuel oil";
            assertEquals(3, tierPatterns.size(), report);
            Set<Set<BlockPos>> silhouettes = tierPatterns.stream()
                    .map(pattern -> pattern.included(false).stream().map(ShipPattern.Block::pos).collect(Collectors.toSet()))
                    .collect(Collectors.toSet());
            assertEquals(3, silhouettes.size(), report + " silhouettes");
        }
    }

    @Test void dataPatternReplacesBuiltInInPlaceAndNewOnesFollow() {
        List<ShipPattern> builtIns = catalog();
        ShipPattern first = builtIns.getFirst();
        ShipPattern replacement = new ShipPattern(first.id(), "Replaced", "", first.tier(), builtIns.get(1).blocks());
        ShipPattern extra = new ShipPattern(net.minecraft.resources.ResourceLocation.parse("pack:extra"), "Extra", "", DockTier.SCOUT, first.blocks());
        List<ShipPattern> merged = ShipPatterns.merge(builtIns, Map.of(extra.id(), extra, first.id(), replacement));
        assertEquals(16, merged.size());
        assertEquals(replacement, merged.getFirst());
        assertEquals(extra, merged.getLast());
        assertEquals(builtIns.subList(1, 15), merged.subList(1, 15));
        ShipPattern retiered = new ShipPattern(first.id(), "Wrong tier", "", DockTier.BRIG, first.blocks());
        assertEquals(builtIns, ShipPatterns.merge(builtIns, Map.of(first.id(), retiered)), "a replacement must keep the built-in's tier");
    }

    @Test void steamTwinOfRoundTripsThroughJson() {
        ShipPattern original = catalog().getFirst();
        net.minecraft.resources.ResourceLocation twinOf = net.minecraft.resources.ResourceLocation.parse("skydock:cruiser_cutter");
        ShipPattern twin = new ShipPattern(Skydock.id("cruiser_cutter_steam"), "Twin", "", original.tier(), original.blocks(), false, twinOf);
        assertEquals(twinOf, reparse(twin).steamTwinOf(), "the marker survives a write and a parse");
        assertEquals(twinOf.toString(), PatternJson.write(twin, net.minecraft.commands.arguments.blocks.BlockStateParser::serialize).get("steam_twin_of").getAsString());
        assertEquals(null, reparse(original).steamTwinOf(), "a pattern without it stays without it");
        assertFalse(PatternJson.write(original, net.minecraft.commands.arguments.blocks.BlockStateParser::serialize).has("steam_twin_of"));
    }

    private static ShipPattern reparse(ShipPattern pattern) {
        return PatternJson.parse(pattern.id(), PatternJson.write(pattern, net.minecraft.commands.arguments.blocks.BlockStateParser::serialize),
                PatternJson::state, state -> state.is(Blocks.LECTERN));
    }

    @Test void aTwinUnlocksAsItsOriginal() {
        ShipPattern original = catalog().getFirst();
        ShipPattern twin = new ShipPattern(Skydock.id("scout_cutter_steam"), "Twin", "", original.tier(), original.blocks(), true, original.id());
        assertEquals(original.id(), twin.unlockId());
        assertEquals(original.id(), original.unlockId());
        assertEquals(null, original.steamTwinOf(), "the older arities pass no marker");
    }

    @Test void steamTwinFindsTheTwinOfAnOriginal() {
        ShipPattern original = catalog().get(6);
        ShipPattern twin = new ShipPattern(Skydock.id(original.id().getPath() + "_steam"), "Twin", "", original.tier(), original.blocks(), false, original.id());
        // The production catalog needs Skydock's registered blocks, so the lookup runs over the merge setData makes with the test catalog.
        List<ShipPattern> loaded = ShipPatterns.merge(catalog(), Map.of(twin.id(), twin));
        assertEquals(java.util.Optional.of(twin), ShipPatterns.steamTwin(loaded, original.id()));
        assertEquals(java.util.Optional.empty(), ShipPatterns.steamTwin(loaded, catalog().getFirst().id()), "a pattern with no twin");
        assertEquals(java.util.Optional.empty(), ShipPatterns.steamTwin(loaded, twin.id()), "a twin has no twin of its own");
    }

    /** Stand-ins: a lectern is the steam small's controller, and each note block state is one body cell, as the registered body's cell property would be. */
    @Test void aPatternWithAFormedEngineCostsItsParts() {
        dev.skydock.engine.EngineDesign small = dev.skydock.engine.EngineDesign.byId("steam_engine_small").orElseThrow();
        dev.skydock.engine.EngineShape shape = dev.skydock.engine.EngineShape.of(small);
        List<BlockState> cellStates = Blocks.NOTE_BLOCK.getStateDefinition().getPossibleStates();
        Map<BlockState, Integer> cellOf = new java.util.IdentityHashMap<>();
        List<ShipPattern.Block> cells = new java.util.ArrayList<>();
        for (dev.skydock.engine.EngineShape.Cell c : shape.cells()) {
            BlockState state = c.role() == dev.skydock.engine.EngineShape.Role.CONTROLLER ? Blocks.LECTERN.defaultBlockState() : cellStates.get(c.index());
            cellOf.put(state, c.index());
            cells.add(new ShipPattern.Block(shape.world(new BlockPos(5, 0, 5), Direction.SOUTH, c), state, false));
        }
        java.util.function.Function<BlockState, String> ids = state -> state.is(Blocks.LECTERN) ? "skydock:steam_engine_controls"
                : ShipPattern.itemIdFor("skydock:steam_engine_small", cellOf.get(state), id -> dev.skydock.engine.EngineDesign.byId(id.substring("skydock:".length())));
        Map<String, Integer> cost = ShipPattern.costIds(cells, ids);
        Map<dev.skydock.engine.EngineShape.Role, Integer> counts = shape.counts();
        assertEquals(Map.of("skydock:boiler_plating", counts.get(dev.skydock.engine.EngineShape.Role.CASING),
                "skydock:steam_cylinder", counts.get(dev.skydock.engine.EngineShape.Role.WORKING),
                "skydock:steam_outlet", counts.get(dev.skydock.engine.EngineShape.Role.OUTLET),
                "skydock:steam_engine_controls", 1), cost);
        assertEquals(small.cells(), cost.values().stream().mapToInt(Integer::intValue).sum(), "every cell is charged once");
    }

    @Test void aDoubleSlabCellCostsTwoOfItsItem() {
        BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
        List<ShipPattern.Block> cells = List.of(new ShipPattern.Block(new BlockPos(0, 0, 0), slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE), false),
                new ShipPattern.Block(new BlockPos(1, 0, 0), slab, false));
        assertEquals(Map.of("minecraft:oak_slab", 3), ShipPattern.costIds(cells, state -> "minecraft:oak_slab"));
    }

    @Test void itemlessBlocksOtherThanEngineBodiesAreStillRejected() {
        ShipPattern original = catalog().getFirst();
        List<ShipPattern.Block> cells = new java.util.ArrayList<>(original.blocks());
        cells.add(new ShipPattern.Block(new BlockPos(0, 8, 0), Blocks.FIRE.defaultBlockState(), false));
        assertEquals(net.minecraft.world.item.Items.AIR, ShipPattern.itemFor(Blocks.FIRE.defaultBlockState()));
        assertEquals(net.minecraft.world.item.Items.OAK_PLANKS, ShipPattern.itemFor(Blocks.OAK_PLANKS.defaultBlockState()));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new ShipPattern(original.id(), "Fire", "", original.tier(), cells));
    }

    @Test void listedLiftReachesThePatternFigures() {
        new MassTable().apply(Map.of(Skydock.id("test"), JsonParser.parseString("{\"lift\": {\"minecraft:white_wool\": 1000}}")), null, InactiveProfiler.INSTANCE);
        try {
            for (ShipPattern pattern : catalog()) {
                ShipPattern.Stats stats = pattern.stats(false);
                long wool = pattern.included(false).stream().filter(cell -> cell.state().is(Blocks.WHITE_WOOL)).count();
                assertTrue(wool > 0, pattern.name());
                assertEquals(wool, stats.cells(), pattern.name() + " counts its lift sources");
                assertEquals(wool * 1000.0, stats.lift(), 0, pattern.name());
            }
        } finally {
            new MassTable().apply(Map.of(), null, InactiveProfiler.INSTANCE);
        }
    }

    @Test void decorationToggleChangesPreviewAndCostWithoutChangingTheStructuralReport() {
        for (ShipPattern pattern : catalog()) {
            int coreCost = pattern.cost(false).values().stream().mapToInt(Integer::intValue).sum();
            int decoratedCost = pattern.cost(true).values().stream().mapToInt(Integer::intValue).sum();
            ShipPattern.Stats core = pattern.stats(false), decorated = pattern.stats(true);
            assertEquals(pattern.included(false).stream().mapToInt(cell -> ShipPattern.itemCount(cell.state())).sum(), coreCost, pattern.name());
            assertEquals(pattern.included(true).stream().mapToInt(cell -> ShipPattern.itemCount(cell.state())).sum(), decoratedCost, pattern.name());
            assertTrue(decoratedCost > coreCost, pattern.name());
            assertEquals(core.structuralBlocks(), decorated.structuralBlocks(), pattern.name());
            assertEquals(core.mass(), decorated.mass(), 0, pattern.name());
            assertEquals(core.lift(), decorated.lift(), 0, pattern.name());
            assertEquals(core.cells(), decorated.cells(), pattern.name());
            assertEquals(core.engines(), decorated.engines(), pattern.name());
            assertNotEquals(pattern.cost(false), pattern.cost(true), pattern.name());
            assertFalse(pattern.blocks().stream().filter(ShipPattern.Block::decoration)
                    .map(cell -> Item.byBlock(cell.state().getBlock())).collect(Collectors.toSet()).isEmpty(), pattern.name());
        }
    }

    /** The shared accumulator gives every number a plain loop over the cells gives: engine cells weigh but bear nothing, and the jets count by the way they blow. */
    @Test void hullStatsMatchAPlainCountOverTheCatalog() {
        for (ShipPattern pattern : catalog()) for (boolean decorations : new boolean[] {false, true}) {
            String report = pattern.id() + (decorations ? " decorated" : " core");
            HullStats hull = new HullStats(CLASSIFIER);
            double mass = 0, power = 0, maxSpeed = 0;
            int structural = 0, cells = 0, engines = 0;
            int[] parts = new int[HullStats.Part.values().length], nozzles = new int[NozzleJob.values().length];
            for (ShipPattern.Block cell : pattern.included(decorations)) {
                BlockState state = cell.state();
                hull.add(state, cell.decoration());
                boolean decorative = cell.decoration() || CLASSIFIER.decoration(state);
                if (!decorative) {
                    mass += MassTable.mass(state);
                    if (state.is(Blocks.WHITE_WOOL)) cells++;
                    if (!CLASSIFIER.machinery(state)) {
                        structural++;
                        for (HullStats.Part part : HullStats.Part.values()) if (CLASSIFIER.counts(state, part)) parts[part.ordinal()]++;
                        if (CLASSIFIER.nozzleFacing(state) != null) nozzles[NozzleJob.of(CLASSIFIER.nozzleFacing(state)).ordinal()]++;
                    }
                }
                if (CLASSIFIER.engine(state)) {
                    engines++;
                    power += CLASSIFIER.thrust(state);
                    maxSpeed = Math.max(maxSpeed, CLASSIFIER.maxSpeed(state));
                }
            }
            assertEquals(mass, hull.mass(), 1e-6, report);
            assertEquals(cells * 1000.0, hull.lift(), 0, report);
            assertEquals(structural, hull.structural(), report);
            assertEquals(cells, hull.liftSources(), report);
            assertEquals(engines, hull.engines(), report);
            assertEquals(BuiltInStandIns.controllers(pattern).size(), engines, report);
            assertEquals(power, hull.power(), 0, report);
            assertEquals(maxSpeed, hull.maxSpeed(), 0, report);
            for (HullStats.Part part : HullStats.Part.values()) assertEquals(parts[part.ordinal()], hull.count(part), report + " " + part);
            for (NozzleJob job : NozzleJob.values()) assertEquals(nozzles[job.ordinal()], hull.nozzles(job), report + " " + job);
            assertTrue(hull.count(HullStats.Part.NOZZLE) > 0, report + " carries jets");
        }
    }
}
