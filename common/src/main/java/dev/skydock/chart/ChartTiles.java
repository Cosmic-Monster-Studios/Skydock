package dev.skydock.chart;

import net.minecraft.world.level.material.MapColor;

/** How a chart addresses the world: tiles of 128 x 128 pixels, a pixel being 8 x 8 blocks, so a tile covers 1,024 x 1,024 blocks. */
public final class ChartTiles {
    public static final int TILE_PIXELS = 128, BLOCKS_PER_PIXEL = 8, TILE_BLOCKS = 1024, TILE_BYTES = 16384, MAX_TILES = 16, SAMPLE = 33, MAX_CHARTS = 128;

    private ChartTiles() {}

    public static long key(int tileX, int tileZ) { return ((long) tileX << 32) | (tileZ & 0xFFFFFFFFL); }
    public static int tileX(long key) { return (int) (key >> 32); }
    public static int tileZ(long key) { return (int) key; }
    public static int tileOf(int blockCoord) { return Math.floorDiv(blockCoord, TILE_BLOCKS); }
    public static int pixelOf(int blockCoord) { return Math.floorMod(blockCoord, TILE_BLOCKS) / BLOCKS_PER_PIXEL; }
    public static int index(int blockX, int blockZ) { return pixelOf(blockZ) * TILE_PIXELS + pixelOf(blockX); }

    /** The rows {@code [from, to)} of the 33-row sample a slice (0 to 19) covers; the twenty slices together cover each row once. */
    public static int[] sampleRows(int slice) { return new int[] {slice * SAMPLE / 20, (slice + 1) * SAMPLE / 20}; }

    /** Shades a column by its slope towards the west: two blocks higher is bright, two lower dark. {@code Integer.MIN_VALUE} means no west pixel. */
    public static MapColor.Brightness shade(int height, int westHeight) {
        if (westHeight == Integer.MIN_VALUE) return MapColor.Brightness.NORMAL;
        int slope = height - westHeight;
        return slope >= 2 ? MapColor.Brightness.HIGH : slope <= -2 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
    }
    /** The packed map colour of a column, or 0 (unexplored) when it has no colour. */
    public static byte colour(MapColor colour, int height, int westHeight) {
        return colour == MapColor.NONE ? 0 : colour.getPackedId(shade(height, westHeight));
    }
}
