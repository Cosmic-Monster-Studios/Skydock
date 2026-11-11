package dev.skydock.race;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class RacePrizesTest {
    static JsonObject read(String path) {
        try { return JsonParser.parseString(Files.readString(Path.of(path))).getAsJsonObject(); }
        catch (IOException ex) { throw new UncheckedIOException(ex); }
    }

    @Test void shippedPrizesNameTheDragonfly() { assertEquals(ResourceLocation.parse("skydock:dragonfly"), RacePrizes.parse(read("src/main/resources/data/skydock/races/prizes.json"))); }
    @Test void aBadPrizesFileIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> RacePrizes.parse(new JsonObject()));
        JsonObject bad = new JsonObject(); bad.addProperty("first_gold", "Not An Id!"); assertThrows(IllegalArgumentException.class, () -> RacePrizes.parse(bad));
        JsonObject number = new JsonObject(); number.addProperty("first_gold", 5); assertThrows(IllegalArgumentException.class, () -> RacePrizes.parse(number));
    }
    @Test void theDefaultIsTheDragonfly() { assertEquals(ResourceLocation.parse("skydock:dragonfly"), RacePrizes.firstGold()); }
}
