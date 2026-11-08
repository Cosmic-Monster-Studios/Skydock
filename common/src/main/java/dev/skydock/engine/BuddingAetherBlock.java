package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pale violet stone that only world generation places. On a random tick it may grow an aether crystal cluster on one face
 * ({@link AetherGrowth}). It drops nothing, Silk Touch included, never moves, and ship assembly refuses it.
 */
public final class BuddingAetherBlock extends Block {
    private static final Direction[] FACES = Direction.values();

    public BuddingAetherBlock(Properties properties) { super(properties); }

    @Override protected MapCodec<BuddingAetherBlock> codec() { return simpleCodec(BuddingAetherBlock::new); }

    /** At the rule's chance, one random face: air there starts a small cluster, this block's own cluster there rises a stage. */
    @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!AetherGrowth.picks(level.getGameRules().getInt(AetherGrowth.RULE), random)) return;
        Direction face = FACES[random.nextInt(FACES.length)];
        BlockPos target = pos.relative(face);
        BlockState there = level.getBlockState(target);
        AetherClusterBlock cluster = SkydockBlocks.AETHER_CRYSTAL_CLUSTER.get();
        boolean own = there.is(cluster) && there.getValue(AetherClusterBlock.FACING) == face;
        if (!AetherGrowth.grows(target.getY(), level.canSeeSky(target), there.isAir() || own)) return;
        int stage = own ? there.getValue(AetherClusterBlock.STAGE) : -1;
        int next = AetherGrowth.nextStage(stage);
        if (next == stage) return;
        level.setBlockAndUpdate(target, cluster.defaultBlockState().setValue(AetherClusterBlock.FACING, face).setValue(AetherClusterBlock.STAGE, next));
    }
}
