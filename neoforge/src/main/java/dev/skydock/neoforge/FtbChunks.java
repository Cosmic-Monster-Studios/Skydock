package dev.skydock.neoforge;

import dev.skydock.Skydock;
import dev.skydock.storage.Stores;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;

/**
 * Asks FTB Chunks whether a player may open a block. Its claims stop clicks, and a dock takes from storage without one, so the dock has to
 * ask. The mod is optional and Skydock is not built against it, so its public API is called by name.
 */
final class FtbChunks {
    static final String ID = "ftbchunks";
    private static final String API = "dev.ftb.mods.ftbchunks.api.";
    /** Found when a dock first asks, long after both mods have loaded. */
    static final Stores.Guard GUARD = find();

    private FtbChunks() {}

    private static Stores.Guard find() {
        try {
            Class<?> protection = Class.forName(API + "Protection");
            Object use = protection.getField("INTERACT_BLOCK").get(null);
            Method api = Class.forName(API + "FTBChunksAPI").getMethod("api");
            Method manager = Class.forName(API + "FTBChunksAPI$API").getMethod("getManager");
            Method prevents = Class.forName(API + "ClaimedChunkManager")
                    .getMethod("shouldPreventInteraction", Entity.class, InteractionHand.class, BlockPos.class, protection, Entity.class);
            return (player, pos) -> {
                try {
                    return !(boolean) prevents.invoke(manager.invoke(api.invoke(null)), player, InteractionHand.MAIN_HAND, pos, use, null);
                } catch (ReflectiveOperationException ex) { return unanswered(ex); }
            };
        } catch (ReflectiveOperationException | LinkageError ex) {
            unanswered(ex);
            return (player, pos) -> true;
        }
    }

    private static boolean warned;
    private static boolean unanswered(Throwable why) {
        if (!warned) Skydock.LOGGER.warn("FTB Chunks cannot be asked about claims, so docks take from storage in them", why);
        warned = true;
        return true;
    }
}
