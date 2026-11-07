package dev.skydock.ship;

import dev.skydock.ship.HullStats.Part;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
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
}
