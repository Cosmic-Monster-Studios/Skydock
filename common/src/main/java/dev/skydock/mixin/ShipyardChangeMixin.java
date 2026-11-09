package dev.skydock.mixin;

import dev.skydock.ship.HullWatch;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ShipyardChangeMixin {
    /** Every block-state change in the shipyard goes to the hull watch; in any other level this is one key comparison. */
    @Inject(method = "onBlockStateChange", at = @At("HEAD"))
    private void skydock$watchShipyard(BlockPos pos, BlockState before, BlockState after, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (level.dimension() == ShipManager.SHIPYARD && level.getServer().isSameThread()) HullWatch.SERVER.changed(pos);
    }
}
