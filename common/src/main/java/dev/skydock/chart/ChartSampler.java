package dev.skydock.chart;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.*;

/**
 * Charts the Overworld beneath every launched ship that carries a chart table: a square of 33 x 33 pixels (264 blocks) centred on the
 * ship, swept over one second in twenty slices of at most two rows, from loaded chunks only.
 */
public final class ChartSampler {
    private static final int SLICES = 20, WALK = 16, PRUNE_TICKS = 200;

    /** A ship's chart-table cells, kept while the hull's revision holds, and the charts its tables named at the last slice 0. */
    private static final class Aboard {
        int revision = -1; List<BlockPos> cells = List.of(); List<UUID> charts = List.of();
    }
    private static final Map<UUID, Aboard> ABOARD = new HashMap<>();

    private ChartSampler() {}

    static boolean samples(ResourceKey<Level> dimension) { return Level.OVERWORLD.equals(dimension); }
    /** The pixel of the square's first row or column, so its centre pixel (16) holds {@code coord}. */
    static int squareOrigin(double coord) { return Math.floorDiv(Mth.floor(coord), ChartTiles.BLOCKS_PER_PIXEL) - ChartTiles.SAMPLE / 2; }
    /** A colour is written when it has one, and, with no west pixel to shade it, only over unexplored land. */
    static boolean writes(byte colour, boolean hasWest, byte held) { return colour != 0 && (hasWest || held == 0); }

    public static void stopped(MinecraftServer server) { ABOARD.clear(); }

    public static void tick(MinecraftServer server) {
        ServerLevel world = server.overworld();
        if (!samples(world.dimension())) return;
        long time = world.getGameTime();
        Collection<Ship> ships = ShipManager.ships(world);
        if (time % PRUNE_TICKS == 0 && !ABOARD.isEmpty()) {
            Set<UUID> active = new HashSet<>();
            for (Ship ship : ships) active.add(ship.id);
            ABOARD.keySet().retainAll(active);
        }
        if (ships.isEmpty()) return;
        ServerLevel yard = null;
        for (Ship ship : ships) {
            if (!ship.phase.equals("active") || ship.dormant || ship.yardLost || ship.pose == null) continue;
            int slice = (int) Math.floorMod(time + Math.floorMod(ship.id.hashCode(), SLICES), (long) SLICES);
            if (slice == 0 && yard == null) yard = server.getLevel(ShipManager.SHIPYARD);
            Aboard aboard = slice == 0 && yard != null ? refresh(server, yard, ship) : ABOARD.get(ship.id);
            if (aboard == null || aboard.charts.isEmpty()) continue;
            // Fetched afresh every time, so a chart evicted and replaced in storage is never written through a stale instance.
            List<ChartData> charts = new ArrayList<>(aboard.charts.size());
            for (UUID chart : aboard.charts) charts.add(ChartData.get(server, chart));
            sample(world, ship, ChartTiles.sampleRows(slice), charts);
        }
    }

    /** Re-reads the hull's chart tables (cells recomputed only when the hull changed), marks each chart used, and keeps their ids. */
    private static Aboard refresh(MinecraftServer server, ServerLevel yard, Ship ship) {
        Aboard aboard = ABOARD.computeIfAbsent(ship.id, id -> new Aboard());
        if (aboard.revision != ship.revision) {
            List<BlockPos> cells = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> e : ship.blocks.entrySet()) if (e.getValue().is(SkydockBlocks.CHART_TABLE.get())) cells.add(e.getKey());
            aboard.cells = List.copyOf(cells); aboard.revision = ship.revision;
        }
        LinkedHashSet<UUID> charts = new LinkedHashSet<>();
        for (BlockPos cell : aboard.cells) {
            BlockPos pos = ship.yard.offset(cell);
            if (!yard.isLoaded(pos)) continue;
            if (yard.getBlockEntity(pos) instanceof ChartTableBlockEntity table) charts.add(table.mintChartId());
        }
        for (UUID chart : charts) ChartIndex.use(server, chart);
        aboard.charts = List.copyOf(charts);
        return aboard;
    }

    /** Samples rows {@code [rows[0], rows[1])} of the ship's square once each and writes every colour to each chart that takes it. */
    private static void sample(ServerLevel world, Ship ship, int[] rows, List<ChartData> charts) {
        int originX = squareOrigin(ship.pose.x()), originZ = squareOrigin(ship.pose.z());
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int row = rows[0]; row < rows[1]; row++) {
            int z = (originZ + row) * ChartTiles.BLOCKS_PER_PIXEL + ChartTiles.BLOCKS_PER_PIXEL / 2;
            int westHeight = Integer.MIN_VALUE;
            LevelChunk chunk = null; int chunkX = Integer.MIN_VALUE;
            for (int column = 0; column < ChartTiles.SAMPLE; column++) {
                int x = (originX + column) * ChartTiles.BLOCKS_PER_PIXEL + ChartTiles.BLOCKS_PER_PIXEL / 2;
                if (x >> 4 != chunkX) { chunkX = x >> 4; chunk = world.getChunkSource().getChunkNow(chunkX, z >> 4); }
                if (chunk == null) { westHeight = Integer.MIN_VALUE; continue; }   // never load a chunk to chart it
                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                int bottom = Math.max(chunk.getMinBuildHeight(), top - WALK + 1), height = top;
                MapColor colour = MapColor.NONE;
                for (int y = top; y >= bottom; y--) {
                    cursor.set(x, y, z);
                    MapColor found = chunk.getBlockState(cursor).getMapColor(chunk, cursor);
                    if (found != MapColor.NONE) { colour = found; height = y; break; }
                }
                byte packed = ChartTiles.colour(colour, height, westHeight);
                boolean hasWest = westHeight != Integer.MIN_VALUE;
                if (packed != 0) {
                    long key = ChartTiles.key(ChartTiles.tileOf(x), ChartTiles.tileOf(z));
                    int index = ChartTiles.index(x, z);
                    for (ChartData chart : charts) {
                        byte[] tile = chart.tile(key);
                        if (writes(packed, hasWest, tile == null ? 0 : tile[index])) chart.set(x, z, packed);
                    }
                }
                westHeight = height;
            }
        }
    }
}
