package dev.skydock.cargo;

import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CrateLootTest {
    private static String crate(String rank) throws IOException { return Files.readString(Path.of("src/main/resources/data/skydock/loot_table/crate/" + rank + ".json")); }

    @Test void cratesFromMateUpCarryChargesAndPlatesAndBrassUpCarryCannons() throws IOException {
        for (String rank : List.of("copper", "brass", "gold", "aether")) {
            assertTrue(crate(rank).contains("\"skydock:aether_charge\""), rank); assertTrue(crate(rank).contains("\"skydock:armour_plate\""), rank);
        }
        for (String rank : List.of("brass", "gold", "aether")) assertTrue(crate(rank).contains("\"skydock:aether_cannon\""), rank);
        for (String id : List.of("aether_cannon", "aether_charge", "armour_plate")) assertFalse(crate("tin").contains("skydock:" + id), "Deckhand crates stay unarmed");
    }
}
