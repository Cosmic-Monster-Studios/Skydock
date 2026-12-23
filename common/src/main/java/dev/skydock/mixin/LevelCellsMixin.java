package dev.skydock.mixin;

import dev.skydock.ship.RemoteCells;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mod's screen finds the block aboard it belongs to. Asked first, not after: the level's own answer would load or generate the real
 * chunk at the shipyard's coordinates. With no such screen open this is two static reads.
 */
@Mixin(Level.class)
public abstract class LevelCellsMixin {
    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void skydock$entityAboard(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (RemoteCells.idle()) return;
        // A cell whose block entity is gone answers so: the level would answer with whatever really stands there.
        if (RemoteCells.state(this, pos) != null) cir.setReturnValue(RemoteCells.entity(this, pos));
    }
    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void skydock$stateAboard(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        if (RemoteCells.idle()) return;
        BlockState aboard = RemoteCells.state(this, pos);
        if (aboard != null) cir.setReturnValue(aboard);
    }
}
