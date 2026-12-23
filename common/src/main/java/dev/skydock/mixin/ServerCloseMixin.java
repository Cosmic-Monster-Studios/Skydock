package dev.skydock.mixin;

import dev.skydock.ship.ShipInteractions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** A mod's screen from aboard closes with its block still findable, as it opened. */
@Mixin(ServerPlayer.class)
public abstract class ServerCloseMixin {
    @Redirect(method = "doCloseContainer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;removed(Lnet/minecraft/world/entity/player/Player;)V"))
    private void skydock$closing(AbstractContainerMenu menu, Player player) { ShipInteractions.closing((ServerPlayer) player, menu); }
}
