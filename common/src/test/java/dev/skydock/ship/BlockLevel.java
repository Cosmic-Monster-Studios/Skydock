package dev.skydock.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import sun.reflect.ReflectionFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A server level that is only blocks, air to begin with, made without the server a real one needs. The mod and the game's own collision code read
 * its chunk sections; crashes do no damage in it.
 */
public final class BlockLevel extends ServerLevel {
    private static final int BOTTOM = 0, HEIGHT = 256;
    private Map<Long, Column> columns;
    private Set<Long> unloaded;
    private Columns source;
    private WorldBorder border;
    private GameRules rules;
    /** The boxes whose collisions were asked for. */
    int asked;

    private BlockLevel() { super(null, null, null, null, null, null, null, false, 0, null, false, null); }

    public static BlockLevel ofAir() {
        BlockLevel level = make(BlockLevel.class);
        level.columns = new HashMap<>(); level.unloaded = new HashSet<>(); level.border = new WorldBorder();
        level.source = make(Columns.class); level.source.level = level;
        ShipDamage.init(); level.rules = new GameRules(); level.rules.getRule(ShipDamage.RULE).set(false, null);
        return level;
    }
    private static <T> T make(Class<T> type) {
        try { return type.cast(ReflectionFactory.getReflectionFactory().newConstructorForSerialization(type, Object.class.getDeclaredConstructor()).newInstance()); }
        catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** Sets every block from the first corner to the second, both included. */
    public BlockLevel fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (BlockPos p : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) column(p.getX() >> 4, p.getZ() >> 4).sections[p.getY() - BOTTOM >> 4].setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, state, false);
        return this;
    }
    BlockLevel unload(int chunkX, int chunkZ) { unloaded.add(ChunkPos.asLong(chunkX, chunkZ)); return this; }
    private Column column(int x, int z) { return unloaded.contains(ChunkPos.asLong(x, z)) ? null : columns.computeIfAbsent(ChunkPos.asLong(x, z), key -> Column.ofAir()); }

    @Override public Iterable<VoxelShape> getBlockCollisions(Entity entity, AABB box) { asked++; return super.getBlockCollisions(entity, box); }
    @Override public ServerChunkCache getChunkSource() { return source; }
    @Override public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) { return column(x, z); }
    @Override public BlockState getBlockState(BlockPos pos) { return column(pos.getX() >> 4, pos.getZ() >> 4).getBlockState(pos); }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getMinBuildHeight() { return BOTTOM; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public WorldBorder getWorldBorder() { return border; }
    @Override public GameRules getGameRules() { return rules; }
    @Override public String toString() { return "level of blocks"; }

    private static final class Columns extends ServerChunkCache {
        private BlockLevel level;
        private Columns() { super(null, null, null, null, null, null, 0, 0, false, null, null, null); }
        @Override public LevelChunk getChunkNow(int x, int z) { return level.column(x, z); }
    }
    private static final class Column extends LevelChunk {
        private LevelChunkSection[] sections;
        private Column() { super(null, null); }
        static Column ofAir() {
            Column column = make(Column.class);
            column.sections = new LevelChunkSection[HEIGHT >> 4];
            for (int i = 0; i < column.sections.length; i++) column.sections[i] = new LevelChunkSection(
                    new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES), null);
            return column;
        }
        @Override public LevelChunkSection getSection(int index) { return sections[index]; }
        @Override public BlockState getBlockState(BlockPos pos) {
            return pos.getY() < BOTTOM || pos.getY() >= BOTTOM + HEIGHT ? Blocks.VOID_AIR.defaultBlockState() : sections[pos.getY() - BOTTOM >> 4].getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        /** Every kind of height is the highest block that is not air. */
        @Override public int getHeight(Heightmap.Types type, int x, int z) {
            int y = BOTTOM + HEIGHT - 1;
            while (y >= BOTTOM && getBlockState(new BlockPos(x, y, z)).isAir()) y--;
            return y;
        }
        @Override public int getMinBuildHeight() { return BOTTOM; }
        @Override public int getHeight() { return HEIGHT; }
    }
}
