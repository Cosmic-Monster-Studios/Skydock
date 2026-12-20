package dev.skydock.client;

import dev.skydock.cargo.CargoNetwork;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** The helm's text panel: slots that features fill with lines, stacked under six lines, plus the alert the gauges show. */
public final class HudStatus {
    public enum Slot { TITLE, BERTH, CARGO, HOLDS, OBSTRUCTION, HINTS }
    public enum Role { PILOT, SEATED, ABOARD }
    public record View(Ship ship, Role role, Minecraft mc) {}
    public record Alert(int priority, String text, int colour) {}
    public interface Lines { List<String> lines(View view); }
    public interface Alerts { Optional<Alert> alert(View view); }
    record Provider(int priority, boolean exclusive, Lines lines) {}

    public static final int MAX_LINES = 6, ROW = 13;
    public static final int COLLISION = 400, PIRATE = 300, LOW_FUEL = 200, RAMP = 150, LANDED = 100;
    public static final int AMBER = 0xFFE8A63A, RED = 0xFFD9573B, TEAL = 0xFF4FA89C;
    private static final Map<Slot, List<Provider>> PROVIDERS = new EnumMap<>(Slot.class);
    private static final List<Alerts> ALERTS = new ArrayList<>();
    private static int panelBottom = 8;
    private static boolean defaultsRegistered;
    // Pose and control data advance on client ticks, so the panel's text is formatted and measured once a tick and reused between frames.
    private record Panel(Ship ship, Role role, int guiWidth, int guiHeight, boolean sidebar, List<String> lines, Set<String> hints, int textWidth) {}
    private static Panel panel;
    private HudStatus() {}

    /** Adds lines to a slot; the highest priority comes first, and an exclusive provider with lines replaces the rest of its slot. */
    public static void register(Slot slot, int priority, boolean exclusive, Lines lines) {
        PROVIDERS.computeIfAbsent(slot, s -> new ArrayList<>()).add(new Provider(priority, exclusive, lines));
    }
    public static void alert(Alerts alerts) { ALERTS.add(alerts); }
    public static Optional<Alert> currentAlert(View view) { return highest(ALERTS, view); }
    /** Where this frame's text panel ends, so the gauges can sit below it. */
    static int providerCount(Slot slot) { return PROVIDERS.getOrDefault(slot, List.of()).size(); }
    static int panelBottom() { return panelBottom; }
    /** How many panel lines leave room for the left-hand gauge cluster below them; the panel drops lines on short screens. */
    static int maxLinesAbove(int guiHeight) {
        return Math.clamp(Math.floorDiv(GaugeCluster.lowestY(guiHeight) - 4 - 14, ROW), 0, MAX_LINES);
    }
    static int wrapWidth(int guiWidth, boolean clusterRight) { return guiWidth - 28 - (clusterRight ? 112 : 0); }

    static List<String> slotLines(List<Provider> providers, View view) {
        List<Provider> sorted = new ArrayList<>(providers);
        sorted.sort(Comparator.comparingInt(Provider::priority).reversed());
        List<String> all = new ArrayList<>();
        for (Provider provider : sorted) {
            List<String> lines = provider.lines().lines(view);
            if (provider.exclusive() && !lines.isEmpty()) return lines;
            all.addAll(lines);
        }
        return all;
    }
    static Optional<Alert> highest(List<Alerts> alerts, View view) {
        Alert best = null;
        for (Alerts source : alerts) {
            Optional<Alert> alert = source.alert(view);
            if (alert.isPresent() && (best == null || alert.get().priority() > best.priority())) best = alert.get();
        }
        return Optional.ofNullable(best);
    }
    /** Stacks the slots in order; over the cap the title goes first, then lines from the end. */
    static List<String> compose(EnumMap<Slot, List<String>> slots, int maxLines) {
        List<String> lines = new ArrayList<>();
        for (Slot slot : Slot.values()) lines.addAll(slots.getOrDefault(slot, List.of()));
        if (lines.size() > maxLines) {
            List<String> title = slots.getOrDefault(Slot.TITLE, List.of());
            lines.removeAll(new ArrayList<>(title));
        }
        return lines.size() > maxLines ? new ArrayList<>(lines.subList(0, maxLines)) : lines;
    }
    private static List<String> wrap(Font font, List<String> parts, String separator, int width) {
        List<String> lines = new ArrayList<>(); String line = "";
        for (String part : parts) {
            String joined = line.isEmpty() ? part : line + separator + part;
            if (!line.isEmpty() && font.width(joined) > width) { lines.add(line); line = part; }
            else line = joined;
        }
        if (!line.isEmpty()) lines.add(line);
        return lines;
    }

