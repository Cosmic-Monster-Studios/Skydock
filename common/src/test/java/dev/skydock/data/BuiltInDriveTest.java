package dev.skydock.data;

import dev.skydock.block.Era;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.NozzleJob;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.skydock.data.BuiltInStandIns.KINDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every built-in flies on its multiblock engine: the engine is whole, its jets are reached and clear, and it lifts itself at its listed speed. */
class BuiltInDriveTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static List<ShipPattern> catalog() { return ShipPatterns.createTestCatalog(); }

    private static Map<BlockPos, BlockState> cells(ShipPattern pattern, boolean decorations) {
        Map<BlockPos, BlockState> map = new HashMap<>();
        for (ShipPattern.Block cell : pattern.included(decorations)) map.put(cell.pos(), cell.state());
        return map;
    }

    private static boolean steamTwin(ShipPattern pattern) { return pattern.id().getPath().endsWith("_steam"); }
    private static String family(ShipPattern pattern) {
        String path = pattern.id().getPath().replace("_steam", "");
        return path.substring(path.indexOf('_') + 1);
    }

    @Test void theCatalogHoldsTheTwelveAndTheirThreeSteamTwins() {
        assertEquals(15, catalog().size());
        assertEquals(3, catalog().stream().filter(BuiltInDriveTest::steamTwin).count());
    }

    @Test void everyBuiltInCarriesItsTierEngineWhole() {
        Comparator<EngineDesign> byId = Comparator.comparing(EngineDesign::id);
        for (ShipPattern pattern : catalog()) {
            Map<BlockPos, BlockState> cells = cells(pattern, true);
            Map<BlockPos, EngineDesign> controllers = BuiltInStandIns.controllers(pattern);
            List<EngineDesign> found = new ArrayList<>(controllers.values()), expected = new ArrayList<>(BuiltInStandIns.expectedEngines(pattern));
            found.sort(byId); expected.sort(byId);
            assertEquals(expected, found, pattern.id() + " engines");
            for (Map.Entry<BlockPos, EngineDesign> controller : controllers.entrySet()) {
                EngineDesign design = controller.getValue();
                assertEquals(Direction.NORTH, cells.get(controller.getKey()).getValue(BlockStateProperties.HORIZONTAL_FACING),
                        pattern.id() + ": the crew reach the controller from the bow");
                EngineShape shape = EngineShape.of(design);
                net.minecraft.world.level.levelgen.structure.BoundingBox box = net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingPositions(
                        shape.cells().stream().map(c -> shape.world(controller.getKey(), Direction.NORTH, c)).toList()).orElseThrow();
                for (Map.Entry<BlockPos, BlockState> other : cells.entrySet())
                    assertFalse(box.isInside(other.getKey()) && other.getValue().is(Blocks.LANTERN), pattern.id() + ": a lantern in the engine at " + other.getKey());
                for (EngineShape.Cell cell : shape.cells()) {
                    if (cell.role() == EngineShape.Role.CONTROLLER) continue;
                    BlockPos pos = shape.world(controller.getKey(), Direction.NORTH, cell);
                    BlockState state = cells.get(pos);
                    assertNotNull(state, pattern.id() + " lost " + design.id() + " cell " + cell.index() + " at " + pos);
                    assertTrue(state.is(BuiltInStandIns.BODIES.get(design.era()).get(cell.role())),
                            pattern.id() + ": " + design.id() + " cell " + cell.index() + " at " + pos + " holds " + state);
                }
            }
        }
    }

    @Test void everyBuiltInDrivesAtFullThrust() {
        for (ShipPattern pattern : catalog()) {
            Map<BlockPos, BlockState> cells = cells(pattern, true);
            DriveNetworks nets = BuiltInStandIns.networks(pattern);
            double thrust = BuiltInStandIns.controllers(pattern).values().stream().mapToDouble(EngineDesign::thrust).sum();
            assertEquals(thrust, nets.forwardThrust(p -> KINDS.engine(p, cells.get(p)).thrust()), 1e-9, pattern.id() + " drives through its aft jets");
            int jets = 0, reached = 0;
            for (BlockState state : cells.values()) if (KINDS.nozzle(state) != null) jets++;
            for (DriveNetworks.Network n : nets.networks()) {
                reached += n.nozzles().size();
                assertEquals(0, n.blocked(), pattern.id() + " has a jet blowing into its own hull");
            }
            assertEquals(jets, reached, pattern.id() + ": every jet is reached by a duct from an engine");
        }
    }

    /** The dock screen's figures are what the ship can reach: power through the aft jets, turn from off-centre side jets, climb from lift jets. */
    @Test void patternFiguresCountOnlyWhatTheJetsPass() {
        for (ShipPattern pattern : catalog()) {
            ShipPattern.Stats stats = pattern.stats(false, dev.skydock.ship.StandIns.CLASSIFIER, KINDS);
            double thrust = BuiltInStandIns.controllers(pattern).values().stream().mapToDouble(EngineDesign::thrust).sum();
            assertEquals(thrust, stats.power(), 1e-9, pattern.id() + " power");
            NozzleState fitted = NozzleState.fitted(BuiltInStandIns.networks(pattern));
            assertEquals(ShipPattern.turnRate(stats.mass(), Math.max(stats.width(), stats.length()), 0, fitted.turnSide()), stats.turnRate(), 1e-9, pattern.id().toString());
            assertEquals(ShipPattern.climbRate(stats.mass(), stats.lift(), fitted.lift(), true), stats.climbRate(), 1e-9, pattern.id().toString());
        }
        // A jet buried in the hull passes nothing: one steam small behind a single aft jet gives 2.0, and 0 once a block stands in front.
        EngineDesign small = EngineDesign.byId("steam_engine_small").orElseThrow();
        EngineShape shape = EngineShape.of(small);
        List<ShipPattern.Block> cells = new ArrayList<>();
        BlockPos controller = new BlockPos(5, 1, 5);
        BlockPos outlet = null;
        for (EngineShape.Cell cell : shape.cells()) {
            BlockPos pos = shape.world(controller, Direction.NORTH, cell);
            BlockState state = cell.role() == EngineShape.Role.CONTROLLER ? Blocks.LOOM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    : BuiltInStandIns.BODIES.get(Era.STEAM).get(cell.role()).defaultBlockState();
            if (cell.role() == EngineShape.Role.OUTLET) outlet = pos;
            cells.add(new ShipPattern.Block(pos, state, false));
        }
        cells.add(new ShipPattern.Block(new BlockPos(5, 8, 5), Blocks.LECTERN.defaultBlockState(), false));
        cells.add(new ShipPattern.Block(outlet.south(), Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH), false));
        ShipPattern open = new ShipPattern(dev.skydock.Skydock.id("open"), "Open", "", DockTier.SCOUT, cells);
        assertEquals(2.0, open.stats(false, dev.skydock.ship.StandIns.CLASSIFIER, KINDS).power(), 1e-9);
        List<ShipPattern.Block> buried = new ArrayList<>(cells);
        buried.add(new ShipPattern.Block(outlet.south(2), Blocks.OAK_PLANKS.defaultBlockState(), false));
        assertEquals(0, new ShipPattern(dev.skydock.Skydock.id("buried"), "Buried", "", DockTier.SCOUT, buried)
                .stats(false, dev.skydock.ship.StandIns.CLASSIFIER, KINDS).power(), 1e-9);
    }

    /**
     * The dock's speed is what the ship reaches at FULL: a hull too heavy for its thrust to reach the engine's limit, as the Bastion
     * is, shows its terminal speed under drag, not the limit it never reaches.
     */
    @Test void theDockSpeedIsTheSpeedReachedAtFull() {
        EngineDesign small = EngineDesign.byId("steam_engine_small").orElseThrow();
        EngineShape shape = EngineShape.of(small);
        List<ShipPattern.Block> cells = new ArrayList<>();
        BlockPos controller = new BlockPos(5, 1, 5);
        for (EngineShape.Cell cell : shape.cells()) {
            BlockPos pos = shape.world(controller, Direction.NORTH, cell);
            BlockState state = cell.role() == EngineShape.Role.CONTROLLER ? Blocks.LOOM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    : BuiltInStandIns.BODIES.get(Era.STEAM).get(cell.role()).defaultBlockState();
            cells.add(new ShipPattern.Block(pos, state, false));
            if (cell.role() == EngineShape.Role.OUTLET)
                cells.add(new ShipPattern.Block(pos.south(), Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH), false));
        }
        ShipPattern light = new ShipPattern(dev.skydock.Skydock.id("light"), "Light", "", DockTier.SCOUT, cells);
        ShipPattern.Stats lightStats = light.stats(false, dev.skydock.ship.StandIns.CLASSIFIER, KINDS);
        assertEquals(small.maxSpeed(), lightStats.topSpeed(), 1e-9, "a light hull reaches its engine's limit");
        List<ShipPattern.Block> ballast = new ArrayList<>(cells);
        for (int x = 20; x < 45; x++) for (int z = 0; z < 45; z++) for (int y = 20; y < 25; y++)
            ballast.add(new ShipPattern.Block(new BlockPos(x, y, z), Blocks.OBSIDIAN.defaultBlockState(), false));
        ShipPattern.Stats heavy = new ShipPattern(dev.skydock.Skydock.id("heavy"), "Heavy", "", DockTier.BRIG, ballast)
                .stats(false, dev.skydock.ship.StandIns.CLASSIFIER, KINDS);
        double terminal = FlightDynamics.ACCELERATION / (1 - FlightDynamics.DRAG) * heavy.power() / FlightDynamics.inertia(heavy.mass());
        assertTrue(terminal < small.maxSpeed(), "the ballast keeps the hull under the limit");
        assertEquals(terminal, heavy.topSpeed(), 1e-9, "a heavy hull shows the speed its thrust holds against drag");
    }

    @Test void nozzleJobsMatchTheFamily() {
        for (ShipPattern pattern : catalog()) {
            NozzleState fitted = NozzleState.fitted(BuiltInStandIns.networks(pattern));
            String family = family(pattern), report = pattern.id().toString();
            int aft = switch (pattern.tier()) {
                case SCOUT -> family.equals("twinhull") ? 2 : 1;
                case BRIG -> 2;
                case CRUISER -> steamTwin(pattern) ? 4 : 3;
                case DREADNOUGHT -> 3;
            };
            Era era = BuiltInStandIns.controllers(pattern).values().iterator().next().era();
            assertEquals(aft * dev.skydock.engine.NozzleBlock.capacity(era), fitted.mainCapacity(), 1e-9, report + " aft jets");
            assertEquals(0, fitted.reverseCapacity(), report);
            assertEquals(0, fitted.trim(), report);
            assertEquals(family.equals("cutter") ? 2 : 0, fitted.slideSide(), report + " side jets");
            assertEquals(family.equals("cutter") ? 2 : 0, fitted.turnSide(), report + " side jets sit off-centre");
            assertEquals(family.equals("hauler") ? pattern.tier() == DockTier.SCOUT ? 2 : 4 : 0, fitted.lift(), report + " lift jets");
            if (family.equals("twinhull")) {
                int centre = (int) pattern.bounds(false).minX + (int) pattern.bounds(false).getXsize() / 2, left = 0, right = 0;
                for (DriveNetworks.Network n : BuiltInStandIns.networks(pattern).networks()) for (DriveNetworks.Nozzle z : n.nozzles())
                    if (z.job() == NozzleJob.MAIN) { if (z.cell().getX() < centre) left++; else if (z.cell().getX() > centre) right++; }
                assertTrue(left >= 1 && left == right, report + ": each hull blows aft through as many jets as the other (" + left + ", " + right + ")");
            }
        }
    }

    @Test void everyBuiltInLiftsItselfAndStaysUnderItsMassCeiling() {
        for (ShipPattern pattern : catalog()) {
            Map<BlockPos, BlockState> cells = cells(pattern, true);
            double mass = 0; int lift = 0;
            for (ShipPattern.Block cell : pattern.included(false)) {
                mass += BuiltInStandIns.mass(cell.state());
                if (cell.state().is(Blocks.WHITE_WOOL)) lift++;
            }
            String report = String.format(java.util.Locale.ROOT, "%s: %d cells, %.0f kg", pattern.id(), lift, mass);
            assertTrue(lift * 1000.0 >= mass, report);
            DriveNetworks nets = BuiltInStandIns.networks(pattern);
            double thrust = nets.forwardThrust(p -> KINDS.engine(p, cells.get(p)).thrust());
            double cap = BuiltInStandIns.controllers(pattern).values().stream().mapToDouble(EngineDesign::maxSpeed).max().orElseThrow();
            double listed = steamTwin(pattern) ? 10.0 : switch (pattern.tier()) {
                case SCOUT -> 9.6;
                case BRIG -> 10.0;
                case CRUISER -> 11.6;
                case DREADNOUGHT -> 12.5;
            };
            assertEquals(listed, 20 * Vectoring.topSpeed(0, thrust, cap, mass), .05, report + " reaches its listed speed");
        }
    }

    @Test void theControllerFacesAWalkableCell() {
        for (ShipPattern pattern : catalog()) {
            Map<BlockPos, BlockState> all = cells(pattern, true), core = cells(pattern, false);
            for (BlockPos controller : BuiltInStandIns.controllers(pattern).keySet()) {
                BlockPos front = controller.north();
                assertFalse(all.containsKey(front), pattern.id() + ": something stands in front of the controller at " + front);
                assertFalse(all.containsKey(front.above()), pattern.id() + ": no headroom in front of the controller at " + front);
                BlockState floor = core.get(front.below());
                assertTrue(floor != null && floor.isFaceSturdy(EmptyBlockGetter.INSTANCE, front.below(), Direction.UP),
                        pattern.id() + ": no floor in front of the controller at " + front.below());
            }
        }
    }

    /** The shop freighters fly as the haulers do: their engines whole and facing the bow, all thrust through clear aft jets, four lift jets. */
    @Test void everyFreighterDrivesAtFullThrustWithFourLiftJets() {
        Map<String, List<EngineDesign>> engines = Map.of(
                "brig_freighter", List.of(EngineDesign.byId("steam_engine_medium").orElseThrow()),
                "cruiser_freighter", List.of(EngineDesign.byId("turbine_engine_large").orElseThrow()),
                "cruiser_freighter_steam", List.of(EngineDesign.byId("steam_engine_medium").orElseThrow(), EngineDesign.byId("steam_engine_medium").orElseThrow()),
                "dreadnought_freighter", List.of(EngineDesign.byId("aether_engine_large").orElseThrow()));
        for (Map.Entry<String, List<EngineDesign>> freighter : engines.entrySet()) {
            ShipPattern pattern = BuiltInStandIns.parseShipped(freighter.getKey());
            String report = freighter.getKey();
            Map<BlockPos, BlockState> cells = cells(pattern, true), core = cells(pattern, false);
            Map<BlockPos, EngineDesign> controllers = BuiltInStandIns.controllers(pattern);
            assertEquals(freighter.getValue(), List.copyOf(controllers.values()), report + " engines");
            for (Map.Entry<BlockPos, EngineDesign> controller : controllers.entrySet()) {
                EngineShape shape = EngineShape.of(controller.getValue());
                for (EngineShape.Cell cell : shape.cells()) {
                    BlockState state = cells.get(shape.world(controller.getKey(), Direction.NORTH, cell));
                    assertTrue(state != null && (cell.role() == EngineShape.Role.CONTROLLER ? BuiltInStandIns.CONTROLLERS.containsKey(state.getBlock())
                            : state.is(BuiltInStandIns.BODIES.get(controller.getValue().era()).get(cell.role()))), report + " cell " + cell.index());
                }
                BlockPos front = controller.getKey().north();
                assertFalse(cells.containsKey(front) || cells.containsKey(front.above()), report + ": the controller's front is clear");
                assertTrue(core.containsKey(front.below()), report + ": the controller's front has a floor");
            }
            DriveNetworks nets = BuiltInStandIns.networks(pattern);
            double thrust = freighter.getValue().stream().mapToDouble(EngineDesign::thrust).sum();
            assertEquals(thrust, nets.forwardThrust(p -> KINDS.engine(p, cells.get(p)).thrust()), 1e-9, report + " drives through its aft jets");
            int jets = 0, reached = 0;
            for (BlockState state : cells.values()) if (KINDS.nozzle(state) != null) jets++;
            for (DriveNetworks.Network n : nets.networks()) { reached += n.nozzles().size(); assertEquals(0, n.blocked(), report + " blocked jets"); }
            assertEquals(jets, reached, report + ": every jet is reached");
            NozzleState fitted = NozzleState.fitted(nets);
            assertEquals(4, fitted.lift(), report + " lift jets");
            assertEquals(0, fitted.slideSide() + fitted.trim(), report);
            Era era = freighter.getValue().getFirst().era();
            long stores = core.values().stream().filter(s -> BuiltInStandIns.eraOf(BuiltInStandIns.STORES, s) == era).count();
            assertEquals(freighter.getValue().size(), stores, report + " fuel stores");
        }
    }

    @Test void everyBuiltInCarriesItsEraStore() {
        for (ShipPattern pattern : catalog()) {
            Map<Era, Integer> stores = new HashMap<>();
            for (ShipPattern.Block cell : pattern.included(false)) {
                Era era = BuiltInStandIns.eraOf(BuiltInStandIns.STORES, cell.state());
                if (era != null) stores.merge(era, 1, Integer::sum);
            }
            Map<Era, Integer> expected = steamTwin(pattern) ? Map.of(Era.STEAM, 2) : Map.of(switch (pattern.tier()) {
                case SCOUT, BRIG -> Era.STEAM;
                case CRUISER -> Era.TURBINE;
                case DREADNOUGHT -> Era.AETHER;
            }, 1);
            assertEquals(expected, stores, pattern.id() + " fuel stores");
        }
    }
}
