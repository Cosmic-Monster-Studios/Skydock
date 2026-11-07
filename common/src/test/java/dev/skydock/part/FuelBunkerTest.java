package dev.skydock.part;

import dev.skydock.block.EngineTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.function.ToIntFunction;
import static org.junit.jupiter.api.Assertions.*;

/** The fuel bunker hands its fuel out an item at a time, and its fuel counts at the engines' efficiency. */
class FuelBunkerTest {
    private static final ToIntFunction<ItemStack> BURN = s -> s.is(Items.COAL) ? 1600 : s.is(Items.LAVA_BUCKET) ? 20000 : 0;
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void drawsOneItemFromTheFirstFuelSlot() {
        NonNullList<ItemStack> items = NonNullList.withSize(9, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.COBBLESTONE, 5)); items.set(3, new ItemStack(Items.COAL, 3));
        assertEquals(1600, FuelBunkerBlockEntity.take(items, BURN));
        assertEquals(2, items.get(3).getCount()); assertEquals(5, items.get(0).getCount(), "non-fuel is skipped, never consumed");
    }
    @Test void aLavaBucketLeavesItsBucket() {
        NonNullList<ItemStack> items = NonNullList.withSize(9, ItemStack.EMPTY); items.set(0, new ItemStack(Items.LAVA_BUCKET));
        assertEquals(20000, FuelBunkerBlockEntity.take(items, BURN));
        assertTrue(items.get(0).is(Items.BUCKET)); assertEquals(1, items.get(0).getCount());
        assertEquals(0, FuelBunkerBlockEntity.take(items, BURN), "an empty bucket is not fuel");
    }
    @Test void itHoldsTheBurnTimeOfEveryItem() {
        NonNullList<ItemStack> items = NonNullList.withSize(9, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.COAL, 3)); items.set(4, new ItemStack(Items.COBBLESTONE, 64)); items.set(8, new ItemStack(Items.LAVA_BUCKET));
        assertEquals(3 * 1600 + 20000, FuelBunkerBlockEntity.held(items, BURN));
        assertEquals(0, FuelBunkerBlockEntity.held(NonNullList.withSize(9, ItemStack.EMPTY), BURN));
    }
    @Test void heldBurnTimeIsCappedRatherThanOverflowing() {
        NonNullList<ItemStack> items = NonNullList.withSize(9, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.COAL, 64)); items.set(1, new ItemStack(Items.COAL, 64));
        assertEquals(Integer.MAX_VALUE, FuelBunkerBlockEntity.held(items, s -> Integer.MAX_VALUE / 64));
    }
    @Test void anEmptyBunkerGivesNothing() { assertEquals(0, FuelBunkerBlockEntity.take(NonNullList.withSize(9, ItemStack.EMPTY), BURN)); }
    @Test void bunkerFuelCountsAtTheEnginesHarmonicMeanEfficiency() {
        assertEquals(3200, FuelBunkerBlockEntity.fullLoadTicks(3200, List.of(EngineTier.BRASS, EngineTier.BRASS)), 1e-9);
        assertEquals(3200 * 2 / (1 + 1 / 1.6), FuelBunkerBlockEntity.fullLoadTicks(3200, List.of(EngineTier.BRASS, EngineTier.AETHER)), 1e-9);
        assertEquals(0, FuelBunkerBlockEntity.fullLoadTicks(3200, List.of()), 0);
    }
}
