package dev.skydock.engine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * The loaded engine controllers of each server level, so a part placed or broken nearby can ask them to check their shape without
 * scanning the world. Controllers add themselves when they join a level and leave when they are removed or unloaded.
 */
public final class ControllerIndex {
    private static final Map<Level, Set<BlockPos>> CONTROLLERS = new WeakHashMap<>();

    private ControllerIndex() {}

    static synchronized void add(Level level, BlockPos pos) {
        CONTROLLERS.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
    }

    static synchronized void remove(Level level, BlockPos pos) {
        Set<BlockPos> set = CONTROLLERS.get(level);
        if (set == null) return;
        set.remove(pos);
        if (set.isEmpty()) CONTROLLERS.remove(level);
    }

    /** Each indexed controller of {@code level} within {@code radius} blocks of {@code pos} on every axis; the callback may change the index. */
    static void near(Level level, BlockPos pos, int radius, Consumer<BlockPos> controller) {
        List<BlockPos> found;
        synchronized (ControllerIndex.class) {
            Set<BlockPos> set = CONTROLLERS.get(level);
            if (set == null) return;
            found = set.stream().filter(c -> Math.abs(c.getX() - pos.getX()) <= radius && Math.abs(c.getY() - pos.getY()) <= radius
                    && Math.abs(c.getZ() - pos.getZ()) <= radius).toList();
        }
        found.forEach(controller);
    }
}
