package dev.skydock.mixin;

import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipyardSaveScan;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChunkMap.class)
public abstract class ShipyardChunkMapMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;
    @Unique private final ShipyardSaveScan<ChunkHolder> skydock$saveScan = new ShipyardSaveScan<>();

    /** Only the opportunistic save sweep. Actual unloads, explicit saves and other worlds stay vanilla.
     * If another mod replaces the loop, leave its iterator alone. */
    @ModifyVariable(method = "processUnloads", at = @At("STORE"), ordinal = 0, require = 0)
    private ObjectIterator<ChunkHolder> skydock$yardSaveCandidates(ObjectIterator<ChunkHolder> holders) {
        if (!level.dimension().equals(ShipManager.SHIPYARD)) return holders;
        return skydock$saveScan.nextBatch(visibleChunkMap, holders);
    }
}
