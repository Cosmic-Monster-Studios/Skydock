package dev.skydock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Keeps every player-facing string in en_us.json: referenced keys must exist, and no text may be hard-coded. */
class LangCoverageTest {
    private static final Path MAIN = Path.of("src", "main");
    private static final Pattern KEY = Pattern.compile("\"((?:message|status|error|hud|gui|key)\\.skydock\\.[a-z0-9_.]+|pattern\\.skydock\\.[a-z0-9_]+\\.(?:name|description))\"");
    private static final Pattern LITERAL = Pattern.compile("Component\\.literal\\(|\\btell\\([^,()]+,\\s*\"(?!(?:message|status|error)\\.skydock\\.)");

    /** A British spelling. The texts are in American English; ids keep the spelling they were given, because saved worlds and data packs hold them. */
    private static final Pattern BRITISH = Pattern.compile("(?i)\\b\\w*(?:"
            + "(?:arm|behavi|col|endeav|fav|flav|harb|hon|hum|lab|neighb|od|parl|rum|sav|vap)our|calibre|centr(?:e|ing)|fibre|litre|metre|sabre|theatre"
            + "|(?:apolog|author|custom|equal|initial|local|magnet|material|maxim|memor|minim|neutral|normal|optim|organ|pressur|priorit|random|real|recogn"
            + "|serial|special|stabil|summar|synchron|util|visual|voxel)is(?:e|ed|er|ers|es|ing|ation)\\b|(?:anal|catal|paral)ys(?:e|ed|ing)\\b"
            + "|(?:barrel|bevel|cancel|channel|chisel|dial|fuel|funnel|jewel|label|level|marvel|model|panel|shovel|signal|swivel|travel|tunnel)l(?:ed|er|ers|ing)\\b"
            + "|chequer|defence|draught|grey|kerb|licence|manoeuv|mould|offence|plough|storey|tonne|tyre|whilst|whirrs?\\b)\\w*");

    private static List<Path> sources() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN.resolve("java"))) { return files.filter(p -> p.toString().endsWith(".java")).sorted().toList(); }
    }

    private static JsonObject lang() throws IOException {
        return JsonParser.parseString(Files.readString(MAIN.resolve("resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
    }

    @Test void everyReferencedKeyExists() throws IOException {
        JsonObject lang = lang(); TreeSet<String> missing = new TreeSet<>();
        for (Path source : sources()) {
            Matcher matcher = KEY.matcher(Files.readString(source));
            while (matcher.find()) if (!lang.has(matcher.group(1))) missing.add(matcher.group(1) + "  (" + source.getFileName() + ")");
        }
        assertTrue(missing.isEmpty(), "Keys missing from en_us.json: " + missing);
    }

    /** The dock screen wraps a pattern's description at 110 px and shows three lines; every pattern description must fit them. */
    @Test void everyPatternDescriptionFitsTheDockScreen() throws IOException {
        JsonObject lang = lang(); TreeSet<String> overflowing = new TreeSet<>(); int checked = 0;
        for (String key : lang.keySet()) {
            if (!key.startsWith("pattern.skydock.") || !key.endsWith(".description")) continue;
            checked++;
            int lines = wrappedLines(lang.get(key).getAsString(), 110);
            if (lines > 3) overflowing.add(key + " takes " + lines + " lines");
        }
        assertTrue(checked > 0, "No pattern descriptions found");
        assertTrue(overflowing.isEmpty(), "Descriptions longer than three 110 px lines: " + overflowing);
    }

    /** Greedy word wrap with the default font's advances: most glyphs 6 px, narrower ones as listed in {@link #advance}. */
    private static int wrappedLines(String text, int width) {
        int lines = 1, current = 0;
        for (String word : text.split(" ")) {
            int w = 0;
            for (char c : word.toCharArray()) w += advance(c);
            if (current > 0 && current + 4 + w > width) { lines++; current = w; } else current = current > 0 ? current + 4 + w : w;
        }
        return lines;
    }

    private static int advance(char c) {
        if ("i!.,:;'|".indexOf(c) >= 0) return 2;
        if (c == 'l') return 3;
        if ("It[]".indexOf(c) >= 0) return 4;
        if ("fk()*<>\"{}".indexOf(c) >= 0) return 5;
        return 6;
    }

    /** Assembly failures derive their cancelled/paused status keys from the error key, so each variant must exist. */
    @Test void derivedAssemblyStatusKeysExist() throws IOException {
        JsonObject lang = lang(); TreeSet<String> missing = new TreeSet<>();
        for (String key : lang.keySet()) if (key.startsWith("error.skydock.assembly_")) {
            String suffix = key.substring("error.skydock.".length());
            if (!lang.has("status.skydock.cancelled_" + suffix)) missing.add("status.skydock.cancelled_" + suffix);
        }
        for (String suffix : List.of("assembly_entities", "assembly_ship")) if (!lang.has("status.skydock.paused_" + suffix)) missing.add("status.skydock.paused_" + suffix);
        assertTrue(missing.isEmpty(), "Derived status keys missing: " + missing);
    }

    @Test void gameTextsAreInAmericanEnglish() throws IOException {
        TreeSet<String> british = new TreeSet<>();
        lang().entrySet().forEach(e -> { if (BRITISH.matcher(e.getValue().getAsString()).find()) british.add(e.getKey() + ": " + e.getValue().getAsString()); });
        assertTrue(british.isEmpty(), "British spelling: " + british);
    }

    /** The README and the guides as they are read: code, ids and link targets keep their spelling. */
    @Test void docsAreInAmericanEnglish() throws IOException {
        TreeSet<String> british = new TreeSet<>();
        for (String file : List.of("README.md", "docs/shipyard.md", "docs/DESIGN.md", "assets-source/blockbench/README.md",
                "assets-source/blockbench/engines-multiblock.README.md", "tools/model-assets/README.md")) {
            Matcher matcher = BRITISH.matcher(Files.readString(Path.of("..", file)).replaceAll("(?s)```.*?```|`[^`\n]*`|\\]\\([^)\n]*\\)", " "));
            while (matcher.find()) british.add(file + ": " + matcher.group());
        }
        assertTrue(british.isEmpty(), "British spelling: " + british);
    }

    @Test void noLiteralPlayerText() throws IOException {
        TreeSet<String> offenders = new TreeSet<>();
        for (Path source : sources()) {
            if (source.getFileName().toString().equals("SkydockCommands.java")) continue; // operator diagnostics
            String[] lines = Files.readString(source).split("\n");
            for (int i = 0; i < lines.length; i++) if (LITERAL.matcher(lines[i]).find()) offenders.add(source.getFileName() + ":" + (i + 1) + "  " + lines[i].strip());
        }
        assertTrue(offenders.isEmpty(), "Hard-coded player text: " + offenders);
    }
}
