package dev.skydock.neoforge.mixin;

import dev.skydock.ship.ShipInteractions;
import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.minecraft.server.network.ServerPlayerConnection;
import net.neoforged.neoforge.network.handling.ServerPayloadContext;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

/**
 * A mod's packet about a screen its player opened aboard runs with that screen's block findable, which is how its tabs, back button
 * and sort buttons work there. The class is the loader's own, so this is optional: were it to change, those buttons would do nothing aboard.
 */
@Mixin(value = ServerPayloadContext.class, remap = false)
public abstract class ServerPayloadContextMixin {
    @Shadow @Final private ServerCommonPacketListener listener;
    @ModifyVariable(method = "enqueueWork(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;", at = @At("HEAD"), argsOnly = true)
    private Runnable skydock$aboard(Runnable task) {
        return listener instanceof ServerPlayerConnection connection ? () -> ShipInteractions.duringPacket(connection.getPlayer(), task) : task;
    }
}
