package dev.skydock.ship;

import dev.skydock.block.EngineKind;
import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class DriveTelemetryTest {
    private static HolderLookup.Provider registries;

    @BeforeAll static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
    }

    private static Ship hull() {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(256, 64, 0);
        ship.pose = new ShipPose(10, 80, -4, 30); ship.previousPose = ship.pose;
        ship.blocks.put(new BlockPos(1, 0, 1), Blocks.OAK_PLANKS.defaultBlockState());
        return ship;
    }

    @Test void enduranceIsFullLoadSecondsPerEngine() {
        assertEquals(DriveTelemetry.NO_ENGINES, DriveTelemetry.endurance(5000, 0));
        assertEquals(1200, DriveTelemetry.endurance(24_000, 1)); assertEquals(600, DriveTelemetry.endurance(24_000, 2));
        assertEquals(0, DriveTelemetry.endurance(0, 3)); assertEquals(0, DriveTelemetry.endurance(-40, 1)); assertEquals(65_534, DriveTelemetry.endurance(1e12, 1));
    }
    @Test void onlyTheFuelledEngineCountsOnAShipOfThreeEras() {
        // Runtime repro: an aether drive with 1824 furnace ticks lit and two crystals in a Crystal Rack, beside a dry turbine medium
        // and a dry steam small. Only the drive burns, at 6.875 furnace ticks per tick: 7247 ticks, 362 s.
        double aether = 11 / 1.60, turbine = 4.5 / 1.35, steam = 2.0 / 1.10;
        int endurance = DriveTelemetry.endurance(3,
                new DriveTelemetry.Store(new double[] {0}, new double[] {steam}, 0),
                new DriveTelemetry.Store(new double[] {0}, new double[] {turbine}, 0),
                new DriveTelemetry.Store(new double[] {1824 / aether}, new double[] {aether}, 2 * 24_000));
        assertEquals(362, endurance);
    }
    @Test void enduranceLastsUntilTheLastEngineRunsDry() {
        // Engines share nothing but the store: one with 1000 ticks of its own outlasts one with 200.
        assertEquals(1000, DriveTelemetry.lastDry(new double[] {1000, 200}, new double[] {1, 1}, 0), 1e-9);
        // The dry engine draws the store first: 600 ticks into it at rate 1 lasts it 200 + 600 = 800, still short of the other's 1000.
        assertEquals(1000, DriveTelemetry.lastDry(new double[] {1000, 200}, new double[] {1, 1}, 600), 1e-9);
        // 1000 into the store: the second engine draws it alone until 1000, then both share the last 200, ending at 1100.
        assertEquals(1100, DriveTelemetry.lastDry(new double[] {1000, 200}, new double[] {1, 1}, 1000), 1e-9);
        // An engine with nothing of its own still burns a stocked store at its own rate.
        assertEquals(400, DriveTelemetry.lastDry(new double[] {0}, new double[] {2.5}, 1000), 1e-9);
        assertEquals(0, DriveTelemetry.lastDry(new double[0], new double[0], 1000), 0);
        assertEquals(0, DriveTelemetry.lastDry(new double[] {0, 0}, new double[] {1, 2}, 0), 0);
    }
    @Test void equallyFuelledEnginesReadAsTheyAlwaysHave() {
        // Two brass engines with 1600 ticks each and a bunker of 3200 raw ticks: the old figure, own fuel plus the bunker over both engines.
        double old = (1600 + 1600 + dev.skydock.engine.FuelStores.fullLoadTicks(3200, new double[] {1, 1}));
        assertEquals(DriveTelemetry.endurance(old, 2),
                DriveTelemetry.endurance(2, new DriveTelemetry.Store(new double[] {1600, 1600}, new double[] {1, 1}, 3200)));
        assertEquals(DriveTelemetry.NO_ENGINES, DriveTelemetry.endurance(0));
        assertEquals(0, DriveTelemetry.endurance(2, new DriveTelemetry.Store(new double[] {0, 0}, new double[] {1, 1}, 0)));
    }
    @Test void fuelledMeansFuelAndEngines() {
        assertFalse(DriveTelemetry.fuelled(0)); assertTrue(DriveTelemetry.fuelled(1)); assertTrue(DriveTelemetry.fuelled(65_534)); assertFalse(DriveTelemetry.fuelled(DriveTelemetry.NO_ENGINES));
    }
    @Test void aHullInstallLeavesTheGaugeInputsUnchanged() {
        Ship flying = hull(); flying.telegraph = Telegraph.FLANK; flying.output = .75; flying.powered = true; flying.bestKind = EngineKind.OIL_TURBINE; flying.endurance = 900; flying.autopilotMode = 2;
        Ship installed = Ship.load(flying.save(registries, false), registries);
        assertEquals(DriveTelemetry.NO_ENGINES, installed.endurance, "a hull header carries no telemetry, so gauges would flash");
        DriveTelemetry.carry(flying, installed);
        assertEquals(Telegraph.FLANK, installed.telegraph); assertEquals(.75, installed.output); assertTrue(installed.powered);
        assertEquals(EngineKind.OIL_TURBINE, installed.bestKind); assertEquals(900, installed.endurance); assertEquals(2, installed.autopilotMode);
    }
    @Test void carryCopiesTheNozzleState() {
        Ship flying = hull(); flying.nozzles = new dev.skydock.engine.NozzleState(4, 0, 2, 2, 4, 0);
        Ship installed = Ship.load(flying.save(registries, false), registries);
        assertEquals(dev.skydock.engine.NozzleState.NONE, installed.nozzles, "live jets are never saved");
        DriveTelemetry.carry(flying, installed);
        assertEquals(flying.nozzles, installed.nozzles);
    }
}
