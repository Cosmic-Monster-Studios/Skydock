package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.architectury.registry.client.rendering.BlockEntityRendererRegistry;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.part.AetherCannonRenderer;
import dev.skydock.client.part.BoardingRampRenderer;
import dev.skydock.client.part.BrassConduitRenderer;
import dev.skydock.client.part.EngineRenderer;
import dev.skydock.client.part.EngineTelegraphRenderer;
import dev.skydock.client.part.FuelBunkerRenderer;
import dev.skydock.client.part.OilTankRenderer;
import dev.skydock.client.part.HarbourBeaconRenderer;
import dev.skydock.client.part.InstrumentPanelRenderer;
import dev.skydock.client.part.NameplateRenderer;
import dev.skydock.client.part.NozzleRenderer;
import dev.skydock.client.part.RudderFinRenderer;
import dev.skydock.client.part.RunningLightRenderer;
import dev.skydock.client.part.SearchlightRenderer;
import dev.skydock.client.part.ShipsBellRenderer;
import dev.skydock.client.part.SpeedPennantRenderer;
import dev.skydock.client.part.StabiliserRenderer;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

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
    /**
     * The sky light at a part, 0..15. In the world it is the packed light's; aboard the packed light is the hull mesh's, whose sky is
     * always 15, so it is the client level's sky light at the cell's world position (0 with no level).
     */
    public static int skyLight(PartContext context) {
        ClientLevel level = Minecraft.getInstance().level;
        return skyLight(context, p -> level == null ? 0 : level.getBrightness(LightLayer.SKY, p));
    }
    /** {@link #skyLight(PartContext)} with {@code worldSky} giving the world's sky light at a block position. */
    static int skyLight(PartContext context, ToIntFunction<BlockPos> worldSky) {
        if (context.ship() == null) return LightTexture.sky(context.light());
        return skyLight(context.ship(), context.cell(), worldSky);
    }
    /** The client level's sky light at {@code cell} aboard {@code ship}, 0..15 (0 with no level). */
    public static int skyLight(Ship ship, BlockPos cell) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0 : skyLight(ship, cell, p -> level.getBrightness(LightLayer.SKY, p));
    }
    private static int skyLight(Ship ship, BlockPos cell, ToIntFunction<BlockPos> worldSky) {
        return worldSky.applyAsInt(BlockPos.containing(ship.blockToWorld(Vec3.atCenterOf(cell))));
    }
    public static void init() {
        SkydockBlocks.ENGINE_TELEGRAPH.listen(block -> register(block, new EngineTelegraphRenderer()));
        SkydockBlocks.INSTRUMENT_PANEL.listen(block -> register(block, new InstrumentPanelRenderer()));
        SkydockBlocks.RUDDER_FIN.listen(block -> register(block, new RudderFinRenderer()));
        SkydockBlocks.STABILISER.listen(block -> register(block, new StabiliserRenderer()));
        SkydockBlocks.FUEL_BUNKER.listen(block -> register(block, new FuelBunkerRenderer()));
        SkydockBlocks.OIL_TANK.listen(block -> register(block, new OilTankRenderer()));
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
        SkydockBlocks.RUNNING_LIGHT.listen(block -> register(block, new RunningLightRenderer()));
        SkydockBlocks.NAMEPLATE.listen(block -> register(block, new NameplateRenderer()));
        SkydockBlocks.SHIPS_BELL.listen(block -> register(block, new ShipsBellRenderer()));
        SkydockBlocks.AETHER_CANNON.listen(block -> register(block, new AetherCannonRenderer()));
        SkydockBlocks.HARBOUR_BEACON.listen(block -> register(block, new HarbourBeaconRenderer()));
        SkydockBlocks.PART_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.FUEL_BUNKER_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.OIL_TANK_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.ENGINE_CONTROLLER_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.NAMEPLATE_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
        SkydockBlocks.CANNON_ENTITY.listen(type -> BlockEntityRendererRegistry.register(type, PartBlockEntityRenderer::new));
    }
}
