package dev.skydock.client;

import dev.skydock.part.FuelBunkerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The bunker's 3 x 3 fuel grid in the engine screen's frame, with the furnace burn time it holds on the left and what it takes on the right. */
public final class FuelBunkerScreen extends AbstractContainerScreen<FuelBunkerMenu> {
    private static final int DARK = 0xFF132C31, TEAL = 0xFF4FA89C, CANVAS = 0xFFE7D6AA, BRASS = 0xFFC69852, TEXT_WIDTH = 92;
    public FuelBunkerScreen(FuelBunkerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); imageWidth = 282; imageHeight = 188; }
    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        g.fill(leftPos - 2, topPos - 2, leftPos + imageWidth + 2, topPos + imageHeight + 2, BRASS);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, DARK);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 5, TEAL);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
            int x = leftPos + 113 + col * 18, y = topPos + 31 + row * 18;
            g.fill(x, y, x + 18, y + 18, BRASS); g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF203C40);
        }
        for (int row = 0; row < 4; row++) for (int col = 0; col < 9; col++) {
            int y = topPos + (row == 3 ? 162 : 104 + row * 18), x = leftPos + 59 + col * 18;
            g.fill(x, y, x + 18, y + 18, 0xFF315056); g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF1B3439);
        }
    }
    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 14, 11, CANVAS, false);
        String seconds = String.format(java.util.Locale.ROOT, "%,d", menu.burnTime() / 20);
        g.drawWordWrap(font, Component.translatable("gui.skydock.bunker_burn_time", seconds), 14, 32, TEXT_WIDTH, menu.burnTime() > 0 ? 0xFF8BE2C8 : 0xFFE7B98E);
        g.drawWordWrap(font, Component.translatable("gui.skydock.bunker_hint"), 176, 32, TEXT_WIDTH, BRASS);
        g.drawString(font, I18n.get("gui.skydock.inventory"), 60, 94, CANVAS, false);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) { super.render(g, mouseX, mouseY, partialTick); renderTooltip(g, mouseX, mouseY); }
}
