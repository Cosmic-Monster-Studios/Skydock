package dev.skydock.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.client.ShipTilt;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    /** An entity riding a leaning ship turns with its deck; only world renders qualify, never a GUI preview. */
    @Inject(method = "render", at = @At("HEAD"))
    private void skydock$beginRider(Entity entity, double x, double y, double z, float rotationYaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        ShipTilt.beginRider(entity, x, y, z, partialTick, poses);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void skydock$endRider(Entity entity, double x, double y, double z, float rotationYaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        ShipTilt.endRider(poses);
    }
}
