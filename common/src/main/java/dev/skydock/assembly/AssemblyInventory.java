package dev.skydock.assembly;

import dev.skydock.storage.ContainerStore;
import dev.skydock.storage.Store;
import dev.skydock.storage.Stores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Deterministic access to the storage touching a dock controller, any mod's, including one connected double-chest half. */
public final class AssemblyInventory {
    private static final List<Direction> SEARCH_ORDER = List.of(
            Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);

    private AssemblyInventory() {}

    /** The storage on the controller's six sides, each asked on the side facing it. A double chest of vanilla's kind brings its other half. */
    private static List<Store> sources(ServerLevel level, BlockPos dockPos) {
        Map<BlockPos, Store> sources = new TreeMap<>(Comparator.comparingLong(BlockPos::asLong));
        for (Direction direction : SEARCH_ORDER) {
            BlockPos adjacent = dockPos.relative(direction); Direction side = direction.getOpposite();
            BlockState state = level.getBlockState(adjacent);
            if (level.getBlockEntity(adjacent) instanceof ChestBlockEntity chest) {
                sources.put(adjacent, new ContainerStore(chest, side));
                if (!(state.getBlock() instanceof ChestBlock) || !state.hasProperty(ChestBlock.TYPE) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) continue;
                BlockPos other = adjacent.relative(ChestBlock.getConnectedDirection(state));
                if (level.getBlockEntity(other) instanceof ChestBlockEntity half) sources.put(other, new ContainerStore(half, side));
            } else if (Stores.isStorage(state)) {
                Store store = Stores.at(level, adjacent, side);
                if (store != null) sources.put(adjacent, store);
            }
        }
        return List.copyOf(sources.values());
    }

    public static Map<Item, Integer> available(ServerLevel level, BlockPos dockPos) { return Map.copyOf(Stores.count(sources(level, dockPos))); }

    /** Takes the whole cost, or nothing and returns an empty list ({@link Stores#take}). */
    public static List<ItemStack> extract(ServerLevel level, BlockPos dockPos, Map<Item, Integer> cost) {
        List<ItemStack> escrow = new ArrayList<>();
        for (ItemStack stack : Stores.take(sources(level, dockPos), cost, rest -> drop(level, dockPos, rest))) merge(escrow, stack);
        return escrow;
    }

    public static void refund(ServerLevel level, BlockPos dockPos, List<ItemStack> stacks) {
        List<Store> sources = sources(level, dockPos);
        for (ItemStack stack : stacks) Stores.put(sources, stack, rest -> drop(level, dockPos, rest));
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
