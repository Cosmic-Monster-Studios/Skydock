package dev.skydock.ship;

import dev.skydock.cargo.PodCargo;
import dev.skydock.cargo.PodTag;
import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class NpcRegionsTest {
    private static HolderLookup.Provider registries;

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
    }

    private static PodCargo pod(long contract, int index) {
        return new PodCargo(new PodTag(contract, index, false), "cargo.skydock.name.silk", GlobalPos.of(Level.OVERWORLD, new BlockPos(900, 64, 0)));
    }
    private static Ship ship(ShipKind kind, int region) {
        Ship ship = new Ship(); ship.kind = kind; ship.tier = DockTier.SCOUT; ship.dock = BlockPos.ZERO; ship.yard = ShipSavedData.yardOf(region);
        ship.pose = new ShipPose(0, 64, 0, 0); ship.previousPose = ship.pose;
        ship.blocks.put(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState());
        return ship;
    }

    @Test void aFreedRegionGoesOnlyToTheNextNpcShip() {
        ShipSavedData data = new ShipSavedData(); data.nextRegion = 7;
        assertEquals(7, data.takeNpcRegion()); assertEquals(8, data.nextRegion);
        data.freeNpcRegion(3);
        assertEquals(3, data.takeNpcRegion(), "the free list goes first");
        assertEquals(8, data.nextRegion, "reusing a region never moves the counter player launches take from");
        data.nextRegion = 1_000_000; assertEquals(-1, data.takeNpcRegion(), "the shipyard is full");
    }

    @Test void npcRegionsRoundTripWithTheirStolenPods() {
        ShipSavedData data = new ShipSavedData(); UUID id = new UUID(1, 2);
        data.npcLive.put(id, new ShipSavedData.NpcRegion(id, 9, DockTier.BRIG, new ArrayList<>(List.of(pod(41, 0), pod(41, 2)))));
        data.npcFree.add(3); data.npcFree.add(12);
        data.nextRegion = 13;   // already above every region, so the load's floor leaves it be and the tags can match
        CompoundTag saved = data.save(new CompoundTag(), registries);
        ShipSavedData back = ShipSavedData.load(saved, registries);
        assertEquals(data.npcLive, back.npcLive); assertEquals(List.copyOf(data.npcFree), List.copyOf(back.npcFree));
        assertEquals(saved, back.save(new CompoundTag(), registries));
        assertFalse(new ShipSavedData().save(new CompoundTag(), registries).contains("NpcLive"), "absent when empty");
    }

    @Test void nextRegionStaysAboveEveryLiveAndFreeNpcRegion() {
        ShipSavedData data = new ShipSavedData(); UUID id = new UUID(1, 2); data.nextRegion = 2;
        data.npcLive.put(id, new ShipSavedData.NpcRegion(id, 9, DockTier.SCOUT, new ArrayList<>())); data.npcFree.add(12);
        assertEquals(13, ShipSavedData.load(data.save(new CompoundTag(), registries), registries).nextRegion);
    }

    @Test void aDamagedNpcEntryCostsOnlyItselfAndItsRegionIsNeverReused() {
        ShipSavedData good = new ShipSavedData(); UUID id = new UUID(1, 2);
        good.npcLive.put(id, new ShipSavedData.NpcRegion(id, 9, DockTier.BRIG, new ArrayList<>(List.of(pod(41, 0)))));
        CompoundTag saved = good.save(new CompoundTag(), registries); ListTag live = saved.getList("NpcLive", Tag.TAG_COMPOUND);
        CompoundTag unknownTier = new CompoundTag(); unknownTier.putInt("Region", 30); unknownTier.putString("Tier", "NO_SUCH"); live.add(unknownTier);
        CompoundTag badRegion = new CompoundTag(); badRegion.putString("Region", "x"); live.add(badRegion);
        ShipSavedData back = ShipSavedData.load(saved, registries);
        assertEquals(good.npcLive, back.npcLive); assertTrue(back.npcFree.isEmpty());
        assertTrue(back.nextRegion >= 31, "region 30 may still hold a hull, so no one is given it");
    }

    @Test void npcShipsAreNeverWrittenToTheShipList() {
        ShipSavedData data = new ShipSavedData(); Ship mine = ship(ShipKind.PLAYER, 1), pirate = ship(ShipKind.PIRATE, 2);
        data.ships.put(mine.id, mine); data.ships.put(pirate.id, pirate);
        ListTag list = data.save(new CompoundTag(), registries).getList("Ships", Tag.TAG_COMPOUND);
        assertEquals(1, list.size()); assertEquals(mine.id, list.getCompound(0).getUUID("Id"));
    }

    @Test void aPirateRecordInTheShipListIsDiscarded() {
        ListTag ships = new ListTag(); ships.add(ship(ShipKind.PIRATE, 4).save(registries, true));
        CompoundTag tag = new CompoundTag(); tag.put("Ships", ships);
        ShipSavedData back = ShipSavedData.load(tag, registries);
        assertTrue(back.ships.isEmpty()); assertTrue(back.quarantined.isEmpty(), "not corruption: this version never writes one");
        assertEquals(5, back.nextRegion, "its region is still never reused");
    }

    @Test void releasingTheLiveRegionsFreesEveryOne() {
        ShipSavedData data = new ShipSavedData(); UUID a = new UUID(1, 1), b = new UUID(2, 2);
        ShipSavedData.NpcRegion first = new ShipSavedData.NpcRegion(a, 9, DockTier.BRIG, new ArrayList<>(List.of(pod(41, 0))));
        ShipSavedData.NpcRegion second = new ShipSavedData.NpcRegion(b, 4, DockTier.SCOUT, new ArrayList<>());
        data.npcLive.put(a, first); data.npcLive.put(b, second);
        assertEquals(List.of(first, second), data.releaseLive());
        assertTrue(data.npcLive.isEmpty()); assertEquals(List.of(9, 4), List.copyOf(data.npcFree));
    }
}
