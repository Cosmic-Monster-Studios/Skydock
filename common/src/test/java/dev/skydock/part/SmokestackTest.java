package dev.skydock.part;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

/** SmokestackBlock cannot be constructed once the registries are frozen, so its cap rule is tested as a pure function of the cell above. */
class SmokestackTest {
    static { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final BlockPos POS = new BlockPos(4, 70, 4);
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState BRICKS = Blocks.BRICKS.defaultBlockState();
    private static final Predicate<BlockState> STACK = s -> s.is(Blocks.BRICKS);
    private static Function<BlockPos, BlockState> world(Map<BlockPos, BlockState> cells) { return p -> cells.getOrDefault(p, AIR); }

    @Test void aStackAboveMakesASegmentAndNothingElseDoes() {
        assertTrue(SmokestackBlock.up(POS, world(Map.of(POS.above(), BRICKS)), STACK), "a segment under another segment");
        assertFalse(SmokestackBlock.up(POS, world(Map.of()), STACK), "the top segment gets the cap");
        assertFalse(SmokestackBlock.up(POS, world(Map.of(POS.above(), Blocks.OAK_PLANKS.defaultBlockState())), STACK), "a roof above still leaves the cap");
    }

    @Test void aStackBelowOrBesideLeavesTheCap() {
        assertFalse(SmokestackBlock.up(POS, world(Map.of(POS.below(), BRICKS)), STACK), "a stack below");
        for (BlockPos beside : new BlockPos[] {POS.north(), POS.east(), POS.south(), POS.west(), POS.above(2)})
            assertFalse(SmokestackBlock.up(POS, world(Map.of(beside, BRICKS)), STACK), "a stack at " + beside);
    }
}
