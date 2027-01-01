package dev.skydock.storage;

import dev.skydock.Skydock;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Materials in storage blocks, counted, taken and given back by one rule for every mod: Skydock moves only what a hopper could, and
 * never spends an item that holds others. A stack that shows in two stores (both halves of a double chest, linked storage) counts once.
 */
public final class Stores {
    /** How another mod's block shows its items on {@code side}; null when it shows none there. */
    public interface Finder { @Nullable Store find(ServerLevel level, BlockPos pos, Direction side); }
    /** Set by the loader, which knows how other mods show their items. */
    public static Finder handlers = (level, pos, side) -> null;
    /** Whether a mod that guards land lets a player open the block at a position. */
    public interface Guard { boolean mayOpen(ServerPlayer player, BlockPos pos); }
    /** Set by the loader, which knows whether such a mod is there. */
    public static Guard guard = (player, pos) -> true;
    /** The components that mark an item as packed with others, beside the vanilla ones {@link #usable} reads itself. */
    private static final TagKey<DataComponentType<?>> HOLDS_ITEMS = TagKey.create(Registries.DATA_COMPONENT_TYPE, Skydock.id("holds_items"));
    private record Removal(Store store, int slot, Item item, int count) {}
    private record Taken(Store store, int slot, ItemStack stack) {}
    /** A store that materials came out of, and how many of each. */
    public record Payer(Store store, Map<Item, Integer> paid) {}
    private Stores() {}

