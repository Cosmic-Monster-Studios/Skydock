package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.client.GaugeCluster;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.ShipPartRenderers;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Locale;

/** Draws the instrument panel's three needles and its altitude counter over the static dials of its block model. */
public final class InstrumentPanelRenderer implements ShipPartRenderer {
    /** Dial centres and the counter, in blocks on the panel's face, matching {@code assets-source/blockbench/parts-helm.mjs}. */
    static final double SPEED_X = 5 / 16.0, FUEL_X = 11 / 16.0, TOP_Y = 10.6 / 16, HEADING_X = 5 / 16.0, HEADING_Y = 4.6 / 16;
    static final double COUNTER_X = 11 / 16.0, COUNTER_Y = 4.6 / 16, COUNTER_Z = 12.9 / 16;
    /** The ship speed, in blocks per second, that turns the speed dial to full scale. */
    static final double FULL_SPEED = 14;
    /** One font pixel in blocks, a digit cell being 6 by 8 pixels, and the counter's amber. */
    private static final float PIXEL = .275f / 16;
    private static final int AMBER = 0xFFE8A63A, CELL = 6, DIGIT_HEIGHT = 8;

    /** Degrees a needle turns from straight up, clockwise as the operator sees it: -135 at rest, 135 at full scale. */
    public static float sweep(double fraction) { return (float) (-135 + 270 * Math.clamp(fraction, 0, 1)); }
    public static double speedFraction(double blocksPerSecond) { return Math.clamp(blocksPerSecond / FULL_SPEED, 0, 1); }
    /** The altitude counter's three characters: a rounded height from -99 to 999, as {@code 072} or {@code -12}. */
    public static String counter(double y) {
        long whole = Math.clamp(Math.round(y), -99, 999);
        return whole < 0 ? String.format(Locale.ROOT, "-%02d", -whole) : String.format(Locale.ROOT, "%03d", whole);
    }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        Ship ship = context.ship();
        double altitude = 0, speed = 0, fuel = 0, heading = 0;
        if (ship != null) {
            ShipPose pose = ship.previousPose.interpolate(ship.pose, context.partialTick());
            altitude = pose.y(); heading = pose.yaw(); speed = speedFraction(context.speed()); fuel = GaugeCluster.fuelFraction(ship.endurance);
        }
        var blocks = Minecraft.getInstance().getBlockRenderer();
        BlockState needle = SkydockBlocks.INSTRUMENT_PANEL_NEEDLE.get().defaultBlockState();
        poses.pushPose();
        ShipPartRenderers.faceNorthFrame(poses, context.state().getValue(HorizontalDirectionalBlock.FACING));
        for (double[] dial : new double[][] {{SPEED_X, TOP_Y, sweep(speed)}, {FUEL_X, TOP_Y, sweep(fuel)}, {HEADING_X, HEADING_Y, (float) heading}}) {
            poses.pushPose();
            // The needle piece is authored at rest, pointing up from the middle of its block.
            poses.translate(dial[0], dial[1], 0); poses.mulPose(Axis.ZP.rotationDegrees((float) dial[2])); poses.translate(-.5, -.5, 0);
            blocks.renderSingleBlock(needle, poses, buffers, context.light(), OverlayTexture.NO_OVERLAY);
            poses.popPose();
        }
        drawCounter(poses, buffers, altitude, context.light());
        poses.popPose();
    }
    /** Writes the counter in amber, its last digit rolling up into the next as the altitude climbs through the unit. */
    private void drawCounter(PoseStack poses, MultiBufferSource buffers, double altitude, int light) {
        Font font = Minecraft.getInstance().font;
        boolean rolling = altitude >= 0 && altitude < 999;
        String text = counter(rolling ? Math.floor(altitude) : altitude);
        float fraction = rolling ? (float) (altitude - Math.floor(altitude)) : 0;
        int lit = LightTexture.pack(Math.max(12, LightTexture.block(light)), LightTexture.sky(light));
        poses.pushPose();
        // Text runs along +x and down +y; on the north-facing panel the operator's right is -X and up is +Y.
        poses.translate(COUNTER_X + text.length() * CELL * PIXEL / 2, COUNTER_Y + DIGIT_HEIGHT * PIXEL / 2, COUNTER_Z);
        poses.scale(-PIXEL, -PIXEL, PIXEL);
        for (int i = 0; i < text.length(); i++) {
            boolean last = i == text.length() - 1 && rolling;
            if (!last) { glyph(font, poses, buffers, text.charAt(i), i, 1, 0, lit); continue; }
            glyph(font, poses, buffers, text.charAt(i), i, 1 - fraction, 0, lit);
            glyph(font, poses, buffers, (char) ('0' + (text.charAt(i) - '0' + 1) % 10), i, fraction, DIGIT_HEIGHT, lit);
        }
        poses.popPose();
    }
    /** One character in its cell, squashed toward the cell's top ({@code anchor} 0) or bottom ({@code anchor} 8); skipped when too thin to see. */
    private static void glyph(Font font, PoseStack poses, MultiBufferSource buffers, char c, int cell, float height, int anchor, int light) {
        if (height < .05f) return;
        poses.pushPose();
        poses.translate(0, anchor, 0); poses.scale(1, height, 1); poses.translate(0, -anchor, 0);
        font.drawInBatch(String.valueOf(c), cell * CELL + (CELL - font.width(String.valueOf(c))) / 2f, 0, AMBER, false, poses.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        poses.popPose();
    }
    @Override public int range() { return RANGE_TEXT; }
}
