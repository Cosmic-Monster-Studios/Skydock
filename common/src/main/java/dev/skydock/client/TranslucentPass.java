package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import java.util.ArrayList;
import java.util.List;

/**
 * Client drawers that run after translucent terrain and particles, so what they draw blends over water and glass. The loader
 * calls {@link ShipRenderer#renderTranslucent} at that point of the frame, which runs every registered drawer and ends the batch.
 */
public final class TranslucentPass {
    /**
     * Draws into {@code buffers}. {@code poses} is an identity stack moved by minus the camera position, so world coordinates go
     * in directly; the camera's rotation reaches buffered draws through RenderSystem's model-view matrix. A drawer that draws a
     * vertex buffer itself builds its view matrix from the camera.
     */
    @FunctionalInterface
    public interface Drawer { void draw(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick); }

    private static final List<Drawer> DRAWERS = new ArrayList<>();
    private TranslucentPass() {}

    /** Adds a drawer for the rest of the session; drawers run in the order they were registered. */
    public static void register(Drawer drawer) { DRAWERS.add(drawer); }

    static void drawAll(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick) {
        for (Drawer drawer : DRAWERS) {
            poses.pushPose();
            drawer.draw(poses, buffers, camera, partialTick);
            poses.popPose();
        }
    }
}
