package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skydock.Skydock;
import dev.skydock.client.ClientPartEvents;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.engine.OilTankBlockEntity;
import dev.skydock.engine.SightGlass;
import dev.skydock.network.PartNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import org.joml.Vector3f;

/**
 * Fills the Oil Tank's sight glass to the tank's level: a column of oil up from the bottom of the glass and dark, empty glass above
 * it, drawn just in front of the model's own glass. In the world the level is the block entity's; aboard, the last one the ship's
 * tank reported ({@link PartNetwork#OIL_LEVEL}).
 */
public final class OilTankRenderer implements ShipPartRenderer {
    static final ResourceLocation GLASS = Skydock.id("block/engine/sight_amber");
    /** The glass on the tank's north face, in model pixels, matching {@code assets-source/blockbench/engine-parts.mjs}; drawn a hair proud of it. */
    static final float LEFT = 7, RIGHT = 9, BOTTOM = 5, TOP = 11, FRONT = .45f;
    /** The tile's rows, in pixels down from its top: dark empty glass, then lit oil. */
    private static final float EMPTY_FROM = .5f, EMPTY_TO = 4.5f, OIL_FROM = 8, OIL_TO = 14;
    private static final int WHITE = 0xFFFFFFFF;
    private final Vector3f position = new Vector3f(), normal = new Vector3f();

    /** The height the oil reaches in the glass at {@code level} sixteenths, in model pixels. */
    public static float columnTop(int level) {
        return BOTTOM + (TOP - BOTTOM) * Math.clamp(level, 0, SightGlass.STEPS) / SightGlass.STEPS;
    }

    /** The level the tank at the context's cell shows, 0 empty to 16 full. */
    private static int level(PartContext context) {
        if (context.ship() != null) return ClientPartEvents.data(context.ship().id, context.cell(), PartNetwork.OIL_LEVEL);
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(context.cell()) instanceof OilTankBlockEntity tank ? tank.glassLevel() : 0;
    }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        float split = columnTop(level(context));
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(GLASS);
        VertexConsumer consumer = buffers.getBuffer(Sheets.cutoutBlockSheet());
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        PoseStack.Pose pose = poses.last();
        pose.transformNormal(0, 0, -1, normal);
        if (split > BOTTOM) band(consumer, pose, sprite, BOTTOM, split, OIL_TO - (OIL_TO - OIL_FROM) * (split - BOTTOM) / (TOP - BOTTOM), OIL_TO, context.light());
        if (split < TOP) band(consumer, pose, sprite, split, TOP, EMPTY_FROM, EMPTY_TO, context.light());
        poses.popPose();
    }

    /** One north-facing strip of the glass from model height {@code y0} up to {@code y1}, showing the tile's rows {@code v1} (top) to {@code v0}. */
    private void band(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float y0, float y1, float v1, float v0, int light) {
        // Seen from in front (-Z looking +Z) +X is on the left, so this runs anticlockwise: bottom left, bottom right, top right, top left.
        vertex(consumer, pose, sprite, RIGHT, y0, v0, light); vertex(consumer, pose, sprite, LEFT, y0, v0, light);
        vertex(consumer, pose, sprite, LEFT, y1, v1, light); vertex(consumer, pose, sprite, RIGHT, y1, v1, light);
    }

    private void vertex(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float x, float y, float v, int light) {
        Vector3f p = pose.pose().transformPosition(x / 16, y / 16, FRONT / 16, position);
        consumer.addVertex(p.x(), p.y(), p.z(), WHITE, sprite.getU(x / 16), sprite.getV(v / 16), OverlayTexture.NO_OVERLAY, light, normal.x(), normal.y(), normal.z());
    }

    @Override public int range() { return RANGE_TEXT; }
}
