package dev.skydock.mixin;

import dev.skydock.network.ShipNetwork;
import dev.skydock.ship.ShipInteractions;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Minecraft.class)
public abstract class ClientInteractionMixin {
    @Shadow private int rightClickDelay;
    private boolean skydock$shipHit() { var mc = (Minecraft) (Object) this; return mc.player != null && ShipInteractions.pick(mc.player) != null; }
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void skydock$use(CallbackInfo ci) {
        // Vanilla sets the repeat delay first thing, so a held use repeats every 4 ticks rather than every tick; a use on a ship keeps it.
        if (dev.skydock.client.SkydockClient.useViewedShip()) { rightClickDelay = 4; ci.cancel(); }
    }
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void skydock$attack(CallbackInfoReturnable<Boolean> cir) {
        // A gunner's attack fires the cannon they man and never swings at what they look at.
        if (dev.skydock.client.Gunnery.attack((Minecraft) (Object) this) || skydock$shipHit()) cir.setReturnValue(false);
    }
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void skydock$break(boolean down, CallbackInfo ci) {
        if (down && (dev.skydock.client.Gunnery.manning((Minecraft) (Object) this) || skydock$shipHit())) ci.cancel();
    }
}
