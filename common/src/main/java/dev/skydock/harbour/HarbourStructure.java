package dev.skydock.harbour;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntBinaryOperator;

/**
 * A sky harbour: a jigsaw start placed with its deck at {@link #DECK_Y}, which never generates where the terrain
 * under any turn of its footprint rises above {@link #TERRAIN_MAX}.
 */
public final class HarbourStructure extends Structure {
    /** The deck layer, the depth of the balloon underside below it, the template's bottom layer and where a player stands on the deck. */
    public static final int DECK_Y = 232, UNDERSIDE = 6, BOTTOM_Y = DECK_Y - UNDERSIDE, STAND_Y = DECK_Y + 1;
    /** The highest terrain allowed under the footprint, and the template's footprint from its origin. */
    public static final int TERRAIN_MAX = 200, FOOTPRINT = 48;

    public static final MapCodec<HarbourStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
            Codec.intRange(0, 20).fieldOf("size").forGetter(s -> s.size),
            HeightProvider.CODEC.fieldOf("start_height").forGetter(s -> s.startHeight),
            Codec.intRange(1, 128).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistanceFromCenter)
    ).apply(i, HarbourStructure::new));

    private final Holder<StructureTemplatePool> startPool;
    private final int size;
    private final HeightProvider startHeight;
    private final int maxDistanceFromCenter;

    public HarbourStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int size, HeightProvider startHeight, int maxDistanceFromCenter) {
        super(settings);
        this.startPool = startPool; this.size = size; this.startHeight = startHeight; this.maxDistanceFromCenter = maxDistanceFromCenter;
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos(); int x = chunk.getMinBlockX(), z = chunk.getMinBlockZ();
        if (!terrainAllows(context.chunkGenerator(), x, z, FOOTPRINT, context.heightAccessor(), context.randomState())) return Optional.empty();
        int bottom = startHeight.sample(context.random(), new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor()));
        // addPieces lowers a single piece by its ground-level delta of 1, so start_height names the template's bottom layer.
        return JigsawPlacement.addPieces(context, startPool, Optional.empty(), size, new BlockPos(x, bottom + 1, z), false, Optional.empty(),
                maxDistanceFromCenter, PoolAliasLookup.EMPTY, JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS);
    }

    @Override public StructureType<?> type() { return SkydockBlocks.SKY_HARBOUR.get(); }

    /** Whether the world-surface terrain at every {@link #samples sample} round {@code (x, z)} is at most {@link #TERRAIN_MAX}. */
    public static boolean terrainAllows(ChunkGenerator generator, int x, int z, int halfSize, LevelHeightAccessor heights, RandomState random) {
        return allows((px, pz) -> generator.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, heights, random), x, z, halfSize);
    }

    static boolean allows(IntBinaryOperator baseHeight, int x, int z, int halfSize) {
        for (BlockPos p : samples(x, z, halfSize)) if (baseHeight.applyAsInt(p.getX(), p.getZ()) > TERRAIN_MAX) return false;
        return true;
    }

    /**
     * A template rotated about its origin lies in one quadrant of the square {@code x ± halfSize, z ± halfSize}, so the
     * samples are that square's 3 × 3 grid (every turn's corners) and the centre of each quadrant (every turn's centre).
     */
    static List<BlockPos> samples(int x, int z, int halfSize) {
        List<BlockPos> out = new ArrayList<>(13);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) out.add(new BlockPos(x + dx * halfSize, 0, z + dz * halfSize));
        int half = halfSize / 2;
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) out.add(new BlockPos(x + sx * half, 0, z + sz * half));
        return out;
    }
}
