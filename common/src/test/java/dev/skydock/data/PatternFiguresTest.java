package dev.skydock.data;

import dev.skydock.block.Era;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape;
import dev.skydock.engine.NozzleState;
import dev.skydock.ship.FlightDynamics;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.skydock.data.BuiltInStandIns.KINDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a dock lists of a ship: the power, turn, climb and speed its engines and jets can give it. */
class PatternFiguresTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** The dock screen's figures are what the ship can reach: power through the aft jets, turn from off-center side jets, climb from lift jets. */
    @Test void patternFiguresCountOnlyWhatTheJetsPass() {
        for (ShipPattern pattern : BuiltInStandIns.catalog()) {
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
}
