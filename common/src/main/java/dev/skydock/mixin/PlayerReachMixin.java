package dev.skydock.mixin;

import dev.skydock.ship.RemoteCells;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mod asking whether its player still reaches a block aboard is told by where the ship is, not by the shipyard's coordinates. */
@Mixin(Player.class)
public abstract class PlayerReachMixin {
    @Inject(method = "canInteractWithBlock", at = @At("HEAD"), cancellable = true)
    private void skydock$reachAboard(BlockPos pos, double extra, CallbackInfoReturnable<Boolean> cir) {
        if (RemoteCells.idle()) return;
        Boolean reach = RemoteCells.reach(this, pos);
        if (reach != null) cir.setReturnValue(reach);
    }
}
