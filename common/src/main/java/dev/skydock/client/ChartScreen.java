package dev.skydock.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Axis;
import dev.skydock.chart.ChartMenu;
import dev.skydock.chart.ChartNetwork;
import dev.skydock.chart.ChartTiles;
import dev.skydock.chart.Route;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Telegraph;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.MapColor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static dev.skydock.client.TerminalScreen.*;

/**
 * The chart table: the explored Overworld round the ship, the ship, its berth, known terminals and the table's route,
 * with waypoint editing. Every edit goes to the server and shows only once the server's state comes back.
 */
public final class ChartScreen extends AbstractContainerScreen<ChartMenu> {
    private static final int[] ZOOMS = {1, 2, 4};
    private static final int AMBER = 0xFFE0A030;
    private static final int PICK = 5, CLICK_SLOP = 3;
    private int zoomIndex = 1;
    /** This frame's projection; null while nothing can be placed on the map. */
    private ChartProjection view;
    /** How far the view is panned from the ship, in blocks. */
    private double panX, panZ;
    private int mapX0, mapY0, mapX1, mapY1, columnX, columnW;
    /** The waypoint a left press picked up, or -1. */
    private int dragging = -1;
    private boolean pressedOnMap, panning;
    private double pressX, pressY;
    private final List<DockScreen.ShipwrightButton> lower = new ArrayList<>(), raise = new ArrayList<>(), speeds = new ArrayList<>();
    private DockScreen.ShipwrightButton fly, zoomOut, zoomIn, centre;

    public ChartScreen(ChartMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        titleLabelX = inventoryLabelX = -10000;
    }

    @Override protected void init() {
        imageWidth = Math.max(340, Math.min(520, width - 8));
        imageHeight = Math.max(228, Math.min(340, height - 8));
        super.init();
        lower.clear(); raise.clear(); speeds.clear();
        for (int i = 0; i < Route.MAX_WAYPOINTS; i++) {
            int index = i;
            lower.add(button("gui.skydock.chart_altitude_down", () -> send(ChartNetwork.ALTITUDE, index, 0, -step(), 0)));
            raise.add(button("gui.skydock.chart_altitude_up", () -> send(ChartNetwork.ALTITUDE, index, 0, step(), 0)));
        }
        for (int i = 0; i < Route.SPEED_KEYS.size(); i++) {
            int speed = Telegraph.SLOW + i;
            speeds.add(button(Route.SPEED_KEYS.get(i), () -> send(ChartNetwork.SPEED, 0, 0, speed, 0)));
        }
        fly = button("gui.skydock.chart_fly", () -> send(routeFlying() ? ChartNetwork.STOP : ChartNetwork.ENGAGE, 0, 0, 0, 0));
        zoomOut = button("gui.skydock.chart_altitude_down", () -> zoom(1));
        zoomIn = button("gui.skydock.chart_altitude_up", () -> zoom(-1));
        centre = button("gui.skydock.chart_centre", () -> { panX = 0; panZ = 0; });
        layout();
    }

    private DockScreen.ShipwrightButton button(String label, Runnable action) {
        return addRenderableWidget(new DockScreen.ShipwrightButton(0, 0, 10, 10, Component.translatable(label), action));
    }
    private static int step() { return Screen.hasShiftDown() ? 10 : 1; }
    private void send(int action, int index, int x, int y, int z) { ChartNetwork.send(menu.containerId, action, index, x, y, z); }
    private int zoom() { return ZOOMS[zoomIndex]; }
    private void zoom(int by) { zoomIndex = Math.clamp(zoomIndex + by, 0, ZOOMS.length - 1); }

