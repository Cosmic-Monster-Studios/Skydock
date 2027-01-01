package dev.skydock.assembly;

import dev.skydock.storage.Store;
import dev.skydock.storage.Stores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Predicate;

/** Deterministic access to the storage joined to a dock controller, any mod's. */
public final class AssemblyInventory {
    private static final List<Direction> SEARCH_ORDER = List.of(
            Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);
    /** How many blocks of storage a dock draws on at most; a double chest is two. The largest ship's materials fill fewer than half as many. */
    static final int JOINED = 32;

    private AssemblyInventory() {}

    /**
     * The storage joined to a controller at {@code dock}, nearest first: the blocks of it on the controller's six sides, those touching
     * these, and so on up to {@link #JOINED}. One that is not {@code open} ends the row there, like a gap. Each comes with the side it is
     * asked on, which faces the one it was reached from.
     */
    static Map<BlockPos, Direction> joined(BlockPos dock, Predicate<BlockPos> storage, Predicate<BlockPos> open) {
        Map<BlockPos, Direction> found = new LinkedHashMap<>();
        Queue<BlockPos> edge = new ArrayDeque<>(List.of(dock));
        while (!edge.isEmpty()) {
            BlockPos from = edge.remove();
            for (Direction direction : SEARCH_ORDER) {
                BlockPos next = from.relative(direction);
                if (next.equals(dock) || found.containsKey(next) || !storage.test(next) || !open.test(next)) continue;
                found.put(next, direction.getOpposite());
                if (found.size() == JOINED) return found;
                edge.add(next);
            }
        }
        return found;
    }

    /** What a build was paid with, and the storage it could draw on. */
    public record Payment(List<ItemStack> stacks, List<AssemblyJob.Source> sources) {}
    record Found(BlockPos pos, Direction side, Store store) {}

    /** The joined storage {@code builder} may open by hand, so that nobody builds out of a claim that keeps them out; with no builder, all of it. */
    static List<Found> sources(ServerLevel level, BlockPos dockPos, @Nullable ServerPlayer builder) {
        List<Found> sources = new ArrayList<>();
        joined(dockPos, pos -> isStorage(level, pos), pos -> builder == null || builder.mayInteract(level, pos) && Stores.guard.mayOpen(builder, pos)).forEach((pos, side) -> {
            Store store = Stores.at(level, pos, side);
            if (store != null) sources.add(new Found(pos, side, store));
        });
        return sources;
    }
    private static boolean isStorage(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && Stores.isStorage(level.getBlockState(pos));
    }

    /** What {@code builder} may build from at the dock. */
    public static Map<Item, Integer> available(ServerPlayer builder, BlockPos dockPos) {
        return Map.copyOf(Stores.count(sources(builder.serverLevel(), dockPos, builder).stream().map(Found::store).toList()));
    }

    /** Takes the whole cost, or nothing and returns no stacks ({@link Stores#take}). */
    public static Payment extract(ServerPlayer builder, BlockPos dockPos, Map<Item, Integer> cost) {
        ServerLevel level = builder.serverLevel();
        List<Found> sources = sources(level, dockPos, builder);
        Map<Store, Map<Item, Integer>> paid = new IdentityHashMap<>();
        List<ItemStack> escrow = new ArrayList<>();
        for (ItemStack taken : Stores.take(sources.stream().map(Found::store).toList(), cost, rest -> drop(level, dockPos, rest),
                (store, stack) -> paid.computeIfAbsent(store, key -> new HashMap<>()).merge(stack.getItem(), stack.getCount(), Integer::sum))) merge(escrow, taken);
        return new Payment(escrow, sources.stream().map(found -> new AssemblyJob.Source(found.pos, found.side, paid.getOrDefault(found.store, Map.of()))).toList());
    }

    /**
     * Gives materials back to the storage that paid them ({@link Stores#refund}), wherever that still stands, and never to any the builder
     * could not open. A build that does not know who paid gives them to all that is joined now, the nearest first.
     */
    public static void refund(ServerLevel level, BlockPos dockPos, List<AssemblyJob.Source> sources, List<ItemStack> stacks) {
        List<Stores.Payer> payers = new ArrayList<>();
        if (sources.isEmpty()) for (Found found : sources(level, dockPos, null)) payers.add(new Stores.Payer(found.store, Map.of()));
        for (AssemblyJob.Source source : sources) {
            Store store = isStorage(level, source.pos()) ? Stores.at(level, source.pos(), source.side()) : null;
            if (store != null) payers.add(new Stores.Payer(store, source.paid()));
        }
        Stores.refund(payers, stacks, rest -> drop(level, dockPos, rest));
    }
    private static void drop(ServerLevel level, BlockPos dockPos, ItemStack stack) {
        Containers.dropItemStack(level, dockPos.getX() + .5, dockPos.getY() + 1, dockPos.getZ() + .5, stack);
    }

    static void merge(List<ItemStack> into, ItemStack stack) {
        int remaining = stack.getCount();
        for (ItemStack current : into) if (remaining > 0 && ItemStack.isSameItemSameComponents(current, stack)) {
            int room = current.getMaxStackSize() - current.getCount();
            int moved = Math.min(room, remaining);
            if (moved > 0) { current.grow(moved); remaining -= moved; }
        }
        while (remaining > 0) {
            int count = Math.min(stack.getMaxStackSize(), remaining);
            into.add(stack.copyWithCount(count));
            remaining -= count;
        }
    }
}
