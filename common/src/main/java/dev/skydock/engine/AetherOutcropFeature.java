package dev.skydock.engine;

import com.mojang.serialization.Codec;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A small outcrop of budding aether set into the top surface of high ground, rimmed with calcite so it stands out from a ship's
 * deck. The placed feature hands it the first open cell above the surface; it refuses below Y {@value AetherGrowth#MIN_Y} or under
 * cover, then sets 3 to 6 budding aether into the top layer of a 3 x 3 patch (none when fewer than 3 cells there will take one) and calcite into the solid ground beside them. It never
 * replaces air or fluid, nor a block features may not replace.
 */
public final class AetherOutcropFeature extends Feature<NoneFeatureConfiguration> {
    public AetherOutcropFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        // Sky light is not computed yet while features place, so open sky is read from the heightmap: nothing above the origin.
        if (origin.getY() < AetherGrowth.MIN_Y || level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, origin.getX(), origin.getZ()) > origin.getY()) return false;
        BlockPos surface = origin.below();
        if (!ground(level, surface)) return false;
        // The centre first, then the eight around it in random order.
        List<BlockPos> patch = new ArrayList<>(9);
        patch.add(surface);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx != 0 || dz != 0) patch.add(surface.offset(dx, 0, dz));
        for (int i = patch.size() - 1; i > 1; i--) Collections.swap(patch, i, 1 + random.nextInt(i));
        BlockState budding = SkydockBlocks.BUDDING_AETHER.get().defaultBlockState();
        List<BlockPos> eligible = new ArrayList<>(patch.size());
        for (BlockPos p : patch) if (ground(level, p) && level.getBlockState(p.above()).isAir()) eligible.add(p);
        List<BlockPos> placed = AetherGrowth.buds(eligible, AetherGrowth.MIN_BUDS + random.nextInt(AetherGrowth.MAX_BUDS - AetherGrowth.MIN_BUDS + 1));
        if (placed.isEmpty()) return false;
        for (BlockPos p : placed) level.setBlock(p, budding, Block.UPDATE_CLIENTS);
        BlockState calcite = Blocks.CALCITE.defaultBlockState();
        for (BlockPos p : placed) for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos rim = p.relative(side);
            if (ground(level, rim) && !level.getBlockState(rim).is(budding.getBlock())) level.setBlock(rim, calcite, Block.UPDATE_CLIENTS);
        }
        return true;
    }

    /** Solid ground an outcrop may replace: a full opaque block, no fluid, not one features must leave alone. */
    private static boolean ground(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.getFluidState().isEmpty() && state.isSolidRender(level, pos) && !state.is(BlockTags.FEATURES_CANNOT_REPLACE);
    }
}
