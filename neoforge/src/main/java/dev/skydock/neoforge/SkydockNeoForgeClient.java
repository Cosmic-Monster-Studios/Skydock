package dev.skydock.neoforge;

import dev.skydock.client.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class SkydockNeoForgeClient {
    public static void init(IEventBus modBus) {
        SkydockClient.init();
        modBus.addListener((RegisterParticleProvidersEvent event) ->
                SkydockParticleProviders.register((type, provider) -> event.registerSpriteSet(type.get(), provider::apply)));
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)
                ShipRenderer.render(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera(), event.getFrustum(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
            else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES)
                ShipRenderer.renderTranslucent(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera(), event.getFrustum(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
        });
    }
}
