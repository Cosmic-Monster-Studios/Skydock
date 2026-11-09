package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.ship.Ship;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Draws a part's moving or glowing pieces, aboard a launched hull and in the world; its static base stays in the block model. */
public interface ShipPartRenderer {
    /** Draw distances: lights and beams, moving parts, text and needles. */
    int RANGE_LIGHT = 256, RANGE_MOVING = 96, RANGE_TEXT = 32;

    /** {@code poses} starts at the cell's lower north-west corner: in the ship-local north frame aboard, at the block's corner in the world. */
    void render(PartContext context, PoseStack poses, MultiBufferSource buffers);
    default int range() { return RANGE_MOVING; }
    /** Whether the part draws nothing at {@code cell} aboard {@code ship} this frame, so it spends no draw slot; a cheap check. */
    default boolean idleAboard(Ship ship, BlockPos cell) { return false; }
    /** Blocks the drawing extends beyond its cell, which widens the hull's frustum box and the world render box. */
    default double reach(BlockState state) { return 0; }
}
