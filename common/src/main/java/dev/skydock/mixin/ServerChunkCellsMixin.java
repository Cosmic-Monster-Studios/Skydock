package dev.skydock.mixin;

import dev.skydock.ship.RemoteCells;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mod that asks the server whether the chunk of its block aboard is loaded hears yes, or it would ignore its own screen's buttons. Nothing is loaded for it. */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCellsMixin {
    @Shadow @Final ServerLevel level;
    @Inject(method = "hasChunk", at = @At("HEAD"), cancellable = true)
    private void skydock$loadedAboard(int x, int z, CallbackInfoReturnable<Boolean> cir) {
        if (!RemoteCells.idle() && RemoteCells.covers(level, x, z)) cir.setReturnValue(true);
    }
}
