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
import net.minecraft.world.entity.player.Inventory;

import java.util.Locale;

/**
 * The engine controller's screen in the engine screen's frame: the engine's name once formed, its output, fuel bar and nozzles; while
 * unformed, the nearest design and the parts it still lacks; the turbine's amber sight glass in place of slots.
 */
public final class EngineControlsScreen extends AbstractContainerScreen<EngineControlsMenu> {
    private static final int DARK = 0xFF132C31, TEAL = 0xFF4FA89C, CANVAS = 0xFFE7D6AA, BRASS = 0xFFC69852, GOOD = 0xFF8BE2C8, LOW = 0xFFE7B98E,
            WHITE = 0xFFFFFFFF, WELL = 0xFF203C40;
    private static final int LINE_X = 14, BAR_RIGHT = 268, GLASS_LEFT = 59, GLASS_RIGHT = 221, GLASS_TOP = 67, GLASS_BOTTOM = 85;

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
            int top = topPos + 45, right = leftPos + BAR_RIGHT, x = leftPos + LINE_X;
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
        g.drawString(font, design != null ? EngineControllerBlockEntity.name(design) : title, LINE_X, 11, CANVAS, false);
        if (design != null) {
            g.drawString(font, I18n.get("gui.skydock.engine_output", Math.round(menu.output() * 100)), LINE_X, 23, WHITE, false);
            double minutes = menu.fuelMinutes();
            g.drawString(font, I18n.get("gui.skydock.engine_controls_fuel", String.format(Locale.ROOT, "%.1f", minutes)), LINE_X, 34,
                    minutes > 0 ? GOOD : LOW, false);
            g.drawString(font, I18n.get("gui.skydock.engine_nozzles", menu.nozzles(0), menu.nozzles(1), menu.nozzles(2), menu.nozzles(3),
                    menu.nozzles(4)), LINE_X, 55, BRASS, false);
        } else {
            EngineDesign target = menu.target();
            if (target != null) {
                g.drawString(font, Component.translatable("gui.skydock.engine_target", EngineControllerBlockEntity.name(target)), LINE_X, 23, CANVAS, false);
                g.drawString(font, I18n.get("gui.skydock.engine_missing", menu.missing(Role.CASING), menu.missing(Role.WORKING),
                        menu.missing(Role.OUTLET)), LINE_X, 34, LOW, false);
            }
        }
        if (menu.era == Era.TURBINE) {
            String glass = menu.oilAvailable()
                    ? I18n.get("gui.skydock.engine_oil", menu.oil(), EngineControllerBlockEntity.TURBINE_TANK)
                    : I18n.get("gui.skydock.engine_no_fuel_oil");
            int middle = (GLASS_LEFT + GLASS_RIGHT) / 2, y = (GLASS_TOP + GLASS_BOTTOM) / 2 - 4;
            g.drawString(font, glass, middle - font.width(glass) / 2, y, menu.oilAvailable() ? WHITE : HudStatus.RED, true);
        }
        g.drawString(font, I18n.get("gui.skydock.inventory"), 60, 94, CANVAS, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
