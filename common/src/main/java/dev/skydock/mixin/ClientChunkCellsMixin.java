package dev.skydock.mixin;

import dev.skydock.ship.RemoteCells;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mod's screen that asks the client whether its block's chunk is there gets the empty chunk the game keeps for places it has not
 * loaded, and then finds its block aboard ({@link LevelCellsMixin}). The last return is reached only when the chunk is not loaded.
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCellsMixin {
    @Shadow @Final ClientLevel level;
    @Shadow @Final private LevelChunk emptyChunk;
    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/LevelChunk;", at = @At("TAIL"), cancellable = true)
    private void skydock$loadedAboard(int x, int z, ChunkStatus status, boolean required, CallbackInfoReturnable<LevelChunk> cir) {
        if (!required && !RemoteCells.idle() && RemoteCells.covers(level, x, z)) cir.setReturnValue(emptyChunk);
    }
}
