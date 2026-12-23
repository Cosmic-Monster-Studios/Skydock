package dev.skydock.ship;

import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

/** Sowing, picking, feeding and tilling by hand aboard a launched ship. Tags are unbound in unit tests, so predicates stand in for them. */
class GardeningTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final Predicate<BlockState> GARDEN = s -> Set.of(Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS, Blocks.NETHER_WART, Blocks.SWEET_BERRY_BUSH).contains(s.getBlock());
    private static final Predicate<BlockState> SOIL = s -> s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK);
    private static final BlockPos BED = new BlockPos(3, 2, 4), CROP = BED.above();
    private static BlockState wheat(int age) { return ((CropBlock) Blocks.WHEAT).getStateForAge(age); }
    private static BlockState wart(int age) { return Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, age); }
    private static Gardening.Act act(Item item, Block clicked) { return act(item, clicked.defaultBlockState()); }
    private static Gardening.Act act(Item item, BlockState clicked) { return Gardening.act(item, clicked, GARDEN, SOIL); }

    @Test void eachGardenSeedSowsItsOwnCropUnripe() {
        Map<Item, Block> seeds = Map.of(Items.WHEAT_SEEDS, Blocks.WHEAT, Items.CARROT, Blocks.CARROTS, Items.POTATO, Blocks.POTATOES,
                Items.BEETROOT_SEEDS, Blocks.BEETROOTS, Items.NETHER_WART, Blocks.NETHER_WART, Items.SWEET_BERRIES, Blocks.SWEET_BERRY_BUSH);
        seeds.forEach((seed, crop) -> assertEquals(crop.defaultBlockState(), Gardening.sown(seed, GARDEN), seed.toString()));
    }
    @Test void nothingElseIsEverSetDownAboard() {
        for (Item item : List.of(Items.AIR, Items.STONE, Items.TORCH, Items.CHEST, Items.OAK_SAPLING, Items.MELON_SEEDS, Items.PUMPKIN_SEEDS, Items.SUGAR_CANE, Items.BAMBOO,
                Items.PITCHER_POD, Items.KELP, Items.WATER_BUCKET, Items.BONE_MEAL, Items.WHEAT))
            assertNull(Gardening.sown(item, s -> true), item + " grows into another cell or is no crop, whatever the tag says");
        assertNull(Gardening.sown(Items.WHEAT_SEEDS, s -> false), "a crop taken out of the garden tag is not sown");
    }

    @Test void aRipeCropStartsAgainFromASprout() {
        assertEquals(wheat(0), Gardening.replanted(wheat(7), GARDEN));
        assertEquals(wart(0), Gardening.replanted(wart(3), GARDEN));
        BeetrootBlock beet = (BeetrootBlock) Blocks.BEETROOTS;
        assertEquals(beet.getStateForAge(0), Gardening.replanted(beet.getStateForAge(3), GARDEN), "beetroots ripen at 3");
    }
    @Test void onlyRipeGardenCropsArePicked() {
        for (int age = 0; age < 7; age++) assertNull(Gardening.replanted(wheat(age), GARDEN), "wheat at " + age);
        for (int age = 0; age < 3; age++) assertNull(Gardening.replanted(wart(age), GARDEN), "wart at " + age);
        assertNull(Gardening.replanted(wheat(7), s -> false), "not in the garden tag");
        assertNull(Gardening.replanted(Blocks.FARMLAND.defaultBlockState(), s -> true));
        assertNull(Gardening.replanted(Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3), GARDEN), "a berry bush keeps its own picking");
    }
    @Test void replantingCostsOneSeedOfTheHarvest() {
        List<ItemStack> drops = List.of(new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS, 2), new ItemStack(Items.WHEAT_SEEDS, 2));
        Gardening.takeSeed(drops, Items.WHEAT_SEEDS);
        assertEquals(List.of(1, 1, 2), drops.stream().map(ItemStack::getCount).toList());
    }
    @Test void aHarvestWithoutSeedsIsKeptWhole() {
        List<ItemStack> drops = List.of(new ItemStack(Items.WHEAT, 3));
        Gardening.takeSeed(drops, Items.WHEAT_SEEDS);
        assertEquals(3, drops.get(0).getCount());
    }

    @Test void boneMealFeedsGrowingCrops() {
        assertEquals(Gardening.Act.FEED, act(Items.BONE_MEAL, wheat(0)));
        assertEquals(Gardening.Act.FEED, act(Items.BONE_MEAL, Blocks.SWEET_BERRY_BUSH));
        assertEquals(Gardening.Act.NONE, act(Items.BONE_MEAL, wheat(7)), "a ripe crop takes none");
    }
    /** Bone meal on any of these grows blocks beside or above it, in cells the hull does not own. */
    @Test void boneMealNeverReachesABlockThatGrowsOutOfItsCell() {
        for (Block b : List.of(Blocks.OAK_SAPLING, Blocks.CHERRY_SAPLING, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK, Blocks.SHORT_GRASS, Blocks.SUNFLOWER, Blocks.BAMBOO, Blocks.MELON_STEM,
                Blocks.KELP, Blocks.CRIMSON_NYLIUM, Blocks.CRIMSON_FUNGUS, Blocks.AZALEA, Blocks.BIG_DRIPLEAF, Blocks.GLOW_LICHEN, Blocks.PITCHER_CROP, Blocks.ROOTED_DIRT)) {
            assertEquals(Gardening.Act.NONE, act(Items.BONE_MEAL, b), b.toString());
            assertEquals(Gardening.Act.NONE, Gardening.act(Items.BONE_MEAL, b.defaultBlockState(), s -> true, s -> true), b + ", even tagged as a garden crop");
        }
    }
    @Test void aHoeTillsSoilOnly() {
        for (Item hoe : List.of(Items.WOODEN_HOE, Items.NETHERITE_HOE)) assertEquals(Gardening.Act.TILL, act(hoe, Blocks.DIRT));
        assertEquals(Gardening.Act.NONE, act(Items.IRON_HOE, Blocks.FARMLAND));
        assertEquals(Gardening.Act.NONE, act(Items.IRON_HOE, Blocks.OAK_PLANKS));
        assertEquals(Gardening.Act.NONE, act(Items.IRON_SHOVEL, Blocks.DIRT));
    }
    @Test void seedsAreForSowing() {
        assertEquals(Gardening.Act.SOW, act(Items.WHEAT_SEEDS, Blocks.FARMLAND));
        assertEquals(Gardening.Act.NONE, act(Items.AIR, Blocks.FARMLAND));
        assertEquals(Gardening.Act.NONE, act(Items.TORCH, Blocks.FARMLAND));
    }

    @Test void aCropFitsAHullItsDockWouldStillLaunch() { assertEquals("", Gardening.refusal(DockTier.SCOUT, CROP, 99, 100, true)); }
    @Test void aCropMayNotStandAboveTheDocksSpace() {
        assertEquals("", Gardening.refusal(DockTier.SCOUT, new BlockPos(0, DockTier.SCOUT.height - 1, 0), 1, 100, true));
        assertEquals("message.skydock.crop_outside", Gardening.refusal(DockTier.SCOUT, new BlockPos(0, DockTier.SCOUT.height, 0), 1, 100, true));
    }
    @Test void aFullHullTakesNoCrop() { assertEquals("message.skydock.pod_cap", Gardening.refusal(DockTier.SCOUT, CROP, 100, 100, true)); }
    @Test void aShipWithoutLiftToSpareTakesNoCrop() { assertEquals("message.skydock.crop_overweight", Gardening.refusal(DockTier.SCOUT, CROP, 1, 100, false)); }

    @Test void aSownCropJoinsTheHullAndGrowsButNotTheBlueprint() {
        Ship ship = new Ship(); ship.blocks.put(BED, Blocks.FARMLAND.defaultBlockState()); ship.blueprint.putAll(ship.blocks);
        assertEquals(List.of(), ship.gardenCells(GARDEN));
        Gardening.join(ship, CROP, wheat(0));
        assertEquals(wheat(0), ship.blocks.get(CROP));
        assertEquals(1, ship.revision, "players are sent the new cell");
        assertEquals(List.of(CROP), ship.gardenCells(GARDEN), "it grows on the next pass");
        assertEquals(Map.of(BED, Blocks.FARMLAND.defaultBlockState()), ship.blueprint, "a repair restores the hull as launched");
    }
    @Test void aSownCropKeepsItsPlaceWhenThePositionGivenMovesOn() {
        Ship ship = new Ship(); BlockPos.MutableBlockPos cursor = CROP.mutable();
        Gardening.join(ship, cursor, wheat(0)); cursor.move(1, 0, 0);
        assertEquals(wheat(0), ship.blocks.get(CROP));
    }
}
