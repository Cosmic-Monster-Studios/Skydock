package dev.skydock.ship;

import dev.skydock.block.EngineKind;
import dev.skydock.engine.Burner;
import dev.skydock.engine.FuelStores;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One engine loop burns old and new engines alike, sorting their thrust by {@link Burner#direct()}. */
class BurnerLoopTest {
    private static final BlockPos A = new BlockPos(0, 0, 0), B = new BlockPos(3, 0, 0);

    /** A burner that burns when {@code fuelled}, recording each load it is asked for. */
    private record Fake(EngineKind kind, double thrust, double maxSpeed, boolean direct, boolean fuelled, List<Double> loads) implements Burner {
        Fake(EngineKind kind, double thrust, double maxSpeed, boolean direct, boolean fuelled) { this(kind, thrust, maxSpeed, direct, fuelled, new ArrayList<>()); }
        @Override public double fuelEfficiency() { return 1; }
        @Override public boolean burn(double load, FuelStores stores) { loads.add(load); return fuelled; }
        @Override public double fuelTicks() { return fuelled ? 1 : 0; }
    }

    private static Map<BlockPos, Burner> of(Burner a, Burner b) {
        Map<BlockPos, Burner> burners = new LinkedHashMap<>();
        burners.put(A, a);
        if (b != null) burners.put(B, b);
        return burners;
    }

    @Test void oldEnginesAddDirectlyAndNewOnesSeparately() {
        ShipPhysics.Burned burned = ShipPhysics.burnAll(of(new Fake(EngineKind.BRASS, 1.0, .42, true, true),
                new Fake(EngineKind.STEAM_SMALL, 2.0, .48, false, true)), p -> 1, FuelStores.NONE);
        assertEquals(1.0, burned.direct(), 0);
        assertEquals(2.0, burned.multiblock(), 0);
    }

    @Test void theBestKindAndFastestLimitWin() {
        ShipPhysics.Burned burned = ShipPhysics.burnAll(of(new Fake(EngineKind.BRASS, 1.0, .42, true, true),
                new Fake(EngineKind.STEAM_SMALL, 2.0, .48, false, true)), p -> 1, FuelStores.NONE);
        assertEquals(EngineKind.STEAM_SMALL, burned.best());
        assertEquals(.48, burned.maxSpeed(), 0);
    }

    @Test void burnedAtListsOnlyMultiblockEnginesThatBurned() {
        ShipPhysics.Burned burned = ShipPhysics.burnAll(of(new Fake(EngineKind.STEAM_SMALL, 2.0, .48, false, true),
                new Fake(EngineKind.STEAM_MEDIUM, 3.5, .50, false, false)), p -> 1, FuelStores.NONE);
        assertEquals(Map.of(A, 2.0), burned.burnedAt());
    }

    @Test void eachEngineGetsItsOwnLoad() {
        Fake a = new Fake(EngineKind.STEAM_SMALL, 2.0, .48, false, true), b = new Fake(EngineKind.OIL_TURBINE, 4.5, .552, false, true);
        ShipPhysics.burnAll(of(a, b), p -> p.equals(A) ? .5 : 1.0, FuelStores.NONE);
        assertEquals(List.of(.5), a.loads());
        assertEquals(List.of(1.0), b.loads());
    }

    @Test void aDryBurnerAddsNothing() {
        ShipPhysics.Burned burned = ShipPhysics.burnAll(of(new Fake(EngineKind.AETHER, 3.2, .624, true, false),
                new Fake(EngineKind.AETHER_DRIVE, 11.0, .624, false, false)), p -> 1, FuelStores.NONE);
        assertEquals(0, burned.direct(), 0);
        assertEquals(0, burned.multiblock(), 0);
        assertEquals(0, burned.maxSpeed(), 0);
        assertNull(burned.best());
        assertTrue(burned.burnedAt().isEmpty());
    }

    @Test void noBurnersGivesNothing() {
        ShipPhysics.Burned burned = ShipPhysics.burnAll(Map.of(), p -> 1, FuelStores.NONE);
        assertNull(burned.best());
        assertEquals(0, burned.direct(), 0);
        assertEquals(0, burned.multiblock(), 0);
        assertEquals(0, burned.maxSpeed(), 0);
        assertTrue(burned.burnedAt().isEmpty());
    }
}
