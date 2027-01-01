package dev.skydock.mixin;

import dev.skydock.gun.AircraftFire;
import dev.skydock.ship.ShipBlast;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private Level level;

    /** Once vanilla has hurt creatures and gathered its blocks, the blast reaches the ships nearby; their hulls live in the shipyard, out of its sight. */
    @Inject(method = "explode", at = @At("TAIL"))
    private void skydock$strikeShips(CallbackInfo ci) {
        if (!(level instanceof ServerLevel world) || !world.getServer().isSameThread()) return;
        Explosion self = (Explosion) (Object) this;
        Explosion.BlockInteraction interaction = self.getBlockInteraction();
        boolean breaks = interaction == Explosion.BlockInteraction.DESTROY || interaction == Explosion.BlockInteraction.DESTROY_WITH_DECAY;
        Entity cause = self.getIndirectSourceEntity();
        // An aircraft's bomb names nobody and may be set to spare terrain; it strikes ships as its pilot's, and only pushes once they are gone.
        AircraftFire.Round bomb = AircraftFire.of(self.getDirectSourceEntity());
        if (bomb != null) {
            cause = AircraftFire.pilot(world, bomb);
            breaks = cause != null;
        }
        ShipBlast.explode(world, self.center(), self.radius(), breaks, cause);
    }
}
