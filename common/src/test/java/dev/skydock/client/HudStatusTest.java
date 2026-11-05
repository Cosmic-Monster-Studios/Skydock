package dev.skydock.client;

import org.junit.jupiter.api.Test;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import static dev.skydock.client.HudStatus.Slot.*;
import static org.junit.jupiter.api.Assertions.*;

class HudStatusTest {
    private static final HudStatus.View VIEW = new HudStatus.View(null, HudStatus.Role.PILOT, null);

    @Test void slotsStackInOrder() {
        EnumMap<HudStatus.Slot, List<String>> lines = new EnumMap<>(HudStatus.Slot.class); lines.put(HINTS, List.of("hints")); lines.put(TITLE, List.of("title")); lines.put(HOLDS, List.of("holds"));
        assertEquals(List.of("title", "holds", "hints"), HudStatus.compose(lines, HudStatus.MAX_LINES));
    }
    @Test void thePanelKeepsSixLinesDroppingTheTitleFirst() {
        EnumMap<HudStatus.Slot, List<String>> lines = new EnumMap<>(HudStatus.Slot.class);
        lines.put(TITLE, List.of("title")); lines.put(BERTH, List.of("b1", "b2")); lines.put(CARGO, List.of("cargo")); lines.put(HOLDS, List.of("holds")); lines.put(HINTS, List.of("h1", "h2"));
        assertEquals(List.of("b1", "b2", "cargo", "holds", "h1", "h2"), HudStatus.compose(lines, 6));
        lines.put(OBSTRUCTION, List.of("blocked"));
        assertEquals(List.of("b1", "b2", "cargo", "holds", "blocked", "h1"), HudStatus.compose(lines, 6));
    }
    @Test void aShortScreenDropsTheTitleThenTheTailOfThePanel() {
        EnumMap<HudStatus.Slot, List<String>> lines = new EnumMap<>(HudStatus.Slot.class);
        lines.put(TITLE, List.of("title")); lines.put(HOLDS, List.of("a", "b")); lines.put(HINTS, List.of("h1", "h2", "h3"));
        assertEquals(List.of("a", "b", "h1", "h2", "h3"), HudStatus.compose(lines, 5));
        assertEquals(List.of("a", "b", "h1"), HudStatus.compose(lines, 3));
        assertEquals(List.of(), HudStatus.compose(lines, 0));
        assertEquals(4, HudStatus.maxLinesAbove(246));
    }
    @Test void anExclusiveProviderReplacesItsSlot() {
        var base = new HudStatus.Provider(0, false, v -> List.of("berth"));
        assertEquals(List.of("lap 2/3"), HudStatus.slotLines(List.of(base, new HudStatus.Provider(100, true, v -> List.of("lap 2/3"))), VIEW));
        assertEquals(List.of("berth"), HudStatus.slotLines(List.of(base, new HudStatus.Provider(100, true, v -> List.of())), VIEW), "an idle exclusive provider yields");
        assertEquals(List.of("b", "a"), HudStatus.slotLines(List.of(new HudStatus.Provider(0, false, v -> List.of("a")), new HudStatus.Provider(50, false, v -> List.of("b"))), VIEW));
    }
    @Test void defaultsRegisterOnceWhateverElseIsRegistered() {
        HudStatus.register(TITLE, 100, false, v -> List.of("plan 2"));
        HudStatus.registerDefaults();
        int titles = HudStatus.providerCount(TITLE);
        assertTrue(titles >= 2, "the default title joins the earlier provider");
        assertTrue(HudStatus.providerCount(BERTH) >= 1 && HudStatus.providerCount(HOLDS) >= 1);
        HudStatus.registerDefaults();
        assertEquals(titles, HudStatus.providerCount(TITLE), "a second call adds nothing");
    }
    @Test void theHighestAlertWins() {
        HudStatus.Alerts landed = v -> Optional.of(new HudStatus.Alert(HudStatus.LANDED, "landed", HudStatus.AMBER)), none = v -> Optional.empty(),
                collision = v -> Optional.of(new HudStatus.Alert(HudStatus.COLLISION, "terrain", HudStatus.RED));
        assertEquals(HudStatus.COLLISION, HudStatus.highest(List.of(landed, none, collision), VIEW).orElseThrow().priority());
        assertTrue(HudStatus.highest(List.of(none), VIEW).isEmpty());
    }
    @Test void theTextPanelWrapsClearOfTheCluster() { assertEquals(180, HudStatus.wrapWidth(320, true)); assertEquals(292, HudStatus.wrapWidth(320, false)); }
}
