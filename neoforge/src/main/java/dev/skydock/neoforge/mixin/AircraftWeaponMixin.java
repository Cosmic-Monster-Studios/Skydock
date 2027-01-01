package dev.skydock.neoforge.mixin;

import dev.skydock.gun.AircraftFire;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Notes every round an Immersive Aircraft weapon fires, just before it enters the world: a bomb never learns who dropped it and a bolt is
 * a plain arrow, so nothing later can tell. The class is that mod's, so this is optional: without it nothing happens.
 */
@Pseudo
@Mixin(targets = "immersive_aircraft.entity.weapon.BulletWeapon", remap = false)
public abstract class AircraftWeaponMixin {
    @ModifyArg(method = "fire", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private Entity skydock$fired(Entity round) {
        AircraftFire.fired(this, round);
        return round;
    }
}
