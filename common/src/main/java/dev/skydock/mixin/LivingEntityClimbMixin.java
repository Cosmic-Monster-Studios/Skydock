package dev.skydock.mixin;

import dev.skydock.ship.ShipCollision;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A ladder, vine or other climbable block aboard a ship is climbable where the hull is, not only in its shipyard. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityClimbMixin {
    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void skydock$hullClimbable(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && ShipCollision.climbable((LivingEntity) (Object) this)) cir.setReturnValue(true);
    }
}
