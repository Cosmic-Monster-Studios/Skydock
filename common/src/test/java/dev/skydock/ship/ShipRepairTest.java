package dev.skydock.ship;

import dev.skydock.data.ShipPattern;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.Items;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class ShipRepairTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aDoubleSlabCostsTwo() {
        assertEquals(2, ShipPattern.itemCount(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE)));
        assertEquals(1, ShipPattern.itemCount(Blocks.OAK_SLAB.defaultBlockState()));
        assertEquals(1, ShipPattern.itemCount(Blocks.STONE.defaultBlockState()));
    }

    @Test void aBlockThatDropsSeveralCostsThatMany() {
        assertEquals(4, ShipPattern.itemCount(Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4)), "four candles");
        assertEquals(1, ShipPattern.itemCount(Blocks.CANDLE.defaultBlockState()));
        assertEquals(4, ShipPattern.itemCount(Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 4)), "four sea pickles");
        assertEquals(3, ShipPattern.itemCount(Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 3)), "three turtle eggs");
        assertEquals(8, ShipPattern.itemCount(Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 8)), "eight snow layers");
        assertEquals(4, ShipPattern.itemCount(Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 4)), "four pink petals");
        BlockState lichen = Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true)
                .setValue(MultifaceBlock.getFaceProperty(Direction.NORTH), true);
        assertEquals(2, ShipPattern.itemCount(lichen), "glow lichen on two faces");
        assertEquals(1, ShipPattern.itemCount(Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7)), "a ripe crop costs its one seed");
    }

    @Test void growthFillAndContentsComeBackAtTheirBase() {
        assertEquals(Blocks.WHEAT.defaultBlockState(), ShipPattern.restoredState(Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7)), "ripe wheat comes back at age 0");
        assertEquals(Blocks.BEETROOTS.defaultBlockState(), ShipPattern.restoredState(Blocks.BEETROOTS.defaultBlockState().setValue(BeetrootBlock.AGE, 3)));
        assertEquals(Blocks.SWEET_BERRY_BUSH.defaultBlockState(), ShipPattern.restoredState(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3)));
        assertEquals(Blocks.COMPOSTER.defaultBlockState(), ShipPattern.restoredState(Blocks.COMPOSTER.defaultBlockState().setValue(ComposterBlock.LEVEL, 8)), "an empty composter");
        BlockState hive = Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.EAST);
        assertEquals(hive, ShipPattern.restoredState(hive.setValue(BeehiveBlock.HONEY_LEVEL, 5)), "a hive with no honey, facing as it was");
        assertEquals(Blocks.CAULDRON.defaultBlockState(), ShipPattern.restoredState(Blocks.LAVA_CAULDRON.defaultBlockState()), "a lava cauldron comes back empty");
        assertEquals(Blocks.CAULDRON.defaultBlockState(), ShipPattern.restoredState(Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)));
        assertEquals(Blocks.CAULDRON.defaultBlockState(), ShipPattern.restoredState(Blocks.POWDER_SNOW_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 2)));
        assertEquals(Items.CAULDRON, ShipPattern.itemFor(Blocks.LAVA_CAULDRON.defaultBlockState()), "and is paid for with a cauldron");
        assertEquals(Blocks.RESPAWN_ANCHOR.defaultBlockState(), ShipPattern.restoredState(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 4)), "an uncharged anchor");
        assertEquals(Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 4),
                ShipPattern.restoredState(Blocks.TURTLE_EGG.defaultBlockState().setValue(TurtleEggBlock.EGGS, 4).setValue(TurtleEggBlock.HATCH, 2)), "unhatched, all four eggs");
        BlockState candles = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4);
        assertEquals(candles, ShipPattern.restoredState(candles), "the count stays: it is paid for");
        assertEquals(Blocks.LECTERN.defaultBlockState(), ShipPattern.restoredState(Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true)), "a lectern comes back with no book");
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        assertEquals(stairs, ShipPattern.restoredState(stairs), "an ordinary block comes back as it was");
    }

    @Test void theRestorePlacesTheBaseStateOfAGrownCell() {
        BlockState air = Blocks.AIR.defaultBlockState();
        assertEquals(Blocks.WHEAT.defaultBlockState(), ShipRepair.placedState(Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), BlockPos.ZERO, p -> air));
        assertEquals(Blocks.CAULDRON.defaultBlockState(), ShipRepair.placedState(Blocks.LAVA_CAULDRON.defaultBlockState(), BlockPos.ZERO, p -> air));
    }

    @Test void aCellIsPaidForInFullOrNotAtAll() {
        int[] stock = {1}, given = {0};
        assertFalse(ShipRepair.takeAll(2, () -> stock[0]-- > 0, () -> given[0]++), "one of two is not enough");
        assertEquals(1, given[0], "the one already taken goes back");
        stock[0] = 2; given[0] = 0;
        assertTrue(ShipRepair.takeAll(2, () -> stock[0]-- > 0, () -> given[0]++));
        assertEquals(0, given[0]);
        assertEquals(0, stock[0]);
    }
    private static Map<BlockPos, Object> row(int n) {
        Map<BlockPos, Object> map = new LinkedHashMap<>();
        for (int x = 0; x < n; x++) map.put(new BlockPos(x, 0, 0), "planks");
        return map;
    }

    @Test void restoresNearestMissingCellsFirst() {
        List<BlockPos> picked = ShipRepair.missing(row(10), p -> true, p -> false, new Vec3(8.5, .5, .5), 3);
        assertEquals(new BlockPos(8, 0, 0), picked.get(0));
        assertEquals(Set.of(new BlockPos(7, 0, 0), new BlockPos(9, 0, 0)), Set.copyOf(picked.subList(1, 3)));
    }

    @Test void tiesBreakByYThenXThenZ() {
        Map<BlockPos, Object> map = new LinkedHashMap<>();
        for (BlockPos p : List.of(new BlockPos(1, 0, 0), new BlockPos(0, 1, 0), new BlockPos(-1, 0, 0), new BlockPos(0, -1, 0), new BlockPos(0, 0, 1), new BlockPos(0, 0, -1)))
            map.put(p, "x");
        List<BlockPos> picked = ShipRepair.missing(map, p -> true, p -> false, new Vec3(.5, .5, .5), 6);
        assertEquals(List.of(new BlockPos(0, -1, 0), new BlockPos(-1, 0, 0), new BlockPos(0, 0, -1), new BlockPos(0, 0, 1), new BlockPos(1, 0, 0), new BlockPos(0, 1, 0)), picked);
    }

    @Test void stopsAtTheLimit() {
        assertEquals(ShipRepair.PER_USE, ShipRepair.missing(row(40), p -> true, p -> false, Vec3.ZERO, ShipRepair.PER_USE).size());
        assertEquals(16, ShipRepair.PER_USE);
        assertTrue(ShipRepair.missing(row(5), p -> true, p -> false, Vec3.ZERO, 0).isEmpty());
    }

    @Test void presentCellsAreNotRestored() {
        List<BlockPos> picked = ShipRepair.missing(row(6), p -> p.getX() % 2 == 0, p -> false, Vec3.ZERO, 16);
        assertEquals(Set.of(new BlockPos(0, 0, 0), new BlockPos(2, 0, 0), new BlockPos(4, 0, 0)), Set.copyOf(picked));
    }

    @Test void cellsOverlappingEntitiesAreSkipped() {
        List<BlockPos> picked = ShipRepair.missing(row(4), p -> true, p -> p.getX() == 1, Vec3.ZERO, 16);
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(2, 0, 0), new BlockPos(3, 0, 0)), picked);
    }

    @Test void anUnaffordableNearKindDoesNotStopFartherAffordableOnes() {
        List<BlockPos> sorted = List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0), new BlockPos(2, 0, 0), new BlockPos(3, 0, 0), new BlockPos(4, 0, 0));
        List<BlockPos> done = new ArrayList<>(); List<BlockPos> tried = new ArrayList<>();
        int n = ShipRepair.restore(sorted, p -> p.getX() < 2 ? "lift" : "planks", (p, kind) -> { tried.add(p); if (kind.equals("lift")) return false; done.add(p); return true; }, 2);
        assertEquals(2, n);
        assertEquals(List.of(new BlockPos(2, 0, 0), new BlockPos(3, 0, 0)), done);
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(2, 0, 0), new BlockPos(3, 0, 0)), tried);
    }

    @Test void restoreWalksPastTheLimitOnlyWhenCellsFail() {
        List<BlockPos> sorted = new ArrayList<>(row(40).keySet());
        assertEquals(16, ShipRepair.restore(sorted, p -> "planks", (p, k) -> true, ShipRepair.PER_USE));
    }

    private static BlockPos cell(int x) { return new BlockPos(x, 0, 0); }

    @Test void theGantryNeverPlacesABlockWithoutTakingItsItem() {
        Map<Item, Integer> held = new HashMap<>(Map.of(Items.OAK_PLANKS, 2)); Set<BlockPos> placed = new HashSet<>(); int[] taken = {0};
        List<BlockPos> cells = List.of(cell(0), cell(1), cell(2), cell(3), cell(4));
        ShipRepair.Result r = ShipRepair.restoreEach(cells, p -> p.getX() < 3 ? Items.OAK_PLANKS : Items.GLASS, p -> 1,
                item -> { if (held.getOrDefault(item, 0) == 0) return false; held.merge(item, -1, Integer::sum); taken[0]++; return true; },
                p -> p.getX() != 1 && placed.add(p), item -> { held.merge(item, 1, Integer::sum); taken[0]--; });
        assertEquals(placed.size(), taken[0], "one item gone for every block placed");
        // A cell that will not place fails its kind, as the hammer's does (the setBlock failure in repair's callback), so cell 2 waits for the next use.
        assertEquals(Set.of(cell(0)), placed); assertEquals(1, r.restored()); assertEquals(List.of(Items.GLASS), r.lacking());
        assertEquals(1, held.get(Items.OAK_PLANKS), "the plank for the cell that would not place came back");
    }
    @Test void aDoubleSlabTakesTwoItemsAllOrNothing() {
        Map<Item, Integer> held = new HashMap<>(Map.of(Items.OAK_SLAB, 1)); Set<BlockPos> placed = new HashSet<>();
        Predicate<Item> take = item -> { if (held.getOrDefault(item, 0) == 0) return false; held.merge(item, -1, Integer::sum); return true; };
        Consumer<Item> giveBack = item -> held.merge(item, 1, Integer::sum);
        ShipRepair.Result r = ShipRepair.restoreEach(List.of(cell(0)), p -> Items.OAK_SLAB, p -> 2, take, placed::add, giveBack);
        assertEquals(0, r.restored()); assertEquals(List.of(Items.OAK_SLAB), r.lacking()); assertTrue(placed.isEmpty());
        assertEquals(1, held.get(Items.OAK_SLAB), "the slab taken before the second ran short came back");
        held.put(Items.OAK_SLAB, 2);
        assertEquals(1, ShipRepair.restoreEach(List.of(cell(0)), p -> Items.OAK_SLAB, p -> 2, take, placed::add, giveBack).restored());
        assertEquals(0, held.get(Items.OAK_SLAB), "a double slab costs two");
        held.put(Items.OAK_SLAB, 2);
        assertEquals(0, ShipRepair.restoreEach(List.of(cell(1)), p -> Items.OAK_SLAB, p -> 2, take, p -> false, giveBack).restored());
        assertEquals(2, held.get(Items.OAK_SLAB), "both come back when the block will not place");
    }
    @Test void aCrashFollowedByRepairAllLeavesNoNetGain() {
        BlockState iron = Blocks.IRON_BLOCK.defaultBlockState(), plank = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState doubleSlab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        Map<BlockPos, BlockState> hull = new LinkedHashMap<>(); for (int x = 0; x < 10; x++) hull.put(cell(x), x % 3 == 0 ? iron : x % 3 == 1 ? plank : doubleSlab);
        Map<Item, Integer> held = new HashMap<>(Map.of(Items.OAK_PLANKS, 5, Items.IRON_BLOCK, 0, Items.OAK_SLAB, 1)), before = new HashMap<>(held);
        List<BlockPos> broken = List.of(cell(1), cell(2), cell(5), cell(6));
        // A crash hands each broken block's drops to the player (ShipDamage.shatter): two slabs for a double slab.
        for (BlockPos p : broken) held.merge(Item.byBlock(hull.get(p).getBlock()), ShipPattern.itemCount(hull.get(p)), Integer::sum);
        ShipRepair.Result r = ShipRepair.restoreEach(broken, p -> Item.byBlock(hull.get(p).getBlock()), p -> ShipPattern.itemCount(hull.get(p)),
                item -> held.get(item) > 0 && held.merge(item, -1, Integer::sum) >= 0, p -> true, item -> held.merge(item, 1, Integer::sum));
        assertEquals(4, r.restored()); assertEquals(before, held, "every item the crash handed out went back into the hull, two slabs for each double slab");
    }
    @Test void theQuoteCountsADoubleSlabAsTwoAndOnlyCellsWhoseItemsAreAllAtHand() {
        Map<BlockPos, Integer> cost = Map.of(cell(0), 2, cell(1), 1, cell(2), 1, cell(3), 1, cell(4), 1); // cell 0 is a double slab
        ShipRepair.Needs n = ShipRepair.tally(List.of(cell(0), cell(1), cell(2), cell(3), cell(4)), p -> p.getX() < 3 ? Items.OAK_SLAB : Items.GLASS,
                cost::get, Map.of(Items.OAK_SLAB, 2, Items.GLASS, 5));
        assertEquals(5, n.missing()); assertEquals(Map.of(Items.OAK_SLAB, 4, Items.GLASS, 2), n.needed());
        assertEquals(3, n.restorable(), "the double slab uses both slabs at hand, so cells 1 and 2 are skipped as the restore will skip them");
    }
    @Test void theHammerAndTheGantrySkipTheSameCells() {
        // One rule for both, and for the quote: a cell whose block has no item, or with a creature standing in it, is never restored.
        assertTrue(ShipRepair.skipped(Items.AIR, false), "no item form");
        assertTrue(ShipRepair.skipped(Items.OAK_PLANKS, true), "a creature stands there");
        assertFalse(ShipRepair.skipped(Items.OAK_PLANKS, false));
    }
    @Test void anItemHoldingContentsIsNeverTakenAsMaterial() {
        ItemStack empty = new ItemStack(Items.SHULKER_BOX), full = new ItemStack(Items.SHULKER_BOX), cleared = new ItemStack(Items.SHULKER_BOX);
        full.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
        cleared.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        assertTrue(ShipRepair.usable(empty, Items.SHULKER_BOX), "an empty shulker box is a block like any other");
        assertTrue(ShipRepair.usable(cleared, Items.SHULKER_BOX));
        assertFalse(ShipRepair.usable(full, Items.SHULKER_BOX), "a loaded shulker box keeps its load");
        assertFalse(ShipRepair.usable(empty, Items.CHEST), "another item never matches");
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStack(Items.EMERALD))));
        assertFalse(ShipRepair.usable(bundle, Items.BUNDLE), "a bundle with contents");
        assertTrue(ShipRepair.usable(new ItemStack(Items.BUNDLE), Items.BUNDLE));
        ItemStack chest = new ItemStack(Items.CHEST); CompoundTag data = new CompoundTag(); data.putString("id", "minecraft:chest");
        chest.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
        assertFalse(ShipRepair.usable(chest, Items.CHEST), "a chest carrying its block entity's data");
    }
}
