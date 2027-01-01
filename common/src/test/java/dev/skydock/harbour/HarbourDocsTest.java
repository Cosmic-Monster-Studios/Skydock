package dev.skydock.harbour;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/** The sky harbour docs against the harbour's rules: the README section's numbers and order, the shipyard guide, the design notes and the version. */
class HarbourDocsTest {
    private static String read(String path) {
        try { return Files.readString(Path.of("..", path)); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static String section(String text, String heading) {
        int start = text.indexOf("\n" + heading + "\n"); assertTrue(start >= 0, heading);
        int end = text.indexOf("\n#", start + heading.length() + 2);
        return text.substring(start, end < 0 ? text.length() : end);
    }

    @Test void theHarbourSectionStatesEveryRule() {
        String readme = read("README.md"), harbours = section(readme, "### Sky harbors");
        assertTrue(readme.indexOf("### Sky pirates") < readme.indexOf("### Sky harbors"), "after Sky pirates");
        for (String rule : List.of("y = 232", "1,300 blocks", "y = 200", "17 × 17", "within 32 blocks of the pump", "within 32 blocks of the gantry",
                "24,000 ticks", "20 minutes", "4,800 ticks", "at least 2", "1.5×", "up to four", "within 64 blocks of its pad", "16 nearest",
                "6,000 blocks", "five minutes", "512 blocks", "192 blocks", "Oil is bought at the pump", "never sells aether crystals"))
            assertTrue(harbours.contains(rule), rule);
        assertFalse(harbours.contains("cannot be taken back out"), "an Oil Tank drains pumped oil as usual");
        assertTrue(harbours.contains("pumped fuel goes into the ship's stores"));
    }
    @Test void theHarbourParagraphsReadInOrder() {
        String harbours = section(read("README.md"), "### Sky harbors");
        int last = -1;
        for (String opening : List.of("Sky harbors are stations", "A sky harbor's own blocks", "A harbor's Fuel Pump", "A harbor's Repair Gantry",
                "Using a Fuel Pump or the Repair Gantry", "At a harbor master", "A harbor becomes known", "Harbors are safe water")) {
            int at = harbours.indexOf("\n" + opening); assertTrue(at > last, opening); last = at;
        }
    }
    @Test void theShipyardGuideAndDesignNotesKnowHarbours() {
        String shipyard = read("docs/shipyard.md"), cargo = section(shipyard, "## Cargo");
        assertTrue(shipyard.indexOf("## Cargo") < shipyard.indexOf("## Pirates"));
        assertTrue(cargo.toLowerCase(java.util.Locale.ROOT).contains("sky harbor") && cargo.contains("README.md#sky-harbors"), "a harbor paragraph pointing to the README");
        assertTrue(section(shipyard, "## Engines and fuel").contains("into the ship's stores"), "pumped fuel is ordinary fuel aboard");
        assertFalse(read("docs/DESIGN.md").contains("world-generated berths"), "harbours are the world-generated berths");
    }
    @Test void theReadmeNamesThisVersionsJar() {
        Matcher version = Pattern.compile("(?m)^mod_version=(\\S+)$").matcher(read("gradle.properties"));
        assertTrue(version.find()); assertEquals("0.4.0-alpha.26", version.group(1));
        assertTrue(read("README.md").contains("`neoforge/build/libs/skydock-neoforge-" + version.group(1) + ".jar`"));
    }
}
