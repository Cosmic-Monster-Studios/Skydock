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
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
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
    private static final Map<DockTier, Dimensions> DIMENSIONS = Map.of(
            DockTier.SCOUT, new Dimensions(11, 9, 19),
            DockTier.BRIG, new Dimensions(17, 12, 27),
            DockTier.CRUISER, new Dimensions(23, 15, 35),
            DockTier.DREADNOUGHT, new Dimensions(29, 18, 43));
    private static final Map<String, Integer> LIFT_CELLS = Map.ofEntries(
            Map.entry("scout_cutter", 112), Map.entry("scout_twinhull", 102), Map.entry("scout_hauler", 92),
            Map.entry("brig_cutter", 317), Map.entry("brig_twinhull", 324), Map.entry("brig_hauler", 288),
            Map.entry("cruiser_cutter", 676), Map.entry("cruiser_twinhull", 590), Map.entry("cruiser_hauler", 440),
            Map.entry("cruiser_cutter_steam", 676), Map.entry("cruiser_twinhull_steam", 590), Map.entry("cruiser_hauler_steam", 440),
            Map.entry("dreadnought_cutter", 1200), Map.entry("dreadnought_twinhull", 1052), Map.entry("dreadnought_hauler", 704));

    @BeforeAll static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<ShipPattern> catalog() { return ShipPatterns.createTestCatalog(); }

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

    /** A dark hold spawns mobs that stall an assembly and wait for the crew after a redock; lanterns that stay without decorations light it. */
    @Test void everyCoveredFloorIsLitEvenWithoutDecorations() {
        for (ShipPattern pattern : catalog()) {
            Map<BlockPos, BlockState> structure = new HashMap<>();
            for (ShipPattern.Block cell : pattern.included(false)) structure.put(cell.pos(), cell.state());
            assertEquals(List.of(), HullLighting.darkFloors(structure), pattern.id() + " has unlit covered floors");
        }
    }

    @Test void anEnclosedRoomGetsOneLanternAgainstAWall() {
        Map<BlockPos, BlockState> room = new HashMap<>();
        for (int x = 0; x <= 6; x++) for (int y = 0; y <= 4; y++) for (int z = 0; z <= 6; z++)
            if (x == 0 || x == 6 || y == 0 || y == 4 || z == 0 || z == 6) room.put(new BlockPos(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
        assertEquals(25, HullLighting.darkFloors(room).size(), "the whole 5 x 5 floor is dark");
        List<BlockPos> placed = new java.util.ArrayList<>();
        HullLighting.light(room, Blocks.LANTERN.defaultBlockState(), (pos, state) -> { room.put(pos, state); placed.add(pos); });
        assertEquals(1, placed.size());
        assertEquals(1, placed.getFirst().getY(), "it stands on the floor");
        assertTrue(placed.getFirst().getX() == 1 || placed.getFirst().getX() == 5 || placed.getFirst().getZ() == 1 || placed.getFirst().getZ() == 5,
                "it stands against a wall, out of the way: " + placed.getFirst());
        assertEquals(List.of(), HullLighting.darkFloors(room));
    }

    /** A lantern never stands in a doorway or on the floor just inside one, where it would block the way through. */
    @Test void lanternsStayOutOfDoorways() {
        // Two 5 x 5 rooms joined by a one-wide door in the wall between them.
        Map<BlockPos, BlockState> rooms = new HashMap<>();
        for (int x = 0; x <= 12; x++) for (int y = 0; y <= 4; y++) for (int z = 0; z <= 6; z++)
            if (x == 0 || x == 6 || x == 12 || y == 0 || y == 4 || z == 0 || z == 6) rooms.put(new BlockPos(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
        rooms.remove(new BlockPos(6, 1, 3)); rooms.remove(new BlockPos(6, 2, 3));
        List<BlockPos> placed = new java.util.ArrayList<>();
        HullLighting.light(rooms, Blocks.LANTERN.defaultBlockState(), (pos, state) -> { rooms.put(pos, state); placed.add(pos); });
        assertFalse(placed.isEmpty());
        for (BlockPos lantern : placed) {
            assertNotEquals(new BlockPos(6, 1, 3), lantern, "in the doorway");
            assertNotEquals(new BlockPos(5, 1, 3), lantern, "in front of the doorway");
            assertNotEquals(new BlockPos(7, 1, 3), lantern, "in front of the doorway");
        }
        assertEquals(List.of(), HullLighting.darkFloors(rooms));
    }

    @Test void catalogHasThreeStableAndDistinctChoicesPerTier() {
        List<ShipPattern> catalog = catalog();
        assertEquals(15, catalog.size());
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

    @Test void everyPatternUsesThePromisedCanvasAndHullEnvelope() {
        for (ShipPattern pattern : catalog()) {
            Dimensions expected = DIMENSIONS.get(pattern.tier());
            AABB core = pattern.bounds(false), decorated = pattern.bounds(true);
            assertEquals(expected.width, (int) core.getXsize(), pattern.name());
            assertEquals(expected.height, (int) core.getYsize(), pattern.name());
            assertEquals(expected.length, (int) core.getZsize(), pattern.name());
            assertEquals(core.minX, decorated.minX, 0, pattern.name());
            assertEquals(core.maxX, decorated.maxX, 0, pattern.name());
            assertEquals(core.minZ, decorated.minZ, 0, pattern.name());
            assertEquals(core.maxZ, decorated.maxZ, 0, pattern.name());
            assertEquals(3, (int) core.minZ, pattern.name() + " front margin");
            assertEquals(0, (int) core.minY, pattern.name() + " keel level");
            assertTrue(core.maxX <= pattern.tier().width && core.maxY <= pattern.tier().height
                    && core.maxZ <= pattern.tier().length, pattern.name() + " dock envelope");
        }
    }

    @Test void launchCoresAreFaceConnectedAndEveryDecorationRemainsAttached() {
        for (ShipPattern pattern : catalog()) {
            assertConnected(pattern, false);
            assertConnected(pattern, true);
            Set<BlockPos> core = pattern.included(false).stream().map(ShipPattern.Block::pos).collect(Collectors.toSet());
            for (ShipPattern.Block decoration : pattern.blocks().stream().filter(ShipPattern.Block::decoration).toList()) {
                boolean touchesPattern = neighbors(decoration.pos()).stream().anyMatch(pos ->
                        core.contains(pos) || pattern.blocks().stream().anyMatch(cell -> cell.decoration() && cell.pos().equals(pos)));
                assertTrue(touchesPattern, pattern.name() + " loose decoration at " + decoration.pos());
            }
        }
    }

    @Test void deviceLoadsAndLiftReportsMatchTheAuthoredBills() {
        for (ShipPattern pattern : catalog()) {
            Map<Block, Long> blocks = pattern.included(false).stream().collect(Collectors.groupingBy(
                    cell -> cell.state().getBlock(), HashMap::new, Collectors.counting()));
            int liftCells = blocks.getOrDefault(Blocks.WHITE_WOOL, 0L).intValue();
            double mass = pattern.included(false).stream().mapToDouble(cell -> BuiltInStandIns.mass(cell.state())).sum();
            String report = report(pattern, liftCells, mass);
            assertEquals(1L, blocks.getOrDefault(Blocks.LECTERN, 0L).longValue(), report);
            List<String> engines = BuiltInStandIns.controllers(pattern).values().stream().map(dev.skydock.engine.EngineDesign::id).sorted().toList();
            assertEquals(BuiltInStandIns.expectedEngines(pattern).stream().map(dev.skydock.engine.EngineDesign::id).sorted().toList(), engines, report);
            assertTrue(blocks.getOrDefault(Blocks.IRON_BLOCK, 0L) >= 1, report);
            assertTrue(blocks.getOrDefault(Blocks.OAK_STAIRS, 0L) >= 1, report);
            assertTrue(blocks.getOrDefault(Blocks.CHEST, 0L) >= 1, report);
            assertTrue(blocks.getOrDefault(Blocks.FURNACE, 0L) >= 1, report);
            assertEquals(LIFT_CELLS.get(pattern.id().getPath()).intValue(), liftCells, report);
            assertTrue(liftCells * MassTable.liftPerCell() >= mass, report);
            assertTrue(pattern.included(false).size() <= liftCells * MassTable.blocksPerCell(), report);
        }
    }

    @Test void listedLiftReachesThePatternFigures() {
        new MassTable().apply(Map.of(Skydock.id("test"), JsonParser.parseString("{\"lift\": {\"minecraft:white_wool\": 1000}}")), null, InactiveProfiler.INSTANCE);
        try {
            for (ShipPattern pattern : catalog()) {
                ShipPattern.Stats stats = pattern.stats(false);
                int wool = LIFT_CELLS.get(pattern.id().getPath());
                assertEquals(wool, stats.cells(), pattern.name() + " counts its lift sources");
                assertEquals(wool * 1000.0, stats.lift(), 0, pattern.name());
                assertTrue(stats.structuralBlocks() <= (long) stats.cells() * MassTable.blocksPerCell(), pattern.name());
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
            assertEquals(pattern.included(false).size(), coreCost, pattern.name());
            assertEquals(pattern.included(true).size(), decoratedCost, pattern.name());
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
            assertEquals(BuiltInStandIns.expectedEngines(pattern).size(), engines, report);
            assertEquals(power, hull.power(), 0, report);
            assertEquals(maxSpeed, hull.maxSpeed(), 0, report);
            if (!decorations) assertEquals(LIFT_CELLS.get(pattern.id().getPath()).intValue(), hull.liftSources(), report);
            assertTrue(hull.structural() <= hull.support(MassTable.blocksPerCell()), report);
            for (HullStats.Part part : HullStats.Part.values()) assertEquals(parts[part.ordinal()], hull.count(part), report + " " + part);
            for (NozzleJob job : NozzleJob.values()) assertEquals(nozzles[job.ordinal()], hull.nozzles(job), report + " " + job);
            assertTrue(hull.count(HullStats.Part.NOZZLE) > 0 && hull.count(HullStats.Part.DUCT) > 0, report + " carries jets and ducts");
            for (HullStats.Part part : new HullStats.Part[] {HullStats.Part.RUDDER, HullStats.Part.CANNON, HullStats.Part.ARMOUR, HullStats.Part.ENVELOPE, HullStats.Part.SKID})
                assertEquals(0, hull.count(part), report + " " + part);
        }
    }

    @Test void eachFamilyKeepsItsDefiningDeckSilhouette() {
        for (ShipPattern pattern : catalog()) {
            AABB bounds = pattern.bounds(false);
            int centerX = (int) bounds.minX + (int) bounds.getXsize() / 2;
            int frontZ = (int) bounds.minZ;
            Set<BlockPos> core = pattern.included(false).stream().map(ShipPattern.Block::pos).collect(Collectors.toSet());
            String family = pattern.id().getPath().replace("_steam", "");
            if (family.endsWith("_cutter")) {
                long bowWidth = core.stream().filter(pos -> pos.getY() == 1 && pos.getZ() == frontZ).count();
                assertEquals(1, bowWidth, pattern.name() + " pointed bow");
            } else if (family.endsWith("_twinhull")) {
                assertFalse(core.contains(new BlockPos(centerX, 1, frontZ + 2)), pattern.name() + " open center channel");
            } else {
                int middleZ = frontZ + (int) bounds.getZsize() / 2;
                long deckWidth = core.stream().filter(pos -> pos.getY() == 1 && pos.getZ() == middleZ).count();
                assertEquals((int) bounds.getXsize(), deckWidth, pattern.name() + " broad barge deck");
            }
        }
    }

    @Test void deckStairsKeepPlayerHeadroom() {
        for (ShipPattern pattern : catalog()) {
            Set<BlockPos> core = pattern.included(false).stream().map(ShipPattern.Block::pos).collect(Collectors.toSet());
            List<BlockPos> steps = pattern.included(false).stream().filter(cell -> cell.state().getBlock() instanceof StairBlock
                    && cell.state().getValue(StairBlock.FACING) == Direction.SOUTH).map(ShipPattern.Block::pos).toList();
            int lowest = steps.stream().mapToInt(BlockPos::getY).min().orElse(Integer.MAX_VALUE);
            for (BlockPos step : steps) {
                assertFalse(core.contains(step.above()) || core.contains(step.above(2)), pattern.name() + " stair without headroom at " + step);
                // The tile a player steps off from must clear a rising head too, not only the steps themselves.
                if (step.getY() == lowest) for (int dy = 0; dy <= 2; dy++)
                    assertFalse(core.contains(step.north().above(dy)), pattern.name() + " blocked stair approach at " + step.north().above(dy));
            }
        }
    }

    @Test void prefabRailingsFormReciprocalRunsWithRealCornerStates() {
        for (ShipPattern pattern : catalog()) {
            Map<BlockPos, BlockState> states = pattern.included(true).stream().collect(Collectors.toMap(
                    ShipPattern.Block::pos, ShipPattern.Block::state));
            List<ShipPattern.Block> railings = pattern.blocks().stream()
                    .filter(cell -> cell.decoration() && cell.state().getBlock() instanceof FenceBlock).toList();
            assertFalse(railings.isEmpty(), pattern.name());
            for (ShipPattern.Block railing : railings) {
                int arms = 0;
                assertFalse(railing.state().getValue(CrossCollisionBlock.WATERLOGGED), pattern.name());
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    boolean connected = railing.state().getValue(fenceProperty(direction));
                    BlockState neighbor = states.getOrDefault(railing.pos().relative(direction), Blocks.AIR.defaultBlockState());
                    boolean neighborRailing = neighbor.getBlock() instanceof FenceBlock;
                    if (connected) {
                        arms++;
                        assertFalse(neighbor.isAir(), pattern.name() + " phantom arm from " + railing.pos() + " toward " + direction);
                    }
                    if (neighborRailing) {
                        assertTrue(connected, pattern.name() + " missing arm from " + railing.pos() + " toward " + direction);
                        assertTrue(neighbor.getValue(fenceProperty(direction.getOpposite())),
                                pattern.name() + " one-way railing connection at " + railing.pos());
                    }
                }
                assertTrue(arms > 0, pattern.name() + " isolated railing at " + railing.pos());
            }
            if (pattern.id().getPath().replace("_steam", "").endsWith("_cutter"))
                assertTrue(railings.stream().anyMatch(cell -> hasArmOnBothAxes(cell.state())),
                        pattern.name() + " tapered bow has no corner railing state");
        }
    }

    /** The shop freighters must assemble with eight 40 kg cargo pods aboard, using the shipped mass rules. */
    @Test void shopFreightersLiftAFullPodLoad() throws java.io.IOException {
        com.google.gson.JsonObject rules = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/skydock/skydock_mass/default.json"))).getAsJsonObject();
        com.google.gson.JsonObject masses = rules.getAsJsonObject("blocks");
        double defaultMass = rules.get("default_mass").getAsDouble(), liftPerCell = rules.get("lift_per_cell").getAsDouble(), pod = masses.get("skydock:cargo_pod").getAsDouble();
        int perCell = rules.get("blocks_per_cell").getAsInt();
        Map<String, DockTier> freighters = Map.of("brig_freighter", DockTier.BRIG, "cruiser_freighter", DockTier.CRUISER,
                "cruiser_freighter_steam", DockTier.CRUISER, "dreadnought_freighter", DockTier.DREADNOUGHT);
        for (Map.Entry<String, DockTier> freighter : freighters.entrySet()) {
            String text = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/data/skydock/skydock_patterns/" + freighter.getKey() + ".json"));
            com.google.gson.JsonObject json = com.google.gson.JsonParser.parseString(text).getAsJsonObject();
            // Skydock's blocks are not registered in unit tests, so vanilla stand-ins take their place for the parse.
            ShipPattern pattern = BuiltInStandIns.parseShipped(freighter.getKey());
            assertTrue(pattern.shopOnly(), freighter.getKey());
            assertEquals(freighter.getValue(), pattern.tier(), freighter.getKey());
            assertConnected(pattern, false);
            assertConnected(pattern, true);
            Set<String> decorations = new HashSet<>();
            json.getAsJsonArray("decorations").forEach(e -> decorations.add(e.getAsString()));
            double mass = 0; int structural = 0, cells = 0, engines = 0, clamps = 0;
            for (var layer : json.getAsJsonArray("layers")) for (var row : layer.getAsJsonArray()) for (char c : row.getAsString().toCharArray()) {
                if (c == '.' || c == ' ' || decorations.contains(String.valueOf(c))) continue;
                String id = json.getAsJsonObject("palette").get(String.valueOf(c)).getAsString().split("\\[")[0];
                structural++; mass += masses.has(id) ? masses.get(id).getAsDouble() : defaultMass;
                if (id.equals("skydock:lift_cell")) cells++;
                if (id.endsWith("_engine_controls") || id.equals("skydock:aether_engine_breech")) engines++;
                if (id.equals("skydock:mooring_clamp")) clamps++;
            }
            String report = freighter.getKey() + ": " + structural + " blocks, " + mass + " kg, " + cells + " cells, " + engines + " engines";
            assertTrue(engines >= 1, report);
            assertEquals(1, clamps, report + ": a freighter needs its clamp to moor at a post, on skids or by glide");
            assertTrue(cells * liftPerCell >= mass + 8 * pod, report);
            assertTrue(cells >= (structural + perCell - 1) / perCell, report);
            assertTrue(pattern.blocks().size() <= freighter.getValue().defaultCap, report);
        }
    }

    private static void assertConnected(ShipPattern pattern, boolean decorations) {
        Set<BlockPos> occupied = pattern.included(decorations).stream().map(ShipPattern.Block::pos).collect(Collectors.toSet());
        Set<BlockPos> reached = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        BlockPos start = occupied.iterator().next();
        reached.add(start); open.add(start);
        while (!open.isEmpty()) for (BlockPos next : neighbors(open.removeFirst()))
            if (occupied.contains(next) && reached.add(next)) open.addLast(next);
        assertEquals(occupied.size(), reached.size(), report(pattern,
                count(pattern, Blocks.WHITE_WOOL), pattern.included(false).stream().mapToDouble(cell -> MassTable.mass(cell.state())).sum()));
    }

    private static List<BlockPos> neighbors(BlockPos pos) {
        return java.util.Arrays.stream(Direction.values()).map(pos::relative).toList();
    }

    private static int count(ShipPattern pattern, Block block) {
        return (int) pattern.included(false).stream().filter(cell -> cell.state().is(block)).count();
    }

    private static boolean hasArmOnBothAxes(BlockState state) {
        return (state.getValue(CrossCollisionBlock.NORTH) || state.getValue(CrossCollisionBlock.SOUTH))
                && (state.getValue(CrossCollisionBlock.EAST) || state.getValue(CrossCollisionBlock.WEST));
    }

    /**
     * The builder resolves every cell through {@code resolveConnected}. A brass conduit cannot be constructed here (the block registry is
     * frozen and Skydock's blocks are not registered), so this checks the seam: a railing gets its arms, and a non-connecting state, which
     * reaches {@code BrassConduitBlock.resolve}, comes back unchanged. The conduit's own linking is BrassConduitTest's.
     */
    @Test void patternCellsResolveRailingsAndPassOtherStatesThrough() {
        BlockState fence = Blocks.OAK_FENCE.defaultBlockState();
        Map<BlockPos, BlockState> cells = Map.of(BlockPos.ZERO, fence, BlockPos.ZERO.east(), fence, BlockPos.ZERO.north(), Blocks.STONE.defaultBlockState());
        BlockState resolved = ShipPatterns.resolveConnected(fence, BlockPos.ZERO, p -> cells.getOrDefault(p, Blocks.AIR.defaultBlockState()));
        assertTrue(resolved.getValue(CrossCollisionBlock.EAST), "railing joins the railing east");
        assertTrue(resolved.getValue(CrossCollisionBlock.NORTH), "railing joins the sturdy stone north");
        assertFalse(resolved.getValue(CrossCollisionBlock.SOUTH) || resolved.getValue(CrossCollisionBlock.WEST), "no arm toward air");
        BlockState stone = Blocks.STONE.defaultBlockState();
        assertTrue(stone == ShipPatterns.resolveConnected(stone, BlockPos.ZERO, p -> fence), "a non-connecting state is returned unchanged");
    }

    private static net.minecraft.world.level.block.state.properties.BooleanProperty fenceProperty(Direction direction) {
        return switch (direction) {
            case NORTH -> CrossCollisionBlock.NORTH;
            case EAST -> CrossCollisionBlock.EAST;
            case SOUTH -> CrossCollisionBlock.SOUTH;
            case WEST -> CrossCollisionBlock.WEST;
            default -> throw new IllegalArgumentException("Not horizontal: " + direction);
        };
    }

    private static String report(ShipPattern pattern, int cells, double mass) {
        AABB bounds = pattern.bounds(false);
        return String.format(java.util.Locale.ROOT,
                "%s: core=%d decoration=%d bounds=%dx%dx%d cells=%d lift=%.0f mass=%.0f",
                pattern.id(), pattern.included(false).size(), pattern.blocks().size() - pattern.included(false).size(),
                (int) bounds.getXsize(), (int) bounds.getYsize(), (int) bounds.getZsize(),
                cells, cells * MassTable.liftPerCell(), mass);
    }

    private record Dimensions(int width, int height, int length) {}
}