    /** Whether {@code state} is storage: chests, barrels and the like of any mod, by {@code #skydock:storage}. */
    public static boolean isStorage(BlockState state) { return state.is(SkydockBlocks.STORAGE); }
    /**
     * The block at {@code pos} as a hopper on {@code side} of it would see it, or null when it shows no items there. A vanilla or
     * Skydock block gives its container; another mod's block is asked in that mod's own way first.
     */
    @Nullable public static Store at(ServerLevel level, BlockPos pos, Direction side) {
        Store store = Skydock.anotherMods(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock())) ? handlers.find(level, pos, side) : null;
        return store != null ? store : level.getBlockEntity(pos) instanceof Container container ? new ContainerStore(container, side) : null;
    }

    /**
     * Whether {@code stack} may pay for a block of {@code item}: it is that item and holds nothing. A loaded shulker box, a filled bundle
     * or a container item carrying its contents is never spent on a hull, so its contents are never lost.
     */
    public static boolean usable(ItemStack stack, Item item) { return usable(stack, item, type -> BuiltInRegistries.DATA_COMPONENT_TYPE.wrapAsHolder(type).is(HOLDS_ITEMS)); }
    /** {@link #usable}, with {@code holds} naming other mods' components that mean contents. One the item's kind always carries says nothing. */
    static boolean usable(ItemStack stack, Item item, Predicate<DataComponentType<?>> holds) {
        if (!stack.is(item) || stack.has(DataComponents.BLOCK_ENTITY_DATA)) return false;
        var contents = stack.get(DataComponents.CONTAINER);
        if (contents != null && contents.nonEmptyItems().iterator().hasNext()) return false;
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) return false;
        for (var added : stack.getComponentsPatch().entrySet()) if (added.getValue().isPresent() && holds.test(added.getKey())) return false;
        return true;
    }

    /** What a player calls one {@code item}: its stack's name, since some mods fill theirs in from the stack. */
    public static Component name(Item item) { return new ItemStack(item).getHoverName(); }

    private static Set<ItemStack> seen() { return Collections.newSetFromMap(new IdentityHashMap<>()); }
    /** Two counts together; a bottomless store shows as many as a count can hold. */
    public static int sum(int a, int b) { return (int) Math.min(Integer.MAX_VALUE, (long) a + b); }
    /** How many of each item {@code stores} would give up as material. */
    public static Map<Item, Integer> count(List<Store> stores) {
        Map<Item, Integer> held = new HashMap<>(); Set<ItemStack> seen = seen();
        for (Store store : stores) for (int slot = 0; slot < store.size(); slot++) {
            ItemStack stack = store.peek(slot);
            if (stack.isEmpty() || !usable(stack, stack.getItem()) || !seen.add(stack)) continue;
            int offered = store.offers(slot);
            if (offered > 0) held.merge(stack.getItem(), offered, Stores::sum);
        }
        return held;
    }

    /**
     * Takes all of {@code cost} out of {@code stores} and returns it, or takes nothing and returns an empty list. Every slot is planned
     * first, so a cost they cannot meet touches none. A store that then gives less than it showed, or something else, ends the taking:
     * each stack goes back to the slot it came from, then wherever it fits, and what fits nowhere goes to {@code spill}.
     */
    public static List<ItemStack> take(List<Store> stores, Map<Item, Integer> cost, Consumer<ItemStack> spill) { return take(stores, cost, spill, (store, stack) -> {}); }
    /** {@link #take}, telling {@code paid} which store each stack came out of once all of it is taken. */
    public static List<ItemStack> take(List<Store> stores, Map<Item, Integer> cost, Consumer<ItemStack> spill, BiConsumer<Store, ItemStack> paid) {
        List<Removal> plan = new ArrayList<>();
        for (Map.Entry<Item, Integer> need : cost.entrySet()) {
            int left = need.getValue(); Set<ItemStack> seen = seen();
            for (Store store : stores) for (int slot = 0; left > 0 && slot < store.size(); slot++) {
                ItemStack stack = store.peek(slot);
                if (!usable(stack, need.getKey()) || !seen.add(stack)) continue;
                int count = Math.min(left, store.offers(slot));
                if (count > 0) { plan.add(new Removal(store, slot, need.getKey(), count)); left -= count; }
            }
            if (left > 0) return List.of();
        }
        List<Taken> taken = new ArrayList<>();
        for (Removal removal : plan) for (int left = removal.count; left > 0; ) {
            ItemStack stack = removal.store.take(removal.slot, left);
            if (!stack.isEmpty()) taken.add(new Taken(removal.store, removal.slot, stack));
            if (!usable(stack, removal.item) || stack.getCount() > left) { giveBack(stores, taken, spill); return List.of(); }
            left -= stack.getCount();
        }
        for (Taken stack : taken) paid.accept(stack.store, stack.stack);
        return taken.stream().map(Taken::stack).toList();
    }
    private static void giveBack(List<Store> stores, List<Taken> taken, Consumer<ItemStack> spill) {
        for (Taken back : taken) {
            ItemStack rest = fill(back.store, back.slot, back.stack);
            if (!rest.isEmpty()) put(stores, rest, spill);
        }
    }

    /**
     * Puts a copy of {@code stack} into the first of {@code stores}, onto stacks of the same item and then into empty slots, what does not
     * fit there into the next, and what is left to {@code spill}.
     */
    public static void put(List<Store> stores, ItemStack stack, Consumer<ItemStack> spill) {
        ItemStack rest = stack.copy();
        for (Store store : stores) for (boolean empty : new boolean[] {false, true}) for (int slot = 0; !rest.isEmpty() && slot < store.size(); slot++) {
            ItemStack held = store.peek(slot);
            if (empty ? held.isEmpty() : ItemStack.isSameItemSameComponents(held, rest)) rest = fill(store, slot, rest);
        }
        if (!rest.isEmpty()) spill.accept(rest);
    }
    /** {@link Store#put}, where a slot that destroys what does not fit gets only what it has room for. */
    private static ItemStack fill(Store store, int slot, ItemStack stack) {
        if (!store.voids(slot, stack)) return store.put(slot, stack);
        // With the item in another slot too, or one that stacks to fewer than its limit is told for, there is no knowing that room.
        int held = store.peek(slot).getCount(), room = Math.min(stack.getCount(), store.limit(slot) - held);
        if (room <= 0 || stack.getMaxStackSize() < 64 || holds(store, stack) != held) return stack;
        store.put(slot, stack.copyWithCount(1));
        if (holds(store, stack) == held) return stack; // it destroys all it is given, that one too
        if (room > 1) store.put(slot, stack.copyWithCount(room - 1));
        return stack.copyWithCount(stack.getCount() - room);
    }
    private static int holds(Store store, ItemStack stack) {
        int count = 0;
        for (int slot = 0; slot < store.size(); slot++) if (ItemStack.isSameItemSameComponents(store.peek(slot), stack)) count = sum(count, store.peek(slot).getCount());
        return count;
    }

    /**
     * Gives {@code stacks} back to the stores that paid them: to each its own first, and what a store has no more room for, once all have
     * theirs, to the first of them that has. What fits in none goes to {@code spill}.
     */
    public static void refund(List<Payer> payers, List<ItemStack> stacks, Consumer<ItemStack> spill) {
        List<Map<Item, Integer>> owed = payers.stream().map(payer -> (Map<Item, Integer>) new HashMap<>(payer.paid)).toList();
        List<ItemStack> homeless = new ArrayList<>();
        for (ItemStack stack : stacks) {
            int left = stack.getCount();
            for (int i = 0; i < payers.size() && left > 0; i++) {
                int own = Math.min(left, owed.get(i).getOrDefault(stack.getItem(), 0));
                if (own <= 0) continue;
                owed.get(i).merge(stack.getItem(), -own, Integer::sum); left -= own;
                put(List.of(payers.get(i).store), stack.copyWithCount(own), homeless::add);
            }
            if (left > 0) homeless.add(stack.copyWithCount(left));
        }
        List<Store> stores = payers.stream().map(Payer::store).toList();
        for (ItemStack stack : homeless) put(stores, stack, spill);
    }
}
