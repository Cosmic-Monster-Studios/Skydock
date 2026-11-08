package dev.skydock.part;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

/** BrassConduitBlock cannot be constructed once the registries are frozen, so its links and turns are tested as pure functions over N, E, S, W, UP, DOWN; the horizontal permutation itself is FaceConnectionsTest's. */
class BrassConduitTest {
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); } // before the block-state constants below

    private static final Predicate<BlockState> JOINS = s -> s.is(Blocks.COPPER_BLOCK) || s.is(Blocks.FURNACE);
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static boolean[] links(Map<BlockPos, BlockState> at) { return BrassConduitBlock.links(BlockPos.ZERO, p -> at.getOrDefault(p, AIR), JOINS); }

    @Test void linksJoinPartsOnAllSixSides() {
        assertArrayEquals(new boolean[]{true, false, false, false, true, false}, links(Map.of(BlockPos.ZERO.north(), Blocks.COPPER_BLOCK.defaultBlockState(),
                BlockPos.ZERO.above(), Blocks.FURNACE.defaultBlockState(), BlockPos.ZERO.east(), Blocks.STONE.defaultBlockState())));
        assertArrayEquals(new boolean[]{false, true, false, true, false, true}, links(Map.of(BlockPos.ZERO.east(), Blocks.COPPER_BLOCK.defaultBlockState(),
                BlockPos.ZERO.west(), Blocks.FURNACE.defaultBlockState(), BlockPos.ZERO.below(), Blocks.COPPER_BLOCK.defaultBlockState())));
    }

    @Test void aRemovedNeighbourDisconnects() {
        Map<BlockPos, BlockState> at = new HashMap<>(Map.of(BlockPos.ZERO.north(), Blocks.COPPER_BLOCK.defaultBlockState(), BlockPos.ZERO.south(), Blocks.FURNACE.defaultBlockState()));
        assertArrayEquals(new boolean[]{true, false, true, false, false, false}, links(at));
        at.put(BlockPos.ZERO.south(), AIR); // the engine was ejected, shattered or hammered out
        assertArrayEquals(new boolean[]{true, false, false, false, false, false}, links(at));
    }

    @Test void resolveLeavesEveryOtherBlockAlone() {
        for (BlockState state : new BlockState[] {AIR, Blocks.STONE.defaultBlockState(), Blocks.OAK_FENCE.defaultBlockState(), Blocks.FURNACE.defaultBlockState()})
            assertSame(state, BrassConduitBlock.resolve(state, BlockPos.ZERO, p -> Blocks.COPPER_BLOCK.defaultBlockState()), state.toString());
    }

    /**
     * The tags are unbound in a unit test, so joins() is checked through its tag list: the drive stores, the multiblock engines'
     * controllers and bodies, never a duct or nozzle.
     */
    @Test void conduitsJoinTheDriveStoresAndNothingElse() {
        assertEquals(List.of(SkydockBlocks.ENGINES, SkydockBlocks.FUEL_BUNKERS, SkydockBlocks.OIL_TANKS, SkydockBlocks.CRYSTAL_RACKS,
                SkydockBlocks.ENGINE_CONTROLLERS, SkydockBlocks.ENGINE_BODIES), BrassConduitBlock.JOINED_TAGS);
        assertFalse(BrassConduitBlock.JOINED_TAGS.contains(SkydockBlocks.DUCTS), "never a duct");
        assertFalse(BrassConduitBlock.JOINED_TAGS.contains(SkydockBlocks.NOZZLES), "never a nozzle");
        for (BlockState state : new BlockState[] {AIR, Blocks.STONE.defaultBlockState(), Blocks.FURNACE.defaultBlockState(), Blocks.COPPER_BLOCK.defaultBlockState()})
            assertFalse(BrassConduitBlock.joins(state), state.toString());
    }

    @Test void upAndDownSurviveEveryTurnAndMirror() {
        boolean[] eastUp = {false, true, false, false, true, false};
        assertArrayEquals(new boolean[]{false, false, true, false, true, false}, BrassConduitBlock.rotate(eastUp, Rotation.CLOCKWISE_90));
        assertArrayEquals(new boolean[]{false, false, false, true, true, false}, BrassConduitBlock.mirror(eastUp, Mirror.FRONT_BACK));
        boolean[] northDown = {true, false, false, false, false, true};
        assertArrayEquals(new boolean[]{false, false, false, true, false, true}, BrassConduitBlock.rotate(northDown, Rotation.COUNTERCLOCKWISE_90));
        assertArrayEquals(new boolean[]{false, false, true, false, false, true}, BrassConduitBlock.mirror(northDown, Mirror.LEFT_RIGHT));
    }
}
