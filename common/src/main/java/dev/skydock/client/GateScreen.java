package dev.skydock.client;

import dev.skydock.race.Courses;
import dev.skydock.race.GateBlockEntity;
import dev.skydock.race.GateMenu;
import dev.skydock.race.Medals;
import dev.skydock.race.RaceGeometry;
import dev.skydock.race.RaceNetwork;
import dev.skydock.race.RaceSavedData;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A gate's screen: its settings on the left, editable by its owner or their team; on a start gate the course status, length, medal note,
 * the viewer's medal and the tier boards on the right, with a Reset for the owner.
 */
public final class GateScreen extends AbstractContainerScreen<GateMenu> {
    private static final int DARK = 0xFF132C31, TEAL = 0xFF4FA89C, CANVAS = 0xFFE7D6AA, BRASS = 0xFFC69852, PANEL = 0xFF1C3A3F, DIM = 0xFF8FA9A6;
    private static final String[] TIERS = {"scout", "brig", "cruiser", "dreadnought"};
    private static final int COLUMN = 12, COLUMN_WIDTH = 120, BOARD = 144, ROW = 10, TAB_GAP = 2;
    private static final String SEPARATOR = " · ";
    /**
     * The start gate's layout, from the screen's top: the tier tabs, then ten board rows at a tighter pitch, the panel's end, and the Reset
     * button below it. The height keeps the whole screen (with its border) inside 240 scaled pixels, a small window at GUI scale 2.
     */
    static final int START_HEIGHT = 232, TABS_Y = 88, TAB_HEIGHT = 16, ROWS_Y = 107, BOARD_ROW = 9, PANEL_END = START_HEIGHT - 28,
            RESET_Y = START_HEIGHT - 24, RESET_HEIGHT = 18;
    private final boolean start;
    private int number = 1, channel, radius = RaceGeometry.DEFAULT_RADIUS, laps = 1;
    private String name = "";
    private int tier;
    private EditBox nameBox;
    private Button numberDown, numberUp, channelButton, radiusDown, radiusUp, lapsDown, lapsUp, save, reset;
    private final List<Button> tabs = new ArrayList<>();
    private boolean editable;

    public GateScreen(GateMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        GateBlockEntity gate = inventory.player.level().getBlockEntity(menu.gate) instanceof GateBlockEntity found ? found : null;
        start = gate != null && gate.start();
        if (gate != null) { number = gate.number; channel = gate.channel; radius = gate.radius; laps = gate.laps; name = gate.courseName; }
        imageWidth = start ? 330 : COLUMN_WIDTH + 2 * COLUMN;
        imageHeight = start ? START_HEIGHT : 150;
    }

    private Optional<RaceNetwork.BoardView> board() { return ClientRace.board().filter(b -> b.gate().equals(menu.gate)); }

