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
}
