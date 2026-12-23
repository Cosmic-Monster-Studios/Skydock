package dev.skydock.client;

import dev.skydock.Skydock;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Keeps a fault in another mod's block, in loading or drawing it aboard, from taking the rest of the ship with it. */
final class ModelGuard {
    private static final Set<Block> warned = ConcurrentHashMap.newKeySet();
    private ModelGuard() {}

    /** Draws {@code block} by {@code own}, or by {@code plain} when that throws; when both do, the block is left out. */
    static void draw(Block block, Runnable own, Runnable plain) {
        try { own.run(); }
        catch (RuntimeException | LinkageError fault) {
            warn(block, fault);
            try { plain.run(); } catch (RuntimeException | LinkageError again) { warn(block, again); }
        }
    }
    /** What {@code own} makes for {@code block}, or null when that throws. */
    @Nullable static <T> T make(Block block, Supplier<T> own) {
        try { return own.get(); } catch (RuntimeException | LinkageError fault) { warn(block, fault); return null; }
    }
    /** One warning per block, however often it is drawn. */
    private static void warn(Block block, Throwable fault) {
        if (warned.add(block)) Skydock.LOGGER.warn("{} cannot be shown aboard as its mod shows it", block, fault);
    }
}
