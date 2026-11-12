package dev.skydock.client;

import dev.skydock.engine.CrystalRackMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The rack's two rows of crystal slots in the engine screen's frame, with the crystals it holds and what it feeds. */
public final class CrystalRackScreen extends AbstractContainerScreen<CrystalRackMenu> {
    private static final int DARK = 0xFF132C31, TEAL = 0xFF4FA89C, CANVAS = 0xFFE7D6AA, BRASS = 0xFFC69852, TEXT_WIDTH = 254;
    public CrystalRackScreen(CrystalRackMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); imageWidth = 282; imageHeight = 188; }
    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        g.fill(leftPos - 2, topPos - 2, leftPos + imageWidth + 2, topPos + imageHeight + 2, BRASS);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, DARK);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 5, TEAL);
        for (int row = 0; row < 2; row++) for (int col = 0; col < 9; col++) {
            int x = leftPos + 59 + col * 18, y = topPos + 49 + row * 18;
            g.fill(x, y, x + 18, y + 18, BRASS); g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF203C40);
        }
        for (int row = 0; row < 4; row++) for (int col = 0; col < 9; col++) {
            int y = topPos + (row == 3 ? 162 : 104 + row * 18), x = leftPos + 59 + col * 18;
            g.fill(x, y, x + 18, y + 18, 0xFF315056); g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF1B3439);
        }
    }
    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 14, 11, CANVAS, false);
        int crystals = menu.crystals();
        String count = I18n.get("gui.skydock.crystal_rack_crystals", crystals);
        g.drawString(font, count, 268 - font.width(count), 11, crystals > 0 ? 0xFF8BE2C8 : 0xFFE7B98E, false);
        g.drawWordWrap(font, Component.translatable("gui.skydock.crystal_rack_hint"), 14, 24, TEXT_WIDTH, BRASS);
        g.drawString(font, I18n.get("gui.skydock.inventory"), 60, 94, CANVAS, false);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) { super.render(g, mouseX, mouseY, partialTick); renderTooltip(g, mouseX, mouseY); }
}
