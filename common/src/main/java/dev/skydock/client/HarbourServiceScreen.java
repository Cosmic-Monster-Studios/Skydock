package dev.skydock.client;

import dev.skydock.harbour.HarbourNetwork;
import dev.skydock.harbour.HarbourServiceMenu;
import dev.skydock.harbour.HarbourServices;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

/**
 * The Fuel Pump and Repair Gantry screen (§9.9), in {@link DeviceScreen}'s look: the server's quote of the work (the pump's engines and
 * stores with their minutes of fuel, or the gantry's needed items), the balance, the fee and one button, inactive with the refusal under
 * it when the work would not go ahead. Nothing is done until the button is pressed.
 */
public final class HarbourServiceScreen extends AbstractContainerScreen<HarbourServiceMenu> {
    private static final int DARK = 0xFF132C31, TEAL = 0xFF4FA89C, CANVAS = 0xFFE7D6AA, BRASS = 0xFFC69852, PANEL = 0xFF1C3A3F, GREY = 0xFF7D8B8C, AMBER = 0xFFFFB347;
    /** Rows that fit the panel. */
    private static final int ROWS = 6;
    /** The last quote received; it belongs to the open screen only when the container ids match. */
    private static @Nullable HarbourNetwork.Quote latest;
    private Button action;

    public HarbourServiceScreen(HarbourServiceMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); imageWidth = 286; imageHeight = 186; }

    /** Keeps {@code quote} for the screen open in its container. */
    public static void receive(HarbourNetwork.Quote quote) { latest = quote; }

    private @Nullable CompoundTag quote() { return latest != null && latest.containerId() == menu.containerId ? latest.data() : null; }
    private boolean pump() { return menu.service == HarbourServices.PUMP; }

    @Override protected void init() {
        super.init();
        action = addRenderableWidget(Button.builder(Component.empty(), button -> press()).bounds(leftPos + 24, topPos + 140, imageWidth - 48, 20).build());
        update();
    }
    private void press() { if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.service); }
    @Override protected void containerTick() { super.containerTick(); update(); }
    private void update() {
        CompoundTag quote = quote();
        if (action == null) return;
        if (quote == null) { action.active = false; action.setMessage(Component.empty()); return; }
        action.setMessage(pump() ? Component.translatable("gui.skydock.pump_fill", quote.getInt("Fee"))
                : Component.translatable("gui.skydock.gantry_repair", quote.getInt("Restorable"), quote.getInt("Fee")));
        action.active = quote.getString("Refusal").isEmpty();
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        g.fill(leftPos - 2, topPos - 2, leftPos + imageWidth + 2, topPos + imageHeight + 2, BRASS);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, DARK);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 5, TEAL);
        g.fill(leftPos + 15, topPos + 30, leftPos + imageWidth - 15, topPos + 120, PANEL);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, I18n.get(pump() ? "gui.skydock.pump_title" : "gui.skydock.gantry_title"), 16, 13, CANVAS, false);
        CompoundTag quote = quote();
        if (quote == null) return;
        ListTag rows = quote.getList("Rows", Tag.TAG_COMPOUND);
        int y = 36, right = imageWidth - 24;
        if (!pump()) { g.drawString(font, I18n.get("gui.skydock.gantry_missing", quote.getInt("Missing")), 24, y, BRASS, false); y += 12; }
        for (int i = 0; i < Math.min(rows.size(), pump() ? ROWS : ROWS - 1); i++) {
            CompoundTag row = rows.getCompound(i);
            if (pump()) {
                boolean notSold = row.getBoolean("NotSold");
                g.drawString(font, I18n.get("gui.skydock.pump_row", I18n.get(row.getString("Name")), Math.round(row.getDouble("Ticks") / 1200)), 24, y, notSold ? GREY : 0xFFFFFFFF, false);
                if (notSold) { String label = I18n.get("gui.skydock.pump_not_sold"); g.drawString(font, label, right - font.width(label), y, GREY, false); }
            } else {
                g.drawString(font, I18n.get("gui.skydock.gantry_row", row.getInt("Count"), itemName(row.getString("Item"))), 24, y, 0xFFFFFFFF, false);
                if (row.getBoolean("Missing")) { String label = I18n.get("gui.skydock.gantry_needs", row.getInt("Short")); g.drawString(font, label, right - font.width(label), y, AMBER, false); }
            }
            y += 12;
        }
        if (pump()) g.drawString(font, I18n.get("gui.skydock.pump_added", Math.round(quote.getDouble("Added") / 1200)), 24, 108, BRASS, false);
        g.drawString(font, I18n.get(pump() ? "gui.skydock.pump_balance" : "gui.skydock.gantry_balance", quote.getInt("Balance")), 24, 126, CANVAS, false);
        String refusal = quote.getString("Refusal");
        if (!refusal.isEmpty()) {
            String text = I18n.get(refusal, HarbourServices.refusalArgs(quote, HarbourServiceScreen::itemName));
            int line = 0;
            for (var part : font.split(net.minecraft.network.chat.FormattedText.of(text), imageWidth - 48)) { if (line++ < 2) g.drawString(font, part, 24, 164 + (line - 1) * 10, AMBER, false); }
        }
    }

    /** An item id's display name; the id itself when it is not a known item. */
    private static String itemName(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null || !BuiltInRegistries.ITEM.containsKey(key) ? id : dev.skydock.storage.Stores.name(BuiltInRegistries.ITEM.get(key)).getString();
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) { super.render(g, mouseX, mouseY, partialTick); renderTooltip(g, mouseX, mouseY); }

    /** Drops a quote kept for a screen that has closed. */
    @Override public void removed() { super.removed(); if (latest != null && latest.containerId() == menu.containerId) latest = null; }
}
