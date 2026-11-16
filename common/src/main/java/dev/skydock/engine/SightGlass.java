package dev.skydock.engine;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * When a tank's sight glass is sent to clients: only when the level it shows (sixteenths, empty only when empty) differs from the
 * level last sent, and at most every {@value #GAP} ticks. A change held back goes once the gap has passed, with no further change.
 * In the world the level travels in the block entity's update; aboard a ship, as a part event to the players tracking it.
 */
public final class SightGlass {
    public static final int STEPS = 16;
    static final int GAP = 10;
    private int shown = -1;
    private long sentAt = Long.MIN_VALUE / 2;

    /** The level a tank holding {@code amount} of {@code capacity} shows: 0 empty, else 1..{@value #STEPS}. */
    static int level(int amount, int capacity) {
        if (amount <= 0 || capacity <= 0) return 0;
        return Math.clamp((long) Math.ceil(amount * (double) STEPS / capacity), 1, STEPS);
    }

    /**
     * {@link #due} for a tank aboard a ship, whose players were sent no chunk to learn its level from: the first call is due too.
     */
    boolean dueAboard(int level, long now) {
        if (shown < 0) { shown = level; sentAt = now; return true; }
        return due(level, now);
    }

    /** Sends {@code be}'s update to the players watching it when {@link #due} for {@code tank}'s level now. */
    void send(BlockEntity be, OilStore tank) {
        if (be.getLevel() == null || be.getLevel().isClientSide) return;
        if (due(level(tank.amount(), tank.capacity()), be.getLevel().getGameTime()))
            be.getLevel().sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Whether to send the glass now, showing {@code level} at game time {@code now}; a true answer counts as sent. The first call only learns the level. */
    boolean due(int level, long now) {
        if (shown < 0) { shown = level; return false; }
        if (level == shown || now - sentAt < GAP) return false;
        shown = level; sentAt = now;
        return true;
    }
}
