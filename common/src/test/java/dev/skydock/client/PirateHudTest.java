package dev.skydock.client;

import dev.skydock.data.DockTier;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipKind;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** The pirate alert names the nearest live pirate in range, and a first encounter shows the Fire key. */
class PirateHudTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A one-cell ship at (x, 120, 0). */
    private static Ship ship(ShipKind kind, double x, boolean wrecked) {
        Ship ship = new Ship(); ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.kind = kind; ship.wrecked = wrecked;
        ship.pose = ship.previousPose = new ShipPose(x, 120, 0, 0);
        ship.blocks.put(new BlockPos(16, 0, 16), Blocks.STONE.defaultBlockState());
        return ship;
    }

    @Test void theNearestLivePirateWithin256Alerts() {
        Ship near = ship(ShipKind.PIRATE, 100, false), far = ship(ShipKind.PIRATE, 400, false), wreck = ship(ShipKind.PIRATE, 50, true), mine = ship(ShipKind.PLAYER, 20, false);
        assertEquals(Optional.of(near), PirateHud.nearestHostile(new Vec3(0, 120, 0), List.of(far, wreck, mine, near), PirateHud.RANGE));
        assertEquals(Optional.empty(), PirateHud.nearestHostile(new Vec3(0, 120, 0), List.of(far, wreck, mine), PirateHud.RANGE), "wrecks and player ships never alert");
    }
    @Test void theFireHintIsForAFirstEncounterOnly() {
        assertTrue(PirateHud.hints(1, true)); assertFalse(PirateHud.hints(2, true)); assertFalse(PirateHud.hints(1, false)); assertFalse(PirateHud.hints(0, true));
    }
    @Test void pirateSearchlightsShineRed() {
        assertEquals(0xFF3020, SearchlightBeams.beamColour(ship(ShipKind.PIRATE, 0, false)));
        assertEquals(0xFFF2D8, SearchlightBeams.beamColour(ship(ShipKind.PLAYER, 0, false)));
        assertEquals(0xFFF2D8, SearchlightBeams.beamColour(null), "a lamp in the world");
    }
}
