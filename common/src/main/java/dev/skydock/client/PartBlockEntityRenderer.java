package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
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
        renderer.render(PartContext.idle(be.getBlockPos(), be.getBlockState(), mc.level.getGameTime(), timePartial,
                ShipPartRenderers.night(mc.level, timePartial), light, distance), poses, buffers);
    }
    /** One instance serves every block of a type, so this is the widest range and {@link #shouldRender} applies each block's own. */
    @Override public int getViewDistance() { return ShipPartRenderer.RANGE_LIGHT; }
    @Override public boolean shouldRender(T be, Vec3 camera) {
        ShipPartRenderer renderer = ShipPartRenderers.get(be.getBlockState());
        return renderer != null && Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, renderer.range());
    }
    /**
     * NeoForge culls a block entity renderer by {@code IBlockEntityRendererExtension.getRenderBoundingBox(T)}, a one-block box by default.
     * {@code common} cannot see that interface, so this declares its erased signature and overrides it at runtime, widened by the part's reach.
     */
    public AABB getRenderBoundingBox(BlockEntity be) {
        ShipPartRenderer renderer = ShipPartRenderers.get(be.getBlockState());
        return new AABB(be.getBlockPos()).inflate(renderer == null ? 0 : renderer.reach(be.getBlockState()));
    }
}