    private CompoundTag state() { return ClientCharts.state(menu.containerId); }
    private boolean engaged() { CompoundTag s = state(); return s != null && s.getBoolean("Engaged"); }
    /** Whether a route flies the ship, from any table aboard: every table then offers Stop route. */
    private boolean routeFlying() { CompoundTag s = state(); return s != null && s.getBoolean("RouteFlying"); }
    private List<int[]> waypoints() {
        CompoundTag s = state(); List<int[]> out = new ArrayList<>();
        if (s == null) return out;
        ListTag list = s.getList("Waypoints", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.size(), Route.MAX_WAYPOINTS); i++) { CompoundTag w = list.getCompound(i); out.add(new int[] {w.getInt("X"), w.getInt("Y"), w.getInt("Z")}); }
        return out;
    }
    private Ship ship() { return menu.ship == null ? null : SkydockClient.SHIPS.get(menu.ship); }
    /** The ship's x, z and yaw: the live client copy, else the server's last state, else null. */
    private double[] shipPose() {
        Ship ship = ship();
        if (ship != null) return new double[] {ship.pose.x(), ship.pose.z(), ship.pose.yaw()};
        CompoundTag s = state();
        if (s != null && s.contains("ShipX")) return new double[] {s.getDouble("ShipX"), s.getDouble("ShipZ"), s.getDouble("ShipYaw")};
        return null;
    }
    private double[] berth() {
        Ship ship = ship();
        if (ship != null && ship.dock != null && ship.dockFacing != null) { ShipPose home = ship.homePose(); return new double[] {home.x(), home.z()}; }
        CompoundTag s = state();
        return s != null && s.contains("BerthX") ? new double[] {s.getDouble("BerthX"), s.getDouble("BerthZ")} : null;
    }
    /** The view centred on the ship (a world table: on the table) plus the pan; null aboard a ship whose pose is not known yet. */
    private ChartProjection view() {
        double[] p = shipPose();
        if (p == null && menu.ship != null) return null;
        double x = p != null ? p[0] : menu.local.getX() + .5, z = p != null ? p[1] : menu.local.getZ() + .5;
        return new ChartProjection(x + panX, z + panZ, zoom(), (mapX0 + mapX1) / 2.0, (mapY0 + mapY1) / 2.0);
    }
    private double screenX(double worldX) { return view.screenX(worldX); }
    private double screenY(double worldZ) { return view.screenY(worldZ); }
    private int worldX(double mouseX) { return view.worldX(mouseX); }
    private int worldZ(double mouseY) { return view.worldZ(mouseY); }
    private boolean onMap(double x, double y) { return x >= mapX0 && x < mapX1 && y >= mapY0 && y < mapY1; }

    /** Places the side column's widgets and shows only those that apply to the current state. */
    private void layout() {
        int right = leftPos + imageWidth, bottom = topPos + imageHeight;
        columnW = Math.max(112, Math.min(150, imageWidth / 3));
        columnX = right - 6 - columnW;
        mapX0 = leftPos + 6; mapY0 = topPos + 30; mapX1 = columnX - 6; mapY1 = bottom - 17;
        view = view();
        List<int[]> points = waypoints();
        boolean known = state() != null;
        int rowH = rowHeight();
        for (int i = 0; i < Route.MAX_WAYPOINTS; i++) {
            int y = mapY0 + i * rowH;
            lower.get(i).setBounds(right - 28, y, 11, rowH - 1); raise.get(i).setBounds(right - 16, y, 11, rowH - 1);
            lower.get(i).visible = raise.get(i).visible = i < points.size();
        }
        int speedW = (columnW - 4) / 3;
        int speed = known ? Route.clampSpeed(state().getInt("RouteSpeed")) : -1;
        for (int i = 0; i < speeds.size(); i++) {
            DockScreen.ShipwrightButton b = speeds.get(i);
            b.setBounds(columnX + i * (speedW + 2), bottom - 66, speedW, 14);
            b.selected = speed == Telegraph.SLOW + i; b.active = known;
        }
        fly.setBounds(columnX, bottom - 49, columnW, 14);
        fly.setMessage(Component.translatable(routeFlying() ? "gui.skydock.chart_stop" : "gui.skydock.chart_fly"));
        fly.active = known && menu.ship != null;
        zoomOut.setBounds(columnX, bottom - 32, 16, 14); zoomIn.setBounds(columnX + 18, bottom - 32, 16, 14);
        centre.setBounds(columnX + 36, bottom - 32, columnW - 36, 14);
        zoomOut.active = zoomIndex < ZOOMS.length - 1; zoomIn.active = zoomIndex > 0;
    }
    private int rowHeight() { return Math.max(9, Math.min(12, (topPos + imageHeight - 70 - mapY0) / Route.MAX_WAYPOINTS)); }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        layout();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override protected void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        int right = leftPos + imageWidth, bottom = topPos + imageHeight;
        graphics.fill(leftPos - 2, topPos - 2, right + 2, bottom + 2, 0xDD0B181B);
        graphics.fill(leftPos, topPos, right, bottom, CANVAS);
        graphics.fill(leftPos, topPos, right, topPos + 24, INK);
        graphics.fill(leftPos, topPos + 23, right, topPos + 26, BRASS);
        graphics.drawString(font, title, leftPos + 10, topPos + 8, PALE, false);
        if (engaged()) { String e = I18n.get("gui.skydock.chart_engaged"); graphics.drawString(font, e, right - 10 - font.width(e), topPos + 8, TEAL, false); }
        graphics.fill(mapX0 - 1, mapY0 - 1, mapX1 + 1, mapY1 + 1, INK);
        graphics.fill(mapX0, mapY0, mapX1, mapY1, CANVAS_DARK);
        graphics.enableScissor(mapX0, mapY0, mapX1, mapY1);
        boolean overworld = minecraft.level.dimension().equals(Level.OVERWORLD);
        if (view != null) { if (overworld) renderTiles(graphics); renderMarkers(graphics, overworld); }
        graphics.disableScissor();
        if (!overworld) {
            String line = font.plainSubstrByWidth(I18n.get("gui.skydock.chart_overworld_only"), mapX1 - mapX0 - 8);
            graphics.drawString(font, line, (mapX0 + mapX1 - font.width(line)) / 2, (mapY0 + mapY1) / 2 - 4, INK, false);
        }
        renderColumn(graphics);
        String zoomLabel = I18n.get("gui.skydock.chart_zoom", zoom());
        graphics.drawString(font, zoomLabel, mapX1 - font.width(zoomLabel), bottom - 13, MUTED, false);
        String hint = I18n.get(waypoints().size() >= Route.MAX_WAYPOINTS ? "gui.skydock.chart_full" : "gui.skydock.chart_hint");
        graphics.drawString(font, font.plainSubstrByWidth(hint, mapX1 - mapX0 - font.width(zoomLabel) - 8), mapX0, bottom - 13, MUTED, false);
    }

    private void renderTiles(GuiGraphics graphics) {
        Textures.sync();
        int size = ChartTiles.TILE_BLOCKS / zoom();
        for (Map.Entry<Long, Textures.Entry> e : Textures.entries.entrySet()) {
            long key = e.getKey();
            int x = (int) Math.floor(screenX((double) ChartTiles.tileX(key) * ChartTiles.TILE_BLOCKS));
            int y = (int) Math.floor(screenY((double) ChartTiles.tileZ(key) * ChartTiles.TILE_BLOCKS));
            if (x >= mapX1 || y >= mapY1 || x + size <= mapX0 || y + size <= mapY0) continue;
            graphics.blit(e.getValue().location, x, y, size, size, 0, 0, ChartTiles.TILE_PIXELS, ChartTiles.TILE_PIXELS, ChartTiles.TILE_PIXELS, ChartTiles.TILE_PIXELS);
        }
    }

    /** Terminals, the berth, the route and, on an Overworld chart, the ship; elsewhere its arrow would sit on the Overworld-only notice. */
    private void renderMarkers(GuiGraphics graphics, boolean overworld) {
        Level level = minecraft.level;
        for (ClientCargo.Site site : ClientCargo.sites()) {
            if (!site.pos().dimension().equals(level.dimension())) continue;
            diamond(graphics, (int) Math.floor(screenX(site.pos().pos().getX() + .5)), (int) Math.floor(screenY(site.pos().pos().getZ() + .5)), site.harbour() ? AMBER : TEAL);
        }
        double[] berth = berth();
        if (berth != null) {
            int x = (int) Math.floor(screenX(berth[0])), y = (int) Math.floor(screenY(berth[1]));
            graphics.fill(x - 3, y - 3, x + 4, y + 4, INK); graphics.fill(x - 2, y - 2, x + 3, y + 3, BRASS);
        }
        double[] ship = shipPose();
        List<int[]> points = waypoints();
        double fromX = ship != null ? screenX(ship[0]) : Double.NaN, fromY = ship != null ? screenY(ship[1]) : Double.NaN;
        for (int[] w : points) {
            double toX = screenX(w[0] + .5), toY = screenY(w[2] + .5);
            if (!Double.isNaN(fromX)) line(graphics, fromX, fromY, toX, toY, INK);
            fromX = toX; fromY = toY;
        }
        for (int i = 0; i < points.size(); i++) {
            int x = (int) Math.floor(screenX(points.get(i)[0] + .5)), y = (int) Math.floor(screenY(points.get(i)[2] + .5));
            graphics.fill(x - 3, y - 3, x + 4, y + 4, PALE); graphics.fill(x - 2, y - 2, x + 3, y + 3, INK);
            String number = String.valueOf(i + 1);
            graphics.fill(x + 4, y - 9, x + 6 + font.width(number), y, PALE);
            graphics.drawString(font, number, x + 5, y - 8, INK, false);
        }
        if (ship != null && overworld) arrow(graphics, screenX(ship[0]), screenY(ship[1]), (float) ship[2]);
    }

    private static void diamond(GuiGraphics graphics, int x, int y, int colour) {
        for (int dy = -4; dy <= 4; dy++) { int w = 4 - Math.abs(dy); graphics.fill(x - w, y + dy, x + w + 1, y + dy + 1, INK); }
        for (int dy = -2; dy <= 2; dy++) { int w = 2 - Math.abs(dy); graphics.fill(x - w, y + dy, x + w + 1, y + dy + 1, colour); }
    }

    /** The ship as an arrow along its yaw; yaw 0 faces north, which is up the chart. */
    private static void arrow(GuiGraphics graphics, double x, double y, float yaw) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(yaw));
        for (int i = 0; i < 11; i++) { int w = (i + 2) / 2; graphics.fill(-w, -6 + i, w + 1, -5 + i, PALE); }
        for (int i = 0; i < 8; i++) { int w = i / 2; graphics.fill(-w, -4 + i, w + 1, -3 + i, MISSING); }
        pose.popPose();
    }

    /** A one-pixel line, clipped to the map first so a far waypoint costs no more than one across the map. */
    private void line(GuiGraphics graphics, double x0, double y0, double x1, double y1, int colour) {
        double t0 = 0, t1 = 1, dx = x1 - x0, dy = y1 - y0;
        double[] p = {-dx, dx, -dy, dy}, q = {x0 - mapX0, mapX1 - 1 - x0, y0 - mapY0, mapY1 - 1 - y0};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) { if (q[i] < 0) return; continue; }
            double t = q[i] / p[i];
            if (p[i] < 0) t0 = Math.max(t0, t); else t1 = Math.min(t1, t);
        }
        if (t0 > t1) return;
        double ax = x0 + t0 * dx, ay = y0 + t0 * dy, bx = x0 + t1 * dx, by = y0 + t1 * dy;
        int steps = (int) Math.ceil(Math.max(Math.abs(bx - ax), Math.abs(by - ay)));
        for (int s = 0; s <= steps; s++) {
            double f = steps == 0 ? 0 : (double) s / steps;
            int px = (int) Math.floor(ax + (bx - ax) * f), py = (int) Math.floor(ay + (by - ay) * f);
            graphics.fill(px, py, px + 1, py + 1, colour);
        }
    }

    private void renderColumn(GuiGraphics graphics) {
        List<int[]> points = waypoints();
        int rowH = rowHeight(), textW = columnW - 30;
        if (points.isEmpty()) graphics.drawString(font, font.plainSubstrByWidth(I18n.get("gui.skydock.chart_no_waypoints"), columnW), columnX, mapY0 + 2, MUTED, false);
        for (int i = 0; i < points.size(); i++) {
            int[] w = points.get(i);
            String text = I18n.get("gui.skydock.chart_waypoint", i + 1, w[0], w[2], w[1]);
            int y = mapY0 + i * rowH + (rowH - 8) / 2;
            int width = font.width(text);
            if (width <= textW) { graphics.drawString(font, text, columnX, y, INK, false); continue; }
            float scale = Math.max(.6f, (float) textW / width);
            var pose = graphics.pose();
            pose.pushPose(); pose.translate(columnX, y + (8 - 8 * scale) / 2, 0); pose.scale(scale, scale, 1);
            graphics.drawString(font, font.plainSubstrByWidth(text, (int) (textW / scale)), 0, 0, INK, false);
            pose.popPose();
        }
    }

    private int waypointAt(double mouseX, double mouseY) {
        List<int[]> points = waypoints(); int best = -1; double bestDistance = PICK * PICK;
        for (int i = 0; i < points.size(); i++) {
            double dx = screenX(points.get(i)[0] + .5) - mouseX, dy = screenY(points.get(i)[2] + .5) - mouseY, d = dx * dx + dy * dy;
            if (d <= bestDistance) { best = i; bestDistance = d; }
        }
        return best;
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        view = view();
        if (onMap(mouseX, mouseY) && state() != null && view != null) {
            int hit = waypointAt(mouseX, mouseY);
            if (button == 0) { dragging = hit; pressedOnMap = true; panning = false; pressX = mouseX; pressY = mouseY; return true; }
            if (button == 1) { if (hit >= 0) send(ChartNetwork.REMOVE, hit, 0, 0, 0); return true; }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        view = view();
        if (button == 0 && pressedOnMap && view != null) {
            if (dragging < 0 && (panning || Math.abs(mouseX - pressX) >= CLICK_SLOP || Math.abs(mouseY - pressY) >= CLICK_SLOP)) {
                panning = true; panX -= dragX * zoom(); panZ -= dragY * zoom();
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        view = view();
        if (button == 0 && pressedOnMap) {
            if (view == null) { dragging = -1; pressedOnMap = false; panning = false; return true; }
            boolean moved = Math.abs(mouseX - pressX) >= CLICK_SLOP || Math.abs(mouseY - pressY) >= CLICK_SLOP;
            if (dragging >= 0) { if (moved && onMap(mouseX, mouseY)) send(ChartNetwork.MOVE, dragging, worldX(mouseX), 0, worldZ(mouseY)); }
            else if (!panning && !moved && waypoints().size() < Route.MAX_WAYPOINTS) send(ChartNetwork.ADD, 0, worldX(mouseX), 0, worldZ(mouseY));
            dragging = -1; pressedOnMap = false; panning = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && onMap(mouseX, mouseY)) { zoom(scrollY > 0 ? -1 : 1); return true; }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** Frees every tile texture, for leaving the world. */
    public static void releaseTextures() { Textures.releaseAll(); }

    /**
     * One texture per held tile, registered once and refilled in place when its tile changes. The textures outlive the
     * screen, as the tiles do, and go when their tile is dropped, another chart's tiles arrive, or the player leaves the world.
     */
    private static final class Textures {
        private record Entry(DynamicTexture texture, ResourceLocation location, int[] revision) {}
        static final Map<Long, Entry> entries = new HashMap<>();
        private static UUID chart;
        private static int version = Integer.MIN_VALUE;

        static void sync() {
            if (version == ClientCharts.version()) return;
            version = ClientCharts.version();
            UUID now = ClientCharts.chart();
            if (now == null || !now.equals(chart)) { releaseAll(); version = ClientCharts.version(); chart = now; }
            if (now == null) return;
            Set<Long> keys = ClientCharts.keys(now);
            for (Iterator<Map.Entry<Long, Entry>> it = entries.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<Long, Entry> e = it.next();
                if (!keys.contains(e.getKey())) { Minecraft.getInstance().getTextureManager().release(e.getValue().location); it.remove(); }
            }
            for (long key : keys) {
                int revision = ClientCharts.revision(now, key);
                Entry entry = entries.get(key);
                if (entry == null) {
                    DynamicTexture texture = new DynamicTexture(ChartTiles.TILE_PIXELS, ChartTiles.TILE_PIXELS, true);
                    entry = new Entry(texture, Minecraft.getInstance().getTextureManager().register("skydock_chart", texture), new int[] {0});
                    entries.put(key, entry);
                }
                if (entry.revision[0] != revision) { fill(entry.texture, ClientCharts.tile(now, key)); entry.revision[0] = revision; }
            }
        }

        private static void fill(DynamicTexture texture, byte[] colours) {
            NativeImage pixels = texture.getPixels();
            if (pixels == null || colours == null) return;
            for (int z = 0; z < ChartTiles.TILE_PIXELS; z++) for (int x = 0; x < ChartTiles.TILE_PIXELS; x++) {
                int b = colours[z * ChartTiles.TILE_PIXELS + x];
                pixels.setPixelRGBA(x, z, b == 0 ? 0 : MapColor.getColorFromPackedId(b & 0xFF));
            }
            texture.upload();
        }

        static void releaseAll() {
            for (Entry e : entries.values()) Minecraft.getInstance().getTextureManager().release(e.location);
            entries.clear(); chart = null; version = Integer.MIN_VALUE;
        }
    }
}
