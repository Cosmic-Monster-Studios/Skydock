package dev.skydock.client;

import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Ship;
import dev.skydock.ship.Telegraph;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GaugeClusterTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /**
     * Advances of the vanilla default font's ASCII page, worked out as its bitmap provider does: a glyph's width is its rightmost
     * opaque column plus one, its advance one more; the space is 4 (font/include/space.json).
     */
    private static int[] asciiAdvances() throws java.io.IOException {
        try (var in = GaugeClusterTest.class.getResourceAsStream("/assets/minecraft/textures/font/ascii.png")) {
            assertNotNull(in, "the vanilla font page is on the test classpath");
            java.awt.image.BufferedImage page = javax.imageio.ImageIO.read(in);
            int cell = page.getWidth() / 16;
            int[] advances = new int[128];
            for (int c = 33; c < 127; c++) {
                int x0 = c % 16 * cell, y0 = c / 16 * cell, width = 0;
                for (int x = 0; x < cell; x++) for (int y = 0; y < cell; y++) if ((page.getRGB(x0 + x, y0 + y) >>> 24) != 0) width = x + 1;
                advances[c] = width * 8 / cell + 1;
            }
            advances[' '] = 4;
            return advances;
        }
    }
    private static int width(int[] advances, String text) {
        int w = 0;
        for (char c : text.toCharArray()) { assertTrue(c > 31 && c < 127, "ASCII only: " + text); w += advances[c]; }
        return w;
    }
    @Test void everyAlertShowsWholeInTheGauge() throws java.io.IOException {
        int[] advances = asciiAdvances();
        assertEquals(6, advances['T']); assertEquals(4, advances['I']); assertEquals(2, advances['.']);
        com.google.gson.JsonObject lang = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
        for (String key : java.util.List.of("hud.skydock.alert_landed", "hud.skydock.alert_ramp"))
            assertTrue(width(advances, lang.get(key).getAsString()) <= GaugeCluster.TEXT_WIDTH, key);
        // Every time the look-ahead can show, from 0.0 to its horizon, formatted as CollisionForecast formats it.
        double horizon = CollisionForecast.SAMPLES * CollisionForecast.STEP_TICKS / 20.0;
        for (String key : java.util.List.of("hud.skydock.alert_terrain", "hud.skydock.alert_ship"))
            for (int tenths = 0; tenths <= Math.round(horizon * 10); tenths++) {
                String text = String.format(java.util.Locale.ROOT, lang.get(key).getAsString(), String.format(java.util.Locale.ROOT, "%.1f", tenths / 10.0));
                assertTrue(width(advances, text) <= GaugeCluster.TEXT_WIDTH, text + " is " + width(advances, text) + " px");
            }
    }

    @Test void everyPirateAlertShowsWholeOnTwoSmallLines() throws java.io.IOException {
        int[] advances = asciiAdvances();
        com.google.gson.JsonObject lang = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
        // every name a pirate flies under: a steam twin flies under its original's (NpcShips.prototype)
        java.util.List<String> names = new java.util.ArrayList<>();
        try (var patterns = java.nio.file.Files.list(java.nio.file.Path.of("src/main/resources/data/skydock/skydock_patterns"))) {
            for (java.nio.file.Path file : patterns.filter(f -> f.getFileName().toString().startsWith("pirate_")).toList()) {
                com.google.gson.JsonObject pattern = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
                if (!pattern.has("steam_twin_of")) names.add(lang.get(pattern.get("name").getAsString()).getAsString());
            }
        }
        assertTrue(names.containsAll(java.util.List.of("Magpie", "Black Kestrel", "Grim Albatross", "Leviathan")), names.toString());
        String format = lang.get("hud.skydock.alert_pirate").getAsString();
        java.util.function.ToIntFunction<String> w = t -> width(advances, t);
        for (String name : names) for (long metres = 0; metres <= PirateHud.RANGE; metres++) for (int yaw = 0; yaw < 360; yaw += 45) {
            String point = dev.skydock.ship.Navigation.compass(yaw);
            String text = String.format(java.util.Locale.ROOT, format, name, metres, point);
            assertTrue(GaugeCluster.small(text, w));
            java.util.List<String> lines = GaugeCluster.alertLines(text, w);
            assertEquals(java.util.List.of("PIRATE " + name, metres + "m " + point), lines, "name, distance and compass point, nothing cut");
            for (String line : lines) assertTrue(width(advances, line) * GaugeCluster.ALERT_SCALE <= GaugeCluster.TEXT_WIDTH, line + " is too wide");
        }
    }
    @Test void theLowFuelAlertShowsWholeOnTwoSmallLines() throws java.io.IOException {
        int[] advances = asciiAdvances();
        com.google.gson.JsonObject lang = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
        String format = lang.get("hud.skydock.alert_low_fuel").getAsString();
        // the dot, degree sign and delta are not on the ASCII page: each is measured as a wide '@'
        java.util.function.ToIntFunction<String> w = t -> width(advances, t.replace('·', '@').replace('°', '@').replace('Δ', '@'));
        for (long metres : new long[] {0, 9, 99, 999, 9_999, 99_999}) for (int bearing : new int[] {0, 45, 188, 359}) for (long dy : new long[] {0, -9, 99, -320}) {
            String text = String.format(java.util.Locale.ROOT, format, metres, bearing, dev.skydock.ship.Navigation.compass(bearing), String.format(java.util.Locale.ROOT, "%+d", dy));
            java.util.List<String> lines = GaugeCluster.alertLines(text, w);
            assertEquals(2, lines.size(), text);
            assertEquals(text.replace("\n", "|"), String.join("|", lines), "distance, bearing and height, nothing cut");
            for (String line : lines) assertTrue(w.applyAsInt(line) * GaugeCluster.ALERT_SCALE <= GaugeCluster.TEXT_WIDTH, line + " is too wide");
        }
    }
    @Test void anAlertWithoutABreakWrapsAtSpacesWhenTooWide() {
        assertEquals(java.util.List.of("a".repeat(60) + " " + "b".repeat(50), "c".repeat(20)),
                GaugeCluster.alertLines("a".repeat(60) + " " + "b".repeat(50) + " " + "c".repeat(20), String::length));
    }
    @Test void anAlertThatFitsStaysOneFullSizeLine() {
        assertEquals(java.util.List.of("SHIP 1.2s"), GaugeCluster.alertLines("SHIP 1.2s", String::length)); assertFalse(GaugeCluster.small("SHIP 1.2s", String::length));
        java.util.List<String> cut = GaugeCluster.alertLines("x".repeat(300), String::length);
        assertEquals(1, cut.size()); assertEquals((int) (GaugeCluster.TEXT_WIDTH / GaugeCluster.ALERT_SCALE), cut.get(0).length(), "one word too long is cut, never drawn past the bezel");
        assertEquals(java.util.List.of("SHIP", "1.2s"), GaugeCluster.alertLines("SHIP\n1.2s", String::length), "a break asks for two small lines");
    }

    @Test void theClusterSitsCentredAtTheRightEdge() { assertArrayEquals(new int[] {750, 176}, GaugeCluster.origin(854, 480, false, 60)); }
    @Test void aSidebarMovesItLeftBelowThePanel() {
        assertArrayEquals(new int[] {8, 64}, GaugeCluster.origin(854, 480, true, 60));
        assertArrayEquals(new int[] {8, 304}, GaugeCluster.origin(854, 480, true, 400), "a panel that cannot fit leaves the cluster at the chat margin; the render drops lines first");
        assertArrayEquals(new int[] {750, 176}, GaugeCluster.origin(854, 480, false, 400), "the right edge ignores the panel");
    }
    @Test void aShortScreenCutsThePanelSoTheClusterFitsBelowIt() {
        int lines = HudStatus.maxLinesAbove(246), bottom = 14 + lines * HudStatus.ROW;
        assertTrue(lines < HudStatus.MAX_LINES);
        assertEquals(bottom + 4, GaugeCluster.origin(325, 246, true, bottom)[1]);
        assertTrue(GaugeCluster.origin(325, 246, true, bottom)[1] + GaugeCluster.H <= 246 - 48, "clear of the chat");
        assertTrue(14 + (lines + 1) * HudStatus.ROW + 4 > GaugeCluster.lowestY(246), "one more line would not fit");
    }
    @Test void theClusterNeverRisesOverThePanelOnTheLeft() {
        for (int h = 100; h <= 1000; h += 7) {
            int lines = HudStatus.maxLinesAbove(h), bottom = lines == 0 ? 8 : 14 + lines * HudStatus.ROW;
            assertTrue(GaugeCluster.origin(854, h, true, bottom)[1] >= bottom + 4 || bottom + 4 > GaugeCluster.lowestY(h), "height " + h);
            assertTrue(GaugeCluster.origin(854, h, true, bottom)[1] >= GaugeCluster.MARGIN);
        }
        assertEquals(6, HudStatus.maxLinesAbove(985));
        assertEquals(0, HudStatus.maxLinesAbove(150));
        assertArrayEquals(new int[] {8, 8}, GaugeCluster.origin(854, 150, true, 8));
    }
    @Test void aTeamColouredSidebarAlsoMovesTheCluster() {
        Scoreboard board = new Scoreboard(); PlayerTeam red = board.addPlayerTeam("red"); red.setColor(ChatFormatting.RED);
        assertFalse(GaugeCluster.sidebarShown(board, red));
        Objective o = board.addObjective("o", ObjectiveCriteria.DUMMY, Component.literal("o"), ObjectiveCriteria.RenderType.INTEGER, false, null);
        board.setDisplayObjective(DisplaySlot.TEAM_RED, o); assertTrue(GaugeCluster.sidebarShown(board, red)); assertFalse(GaugeCluster.sidebarShown(board, null));
        board.setDisplayObjective(DisplaySlot.SIDEBAR, o); assertTrue(GaugeCluster.sidebarShown(board, null));
    }
    @Test void theDialNamesWhatDrivesTheShip() {
        Ship s = new Ship(); s.engines = 2; s.endurance = 0; assertEquals("hud.skydock.dial_no_fuel", GaugeCluster.dialLabel(s));
        s.endurance = DriveTelemetry.NO_ENGINES; assertNull(GaugeCluster.dialLabel(s), "not measured yet");
        s.endurance = 600; assertNull(GaugeCluster.dialLabel(s));
        s.cruise = true; assertEquals("hud.skydock.dial_cruise", GaugeCluster.dialLabel(s)); s.cruise = false;
        s.autopilotMode = 1; assertEquals("hud.skydock.dial_glide", GaugeCluster.dialLabel(s));
        s.autopilotMode = 2; assertEquals("hud.skydock.dial_route", GaugeCluster.dialLabel(s));
    }
    @Test void theFuelBarIsFullAtTwentyMinutes() {
        assertEquals(1, GaugeCluster.fuelFraction(1200)); assertEquals(1, GaugeCluster.fuelFraction(5000)); assertEquals(.5, GaugeCluster.fuelFraction(600));
        assertEquals(0, GaugeCluster.fuelFraction(0)); assertEquals(0, GaugeCluster.fuelFraction(DriveTelemetry.NO_ENGINES));
    }
    @Test void timeLeftFollowsTheCurrentPower() {
        assertEquals(600, GaugeCluster.timeLeft(600, 0, false)); assertEquals(1200, GaugeCluster.timeLeft(600, .5, false));
        assertEquals(300, GaugeCluster.timeLeft(600, 1, true)); assertEquals(0, GaugeCluster.timeLeft(DriveTelemetry.NO_ENGINES, .5, false));
        assertEquals("0:00", GaugeCluster.clock(0)); assertEquals("1:05", GaugeCluster.clock(65)); assertEquals("1:02:05", GaugeCluster.clock(3725));
    }
    @Test void theNeedleSitsOnTheSectorItsOutputMatches() {
        assertEquals(0, GaugeCluster.needle(-1, false), 1e-9); assertEquals(.5 / 6, GaugeCluster.needle(-.5, false), 1e-9);
        assertEquals(1.5 / 6, GaugeCluster.needle(0, false), 1e-9); assertEquals(2.5 / 6, GaugeCluster.needle(.25, false), 1e-9);
        assertEquals(3.5 / 6, GaugeCluster.needle(.5, false), 1e-9); assertEquals(4.5 / 6, GaugeCluster.needle(1, false), 1e-9);
        assertEquals(5.5 / 6, GaugeCluster.needle(1, true), 1e-9); assertEquals(2 / 6.0, GaugeCluster.needle(.125, false), 1e-9);
        assertEquals(4.5 / 6, GaugeCluster.needle(3, false), 1e-9);
    }
    @Test void theClusterReadsFlankFromTheSyncedDrive() {
        Ship s = new Ship(); s.telegraph = Telegraph.FLANK; s.output = 1;
        assertTrue(GaugeCluster.overdriven(s)); assertEquals(5.5 / 6, GaugeCluster.needle(s.output, GaugeCluster.overdriven(s)), 1e-9);
        s.output = -.5; assertFalse(GaugeCluster.overdriven(s), "driving astern under a held S");
        s.output = 1; s.cruise = true; assertFalse(GaugeCluster.overdriven(s));
        s.cruise = false; s.telegraph = Telegraph.FULL; assertFalse(GaugeCluster.overdriven(s));
    }
}
