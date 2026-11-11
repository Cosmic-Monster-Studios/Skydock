package dev.skydock.client;

import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.ShipPose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class HarbourHudTest {
    private static ClientCargo.Site site(ResourceKey<Level> dimension, int x, boolean harbour) {
        BlockPos pos = new BlockPos(x, 233, 0);
        return new ClientCargo.Site(GlobalPos.of(dimension, pos), pos, harbour, false);
    }

    @Test void theAlertComesUnderFiveMinutesOfFuel() {
        assertTrue(HarbourHud.lowFuel(299)); assertTrue(HarbourHud.lowFuel(0)); assertFalse(HarbourHud.lowFuel(300));
        assertFalse(HarbourHud.lowFuel(DriveTelemetry.NO_ENGINES), "a ship without engines needs no harbour");
    }
    @Test void itPointsAtTheNearestHarbourInThisDimension() {
        ClientCargo.Site near = site(Level.OVERWORLD, 400, true), far = site(Level.OVERWORLD, 900, true), outpost = site(Level.OVERWORLD, 50, false), nether = site(Level.NETHER, 10, true);
        assertEquals(Optional.of(near), HarbourHud.nearestHarbour(new ShipPose(0, 120, 0, 0), Level.OVERWORLD, List.of(far, outpost, nether, near)));
        assertEquals(Optional.empty(), HarbourHud.nearestHarbour(new ShipPose(0, 120, 0, 0), Level.OVERWORLD, List.of(outpost, nether)));
    }
}