    /** Drops the cached panel text; called once every client tick. */
    static void invalidate() { panel = null; }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || mc.level == null || mc.player == null) return;
        Ship piloted = SkydockClient.piloted(), seated = SkydockClient.seatedShip(), ship = piloted != null ? piloted : seated != null ? seated : SkydockClient.aboard();
        if (ship == null) return;
        Role role = ship == piloted ? Role.PILOT : ship == seated ? Role.SEATED : Role.ABOARD;
        View view = new View(ship, role, mc);
        boolean sidebar = GaugeCluster.sidebarShown(mc.level.getScoreboard(), mc.level.getScoreboard().getPlayersTeam(mc.player.getScoreboardName()));
        Panel p = panel;
        if (p == null || p.ship() != ship || p.role() != role || p.guiWidth() != graphics.guiWidth() || p.guiHeight() != graphics.guiHeight() || p.sidebar() != sidebar)
            panel = p = layout(view, mc.font, graphics.guiWidth(), graphics.guiHeight(), sidebar);
        panelBottom = p.lines().isEmpty() ? 8 : 14 + p.lines().size() * ROW;
        if (!p.lines().isEmpty()) {
            graphics.fill(8, 8, p.textWidth() + 20, panelBottom, 0xCC101E28);
            int y = 14;
            for (String line : p.lines()) { graphics.drawString(mc.font, line, 14, y, p.hints().contains(line) ? 0xFFE3E6E8 : 0xFF9AE4D2); y += ROW; }
        }
        GaugeCluster.render(graphics, mc, ship, role, currentAlert(view));
    }
    private static Panel layout(View view, Font font, int guiWidth, int guiHeight, boolean sidebar) {
        int width = wrapWidth(guiWidth, !sidebar);
        EnumMap<Slot, List<String>> slots = new EnumMap<>(Slot.class);
        for (Slot slot : Slot.values()) {
            List<String> parts = slotLines(PROVIDERS.getOrDefault(slot, List.of()), view);
            slots.put(slot, wrap(font, parts, slot == Slot.HINTS ? "  " : "  |  ", width));
        }
        Set<String> hints = new HashSet<>(slots.get(Slot.HINTS));
        List<String> lines = compose(slots, sidebar ? maxLinesAbove(guiHeight) : MAX_LINES);
        int textWidth = 0;
        for (String line : lines) textWidth = Math.max(textWidth, font.width(line));
        return new Panel(view.ship(), view.role(), guiWidth, guiHeight, sidebar, List.copyOf(lines), hints, textWidth);
    }

    private static boolean crew(View view) { return view.role() != Role.ABOARD; }
    public static void registerDefaults() {
        if (defaultsRegistered) return;
        defaultsRegistered = true;
        // An NPC ship's name is a lang key, so a player standing on a pirate's deck reads its name rather than the key.
        register(Slot.TITLE, 0, false, v -> List.of(v.ship().name.isEmpty() ? I18n.get("hud.skydock.title")
                : I18n.get("hud.skydock.title_named", v.ship().kind == dev.skydock.ship.ShipKind.PLAYER ? v.ship().name : I18n.get(v.ship().name))));
        register(Slot.BERTH, 0, false, v -> {
            if (!crew(v) || v.ship().kind != dev.skydock.ship.ShipKind.PLAYER) return List.of();
            // The client knows the ship's reserved berth from its header; show the line only to those flying or seated aboard.
            ShipPose home = v.ship().homePose();
            Navigation.Berth berth = Navigation.berth(v.ship().pose, new Vec3(home.x(), home.y(), home.z()), home.yaw());
            List<String> lines = new ArrayList<>(List.of(I18n.get("hud.skydock.berth", (Object[]) Navigation.berthText(berth))));
            if (Navigation.redockReady(berth, v.ship().velocity.length())) lines.add(I18n.get("hud.skydock.redock_ready"));
            return lines;
        });
        register(Slot.CARGO, 0, false, v -> {
            if (!crew(v)) return List.of();
            Optional<BlockPos> pad = Navigation.nearest(v.ship().pose, ClientCargo.destinations().stream().filter(d -> d.dimension().equals(v.mc().level.dimension())).map(CargoNetwork.Destination::pad).toList());
            if (pad.isEmpty()) return List.of();
            Navigation.Berth cargo = Navigation.berth(v.ship().pose, Vec3.atCenterOf(pad.get()), 0);
            String[] text = Navigation.berthText(cargo);
            return List.of(I18n.get("hud.skydock.cargo", text[0], text[1], Navigation.compass(cargo.bearing()), String.valueOf(Math.abs(Math.round(cargo.dy()))), I18n.get(cargo.dy() < 0 ? "hud.skydock.cargo_below" : "hud.skydock.cargo_above")));
        });
        register(Slot.HOLDS, 0, false, v -> {
            Ship ship = v.ship();
            List<String> lines = new ArrayList<>();
            if (!Double.isNaN(ship.holdAltitude)) lines.add(I18n.get("hud.skydock.alt_hold", String.format(Locale.ROOT, "%.0f", ship.holdAltitude)));
            if (!Double.isNaN(ship.headingLock)) lines.add(I18n.get("hud.skydock.heading_lock", String.format(Locale.ROOT, "%.0f", ship.headingLock)));
            if (ship.cruise) lines.add(I18n.get("hud.skydock.cruise", String.format(Locale.ROOT, "%.1f", ship.cruiseSpeed * 20)));
            return lines;
        });
        register(Slot.OBSTRUCTION, 0, false, v -> v.ship().blocked ? List.of(I18n.get("hud.skydock.obstructed")) : List.of());
        register(Slot.HINTS, 0, false, v -> switch (v.role()) {
            case PILOT -> pilotHints(v);
            case SEATED -> List.of();
            case ABOARD -> List.of(I18n.get("hud.skydock.ctl_walk"), I18n.get("hud.skydock.ctl_cruise", SkydockClient.cruiseKey()));
        });
    }
    private static List<String> pilotHints(View v) {
        List<String> hints = new ArrayList<>(List.of(I18n.get("hud.skydock.ctl_telegraph", SkydockClient.keyLabel(HelmKeys.TELEGRAPH_AHEAD), SkydockClient.keyLabel(HelmKeys.TELEGRAPH_ASTERN)),
                    I18n.get("hud.skydock.ctl_speed", SkydockClient.thrustKeys()), I18n.get("hud.skydock.ctl_turn", SkydockClient.turnKeys()),
                    I18n.get("hud.skydock.ctl_altitude", SkydockClient.altitudeKeys()), I18n.get("hud.skydock.ctl_cruise", SkydockClient.cruiseKey()),
                    I18n.get("hud.skydock.ctl_release", SkydockClient.releaseKey()),
                    ShipCamera.active() ? I18n.get("hud.skydock.ctl_zoom", SkydockClient.keyLabel(v.mc().options.keySprint), SkydockClient.keyLabel(ShipCamera.ZOOM_IN), SkydockClient.keyLabel(ShipCamera.ZOOM_OUT))
                            : I18n.get("hud.skydock.ship_view", SkydockClient.keyLabel(v.mc().options.keyTogglePerspective))));
        if (v.ship().handling().sideNozzles() > 0) {
            hints.add(I18n.get("hud.skydock.ctl_slide", SkydockClient.keyLabel(HelmKeys.SLIDE_LEFT) + "/" + SkydockClient.keyLabel(HelmKeys.SLIDE_RIGHT)));
            var options = v.mc().options;
            boolean sharesKey = options.keyInventory.same(HelmKeys.SLIDE_LEFT) || options.keyInventory.same(HelmKeys.SLIDE_RIGHT);
            if (sharesKey)
                hints.add(I18n.get("hud.skydock.ctl_inventory", SkydockClient.releaseKey()));
        }
        return hints;
    }
}
