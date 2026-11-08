package dev.skydock.ship;

import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import dev.skydock.engine.EngineDesign;
import dev.skydock.ship.HullStats.Part;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static dev.skydock.ship.StandIns.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class HullStatsTest {
    @BeforeAll static void bootstrapVanillaRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void decorationsCountAsBlocksButAddNoMassLiftOrStructure() {
        HullStats s = new HullStats(StandIns.CLASSIFIER);
        s.add(WOOL, false); s.add(PLANKS, false); s.add(LANTERN, false); s.add(WOOL, true); s.add(Blocks.AIR.defaultBlockState(), false);
        assertEquals(4, s.blocks()); assertEquals(2, s.structural()); assertEquals(20, s.mass()); assertEquals(1000, s.lift()); assertEquals(1, s.liftSources());
    }

    @Test void enginesCountEvenWhenDecorated() {
        HullStats s = new HullStats(StandIns.CLASSIFIER); s.add(ENGINE, true); s.add(AETHER, false);
        assertEquals(2, s.engines()); assertEquals(4.2, s.power(), 1e-12); assertEquals(.624, s.maxSpeed()); assertEquals(1, s.structural());
    }

    @Test void supportIsLiftSourcesTimesBlocksPerCell() {
        assertEquals(384, HullStats.of(List.of(WOOL, WOOL, WOOL, PLANKS), StandIns.CLASSIFIER).support(128));
    }

    @Test void partsCountOnlyOutsideDecorations() {
        HullStats s = new HullStats(StandIns.CLASSIFIER);
        s.add(FIN, false); s.add(FIN, true); s.add(FIN, false); s.add(STABILISER, false); s.add(nozzle(Direction.EAST), false);
        assertEquals(2, s.count(Part.RUDDER)); assertEquals(1, s.count(Part.STABILISER)); assertEquals(1, s.count(Part.NOZZLE));
        assertEquals(0, s.count(Part.CANNON)); assertEquals(0, s.count(Part.OIL_TANK));
        assertEquals(0, s.engines()); assertEquals(0, s.power()); assertEquals(0, s.maxSpeed());   // parts add no engine power or top speed
    }

    @Test void nozzlesCountByWhereTheyBlow() {
        HullStats s = HullStats.of(List.of(nozzle(Direction.SOUTH), nozzle(Direction.SOUTH), nozzle(Direction.EAST), nozzle(Direction.WEST),
                nozzle(Direction.DOWN), nozzle(Direction.UP), nozzle(Direction.NORTH), PLANKS), StandIns.CLASSIFIER);
        assertEquals(List.of(2, 1, 2, 1, 1), Arrays.stream(NozzleJob.values()).map(s::nozzles).toList());   // MAIN, REVERSE, SIDE, LIFT, TRIM
        HullStats decorated = new HullStats(StandIns.CLASSIFIER); decorated.add(nozzle(Direction.DOWN), true);
        assertEquals(0, decorated.nozzles(NozzleJob.LIFT), "a decorative cell is no nozzle");
    }

    @Test void everyPartHasItsTag() {
        assertEquals(List.of("rudders", "stabilisers", "fuel_bunkers", "envelopes", "skids", "cannons", "armour", "oil_tanks", "crystal_racks", "ducts", "nozzles"),
                Arrays.stream(Part.values()).map(p -> p.tag().location().getPath()).toList());
    }

    /** A formed steam small: a furnace stands in for its controller at {@code formed = 1}, iron blocks for its 46 body cells. */
    @Test void aFormedEngineCountsOnceWithItsDesignsNumbersAndNoSupport() {
        EngineDesign small = EngineDesign.forController(Era.STEAM, 1);
        BlockState controller = Blocks.FURNACE.defaultBlockState(), body = Blocks.IRON_BLOCK.defaultBlockState();
        HullStats.Classifier formed = new HullStats.Classifier() {
            public boolean decoration(BlockState s) { return CLASSIFIER.decoration(s); }
            public boolean liftCell(BlockState s) { return CLASSIFIER.liftCell(s); }
            public boolean engine(BlockState s) { return s == controller; }
            public boolean counts(BlockState s, Part p) { return CLASSIFIER.counts(s, p); }
            public double mass(BlockState s) { return s == controller ? 50 : s == body ? small.mass() / small.cells() : CLASSIFIER.mass(s); }
            public double lift(BlockState s) { return CLASSIFIER.lift(s); }
            public EngineKind kind(BlockState s) { return small.kind(); }
            public double thrust(BlockState s) { return small.thrust(); }
            public double maxSpeed(BlockState s) { return small.maxSpeed(); }
            public Direction nozzleFacing(BlockState s) { return null; }
            @Override public boolean machinery(BlockState s) { return s == controller || s == body; }
        };
        HullStats s = new HullStats(formed);
        s.add(PLANKS, false);
        double planks = s.mass();
        s.add(controller, false);
        for (int i = 0; i < small.cells() - 1; i++) s.add(body, false);
        assertEquals(1, s.engines());
        assertEquals(2.0, s.power(), 1e-12);
        assertEquals(.48, s.maxSpeed(), 1e-12);
        assertEquals(small.mass(), s.mass() - planks, small.mass() / small.cells(), "the engine weighs its design, within one cell");
        assertEquals(1, s.structural(), "the engine's cells carry no structural load");
        assertEquals(small.cells() + 1, s.blocks());
        assertEquals(0, s.liftSources());
    }

    @Test void aClassifierHasNoMachineryUnlessItSaysSo() {
        assertEquals(false, CLASSIFIER.machinery(PLANKS));
        assertEquals(false, CLASSIFIER.machinery(ENGINE), "an old engine stays structural");
    }
}
