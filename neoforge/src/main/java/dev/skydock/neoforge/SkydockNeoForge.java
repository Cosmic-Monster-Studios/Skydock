package dev.skydock.neoforge;

import dev.skydock.Skydock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(Skydock.ID)
public final class SkydockNeoForge {
    public SkydockNeoForge(IEventBus modBus) {
        Skydock.init();
        SkydockFluids.init(modBus);
        // Players carry the pilot attributes so skill mods can grant them; common code registers them.
        modBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent event) ->
                dev.skydock.ship.PilotAttributes.all().forEach(attribute -> event.add(net.minecraft.world.entity.EntityType.PLAYER, attribute)));
        // Drain NeoForge's queued SavedData writes first so none can land after the journal, then use its durable atomic write.
        dev.skydock.ship.ShipTransfer.journalWriter = (tag, file) -> {
            net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
            net.neoforged.neoforge.common.IOUtilities.writeNbtCompressed(tag, file);
        };
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) SkydockNeoForgeClient.init(modBus);
    }
}
