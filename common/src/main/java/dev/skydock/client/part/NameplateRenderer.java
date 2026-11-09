package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.part.NameplateBlockEntity;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import org.joml.Matrix4f;
import java.util.List;

/**
 * Writes a nameplate's name in dark lettering on the plate's brass field: the ship's own name aboard, the plate's in the world. The
 * text is centred and scaled so its widest line spans 12 of the plate's 14 pixels, never larger than a 16-character line would be.
 */
public final class NameplateRenderer implements ShipPartRenderer {
    /** The field's centre and a hair in front of it, in blocks, on the north-facing plate of {@code assets-source/blockbench/parts-deck.mjs}. */
    private static final float CENTRE_X = 8 / 16f, CENTRE_Y = 8 / 16f, FACE_Z = 15.2f / 16;
    /** The widest line spans 12 of the plate's 14 pixels. */
    private static final float SPAN = 12 / 16f;
    /** A line of up to 16 average characters (6 font pixels each) stays on one line; it sets the largest scale. */
    static final int ONE_LINE = 16 * 6;
    private static final float MAX_SCALE = SPAN / ONE_LINE;
    private static final int LETTERING = 0xFF132C31;

    /** The last name laid out, so a plate shows the same name frame after frame without measuring it again. */
    private String laidOut;
    private List<String> lines = List.of();
    private float scale;
    private int[] widths = new int[0];

    @Override public int range() { return RANGE_TEXT; }
    /** An unnamed hull's plates draw nothing, so they spend no draw slot. */
    @Override public boolean idleAboard(Ship ship, BlockPos cell) { return ship.name.isEmpty(); }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        String name = name(context);
        if (name.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        layOut(name, font);
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        // The plate faces -Z: text runs along +x and down +y, so the reader's right is -X and up is +Y.
        poses.translate(CENTRE_X, CENTRE_Y, FACE_Z);
        poses.scale(-scale, -scale, scale);
        Matrix4f pose = poses.last().pose();
        int count = lines.size();
        for (int i = 0; i < count; i++) {
            float y = i * font.lineHeight - count * font.lineHeight / 2f + 1;
            font.drawInBatch(lines.get(i), -widths[i] / 2f, y, LETTERING, false, pose, buffers, Font.DisplayMode.POLYGON_OFFSET, 0, context.light());
        }
        poses.popPose();
    }

    /** The ship's name aboard; in the world, the name on the plate's block entity, or none. */
    private static String name(PartContext context) {
        if (context.ship() != null) return context.ship().name;
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(context.cell()) instanceof NameplateBlockEntity plate ? plate.shipName() : "";
    }
    private void layOut(String name, Font font) {
        if (name.equals(laidOut)) return;
        lines = NameplateText.lines(name, font::width, ONE_LINE);
        widths = new int[lines.size()];
        int widest = 1;
        for (int i = 0; i < widths.length; i++) widest = Math.max(widest, widths[i] = font.width(lines.get(i)));
        scale = Math.min(MAX_SCALE, SPAN / widest);
        laidOut = name;
    }
}
