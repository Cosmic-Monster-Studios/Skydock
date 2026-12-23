package dev.skydock.storage;

import dev.skydock.Skydock;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Counting, taking and refunding materials across storage blocks, whatever a block really gives up. */
class StoresTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private final List<ItemStack> spilled = new ArrayList<>();
    private static int total(List<ItemStack> stacks) { return stacks.stream().mapToInt(ItemStack::getCount).sum(); }

    /** A block over {@code slots} that hands out at most a stack a call, and can be locked, short on what it shows, or shut to refunds. */
    private static class FakeStore implements Store {
        final ItemStack[] slots;
        boolean locked, closed;
        int gives = Integer.MAX_VALUE;
        FakeStore(ItemStack... slots) { this.slots = slots; }
        @Override public int size() { return slots.length; }
        @Override public ItemStack peek(int slot) { return slots[slot]; }
        @Override public int offers(int slot) { return locked ? 0 : slots[slot].getCount(); }
        @Override public ItemStack take(int slot, int count) {
            int n = Math.min(Math.min(count, 64), Math.min(slots[slot].getCount(), gives)); gives -= n;
            return slots[slot].split(n);
        }
        @Override public ItemStack put(int slot, ItemStack stack) {
            if (closed || !slots[slot].isEmpty() && !ItemStack.isSameItemSameComponents(slots[slot], stack)) return stack;
            int n = Math.min(stack.getCount(), 64 - slots[slot].getCount()); if (n <= 0) return stack;
            if (slots[slot].isEmpty()) slots[slot] = stack.copyWithCount(n); else slots[slot].grow(n);
            return stack.copyWithCount(stack.getCount() - n);
        }
    }

    @Test void aDeepSlotCountsWholeAndComesOutAStackAtATime() {
        FakeStore deep = new FakeStore(new ItemStack(Items.IRON_INGOT, 300));
        assertEquals(Map.of(Items.IRON_INGOT, 300), Stores.count(List.of(deep)));
        assertEquals(200, total(Stores.take(List.of(deep), Map.of(Items.IRON_INGOT, 200), spilled::add)));
        assertEquals(100, deep.peek(0).getCount());
    }
    @Test void aSlotThatGivesNothingUpIsNotCounted() {
        FakeStore locked = new FakeStore(new ItemStack(Items.IRON_INGOT, 5)); locked.locked = true;
        assertEquals(Map.of(), Stores.count(List.of(locked)));
        assertEquals(List.of(), Stores.take(List.of(locked), Map.of(Items.IRON_INGOT, 1), spilled::add));
        assertEquals(5, locked.peek(0).getCount());
    }
    @Test void aBottomlessStoreCountsAsMuchAsACountCanHold() {
        FakeStore a = new FakeStore(new ItemStack(Items.IRON_INGOT, Integer.MAX_VALUE)), b = new FakeStore(new ItemStack(Items.IRON_INGOT, Integer.MAX_VALUE));
        assertEquals(Map.of(Items.IRON_INGOT, Integer.MAX_VALUE), Stores.count(List.of(a, b)));
    }
    @Test void onlyAnotherModsBlockIsAskedInItsOwnWay() {
        assertTrue(Skydock.anotherMods(ResourceLocation.parse("sophisticatedstorage:diamond_chest")));
        assertFalse(Skydock.anotherMods(ResourceLocation.parse("minecraft:chest"))); assertFalse(Skydock.anotherMods(ResourceLocation.parse("skydock:cargo_pod")));
    }
    @Test void aStackSeenThroughTwoStoresCountsOnce() {
        ItemStack[] shared = {new ItemStack(Items.IRON_INGOT, 10)};
        List<Store> halves = List.of(new FakeStore(shared), new FakeStore(shared));
        assertEquals(Map.of(Items.IRON_INGOT, 10), Stores.count(halves));
        assertEquals(List.of(), Stores.take(halves, Map.of(Items.IRON_INGOT, 20), spilled::add));
        assertEquals(10, shared[0].getCount());
    }
    @Test void aShortTakeTouchesNothing() {
        FakeStore planks = new FakeStore(new ItemStack(Items.OAK_PLANKS, 64)), iron = new FakeStore(new ItemStack(Items.IRON_INGOT, 3));
        assertEquals(List.of(), Stores.take(List.of(planks, iron), Map.of(Items.OAK_PLANKS, 10, Items.IRON_INGOT, 4), spilled::add));
        assertEquals(64, planks.peek(0).getCount()); assertEquals(3, iron.peek(0).getCount()); assertEquals(List.of(), spilled);
    }
    @Test void twoEmptyStoresBothTakeRefunds() {
        FakeStore a = new FakeStore(ItemStack.EMPTY), b = new FakeStore(ItemStack.EMPTY);
        ItemStack refund = new ItemStack(Items.COBBLESTONE); refund.setCount(128);
        Stores.put(List.of(a, b), refund, spilled::add);
        assertEquals(64, a.peek(0).getCount()); assertEquals(64, b.peek(0).getCount()); assertEquals(List.of(), spilled);
    }
    @Test void aStoreThatGivesLessThanItShowedGetsEverythingBack() {
        FakeStore planks = new FakeStore(new ItemStack(Items.OAK_PLANKS, 64)), iron = new FakeStore(new ItemStack(Items.IRON_INGOT, 64)); iron.gives = 10;
        assertEquals(List.of(), Stores.take(List.of(planks, iron), Map.of(Items.OAK_PLANKS, 64, Items.IRON_INGOT, 64), spilled::add));
        assertEquals(64, planks.peek(0).getCount()); assertEquals(64, iron.peek(0).getCount()); assertEquals(List.of(), spilled);
    }
    @Test void whatNoLongerFitsBackIsSpilledNotLost() {
        FakeStore iron = new FakeStore(new ItemStack(Items.IRON_INGOT, 64)); iron.gives = 10; iron.closed = true;
        assertEquals(List.of(), Stores.take(List.of(iron), Map.of(Items.IRON_INGOT, 64), spilled::add));
        assertEquals(10, total(spilled)); assertEquals(54, iron.peek(0).getCount());
    }
    @Test void aStoreThatHandsOutSomethingElseGetsItBack() {
        // A store may answer a slot with another item than it showed; that item is no more the player's than the rest.
        ItemStack[] slots = {new ItemStack(Items.IRON_INGOT, 64)};
        FakeStore swapped = new FakeStore(slots) {
            @Override public ItemStack take(int slot, int count) { return new ItemStack(Items.IRON_NUGGET, 9); }
        };
        assertEquals(List.of(), Stores.take(List.of(swapped), Map.of(Items.IRON_INGOT, 9), spilled::add));
        assertEquals(1, spilled.size()); assertEquals(9, spilled.getFirst().getCount()); assertTrue(spilled.getFirst().is(Items.IRON_NUGGET));
        assertEquals(64, slots[0].getCount());
    }
    @Test void aRefundFillsMatchingStacksFirst() {
        FakeStore empty = new FakeStore(ItemStack.EMPTY), partly = new FakeStore(new ItemStack(Items.IRON_INGOT, 60));
        Stores.put(List.of(empty, partly), new ItemStack(Items.IRON_INGOT, 6), spilled::add);
        assertEquals(64, partly.peek(0).getCount()); assertEquals(2, empty.peek(0).getCount());
    }
    @Test void whatFitsNowhereIsSpilled() {
        FakeStore full = new FakeStore(new ItemStack(Items.DIRT, 64));
        ItemStack refund = new ItemStack(Items.IRON_INGOT, 6);
        Stores.put(List.of(full), refund, spilled::add);
        assertEquals(6, total(spilled)); assertEquals(6, refund.getCount(), "the refund itself is left as it was handed in");
    }
    @Test void aShulkerBoxIsNeverPutInsideAnother() {
        var box = new ShulkerBoxBlockEntity(BlockPos.ZERO, Blocks.SHULKER_BOX.defaultBlockState());
        Stores.put(List.of(new ContainerStore(box, Direction.UP)), new ItemStack(Items.SHULKER_BOX), spilled::add);
        assertTrue(box.isEmpty()); assertEquals(1, spilled.size());
    }
    @Test void aPlainContainerGivesAndTakesThroughEverySlot() {
        SimpleContainer chest = new SimpleContainer(27); chest.setItem(26, new ItemStack(Items.OAK_PLANKS, 20));
        ContainerStore store = new ContainerStore(chest, Direction.DOWN);
        assertEquals(Map.of(Items.OAK_PLANKS, 20), Stores.count(List.of(store)));
        assertEquals(12, total(Stores.take(List.of(store), Map.of(Items.OAK_PLANKS, 12), spilled::add))); assertEquals(8, chest.getItem(26).getCount());
        Stores.put(List.of(store), new ItemStack(Items.OAK_PLANKS, 60), spilled::add);
        assertEquals(64, chest.getItem(26).getCount()); assertEquals(4, chest.getItem(0).getCount()); assertEquals(List.of(), spilled);
    }
    /** A press fed from above and emptied from below: slot 0 only takes, slot 1 only gives. */
    private static final class Press extends SimpleContainer implements WorldlyContainer {
        Press(ItemStack fed, ItemStack pressed) { super(fed, pressed); }
        @Override public int[] getSlotsForFace(Direction side) { return new int[] {side == Direction.DOWN ? 1 : 0}; }
        @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return side == Direction.UP; }
        @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return side == Direction.DOWN; }
    }
    @Test void aContainerWithSidesIsUsedAsAHopperOnThatSideWould() {
        Press press = new Press(new ItemStack(Items.RAW_IRON, 5), new ItemStack(Items.IRON_INGOT, 7));
        List<Store> below = List.of(new ContainerStore(press, Direction.DOWN)), above = List.of(new ContainerStore(press, Direction.UP));
        assertEquals(Map.of(Items.IRON_INGOT, 7), Stores.count(below)); assertEquals(Map.of(), Stores.count(above), "what goes in there does not come out there");
        Stores.put(below, new ItemStack(Items.IRON_INGOT, 1), spilled::add);
        assertEquals(1, total(spilled)); assertEquals(7, press.getItem(1).getCount());
        Stores.put(above, new ItemStack(Items.RAW_IRON, 3), spilled::add);
        assertEquals(1, total(spilled)); assertEquals(8, press.getItem(0).getCount());
    }
    @Test void anItemHoldingContentsIsNeverTakenAsMaterial() {
        ItemStack empty = new ItemStack(Items.SHULKER_BOX), full = new ItemStack(Items.SHULKER_BOX), cleared = new ItemStack(Items.SHULKER_BOX);
        full.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
        cleared.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        assertTrue(Stores.usable(empty, Items.SHULKER_BOX), "an empty shulker box is a block like any other");
        assertTrue(Stores.usable(cleared, Items.SHULKER_BOX));
        assertFalse(Stores.usable(full, Items.SHULKER_BOX), "a loaded shulker box keeps its load");
        assertFalse(Stores.usable(empty, Items.CHEST), "another item never matches");
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStack(Items.EMERALD))));
        assertFalse(Stores.usable(bundle, Items.BUNDLE), "a bundle with contents");
        assertTrue(Stores.usable(new ItemStack(Items.BUNDLE), Items.BUNDLE));
        ItemStack chest = new ItemStack(Items.CHEST); CompoundTag data = new CompoundTag(); data.putString("id", "minecraft:chest");
        chest.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
        assertFalse(Stores.usable(chest, Items.CHEST), "a chest carrying its block entity's data");
        assertEquals(Map.of(Items.SHULKER_BOX, 1), Stores.count(List.of(new FakeStore(full, empty))), "the dock never counts a loaded one either");
    }
    @Test void aPackedChestIsNeverMaterial() {
        ItemStack packed = new ItemStack(Items.CHEST); packed.set(DataComponents.CUSTOM_DATA, CustomData.of(new CompoundTag()));
        assertFalse(Stores.usable(packed, Items.CHEST, type -> type == DataComponents.CUSTOM_DATA));
        assertTrue(Stores.usable(packed, Items.CHEST, type -> false), "a wood type or a name is not contents");
        assertTrue(Stores.usable(new ItemStack(Items.CHEST), Items.CHEST, type -> type == DataComponents.MAX_STACK_SIZE), "a component every chest carries does not count");
    }
    @Test void aMaterialIsNamedAsItsStackIs() {
        // A mod's chest words its name from the stack ("%s%sDiamond Chest"), as a potion does; the item alone has only the pattern.
        assertEquals(new ItemStack(Items.POTION).getHoverName(), Stores.name(Items.POTION));
        assertNotEquals(Items.POTION.getDescription(), Stores.name(Items.POTION));
    }
}
