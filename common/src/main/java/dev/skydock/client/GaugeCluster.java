package dev.skydock.client;

import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.Telegraph;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.ToIntFunction;

/** The helm's gauges: telegraph dial, speed, altitude, climb, fuel and a compass tape, in a 96 by 128 cluster. */
public final class GaugeCluster {
    static final int W = 96, H = 128, MARGIN = 8;
    private static final int BRASS = 0xFFC69852, DARK = 0xFF132C31, FACE = 0xFF0C1A1E, TEXT = 0xFFE3E6E8;
    private static final double[] POWERS = {-1, -.5, 0, .25, .5, 1};
    private static final double[] FRACTIONS = {0, .5 / 6, 1.5 / 6, 2.5 / 6, 3.5 / 6, 4.5 / 6};
    private static final double FULL_BAR_SECONDS = 1200, MAX_SPEED = 14, MAX_CLIMB = 6;
    private GaugeCluster() {}

    static int[] origin(int guiWidth, int guiHeight, boolean sidebar, int panelBottom) {
        if (!sidebar) return new int[] {guiWidth - W - MARGIN, (guiHeight - H) / 2};
        int lowest = lowestY(guiHeight);
        return new int[] {MARGIN, panelBottom + 4 <= lowest ? panelBottom + 4 : Math.max(MARGIN, lowest)};
    }
    /** The lowest the cluster may start and still clear the chat margin. */
    static int lowestY(int guiHeight) { return guiHeight - H - 48; }
    /** The sidebar vanilla would draw: the player's team colour slot first, else the plain sidebar. */
    static boolean sidebarShown(Scoreboard scoreboard, PlayerTeam team) {
        DisplaySlot slot = team == null ? null : DisplaySlot.teamColorToSlot(team.getColor());
        return slot != null && scoreboard.getDisplayObjective(slot) != null || scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) != null;
    }
    static String dialLabel(Ship ship) {
        if (ship.engines > 0 && ship.endurance == 0) return "hud.skydock.dial_no_fuel";
        if (ship.autopilotMode == 1) return "hud.skydock.dial_glide";
        if (ship.autopilotMode == 2) return "hud.skydock.dial_route";
        return ship.cruise ? "hud.skydock.dial_cruise" : null;
    }
    public static double fuelFraction(int endurance) { return DriveTelemetry.fuelled(endurance) ? Math.min(1, endurance / FULL_BAR_SECONDS) : 0; }
    /** The share of the dial's arc an output sits at; overdrive pushes the needle on into the FLANK sector. */
    public static double needle(double output, boolean flank) {
        double power = Math.clamp(output, -1, 1), fraction = FRACTIONS[FRACTIONS.length - 1];
        for (int i = 1; i < POWERS.length; i++) if (power <= POWERS[i]) {
            fraction = FRACTIONS[i - 1] + (power - POWERS[i - 1]) / (POWERS[i] - POWERS[i - 1]) * (FRACTIONS[i] - FRACTIONS[i - 1]);
            break;
        }
        return flank && power > 0 ? fraction + power / 6 : fraction;
    }
    /** Whether the ship is in FLANK, as far as a client can tell; it cannot see the pilot's held throttle. */
    static boolean overdriven(Ship ship) { return Telegraph.flank(ship.cruise, (float) Math.signum(ship.output), ship.telegraph); }
    /** Seconds of fuel at the current power, or the full-power endurance while idle. */
    static int timeLeft(int endurance, double output, boolean flank) {
        if (!DriveTelemetry.fuelled(endurance)) return 0;
        double load = Math.abs(output) >= .05 ? Math.abs(output) * (flank ? 2 : 1) : 1;
        return (int) Math.min(DriveTelemetry.NO_ENGINES - 1, Math.round(endurance / load));
    }
    static String clock(int seconds) {
        return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    public static void render(GuiGraphics g, Minecraft mc, Ship ship, HudStatus.Role role, Optional<HudStatus.Alert> alert) {
        boolean sidebar = sidebarShown(mc.level.getScoreboard(), mc.level.getScoreboard().getPlayersTeam(mc.player.getScoreboardName()));
        int[] at = origin(g.guiWidth(), g.guiHeight(), sidebar, HudStatus.panelBottom());
        int x = at[0], y = at[1];
        boolean full = role != HudStatus.Role.ABOARD;
        bezel(g, x, y, W, full ? H : 40);
        double speed = Math.hypot(ship.velocity.x, ship.velocity.z) * 20, climb = ship.velocity.y * 20;
        String speedText = I18n.get("hud.skydock.gauge_speed", String.format(Locale.ROOT, "%.1f", speed));
        if (!full) {
            reading(g, mc, x, y + 5, "hud.skydock.gauge_speed_label", speedText, speed / MAX_SPEED, false);
            altitude(g, mc, ship, x, y + 21, climb);
            return;
        }
        dial(g, mc, ship, alert, x, y);
        // In the dial's top-left corner, clear of its ticks (radius 26 about y + 38) and its centred label.
        NozzleDiagram.render(g, x + 4, y + 4, ship);
        reading(g, mc, x, y + 62, "hud.skydock.gauge_speed_label", speedText, speed / MAX_SPEED, false);
        altitude(g, mc, ship, x, y + 76, climb);
        reading(g, mc, x, y + 86, "hud.skydock.gauge_climb_label", I18n.get("hud.skydock.gauge_climb", String.format(Locale.ROOT, "%+.1f", climb)), climb / MAX_CLIMB, true);
        fuel(g, mc, ship, x, y + 99);
        tape(g, mc, ship, x, y + 114);
    }

    private static void bezel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, BRASS);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, DARK);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, FACE);
    }
    private static void line(GuiGraphics g, double x0, double y0, double x1, double y1, int thick, int colour) {
        int steps = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int px = (int) Math.round(x0 + (x1 - x0) * i / Math.max(1, steps)), py = (int) Math.round(y0 + (y1 - y0) * i / Math.max(1, steps));
            g.fill(px, py, px + thick, py + thick, colour);
        }
    }
    /** The widest centred line, in GUI pixels; longer text is cut to fit. */
    static final int TEXT_WIDTH = W - 8;
    private static void centred(GuiGraphics g, Minecraft mc, String text, int cx, int y, int colour) {
        text = mc.font.plainSubstrByWidth(text, TEXT_WIDTH);
        g.drawString(mc.font, text, cx - mc.font.width(text) / 2, y, colour, false);
    }
    /** The scale of an alert too wide for one full-size line, drawn on one or two lines in the one line's slot under the dial. */
    static final float ALERT_SCALE = .75f;
    /** GUI pixels between the tops of the two small alert lines: a whole scaled line (6.75), so descenders clear the line below. */
    private static final int ALERT_STEP = 7;
    /**
     * An alert as it is drawn: one line at full size when it fits {@link #TEXT_WIDTH} and asks for no break, else (see {@link #small}) at
     * {@link #ALERT_SCALE} on at most two lines: its own, split at its line break, or wrapped at spaces when it has none. Whatever a line
     * still cannot hold is cut.
     */
    static List<String> alertLines(String text, ToIntFunction<String> width) {
        if (!small(text, width)) return List.of(text);
        int wide = (int) (TEXT_WIDTH / ALERT_SCALE);
        List<String> lines = new ArrayList<>();
        int brk = text.indexOf('\n');
        if (brk >= 0) { lines.add(text.substring(0, brk)); lines.add(text.substring(brk + 1).replace('\n', ' ')); }
        else {
            String[] words = text.split(" ");
            StringBuilder first = new StringBuilder(words[0]);
            int i = 1;
            while (i < words.length && width.applyAsInt(first + " " + words[i]) <= wide) first.append(' ').append(words[i++]);
            lines.add(first.toString());
            if (i < words.length) lines.add(String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length)));
        }
        lines.replaceAll(line -> cut(line, width, wide));
        return lines;
    }
    /** Whether an alert is drawn at {@link #ALERT_SCALE}: it asks for a line break, or is too wide for one full-size line. */
    static boolean small(String text, ToIntFunction<String> width) { return text.indexOf('\n') >= 0 || width.applyAsInt(text) > TEXT_WIDTH; }
    private static String cut(String text, ToIntFunction<String> width, int max) {
        while (!text.isEmpty() && width.applyAsInt(text) > max) text = text.substring(0, text.length() - 1);
        return text;
    }
    private static void alert(GuiGraphics g, Minecraft mc, HudStatus.Alert alert, int cx, int y) {
        List<String> lines = alertLines(alert.text(), mc.font::width);
        if (!small(alert.text(), mc.font::width)) { centred(g, mc, lines.get(0), cx, y + 51, alert.colour()); return; }
        // two lines: caps from y + 49, just under the telegraph label's (y + 42 to 48), to about y + 61, just above SPEED's at y + 62
        int top = lines.size() == 1 ? y + 52 : y + 49;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            g.pose().pushPose();
            g.pose().translate(cx, top + i * ALERT_STEP, 0);
            g.pose().scale(ALERT_SCALE, ALERT_SCALE, 1);
            g.drawString(mc.font, line, -mc.font.width(line) / 2, 0, alert.colour(), false);
            g.pose().popPose();
        }
    }
    /** Draws the telegraph dial, its label, the set step and the alert. */
    private static void dial(GuiGraphics g, Minecraft mc, Ship ship, Optional<HudStatus.Alert> alert, int x, int y) {
        String label = dialLabel(ship);
        int cx = x + W / 2, cy = y + 38, radius = 26;
        if (label != null) centred(g, mc, I18n.get(label), cx, y + 4, label.equals("hud.skydock.dial_no_fuel") ? HudStatus.AMBER : HudStatus.TEAL);
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI * (1 - (i + .5) / 6);
            line(g, cx + Math.cos(angle) * (radius - 4), cy - Math.sin(angle) * (radius - 4), cx + Math.cos(angle) * radius, cy - Math.sin(angle) * radius, 1, i == 5 ? HudStatus.AMBER : BRASS);
        }
        double set = Math.PI * (1 - needle(Telegraph.power(ship.telegraph), ship.telegraph == Telegraph.FLANK));
        line(g, cx, cy, cx + Math.cos(set) * (radius - 8), cy - Math.sin(set) * (radius - 8), 2, BRASS);
        double live = Math.PI * (1 - needle(ship.output, overdriven(ship)));
        line(g, cx, cy, cx + Math.cos(live) * (radius - 2), cy - Math.sin(live) * (radius - 2), 1, HudStatus.TEAL);
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, BRASS);
        centred(g, mc, I18n.get(Telegraph.key(ship.telegraph)), cx, y + 42, HudStatus.TEAL);
        alert.ifPresent(a -> alert(g, mc, a, cx, y));
    }
    /** A label, a value and a thin bar; a centred bar for signed readings. */
    private static void reading(GuiGraphics g, Minecraft mc, int x, int y, String labelKey, String value, double share, boolean signed) {
        g.drawString(mc.font, I18n.get(labelKey), x + 6, y, BRASS, false);
        g.drawString(mc.font, value, x + W - 6 - mc.font.width(value), y, TEXT, false);
        int left = x + 6, right = x + W - 6, top = y + 9;
        g.fill(left, top, right, top + 3, DARK);
        double span = right - left;
        if (signed) {
            int mid = left + (int) (span / 2), end = mid + (int) Math.round(Math.clamp(share, -1, 1) * span / 2);
            g.fill(Math.min(mid, end), top, Math.max(mid, end), top + 3, HudStatus.TEAL);
            g.fill(mid, top - 1, mid + 1, top + 4, BRASS);
        } else g.fill(left, top, left + (int) Math.round(Math.clamp(share, 0, 1) * span), top + 3, HudStatus.TEAL);
    }
    private static void altitude(GuiGraphics g, Minecraft mc, Ship ship, int x, int y, double climb) {
        String text = I18n.get("hud.skydock.gauge_altitude", String.format(Locale.ROOT, "%.0f", ship.pose.y()));
        g.drawString(mc.font, text, x + 6, y, TEXT, false);
        int ax = x + W - 12, dir = climb > .3 ? -1 : climb < -.3 ? 1 : 0;
        if (dir == 0) { g.fill(ax - 3, y + 3, ax + 4, y + 5, BRASS); return; }
        for (int i = 0; i < 4; i++) {
            int rowY = y + (dir < 0 ? i : 7 - i);
            g.fill(ax - i, rowY, ax + i + 1, rowY + 1, HudStatus.TEAL);
        }
    }
    private static void fuel(GuiGraphics g, Minecraft mc, Ship ship, int x, int y) {
        g.drawString(mc.font, I18n.get("hud.skydock.gauge_fuel_label"), x + 6, y, BRASS, false);
        String value = DriveTelemetry.fuelled(ship.endurance) ? I18n.get("hud.skydock.gauge_fuel", clock(timeLeft(ship.endurance, ship.output, overdriven(ship))))
                : ship.engines == 0 ? I18n.get("hud.skydock.gauge_no_engines") : "";
        g.drawString(mc.font, value, x + W - 6 - mc.font.width(value), y, ship.engines > 0 && ship.endurance == 0 ? HudStatus.AMBER : TEXT, false);
        int left = x + 6, right = x + W - 6, top = y + 9;
        g.fill(left, top, right, top + 3, DARK);
        double share = fuelFraction(ship.endurance);
        g.fill(left, top, left + (int) Math.round(share * (right - left)), top + 3, share < .15 ? HudStatus.AMBER : HudStatus.TEAL);
    }
    private static void tape(GuiGraphics g, Minecraft mc, Ship ship, int x, int y) {
        double heading = Math.floorMod(Math.round(ship.pose.yaw()), 360);
        int left = x + 5, right = x + W - 5, mid = (left + right) / 2;
        g.fill(left, y, right, y + 9, DARK);
        g.enableScissor(left, y, right, y + 9);
        for (int bearing = -90; bearing <= 90; bearing += 45) {
            double mark = Math.round(heading / 45) * 45 + bearing, offset = mark - heading;
            int px = mid + (int) Math.round(offset * (right - left) / 100.0);
            String name = Navigation.compass(Math.floorMod((long) mark, 360L));
            g.drawString(mc.font, name, px - mc.font.width(name) / 2, y + 1, name.length() == 1 ? TEXT : BRASS, false);
        }
        g.disableScissor();
        g.fill(mid, y, mid + 1, y + 2, HudStatus.AMBER);
    }
}
