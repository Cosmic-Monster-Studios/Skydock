package dev.skydock.chart;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChartTilesTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void blocksMapToTilesOf1024AndPixelsOf8() {
        assertEquals(0, ChartTiles.tileOf(1023)); assertEquals(1, ChartTiles.tileOf(1024)); assertEquals(-1, ChartTiles.tileOf(-1)); assertEquals(-2, ChartTiles.tileOf(-1025));
        assertEquals(127, ChartTiles.pixelOf(1023)); assertEquals(0, ChartTiles.pixelOf(1024)); assertEquals(127, ChartTiles.pixelOf(-1)); assertEquals(126, ChartTiles.pixelOf(-9));
        long key = ChartTiles.key(-3, 7); assertEquals(-3, ChartTiles.tileX(key)); assertEquals(7, ChartTiles.tileZ(key)); assertNotEquals(ChartTiles.key(7, -3), key);
        assertEquals(ChartTiles.TILE_PIXELS * ChartTiles.TILE_PIXELS, ChartTiles.TILE_BYTES); assertEquals(1024, ChartTiles.TILE_PIXELS * ChartTiles.BLOCKS_PER_PIXEL);
    }
    @Test void twentySlicesSweepAll33RowsOnce() {
        int[] seen = new int[ChartTiles.SAMPLE];
        for (int slice = 0; slice < 20; slice++) { int[] rows = ChartTiles.sampleRows(slice); assertTrue(rows[1] - rows[0] <= 2); for (int r = rows[0]; r < rows[1]; r++) seen[r]++; }
        assertArrayEquals(java.util.stream.IntStream.generate(() -> 1).limit(33).toArray(), seen);
    }
    @Test void slopesShadeAndColourlessColumnsStayUnexplored() {
        assertEquals(MapColor.Brightness.HIGH, ChartTiles.shade(72, 70)); assertEquals(MapColor.Brightness.LOW, ChartTiles.shade(68, 70));
        assertEquals(MapColor.Brightness.NORMAL, ChartTiles.shade(71, 70)); assertEquals(MapColor.Brightness.NORMAL, ChartTiles.shade(90, Integer.MIN_VALUE));
        assertEquals(MapColor.GRASS.getPackedId(MapColor.Brightness.HIGH), ChartTiles.colour(MapColor.GRASS, 72, 70));
        assertEquals(0, ChartTiles.colour(MapColor.NONE, 72, 70));
    }
    @Test void aChartKeepsTheSixteenMostRecentlyChartedTiles() {
        ChartData chart = new ChartData();
        for (int t = 0; t < ChartTiles.MAX_TILES; t++) assertTrue(chart.set(t * 1024, 0, (byte) 4));
        chart.set(5, 0, (byte) 8);                // tile (0, 0) is charted again
        chart.set(16 * 1024, 0, (byte) 4);        // a seventeenth tile
        assertEquals(16, chart.keys().size());
        assertNotNull(chart.tile(ChartTiles.key(0, 0))); assertNull(chart.tile(ChartTiles.key(1, 0)));
        assertEquals(8, chart.tile(ChartTiles.key(0, 0))[ChartTiles.index(5, 0)]);
    }
    @Test void rechartingTheSameColourChangesNothing() {
        ChartData chart = new ChartData(); long key = ChartTiles.key(-1, 0);
        assertTrue(chart.set(-5, 9, (byte) 34)); chart.setDirty(false); int revision = chart.revision(key);
        assertFalse(chart.set(-5, 9, (byte) 34)); assertFalse(chart.isDirty()); assertEquals(revision, chart.revision(key));
        assertTrue(chart.set(-5, 9, (byte) 35)); assertTrue(chart.isDirty()); assertEquals(revision + 1, chart.revision(key));
        assertFalse(chart.set(5000, 5000, (byte) 0)); assertNull(chart.tile(ChartTiles.key(4, 4))); assertEquals(1, chart.keys().size());   // unexplored never makes a tile
    }
    @Test void aChartFileRoundTripsAndSkipsBadTiles() {
        ChartData chart = new ChartData(); chart.set(0, 0, (byte) 5); chart.set(-2000, 3000, (byte) 9);
        CompoundTag saved = chart.save(new CompoundTag(), RegistryAccess.EMPTY);
        ChartData back = ChartData.load(saved, RegistryAccess.EMPTY);
        assertEquals(chart.keys(), back.keys()); for (long k : chart.keys()) assertArrayEquals(chart.tile(k), back.tile(k));
        assertEquals(saved, back.save(new CompoundTag(), RegistryAccess.EMPTY));
        CompoundTag bad = new CompoundTag(); ListTag tiles = new ListTag(); CompoundTag small = new CompoundTag();
        small.putInt("X", 4); small.putInt("Z", 4); small.putByteArray("Colors", new byte[100]); tiles.add(small);
        tiles.add(saved.getList("Tiles", Tag.TAG_COMPOUND).get(0)); bad.put("Tiles", tiles); bad.putLongArray("Order", new long[] {ChartTiles.key(9, 9)});
        assertEquals(1, ChartData.load(bad, RegistryAccess.EMPTY).keys().size());
    }
    @Test void chartsAreKeptOnlyForTheOverworld() {
        assertTrue(ChartSampler.samples(Level.OVERWORLD)); assertFalse(ChartSampler.samples(Level.NETHER)); assertFalse(ChartSampler.samples(Level.END));
    }
    @Test void theSquareCentresOnThePivotsPixel() {
        assertEquals(-16, ChartSampler.squareOrigin(4)); assertEquals(-17, ChartSampler.squareOrigin(-.5)); assertEquals(0, ChartSampler.squareOrigin(128));
    }
    @Test void aPixelWithNoWestNeighbourNeverFlattensChartedLand() {
        assertTrue(ChartSampler.writes((byte) 5, true, (byte) 9));    // shaded from its west neighbour: always
        assertTrue(ChartSampler.writes((byte) 5, false, (byte) 0));   // a row's first pixel on unexplored land
        assertFalse(ChartSampler.writes((byte) 5, false, (byte) 9));  // the square's west edge over charted land keeps its shading
        assertFalse(ChartSampler.writes((byte) 0, true, (byte) 0));   // a colourless column never writes
    }
}
