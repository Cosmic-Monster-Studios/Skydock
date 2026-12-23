package dev.skydock.neoforge;

import dev.skydock.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;

public final class SkydockNeoForgeClient {
    public static void init(IEventBus modBus) {
        ShipRenderer.loader = (entity, data, registries) -> entity.handleUpdateTag(data, registries);
        ShipRenderer.mesher = (view, state, pos, poses, buffer, random) -> {
            var blocks = Minecraft.getInstance().getBlockRenderer(); var model = blocks.getBlockModel(state);
            ModelData data = model.getModelData(view, pos, state, view.getBlockEntity(pos).getModelData());
            blocks.getModelRenderer().tesselateBlock(view, model, state, pos, poses, buffer, true, random, state.getSeed(pos), OverlayTexture.NO_OVERLAY, data, null);
        };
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
