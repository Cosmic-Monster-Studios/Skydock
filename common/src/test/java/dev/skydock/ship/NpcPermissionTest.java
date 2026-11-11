package dev.skydock.ship;

import dev.skydock.data.DockTier;
import dev.skydock.pirate.Wrecks;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NpcPermissionTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static Ship pirate() {
        Ship ship = new Ship(); ship.kind = ShipKind.PIRATE; ship.tier = DockTier.BRIG;
        ship.dock = new BlockPos(5000, 120, 0); ship.yard = ShipSavedData.yardOf(3);
        ship.pose = new ShipPose(5000, 120, 0, 0); ship.previousPose = ship.pose;
        ship.blocks.put(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState());
        return ship;
    }

    @Test void npcShipsPermitNobody() {
        Ship p = pirate(); p.owner = UUID.randomUUID();
        assertFalse(ShipManager.permitted(null, p), "the kind is checked before any player");
        p.wrecked = true; assertFalse(ShipManager.permitted(null, p), "wreck or not");
    }
    @Test void onlyAWreckIsEverLootable() {
        assertFalse(ShipManager.mayLoot(null, pirate()), "a live pirate");
        Ship mine = pirate(); mine.kind = ShipKind.PLAYER; mine.wrecked = true;
        assertFalse(ShipManager.mayLoot(null, mine), "a player ship is used through permissions, never looted");
    }
    @Test void creditedCrewsLootFirstThenAnyoneForTenMinutes() {
        assertTrue(Wrecks.mayLoot(0, true)); assertFalse(Wrecks.mayLoot(0, false));
        assertFalse(Wrecks.mayLoot(2_399, false)); assertTrue(Wrecks.mayLoot(2_400, false));
        assertTrue(Wrecks.mayLoot(11_999, false)); assertFalse(Wrecks.mayLoot(12_000, true));
        assertFalse(Wrecks.mayLoot(-1, true), "time that ran backwards opens nothing");
    }
    @Test void aRecordedWreckOpensByItsCrewsAndItsClock() {
        UUID ship = new UUID(7, 7), crew = new UUID(1, 1), stranger = new UUID(2, 2);
        try {
            assertFalse(Wrecks.mayLoot(crew, ship, 100), "no record, no loot");
            Wrecks.record(ship, 100, java.util.Set.of(crew));
            assertTrue(Wrecks.mayLoot(crew, ship, 100)); assertFalse(Wrecks.mayLoot(stranger, ship, 100));
            assertTrue(Wrecks.creditedOnly(ship, 100)); assertFalse(Wrecks.creditedOnly(ship, 2_500));
            assertTrue(Wrecks.mayLoot(stranger, ship, 2_500));
            Wrecks.forget(ship); assertFalse(Wrecks.mayLoot(crew, ship, 100));
        } finally { Wrecks.clear(); }
    }
    @Test void onlyALootContainerOpensOnAWreck() {
        assertTrue(ShipInteractions.opensAsLoot(new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState())));
        assertTrue(ShipInteractions.opensAsLoot(new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState())));
        assertFalse(ShipInteractions.opensAsLoot(new FurnaceBlockEntity(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState())), "a container, but not loot");
        assertFalse(ShipInteractions.opensAsLoot(null));
    }
    @Test void anNpcShipHoldsNoBerthAndCannotBeSummoned() {
        Ship p = pirate();
        assertFalse(ShipManager.summonable(p, Level.OVERWORLD, p.dock));
        ShipSavedData data = new ShipSavedData(); data.ships.put(p.id, p);
        assertFalse(data.reserves(Level.OVERWORLD, p.dock, null), "its inert dock reserves nothing");
    }
    @Test void npcShipsNeverLapseOrSleep() {
        // lapses guards the drive lapses, so 30 unattended seconds never cut a pirate's cruise or telegraph; it also wraps the
        // Autopilot.lapse lines, which already spare NPC mode (AutopilotTest.lapseRulesSpareNpc)
        assertFalse(ShipManager.lapses(pirate())); Ship mine = pirate(); mine.kind = ShipKind.PLAYER; assertTrue(ShipManager.lapses(mine));
    }
    @Test void playerShipsKeepFlyingThroughWaterAndDroppingDebris() {
        Ship mine = pirate(); mine.kind = ShipKind.PLAYER;
        assertFalse(ShipPhysics.fluidIsTerrain(mine)); assertTrue(ShipPhysics.fluidIsTerrain(pirate()));
        assertTrue(ShipDamage.drops(mine)); assertFalse(ShipDamage.drops(pirate()), "pirates cannot be farmed for blocks");
    }
    @Test void aSinkingWreckBreaksNoShipItLandsOn() {
        dev.skydock.data.CollisionRules rules = dev.skydock.data.CollisionRules.DEFAULT;
        Ship wreck = pirate(); wreck.wrecked = true;
        assertFalse(ShipDamage.damagesOthers(rules, wreck));
        wreck.wrecked = false; assertTrue(ShipDamage.damagesOthers(rules, wreck), "a live pirate rams as before");
    }
    @Test void aWreckSinksAsIfItHadNoLift() {
        Ship wreck = pirate(); wreck.lift = 40_000; wreck.mass = 26_000; wreck.wrecked = true;
        assertEquals(0, ShipPhysics.buoyantLift(wreck));
        wreck.wrecked = false; assertEquals(40_000, ShipPhysics.buoyantLift(wreck));
    }
    @Test void aStruckNpcShipIsStillRefreshedWithTheBatch() {
        // ShipManager.tick refreshes last tick's struck ships (mass, lift, fuel) only when they are still editable; an NPC hull and its wreck are.
        Ship p = pirate(); assertTrue(ShipEdits.editable(p));
        p.wrecked = true; assertTrue(ShipEdits.editable(p));
    }
}
