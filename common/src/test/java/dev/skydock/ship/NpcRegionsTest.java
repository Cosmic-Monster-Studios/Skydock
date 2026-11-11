package dev.skydock.ship;

import dev.skydock.cargo.PodCargo;
import dev.skydock.cargo.PodTag;
import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import dev.skydock.Skydock;
import dev.skydock.data.ShipPattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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

    @Test void aWipeRemovesEachBlockEntityBeforeItsBlockAndSkipsEmptySections() {
        BlockPos corner = ShipSavedData.yardOf(2), hull = corner.offset(1, 0, 1), elsewhere = corner.offset(17, 0, 1);
        List<String> log = new ArrayList<>(); Set<SectionPos> walked = new HashSet<>();
        NpcShips.wipe(corner, DockTier.SCOUT, s -> { walked.add(s); return s.equals(SectionPos.of(hull)); },
                Set.of(hull, elsewhere)::contains, p -> log.add("entity " + p), p -> log.add("air " + p));
        assertEquals(List.of("entity " + hull, "air " + hull), log, "the block entity goes first, so a chest never spills");
        assertEquals(8, walked.size(), "a scout envelope at y 64 spans 2 x 2 x 2 sections, each read once");
    }
    @Test void aPirateIsBuiltFromItsPatternWithAnInertBerth() {
        ShipPattern pattern = new ShipPattern(Skydock.id("pirate_black_kestrel"), "pattern.skydock.pirate_black_kestrel.name", "", DockTier.BRIG, List.of(
                new ShipPattern.Block(new BlockPos(2, 0, 3), Blocks.LODESTONE.defaultBlockState(), false),
                new ShipPattern.Block(new BlockPos(2, 1, 3), Blocks.LANTERN.defaultBlockState(), true)));
        ShipPose pose = new ShipPose(4000.5, 140, -800.5, 90);
        Ship s = NpcShips.prototype(pattern, Level.OVERWORLD, pose);
        assertEquals(ShipKind.PIRATE, s.kind); assertNull(s.owner);
        assertEquals(BlockPos.containing(4000.5, 140, -800.5), s.dock); assertEquals(Direction.NORTH, s.dockFacing);
        assertEquals(2, s.blocks.size(), "decorations come too"); assertEquals(s.blocks, s.blueprint);
        assertEquals("pattern.skydock.pirate_black_kestrel.name", s.name); assertFalse(s.moored); assertEquals("active", s.phase); assertEquals(pose, s.pose);
    }
    @Test void aSteamTwinPirateFliesUnderItsOriginalsName() {
        ShipPattern twin = new ShipPattern(Skydock.id("pirate_grim_albatross_steam"), "pattern.skydock.pirate_grim_albatross_steam.name", "", DockTier.CRUISER,
                List.of(new ShipPattern.Block(BlockPos.ZERO, Blocks.LODESTONE.defaultBlockState(), false)), ShipPattern.Unlock.NPC, Skydock.id("pirate_grim_albatross"));
        Ship s = NpcShips.prototype(twin, Level.OVERWORLD, new ShipPose(0.5, 140, 0.5, 0));
        assertEquals("pattern.skydock.pirate_grim_albatross.name", s.name, "players meet the Grim Albatross whatever the pack");
    }
    @Test void onlyTheFirstRandomizableContainerGetsTheWreckLoot() {
        BlockPos engine = new BlockPos(3, 0, 5), chest = new BlockPos(1, 2, 0), barrel = new BlockPos(2, 2, 0);
        List<ShipPattern.Block> blocks = List.of(new ShipPattern.Block(engine, Blocks.FURNACE.defaultBlockState(), false),   // a container, not a randomizable one
                new ShipPattern.Block(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState(), false),
                new ShipPattern.Block(chest, Blocks.CHEST.defaultBlockState(), false), new ShipPattern.Block(barrel, Blocks.BARREL.defaultBlockState(), false));
        assertEquals(Optional.of(chest), NpcShips.lootCell(blocks, Set.of(chest, barrel)::contains), "the engine on layer 0 comes first but is passed over");
        assertEquals(Optional.empty(), NpcShips.lootCell(blocks, p -> false));
    }
    @Test void theLootChestBeatsEveryBarrelBeforeIt() {
        BlockPos barrel = new BlockPos(0, 0, 0), covered = new BlockPos(1, 0, 0), chest = new BlockPos(2, 0, 0);
        List<ShipPattern.Block> blocks = List.of(new ShipPattern.Block(barrel, Blocks.BARREL.defaultBlockState(), false),
                new ShipPattern.Block(covered, Blocks.CHEST.defaultBlockState(), false), new ShipPattern.Block(chest, Blocks.CHEST.defaultBlockState(), false),
                new ShipPattern.Block(covered.above(), Blocks.OAK_PLANKS.defaultBlockState(), false));
        assertEquals(Optional.of(chest), NpcShips.lootCell(blocks, Set.of(barrel, covered, chest)::contains), "the chest with an empty cell above it");
        assertEquals(Optional.of(barrel), NpcShips.lootCell(blocks, Set.of(barrel, covered)::contains), "no open chest: the first container");
    }

    @Test void aRegionIsFreedOnlyOnceAndOnlyWhenNothingHoldsIt() {
        ShipSavedData data = new ShipSavedData(); data.nextRegion = 10;
        UUID live = new UUID(5, 5); data.npcLive.put(live, new ShipSavedData.NpcRegion(live, 6, DockTier.SCOUT, new ArrayList<>()));
        Ship player = ship(ShipKind.PLAYER, 2); data.ships.put(player.id, player);
        assertTrue(data.freeNpcRegion(4)); assertFalse(data.freeNpcRegion(4), "a region already free is not listed twice");
        assertFalse(data.freeNpcRegion(6), "a live pirate still holds it");
        assertFalse(data.freeNpcRegion(2), "a player ship holds it");
        assertFalse(data.freeNpcRegion(-1)); assertFalse(data.freeNpcRegion(1_000_000));
        assertFalse(data.freeNpcRegion(10), "never handed out: the next player launch takes it");
        assertEquals(List.of(4), List.copyOf(data.npcFree));
        assertEquals(4, data.takeNpcRegion()); assertEquals(10, data.takeNpcRegion(), "so no region ever goes to two ships");
    }
    @Test void aFreeRegionAlsoHeldByALiveEntryIsDroppedOnLoad() {
        ShipSavedData data = new ShipSavedData(); UUID id = new UUID(3, 3); data.nextRegion = 13;
        data.npcLive.put(id, new ShipSavedData.NpcRegion(id, 9, DockTier.SCOUT, new ArrayList<>()));
        CompoundTag saved = data.save(new CompoundTag(), registries); saved.putIntArray("NpcFree", new int[] {9, 3});
        assertEquals(List.of(3), List.copyOf(ShipSavedData.load(saved, registries).npcFree));
    }
    @Test void aTakenRegionIsInTheSaveBeforeAnyBlockGoesIntoIt() {
        // spawn flushes this tag (ShipTransfer.flush) right after the take, so after a crash a player launch never reuses the region
        ShipSavedData data = new ShipSavedData(); data.nextRegion = 7; UUID id = new UUID(4, 4);
        int region = data.takeNpcRegion(); data.npcLive.put(id, new ShipSavedData.NpcRegion(id, region, DockTier.SCOUT, new ArrayList<>()));
        ShipSavedData back = ShipSavedData.load(data.save(new CompoundTag(), registries), registries);
        assertEquals(8, back.nextRegion); assertEquals(region, back.npcLive.get(id).region());
        assertTrue(back.releaseLive().stream().anyMatch(e -> e.region() == region), "the next start wipes and frees it");
    }

    @Test void aRepeatRemoveNeverWipesTheRegionAnotherPirateTook() {
        ShipSavedData data = new ShipSavedData(); data.nextRegion = 5;
        Ship a = ship(ShipKind.PIRATE, 3); a.tier = DockTier.BRIG; data.ships.put(a.id, a);
        data.npcLive.put(a.id, new ShipSavedData.NpcRegion(a.id, 3, DockTier.BRIG, new ArrayList<>()));
        List<String> wiped = new ArrayList<>();
        assertTrue(NpcShips.remove(data, a, (corner, tier) -> wiped.add(corner + " " + tier)));
        assertEquals(List.of(ShipSavedData.yardOf(3) + " BRIG"), wiped, "its own region, at its entry's tier");
        assertFalse(data.ships.containsKey(a.id)); assertFalse(data.npcLive.containsKey(a.id)); assertEquals(List.of(3), List.copyOf(data.npcFree));

        Ship b = ship(ShipKind.PIRATE, data.takeNpcRegion()); data.ships.put(b.id, b);
        data.npcLive.put(b.id, new ShipSavedData.NpcRegion(b.id, 3, DockTier.SCOUT, new ArrayList<>()));
        assertFalse(NpcShips.remove(data, a, (corner, tier) -> wiped.add(corner + " " + tier)), "the second remove of the first pirate");
        assertEquals(1, wiped.size(), "the region the second pirate holds is not wiped");
        assertTrue(data.ships.containsKey(b.id)); assertEquals(3, data.npcLive.get(b.id).region()); assertTrue(data.npcFree.isEmpty());
    }
    @Test void removingAPlayerShipOrAStrayPirateChangesNothing() {
        ShipSavedData data = new ShipSavedData(); data.nextRegion = 9;
        Ship player = ship(ShipKind.PLAYER, 2); data.ships.put(player.id, player);
        // even an entry filed under its id does not make a player's ship removable
        data.npcLive.put(player.id, new ShipSavedData.NpcRegion(player.id, 2, DockTier.SCOUT, new ArrayList<>()));
        Ship stray = ship(ShipKind.PIRATE, 6); data.ships.put(stray.id, stray);
        data.npcLive.put(stray.id, new ShipSavedData.NpcRegion(stray.id, 7, DockTier.SCOUT, new ArrayList<>()));
        Ship gone = ship(ShipKind.PIRATE, 8);
        List<BlockPos> wiped = new ArrayList<>();
        assertFalse(NpcShips.remove(data, player, (corner, tier) -> wiped.add(corner)), "a player's ship");
        assertFalse(NpcShips.remove(data, stray, (corner, tier) -> wiped.add(corner)), "an entry naming another region");
        assertFalse(NpcShips.remove(data, gone, (corner, tier) -> wiped.add(corner)), "no live entry");
        assertTrue(wiped.isEmpty()); assertEquals(2, data.ships.size()); assertEquals(2, data.npcLive.size()); assertTrue(data.npcFree.isEmpty());
        assertNull(NpcShips.liveEntry(data, player)); assertNull(NpcShips.liveEntry(data, stray)); assertNull(NpcShips.liveEntry(data, gone));
    }
    @Test void aReusedRegionIsWipedWithTheWholeRegionEnvelope() {
        for (DockTier tier : DockTier.values()) {
            assertTrue(NpcShips.ENVELOPE.width >= tier.width && NpcShips.ENVELOPE.height >= tier.height && NpcShips.ENVELOPE.length >= tier.length, tier + " fits the envelope");
            assertEquals(NpcShips.ENVELOPE, NpcShips.wipeEnvelope(true, tier), "a reused region may hold an older, larger hull");
            assertEquals(tier, NpcShips.wipeEnvelope(false, tier), "a new region is empty");
        }
        assertTrue(NpcShips.ENVELOPE.width <= 256 && NpcShips.ENVELOPE.length <= 256, "the envelope stays inside its 256-block region");
    }
    @Test void aStolenPodIsOnDiskBeforeTheTheftReturns() {
        ShipSavedData data = new ShipSavedData(); UUID id = new UUID(6, 6); data.nextRegion = 4;
        data.npcLive.put(id, new ShipSavedData.NpcRegion(id, 3, DockTier.SCOUT, new ArrayList<>()));
        List<CompoundTag> written = new ArrayList<>();
        assertTrue(NpcShips.steal(data, id, pod(41, 2), () -> written.add(data.save(new CompoundTag(), registries))));
        assertEquals(1, written.size(), "written at once, as a taken region is");
        assertEquals(List.of(pod(41, 2)), ShipSavedData.load(written.get(0), registries).npcLive.get(id).stolen(), "the pod is in what was written");
        assertFalse(NpcShips.steal(data, new UUID(7, 7), pod(41, 3), () -> written.add(new CompoundTag())), "no live entry: nothing to hold it");
        assertEquals(1, written.size());
        assertThrows(RuntimeException.class, () -> NpcShips.steal(data, id, pod(41, 4), () -> { throw new IllegalStateException("disk full"); }));
        assertEquals(List.of(pod(41, 2)), data.npcLive.get(id).stolen(), "a theft that could not be written is not kept");
    }
}
