package dev.skydock.ship;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import java.util.BitSet;

/**
 * The cells of an area that hold a block, read from the world once. A box with none of them in it touches nothing, so of all a hull's
 * surfaces, some seventeen thousand on a giant, only the few beside a block are worth testing against its shape.
 */
public final class TerrainScan {
    /** An area without a block. */
    static final TerrainScan NONE = new TerrainScan(0, 0, 0, 0, 0, 0, new BitSet());
    /** An area nobody read, where a block may be anywhere. */
    static final TerrainScan UNREAD = new TerrainScan(0, 0, 0, 0, 0, 0, null);
    private final int x0, y0, z0, width, height, length;
    private final BitSet held;

    private TerrainScan(int x0, int y0, int z0, int width, int height, int length, BitSet held) {
        this.x0 = x0; this.y0 = y0; this.z0 = z0; this.width = width; this.height = height; this.length = length; this.held = held;
    }

    /**
     * Reads {@code area} straight from the chunk sections, passing over those of air alone. Water and lava count only with {@code fluids};
     * a chunk that is not loaded counts as full of blocks with {@code unloaded}, else as air.
     */
    public static TerrainScan of(Level world, AABB area, boolean fluids, boolean unloaded) {
        // One cell more on every side, for the blocks there that reach out of their own.
        int x0 = Mth.floor(area.minX) - 1, y0 = Mth.floor(area.minY) - 1, z0 = Mth.floor(area.minZ) - 1;
        int x1 = Mth.floor(area.maxX) + 1, y1 = Mth.floor(area.maxY) + 1, z1 = Mth.floor(area.maxZ) + 1;
        TerrainScan scan = new TerrainScan(x0, y0, z0, x1 - x0 + 1, y1 - y0 + 1, z1 - z0 + 1, new BitSet());
        int lowest = Math.max(y0 >> 4, world.getMinSection()), highest = Math.min(y1 >> 4, world.getMaxSection() - 1);
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
            LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) { if (unloaded) scan.hold(cx * 16 - 1, y0, cz * 16 - 1, cx * 16 + 16, y1, cz * 16 + 16); continue; }
            for (int cy = lowest; cy <= highest; cy++) {
                var section = chunk.getSection(chunk.getSectionIndexFromSectionY(cy));
                if (section.hasOnlyAir()) continue;
                for (int y = Math.max(y0, cy * 16); y <= Math.min(y1, cy * 16 + 15); y++)
                    for (int z = Math.max(z0, cz * 16); z <= Math.min(z1, cz * 16 + 15); z++)
                        for (int x = Math.max(x0, cx * 16); x <= Math.min(x1, cx * 16 + 15); x++) {
                            BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                            if (state.isAir() || !fluids && state.getBlock() instanceof LiquidBlock) continue;
                            // The game looks for these beside a box too: a fence stands half a block out of its cell.
                            if (state.hasLargeCollisionShape() || state.is(Blocks.MOVING_PISTON)) scan.hold(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
                            else scan.held.set(((y - y0) * scan.length + z - z0) * scan.width + x - x0);
                        }
            }
        }
        return scan;
    }
    private void hold(int xa, int ya, int za, int xb, int yb, int zb) {
        int from = Math.max(xa - x0, 0), to = Math.min(xb - x0, width - 1);
        for (int y = Math.max(ya - y0, 0); y <= Math.min(yb - y0, height - 1); y++)
            for (int z = Math.max(za - z0, 0); z <= Math.min(zb - z0, length - 1); z++) held.set((y * length + z) * width + from, (y * length + z) * width + to + 1);
    }

    public boolean isEmpty() { return held != null && held.isEmpty(); }
    /** Whether a block lies in the box or may reach into it from beside it. What leaves the area may meet anything. */
    public boolean meets(AABB box) {
        if (held == null) return true;
        if (held.isEmpty()) return false;
        int xa = Mth.floor(box.minX) - x0, ya = Mth.floor(box.minY) - y0, za = Mth.floor(box.minZ) - z0;
        int xb = Mth.floor(box.maxX) - x0, yb = Mth.floor(box.maxY) - y0, zb = Mth.floor(box.maxZ) - z0;
        if (xa < 1 || ya < 1 || za < 1 || xb > width - 2 || yb > height - 2 || zb > length - 2) return true;
        for (int y = ya; y <= yb; y++) for (int z = za; z <= zb; z++) {
            int row = (y * length + z) * width;
            for (int x = xa; x <= xb; x++) if (held.get(row + x)) return true;
        }
        return false;
    }
}
