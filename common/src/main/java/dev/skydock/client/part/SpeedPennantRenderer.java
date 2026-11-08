package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skydock.Skydock;
import dev.skydock.client.ClientShipState;
import dev.skydock.client.EffectMath;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Draws the speed pennant's streamer as one two-sided cloth ribbon ending in a swallowtail: it streams back against the airflow and
 * stretches out with speed, and hangs and sways at rest. Its quads share their joint vertices ({@link PennantRibbon}), so the cloth
 * shows no seams at its joints.
 */
public final class SpeedPennantRenderer implements ShipPartRenderer {
    static final ResourceLocation CLOTH = Skydock.id("block/palette_v2/pennant_cloth");
    /**
     * The cloth texture as the old segment model read it: model y 10-6 px is texture v 6-10 px, and one segment spans 3.2 px of U,
     * from 0 on the front and mirrored from 16 on the back.
     */
    private static final float V_TOP = 6 / 16f, V_HEIGHT = 4 / 16f, U_SEGMENT = 3.2f / 16;
    private static final int WHITE = 0xFFFFFFFF, F = PennantRibbon.FLOATS;
    /** The back keeps each quad's first vertex and reverses the rest, so both faces split along the same diagonal and coincide. */
    private static final int[] FRONT = {0, 1, 2, 3}, BACK = {0, 3, 2, 1};
    /** The ribbon and scratch vectors, reused every frame; parts are only drawn on the render thread. */
    private final PennantRibbon ribbon = new PennantRibbon();
    private final Vector3f normal = new Vector3f(), position = new Vector3f();

    /** One ship's flutter phase, in cycles, advanced at most once per frame clock value. */
    static final class Flutter {
        double cycles; double time = Double.NaN;
        /**
         * The phase at frame time {@code time} (ticks): the first call only stores the time; a new time adds {@code hz} × the elapsed
         * seconds, clamped to 0..1 so a pause, a hitch or a clock that steps back never whirls the cloth; the same time adds nothing.
         */
        double advance(double time, double hz) {
            if (time != this.time) {
                if (!Double.isNaN(this.time)) cycles += hz * Math.clamp((time - this.time) / 20, 0, 1);
                this.time = time;
            }
            return cycles;
        }
    }
    private final Map<UUID, Flutter> flutters = ClientShipState.map();

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        double cycles = context.ship() == null ? EffectMath.flutterHz(0) * context.time() / 20
                : flutters.computeIfAbsent(context.ship().id, id -> new Flutter()).advance(context.time(), EffectMath.flutterHz(context.speed()));
        List<Vec3> joints = EffectMath.pennantPoints(context.state().getValue(HorizontalDirectionalBlock.FACING), context.airflow(), context.speed(), cycles);
        int quads = ribbon.build(joints);
        if (quads == 0) return;
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CLOTH);
        VertexConsumer consumer = buffers.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose pose = poses.last();
        int light = context.light();
        float[] q = ribbon.quads;
        for (int at = 0, end = quads * PennantRibbon.QUAD; at < end; at += PennantRibbon.QUAD) {
            // The face normal from the cross product of the diagonals, which also suits a slightly twisted quad.
            float ax = q[at + 2 * F] - q[at], ay = q[at + 2 * F + 1] - q[at + 1], az = q[at + 2 * F + 2] - q[at + 2];
            float bx = q[at + 3 * F] - q[at + F], by = q[at + 3 * F + 1] - q[at + F + 1], bz = q[at + 3 * F + 2] - q[at + F + 2];
            pose.transformNormal(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx, normal);
            float nx = normal.x(), ny = normal.y(), nz = normal.z();
            for (int corner : FRONT) vertex(consumer, pose, sprite, at + corner * F, false, light, nx, ny, nz);
            for (int corner : BACK) vertex(consumer, pose, sprite, at + corner * F, true, light, -nx, -ny, -nz);
        }
    }
    private void vertex(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, int at, boolean back, int light, float nx, float ny, float nz) {
        float[] q = ribbon.quads;
        float s = q[at + 3], h = q[at + 4];
        float u = back ? 1 - U_SEGMENT * s : U_SEGMENT * s, v = V_TOP + V_HEIGHT * (1 - h);
        Vector3f p = pose.pose().transformPosition(q[at], q[at + 1], q[at + 2], position);
        consumer.addVertex(p.x(), p.y(), p.z(), WHITE, sprite.getU(u), sprite.getV(v), OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
    }
    /** The streamer reaches up to a block beyond its cell. */
    @Override public double reach(BlockState state) { return 1; }
}
