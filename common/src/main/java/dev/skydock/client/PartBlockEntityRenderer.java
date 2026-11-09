package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draws a part's moving pieces where it stands in the world, through the same renderer that draws it aboard. */
public final class PartBlockEntityRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    public PartBlockEntityRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public void render(T be, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        ShipPartRenderer renderer = ShipPartRenderers.get(be.getBlockState());
        Minecraft mc = Minecraft.getInstance();
        if (renderer == null || mc.level == null) return;
        float timePartial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double distance = Vec3.atCenterOf(be.getBlockPos()).distanceTo(mc.gameRenderer.getMainCamera().getPosition());
        float night = ShipPartRenderers.night(mc.level, timePartial);
        BlockState state = be.getBlockState();
        EngineDesign design = EngineControllerBlock.design(state);
        // A formed engine idles in the world: it never burns there, and its LIT says whether it holds fuel.
        PartContext context = be instanceof EngineControllerBlockEntity && design != null
                ? PartContext.world(be.getBlockPos(), state, mc.level.getGameTime(), timePartial, night, light, distance, 0, state.getValue(EngineControllerBlock.LIT), design.kind())
                : PartContext.idle(be.getBlockPos(), state, mc.level.getGameTime(), timePartial, night, light, distance);
        renderer.render(context, poses, buffers);
    }
    /** One instance serves every block of a type, so this is the widest range and {@link #shouldRender} applies each block's own. */
    @Override public int getViewDistance() { return ShipPartRenderer.RANGE_LIGHT; }
    @Override public boolean shouldRender(T be, Vec3 camera) {
        ShipPartRenderer renderer = ShipPartRenderers.get(be.getBlockState());
        return renderer != null && Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, renderer.range());
    }
    /**
     * A part that draws more than the hull pass's 2-block margin beyond its block (a searchlight's beam, a formed engine's rig, a
     * deployed ramp) goes on the global block-entity list, so it keeps drawing while its own chunk section is hidden.
     */
    @Override public boolean shouldRenderOffScreen(T be) { return offScreen(ShipPartRenderers.get(be.getBlockState()), be.getBlockState()); }
    static boolean offScreen(ShipPartRenderer renderer, BlockState state) { return renderer != null && renderer.reach(state) > 2; }
    /**
     * NeoForge culls a block entity renderer by {@code IBlockEntityRendererExtension.getRenderBoundingBox(T)}, a one-block box by default.
     * {@code common} cannot see that interface, so this declares its erased signature and overrides it at runtime, widened by the part's reach.
     */
    public AABB getRenderBoundingBox(BlockEntity be) {
        ShipPartRenderer renderer = ShipPartRenderers.get(be.getBlockState());
        return new AABB(be.getBlockPos()).inflate(renderer == null ? 0 : renderer.reach(be.getBlockState()));
    }
}
