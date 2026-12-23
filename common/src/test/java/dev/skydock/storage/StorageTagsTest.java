package dev.skydock.storage;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/** The tags that say which blocks are storage: Skydock loads without any of the mods they name. */
class StorageTagsTest {
    private static final Path TAGS = Path.of("src", "main", "resources", "data", "skydock", "tags"), PARTS = TAGS.resolve("block/storage");

    private static List<JsonElement> values(Path file) throws IOException { return JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonArray("values").asList(); }
    private static String id(JsonElement entry) { return entry.isJsonObject() ? entry.getAsJsonObject().get("id").getAsString() : entry.getAsString(); }
    private static List<Path> parts() throws IOException { try (Stream<Path> files = Files.list(PARTS)) { return files.sorted().toList(); } }

    @Test void everyEntryFromAnotherModIsOptional() throws IOException {
        List<Path> files = new ArrayList<>(parts());
        files.addAll(List.of(TAGS.resolve("block/storage.json"), TAGS.resolve("block/docked_storage.json"), TAGS.resolve("data_component_type/holds_items.json")));
        TreeSet<String> required = new TreeSet<>(); int others = 0;
        for (Path file : files) for (JsonElement entry : values(file)) {
            String id = id(entry), space = id.replace("#", "").split(":")[0];
            if (space.equals("minecraft") || space.equals("skydock")) continue;
            others++;
            if (!entry.isJsonObject() || !entry.getAsJsonObject().has("required") || entry.getAsJsonObject().get("required").getAsBoolean()) required.add(file.getFileName() + ": " + id);
        }
        assertTrue(others > 100, "only " + others + " entries from other mods read");
        assertTrue(required.isEmpty(), "a tag naming a block that is missing does not load at all: " + required);
    }
    @Test void everySubTagIsInTheStorageTag() throws IOException {
        TreeSet<String> listed = new TreeSet<>(), present = new TreeSet<>();
        for (JsonElement entry : values(TAGS.resolve("block/storage.json"))) if (id(entry).startsWith("#skydock:storage/")) listed.add(id(entry).substring("#skydock:storage/".length()));
        for (Path file : parts()) present.add(file.getFileName().toString().replace(".json", ""));
        assertEquals(present, listed);
        for (JsonElement entry : values(TAGS.resolve("block/docked_storage.json"))) assertTrue(present.contains(id(entry).replace("#skydock:storage/", "")), id(entry) + " is storage too");
    }
    @Test void creativeStorageStaysOut() throws IOException {
        // An endless bin beside the dock would pay for any ship.
        for (Path file : parts()) for (JsonElement entry : values(file)) assertFalse(id(entry).contains("creative"), file.getFileName() + ": " + id(entry));
    }
}
