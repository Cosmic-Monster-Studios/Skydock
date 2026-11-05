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
