package dev.skydock.neoforge.mixin;

import dev.skydock.ship.RemoteCells;
import dev.skydock.ship.ShipManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handlers.ClientPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/**
 * The loader disconnects a player whose screen fails to open, and a machine aboard fails so: its screen looks for a block the player's
 * level does not have. Such a screen closes with a message instead. Optional, as {@link ServerPayloadContextMixin} is.
 */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class ClientPayloadHandlerMixin {
    @Redirect(method = "handle(Lnet/neoforged/neoforge/network/payload/AdvancedOpenScreenPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/network/handling/IPayloadContext;disconnect(Lnet/minecraft/network/chat/Component;)V"))
    private static void skydock$stayAboard(IPayloadContext context, Component reason) {
        if (!RemoteCells.aboard()) { context.disconnect(reason); return; }
        var player = Minecraft.getInstance().player;
        player.closeContainer();
        ShipManager.tell(player, "message.skydock.opens_docked_only");
    }
}
