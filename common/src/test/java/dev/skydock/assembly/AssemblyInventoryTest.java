package dev.skydock.assembly;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.data.FleetHulls;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which storage a dock's controller builds from. */
class AssemblyInventoryTest {
    private static final BlockPos DOCK = new BlockPos(100, 64, -20);

    @BeforeAll static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Map<BlockPos, Direction> joined(Set<BlockPos> storage) { return AssemblyInventory.joined(DOCK, storage::contains, pos -> true); }

    @Test void aRowOfStorageCountsFromTheOneThatTouchesTheController() {
        Set<BlockPos> row = Set.of(DOCK.west(), DOCK.west(2), DOCK.west(3), DOCK.west(3).above(), DOCK.above());
        assertEquals(row, joined(row).keySet());
    }

    @Test void aGapEndsTheRowAndACornerDoesNotTouch() {
        assertEquals(Set.of(DOCK.west()), joined(Set.of(DOCK.west(), DOCK.west(3), DOCK.west().north().above(), DOCK.north().east())).keySet());
    }

    /** A dock beside somebody's claim, or a chest of the builder's own set against it, pays with nothing the builder could not open by hand. */
    @Test void storageTheBuilderMayNotOpenIsNeitherCountedNorFollowed() {
        Set<BlockPos> row = Set.of(DOCK.west(), DOCK.west(2), DOCK.west(3), DOCK.above());
        assertEquals(Set.of(DOCK.west(), DOCK.above()), AssemblyInventory.joined(DOCK, row::contains, pos -> !pos.equals(DOCK.west(2))).keySet());
        assertEquals(Set.of(), AssemblyInventory.joined(DOCK, row::contains, pos -> false).keySet());
    }

    /**
     * The storage list alone says what is storage. SecurityCraft's password-protected chest is built on the vanilla chest, and was once
     * emptied because of that, though it gives a hopper nothing.
     */
    @Test void aChestTheStorageListLeavesOutIsNoStorage() throws Exception {
        Yard yard = Yard.of(Map.of(DOCK.west(), Blocks.CHEST, DOCK.east(), Blocks.TRAPPED_CHEST, DOCK.above(), Blocks.BARREL));
        BuiltInRegistries.BLOCK.bindTags(Map.of(SkydockBlocks.STORAGE, List.of(Blocks.CHEST.builtInRegistryHolder(), Blocks.BARREL.builtInRegistryHolder())));
        try { assertEquals(Set.of(DOCK.west(), DOCK.above()), AssemblyInventory.sources(yard, DOCK, null).stream().map(AssemblyInventory.Found::pos).collect(Collectors.toSet())); }
        finally { BuiltInRegistries.BLOCK.resetTags(); }
    }

    /** A level of a few blocks, made without the server a real one needs. */
    private static final class Yard extends ServerLevel {
        private Map<BlockPos, BlockEntity> blocks;
        private Yard() { super(null, null, null, null, null, null, null, false, 0, null, false, null); }
        static Yard of(Map<BlockPos, Block> blocks) throws ReflectiveOperationException {
            Yard yard = (Yard) ReflectionFactory.getReflectionFactory().newConstructorForSerialization(Yard.class, Object.class.getDeclaredConstructor()).newInstance();
            yard.blocks = new HashMap<>();
            blocks.forEach((pos, block) -> yard.blocks.put(pos, ((EntityBlock) block).newBlockEntity(pos, block.defaultBlockState())));
            return yard;
        }
        @Override public boolean isLoaded(BlockPos pos) { return true; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return blocks.get(pos); }
        @Override public BlockState getBlockState(BlockPos pos) { return blocks.containsKey(pos) ? blocks.get(pos).getBlockState() : Blocks.AIR.defaultBlockState(); }
    }

    @Test void eachIsAskedOnTheSideItWasReachedFrom() {
        assertEquals(Map.of(DOCK.west(), Direction.EAST, DOCK.west().above(), Direction.DOWN, DOCK.below(), Direction.UP),
                joined(Set.of(DOCK.west(), DOCK.west().above(), DOCK.below())));
    }

    @Test void theNearestCountUpToTheLimitAndNeverTheControllerItself() {
        Set<BlockPos> hall = new HashSet<>();
        IntStream.rangeClosed(-AssemblyInventory.JOINED, AssemblyInventory.JOINED).forEach(i -> hall.add(DOCK.east(i)));
        List<BlockPos> reached = List.copyOf(joined(hall).keySet());
        assertEquals(AssemblyInventory.JOINED, reached.size());
        assertTrue(reached.stream().allMatch(pos -> !pos.equals(DOCK) && pos.distManhattan(DOCK) <= AssemblyInventory.JOINED / 2));
    }

    /** A dock wants all of a ship's materials before it lays the first block, so the largest ship's must fit plain chests within its reach, with room to spare. */
    @Test void everyShippedShipsMaterialsFitThePlainChestsADockReaches() {
        for (String id : FleetHulls.ids()) {
            Map<String, Integer> bill = new HashMap<>();
            for (String cell : FleetHulls.cells(id).values()) bill.merge(cell.replaceFirst("\\[.*", ""), cell.contains("type=double") ? 2 : 1, Integer::sum);
            int stacks = 0;
            for (var entry : bill.entrySet()) stacks += Mth.positiveCeilDiv(entry.getValue(), stackSize(entry.getKey()));
            assertTrue(stacks <= .75 * 27 * AssemblyInventory.JOINED, id + " takes " + stacks + " stacks");
        }
    }
    private static int stackSize(String block) {
        return block.startsWith("minecraft:") ? BuiltInRegistries.BLOCK.get(ResourceLocation.parse(block)).asItem().getDefaultMaxStackSize() : 64;
    }
}
