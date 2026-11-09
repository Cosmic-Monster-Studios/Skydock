package dev.skydock.client;

import dev.skydock.block.Era;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineControlsMenu;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EngineShape.Role;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;

/**
 * The engine controller's screen in the engine screen's frame: the engine's name once formed, its output, fuel bar and nozzles; while
 * unformed, the nearest design and the parts it still lacks; the turbine's amber sight glass in place of slots.
 */
public final class EngineControlsScreen extends AbstractContainerScreen<EngineControlsMenu> {
    private static final int DARK = 0xFF132C31, TEAL = 0xFF4FA89C, CANVAS = 0xFFE7D6AA, BRASS = 0xFFC69852, GOOD = 0xFF8BE2C8, LOW = 0xFFE7B98E,
            WHITE = 0xFFFFFFFF, WELL = 0xFF203C40;
    private static final String ELLIPSIS = "...";
    /** The fuel bar sits on the fuel line's right, from {@code BAR_LEFT}; the room it left holds the nozzle lines. */
    private static final int BAR_LEFT = 150, BAR_TOP = 35;
    private static final int LINE_X = 14, BAR_RIGHT = 268, LINE_WIDTH = BAR_RIGHT - LINE_X, MAX_WRAPPED = 3, GLASS_LEFT = 59, GLASS_RIGHT = 221, GLASS_TOP = 67, GLASS_BOTTOM = 85;

    public EngineControlsScreen(EngineControlsMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 282;
        imageHeight = 188;
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        g.fill(leftPos - 2, topPos - 2, leftPos + imageWidth + 2, topPos + imageHeight + 2, BRASS);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, DARK);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 5, TEAL);
        int engineSlots = menu.slots.size() - 36;
        int left = leftPos + 140 - engineSlots * 9;
        for (int i = 0; i < engineSlots; i++) {
            int x = left + i * 18;
            g.fill(x, topPos + 67, x + 18, topPos + 85, BRASS);
            g.fill(x + 1, topPos + 68, x + 17, topPos + 84, WELL);
        }
        if (menu.design() != null) {
            int top = topPos + BAR_TOP, right = leftPos + BAR_RIGHT, x = leftPos + BAR_LEFT;
            g.fill(x, top, right, top + 6, BRASS);
            g.fill(x + 1, top + 1, right - 1, top + 5, WELL);
            int fill = (int) Math.round((right - x - 2) * menu.fuelBar());
            if (fill > 0) g.fill(x + 1, top + 1, x + 1 + fill, top + 5, GOOD);
        }
        if (menu.era == Era.TURBINE) {
            int x0 = leftPos + GLASS_LEFT, x1 = leftPos + GLASS_RIGHT, y0 = topPos + GLASS_TOP, y1 = topPos + GLASS_BOTTOM;
            g.fill(x0, y0, x1, y1, BRASS);
            g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, WELL);
            double level = Math.min(1, menu.oil() / (double) EngineControllerBlockEntity.TURBINE_TANK);
            int fill = (int) Math.round((x1 - x0 - 2) * level);
            if (fill > 0) g.fill(x0 + 1, y0 + 1, x0 + 1 + fill, y1 - 1, HudStatus.AMBER);
        }
        for (int row = 0; row < 4; row++) for (int col = 0; col < 9; col++) {
            int y = topPos + (row == 3 ? 162 : 104 + row * 18), x = leftPos + 59 + col * 18;
            g.fill(x, y, x + 18, y + 18, 0xFF315056);
            g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF1B3439);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        EngineDesign design = menu.design();
        line(g, (design != null ? EngineControllerBlockEntity.name(design) : title).getString(), 11, CANVAS);
        if (design != null) {
            line(g, I18n.get("gui.skydock.engine_output", menu.outputPercent()), 23, WHITE);
            double minutes = menu.fuelMinutes();
            String fuel = fit(I18n.get("gui.skydock.engine_controls_fuel", String.format(Locale.ROOT, "%.1f", minutes)), BAR_LEFT - LINE_X - 4);
            g.drawString(font, fuel, LINE_X, 34, minutes > 0 ? GOOD : LOW, false);
            nozzles(g);
        } else {
            EngineDesign target = menu.target();
            if (target != null) {
                line(g, I18n.get("gui.skydock.engine_target", EngineControllerBlockEntity.name(target).getString()), 23, CANVAS);
                // Unformed there is room below for a wrapped line, up to the slot row.
                List<FormattedCharSequence> lines = font.split(Component.translatable("gui.skydock.engine_missing", menu.missing(Role.CASING),
                        menu.missing(Role.WORKING), menu.missing(Role.OUTLET)), LINE_WIDTH);
                for (int i = 0; i < Math.min(MAX_WRAPPED, lines.size()); i++) g.drawString(font, lines.get(i), LINE_X, 34 + i * 10, LOW, false);
            }
        }
        if (menu.era == Era.TURBINE) {
            String glass = fit(menu.oilAvailable()
                    ? I18n.get("gui.skydock.engine_oil", menu.oil(), EngineControllerBlockEntity.TURBINE_TANK)
                    : I18n.get("gui.skydock.engine_no_fuel_oil"), GLASS_RIGHT - GLASS_LEFT - 4);
            int middle = (GLASS_LEFT + GLASS_RIGHT) / 2, y = (GLASS_TOP + GLASS_BOTTOM) / 2 - 4;
            g.drawString(font, glass, middle - font.width(glass) / 2, y, menu.oilAvailable() ? WHITE : HudStatus.RED, true);
        }
        g.drawString(font, I18n.get("gui.skydock.inventory"), 60, 94, CANVAS, false);
    }

    /**
     * The engine's duct network: the engines it joins, on the output line's right; its nozzles by job, or why it pushes nothing; and the
     * nozzles that blow into a block, in amber.
     */
    private void nozzles(GuiGraphics g) {
        int engines = menu.engines();
        if (engines > 1) {
            String joined = fit(I18n.get("gui.skydock.engine_joined", engines - 1), BAR_RIGHT - BAR_LEFT + 40);
            g.drawString(font, joined, BAR_RIGHT - font.width(joined), 23, CANVAS, false);
        }
        int unblocked = 0;
        for (int job = 0; job < EngineControlsMenu.JOBS; job++) unblocked += menu.nozzles(job);
        switch (EngineControlsMenu.nozzleLine(engines, unblocked, menu.blocked())) {
            case NO_NETWORK -> line(g, I18n.get("gui.skydock.nozzle_no_network"), 45, HudStatus.AMBER);
            case NONE -> line(g, I18n.get("gui.skydock.nozzle_none"), 45, HudStatus.AMBER);
            case COUNTS -> line(g, I18n.get("gui.skydock.engine_nozzles", menu.nozzles(0), menu.nozzles(1), menu.nozzles(2), menu.nozzles(3), menu.nozzles(4)), 45, BRASS);
        }
        if (EngineControlsMenu.showsBlocked(engines, menu.blocked())) line(g, I18n.get("gui.skydock.nozzle_blocked", menu.blocked()), 55, HudStatus.AMBER);
    }

    /** One line of text at {@code y}, cut to the panel's width. */
    private void line(GuiGraphics g, String text, int y, int colour) {
        g.drawString(font, fit(text, LINE_WIDTH), LINE_X, y, colour, false);
    }

    /** {@code text} as it fits in {@code width} pixels, ending in an ellipsis when cut. */
    private String fit(String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width(ELLIPSIS))) + ELLIPSIS;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
