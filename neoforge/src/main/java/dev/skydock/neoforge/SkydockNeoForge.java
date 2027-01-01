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
        // Nothing spawns inside a ship while a dock builds it. Architectury's spawn event hands NeoForge the answer the wrong way round, so this asks NeoForge's own.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) -> {
            if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                    && dev.skydock.assembly.AssemblyManager.suppressesSpawns(level, event.getX(), event.getY(), event.getZ(), event.getSpawnType())) event.setSpawnCancelled(true);
        });
        // An aircraft's bullet or bolt strikes a hull in its way before its own tick flies it through.
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) -> {
            if (dev.skydock.gun.AircraftFire.strikes(event.getEntity())) event.setCanceled(true);
        });
        // Another mod's storage shows its items through NeoForge's item handlers, side by side with what it shows a hopper.
        dev.skydock.storage.Stores.handlers = (level, pos, side) -> {
            var handler = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, side);
            return handler == null ? null : new HandlerStore(handler);
        };
        if (net.neoforged.fml.ModList.get().isLoaded(FtbChunks.ID)) dev.skydock.storage.Stores.guard = (player, pos) -> FtbChunks.GUARD.mayOpen(player, pos);
        // Drain NeoForge's queued SavedData writes first so none can land after the journal, then use its durable atomic write.
        dev.skydock.ship.ShipTransfer.journalWriter = (tag, file) -> {
            net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
            net.neoforged.neoforge.common.IOUtilities.atomicWrite(file, out -> dev.skydock.ship.ShipTransfer.compress(tag, out));
        };
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) SkydockNeoForgeClient.init(modBus);
    }
}