    @Override protected void init() {
        // A start gate's board widens with the window so a whole row fits; init runs again on a resize.
        if (start) imageWidth = BoardLayout.screenWidth(width);
        // The widgets are made again, so the old tabs go; otherwise the selected tier would not show as selected after a resize.
        tabs.clear();
        super.init();
        int x = leftPos + COLUMN, y = topPos + 20;
        numberDown = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_less"), b -> number = Courses.clampNumber(number - 1)).bounds(x, y, 20, 20).build());
        numberUp = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_more"), b -> number = Courses.clampNumber(number + 1)).bounds(x + COLUMN_WIDTH - 20, y, 20, 20).build());
        channelButton = addRenderableWidget(Button.builder(channelLabel(), b -> { channel = (channel + 1) % Courses.CHANNELS; b.setMessage(channelLabel()); })
                .bounds(x, y + 24, COLUMN_WIDTH, 20).build());
        radiusDown = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_less"), b -> radius = Courses.clampRadius(radius - 1)).bounds(x, y + 48, 20, 20).build());
        radiusUp = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_more"), b -> radius = Courses.clampRadius(radius + 1)).bounds(x + COLUMN_WIDTH - 20, y + 48, 20, 20).build());
        int saveY = y + 72;
        if (start) {
            nameBox = addRenderableWidget(new EditBox(font, x, y + 72, COLUMN_WIDTH, 18, Component.translatable("gui.skydock.gate_name")));
            nameBox.setMaxLength(Courses.MAX_NAME);
            nameBox.setValue(name);
            nameBox.setHint(Component.translatable("gui.skydock.gate_name"));
            nameBox.setResponder(value -> name = value);
            lapsDown = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_less"), b -> laps = Courses.clampLaps(laps - 1)).bounds(x, y + 94, 20, 20).build());
            lapsUp = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_more"), b -> laps = Courses.clampLaps(laps + 1)).bounds(x + COLUMN_WIDTH - 20, y + 94, 20, 20).build());
            saveY = y + 118;
            int[] labels = new int[TIERS.length];
            for (int i = 0; i < TIERS.length; i++) labels[i] = font.width(I18n.get(tierKey(TIERS[i])));
            int[] widths = BoardLayout.tabWidths(labels, boardWidth(), TAB_GAP);
            for (int i = 0, tabX = leftPos + BOARD; i < TIERS.length; tabX += widths[i] + TAB_GAP, i++) {
                int index = i;
                tabs.add(addRenderableWidget(Button.builder(Component.translatable(tierKey(TIERS[i])), b -> tier = index)
                        .bounds(tabX, topPos + TABS_Y, widths[i], TAB_HEIGHT).build()));
            }
            reset = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.race_reset"), b -> {
                if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            }).bounds(leftPos + imageWidth - 12 - 80, topPos + RESET_Y, 80, RESET_HEIGHT).build());
        }
        save = addRenderableWidget(Button.builder(Component.translatable("gui.skydock.gate_save"),
                b -> RaceNetwork.configure(menu.containerId, menu.gate, number, channel, radius, start ? name : "", laps)).bounds(x, saveY, COLUMN_WIDTH, 20).build());
        refresh();
    }

    /** The whole key of a tier's name, so each is found in the lang file. */
    private static String tierKey(String tier) {
        return switch (tier) {
            case "brig" -> "gui.skydock.race_tier_brig";
            case "cruiser" -> "gui.skydock.race_tier_cruiser";
            case "dreadnought" -> "gui.skydock.race_tier_dreadnought";
            default -> "gui.skydock.race_tier_scout";
        };
    }

    private static String medalKey(String medal) {
        return switch (medal) {
            case Medals.GOLD -> "gui.skydock.race_medal_gold";
            case Medals.SILVER -> "gui.skydock.race_medal_silver";
            default -> "gui.skydock.race_medal_bronze";
        };
    }

    private Component channelLabel() {
        return Component.translatable("gui.skydock.gate_channel", Component.translatable("color.minecraft." + DyeColor.byId(channel).getName()));
    }

    /** Enables the settings only for those the server says may edit, and Reset only for the owner. */
    private void refresh() {
        Optional<RaceNetwork.BoardView> view = board();
        editable = view.map(RaceNetwork.BoardView::editable).orElse(false);
        for (Button button : new Button[]{numberDown, numberUp, channelButton, radiusDown, radiusUp, lapsDown, lapsUp, save}) if (button != null) button.active = editable;
        if (nameBox != null) nameBox.setEditable(editable);
        if (reset != null) reset.visible = reset.active = view.map(RaceNetwork.BoardView::owner).orElse(false);
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).active = i != tier;
    }

    @Override protected void containerTick() { super.containerTick(); refresh(); }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        g.fill(leftPos - 2, topPos - 2, leftPos + imageWidth + 2, topPos + imageHeight + 2, BRASS);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, DARK);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + 5, TEAL);
        if (start) g.fill(leftPos + BOARD - 4, topPos + 18, leftPos + imageWidth - 8, topPos + PANEL_END, PANEL);
        // The channel's swatch on its button.
        int swatch = 0xFF000000 | DyeColor.byId(channel).getTextureDiffuseColor() & 0xFFFFFF;
        g.fill(leftPos + COLUMN + 4, topPos + 20 + 24 + 5, leftPos + COLUMN + 14, topPos + 20 + 24 + 15, swatch);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, COLUMN, 8, CANVAS, false);
        centred(g, I18n.get("gui.skydock.gate_number", number), 20);
        centred(g, I18n.get("gui.skydock.gate_radius", radius), 68);
        int noteY = 118;
        if (start) { centred(g, I18n.get("gui.skydock.gate_laps", laps), 114); noteY = 164; }
        if (!editable) {
            for (FormattedCharSequence line : font.split(FormattedText.of(I18n.get("gui.skydock.gate_read_only")), COLUMN_WIDTH)) { g.drawString(font, line, COLUMN, noteY, DIM, false); noteY += ROW; }
        }
        if (start) renderBoard(g);
    }

    private void centred(GuiGraphics g, String text, int y) {
        g.drawString(font, text, COLUMN + (COLUMN_WIDTH - font.width(text)) / 2, y + 6, CANVAS, false);
    }

    /** The board's text width, from its left edge to just inside the panel's right edge. */
    private int boardWidth() { return imageWidth - BOARD - 12; }

    private void renderBoard(GuiGraphics g) {
        int width = boardWidth(), y = 22;
        Optional<RaceNetwork.BoardView> found = board();
        if (found.isEmpty()) return;
        RaceNetwork.BoardView view = found.get();
        List<String> notes = new ArrayList<>();
        // The status is a lang key the server chose.
        if (!view.status().isEmpty()) notes.add(I18n.get(view.status(), view.statusArg()));
        if (view.medals()) notes.add(I18n.get("gui.skydock.race_medal_course", view.length()));
        else if (view.length() > 0) { notes.add(I18n.get("gui.skydock.race_length", view.length())); notes.add(I18n.get("gui.skydock.race_no_medals")); }
        notes.add(view.medal().isEmpty() ? I18n.get("gui.skydock.race_no_medal") : I18n.get("gui.skydock.race_your_medal", I18n.get(medalKey(view.medal()))));
        for (int i = 0; i < notes.size(); i++)
            for (FormattedCharSequence line : font.split(FormattedText.of(notes.get(i)), width)) {
                if (y > 76) break;
                g.drawString(font, line, BOARD, y, i == 0 ? BRASS : 0xFFFFFFFF, false); y += ROW;
            }
        List<RaceSavedData.Row> rows = view.boards().getOrDefault(TIERS[tier], List.of());
        y = ROWS_Y;
        if (rows.isEmpty()) { g.drawString(font, I18n.get("gui.skydock.race_no_runs"), BOARD, y, DIM, false); return; }
        List<BoardLayout.Row> texts = new ArrayList<>();
        for (int i = 0; i < rows.size() && i < RaceSavedData.BOARD_ROWS; i++) {
            RaceSavedData.Row row = rows.get(i);
            String ship = row.ship().isEmpty() ? I18n.get("gui.skydock.race_unnamed") : row.ship();
            texts.add(new BoardLayout.Row(I18n.get("gui.skydock.race_row_rank", i + 1), row.playerName(), ship, Medals.time(row.time()),
                    I18n.get("gui.skydock.race_row_lap", Medals.time(row.bestLap())), I18n.get("gui.skydock.race_row_day", row.day())));
        }
        List<BoardLayout.Placed> placed = BoardLayout.place(texts, width, SEPARATOR, FooterStatus.ELLIPSIS, font::width);
        for (int i = 0; i < placed.size(); i++) {
            BoardLayout.Placed row = placed.get(i);
            int colour = i == 0 ? CANVAS : 0xFFFFFFFF;
            g.drawString(font, row.name(), BOARD, y, colour, false);
            g.drawString(font, row.time(), BOARD + row.timeX(), y, colour, false);
            g.drawString(font, row.lap(), BOARD + row.lapX(), y, DIM, false);
            g.drawString(font, row.day(), BOARD + row.dayX(), y, DIM, false);
            y += BOARD_ROW;
        }
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        // Typing in the name box must not close the screen on the inventory key.
        if (nameBox != null && nameBox.canConsumeInput() && key != 256) { nameBox.keyPressed(key, scan, modifiers); return true; }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) { super.render(g, mouseX, mouseY, partialTick); renderTooltip(g, mouseX, mouseY); }
}
