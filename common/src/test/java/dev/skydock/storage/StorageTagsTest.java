package dev.skydock.storage;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/** The tags that say which blocks are storage: Skydock loads without any of the mods they name. */
class StorageTagsTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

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
    /** Bees, sherds and a banner's pattern would be gone for good: the ship gets the plain block. */
    @Test void aHiveWithBeesAPotWithSherdsAndAPatternedBannerAreNeverMaterial() throws IOException {
        List<String> holding = values(TAGS.resolve("data_component_type/holds_items.json")).stream().map(StorageTagsTest::id).toList();
        Predicate<DataComponentType<?>> holds = type -> holding.contains(String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)));
        ItemStack hive = new ItemStack(Items.BEEHIVE), pot = new ItemStack(Items.DECORATED_POT), banner = new ItemStack(Items.WHITE_BANNER);
        for (ItemStack plain : List.of(hive, pot, banner)) assertTrue(Stores.usable(plain, plain.getItem(), holds), "a plain " + plain);
        hive.set(DataComponents.BEES, List.of(BeehiveBlockEntity.Occupant.create(0)));
        pot.set(DataComponents.POT_DECORATIONS, new PotDecorations(Optional.of(Items.ANGLER_POTTERY_SHERD), Optional.empty(), Optional.empty(), Optional.empty()));
        banner.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(List.of(new BannerPatternLayers.Layer(Holder.direct(new BannerPattern(ResourceLocation.parse("minecraft:creeper"), "creeper")), DyeColor.BLACK))));
        for (ItemStack worth : List.of(hive, pot, banner)) assertFalse(Stores.usable(worth, worth.getItem(), holds), String.valueOf(worth));
    }
    @Test void creativeStorageStaysOut() throws IOException {
        // An endless bin beside the dock would pay for any ship.
        for (Path file : parts()) for (JsonElement entry : values(file)) assertFalse(id(entry).contains("creative"), file.getFileName() + ": " + id(entry));
    }
}
