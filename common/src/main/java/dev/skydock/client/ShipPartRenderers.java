package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.architectury.registry.client.rendering.BlockEntityRendererRegistry;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.part.BoardingRampRenderer;
import dev.skydock.client.part.BrassConduitRenderer;
import dev.skydock.client.part.EngineRenderer;
import dev.skydock.client.part.EngineTelegraphRenderer;
import dev.skydock.client.part.FuelBunkerRenderer;
import dev.skydock.client.part.InstrumentPanelRenderer;
import dev.skydock.client.part.NozzleRenderer;
import dev.skydock.client.part.RudderFinRenderer;
import dev.skydock.client.part.SearchlightRenderer;
import dev.skydock.client.part.SpeedPennantRenderer;
import dev.skydock.client.part.StabiliserRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import java.util.IdentityHashMap;
import java.util.Map;

/** The part renderer of each animated block, filled from registry callbacks before any world loads; the hull mesher only reads it. */
public final class ShipPartRenderers {
    private static final Map<Block, ShipPartRenderer> RENDERERS = new IdentityHashMap<>();
    private ShipPartRenderers() {}

    public static void register(Block block, ShipPartRenderer renderer) { RENDERERS.put(block, renderer); }
    /** Null when the block has no part renderer. */
    public static ShipPartRenderer get(BlockState state) { return RENDERERS.get(state.getBlock()); }
    /** Turns a north-authored piece to its block's facing about the cell centre, as the blockstate {@code y} rotations do. */
    public static void faceNorthFrame(PoseStack poses, Direction facing) {
        poses.translate(.5, 0, .5); poses.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot())); poses.translate(-.5, 0, -.5);
    }
    /** 0 by day, 1 by night. */
    public static float night(ClientLevel level, float partial) { return Math.clamp((1 - level.getSkyDarken(partial)) / .8f, 0, 1); }
    public static void init() {
        SkydockBlocks.ENGINE_TELEGRAPH.listen(block -> register(block, new EngineTelegraphRenderer()));
        SkydockBlocks.INSTRUMENT_PANEL.listen(block -> register(block, new InstrumentPanelRenderer()));
        SkydockBlocks.RUDDER_FIN.listen(block -> register(block, new RudderFinRenderer()));
        SkydockBlocks.STABILISER.listen(block -> register(block, new StabiliserRenderer()));
        SkydockBlocks.FUEL_BUNKER.listen(block -> register(block, new FuelBunkerRenderer()));
        SkydockBlocks.SPEED_PENNANT.listen(block -> register(block, new SpeedPennantRenderer()));
        SkydockBlocks.BRASS_CONDUIT.listen(block -> register(block, new BrassConduitRenderer()));
        SkydockBlocks.BOARDING_RAMP.listen(block -> register(block, new BoardingRampRenderer()));
        EngineRenderer engines = new EngineRenderer();
        SkydockBlocks.STEAM_ENGINE_CONTROLS.listen(block -> register(block, engines));
        SkydockBlocks.TURBINE_ENGINE_CONTROLS.listen(block -> register(block, engines));
        SkydockBlocks.AETHER_ENGINE_BREECH.listen(block -> register(block, engines));
        NozzleRenderer jets = NozzleRenderer.jets();
        SkydockBlocks.STEAM_JET.listen(block -> register(block, jets));
        SkydockBlocks.EXHAUST_JET.listen(block -> register(block, jets));
        SkydockBlocks.AETHER_JET.listen(block -> register(block, jets));
        SkydockBlocks.AETHER_CONDUIT.listen(block -> register(block, NozzleRenderer.conduit()));
        SkydockBlocks.SEARCHLIGHT.listen(block -> register(block, new SearchlightRenderer()));
        SkydockBlocks.PART_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.FUEL_BUNKER_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.ENGINE_CONTROLLER_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
    }
}
