package dev.skydock.engine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** An empty-hand use reads an Oil Tank: which oil it holds and how much, or that it is empty. Lava stands in for a fuel oil. */
class OilReadingTest {
    private static final Predicate<Fluid> REAL_TAG = FuelOils.tagged;

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @AfterEach void restore() { FuelOils.tagged = REAL_TAG; FuelOils.use(Map.of()); }

    private static TranslatableContents contents(Component line) { return (TranslatableContents) line.getContents(); }

    @Test void anEmptyTankSaysSoAgainstItsCapacity() {
        TranslatableContents line = contents(OilTankBlock.reading(new FluidTank(OilTankBlockEntity.CAPACITY)));
        assertEquals("message.skydock.oil_tank_empty", line.getKey());
        assertEquals(List.of("32,000"), List.of(line.getArgs()));
    }

    @Test void aTankNamesItsOilAndItsAmountAgainstItsCapacity() {
        FuelOils.tagged = f -> f.isSame(Fluids.LAVA);
        FuelOils.use(Map.of(ResourceLocation.withDefaultNamespace("lava"), 50.0));
        FluidTank tank = new FluidTank(OilTankBlockEntity.CAPACITY);
        tank.fill(Fluids.LAVA, 14_000, false);
        TranslatableContents line = contents(OilTankBlock.reading(tank));
        assertEquals("message.skydock.oil_tank_level", line.getKey());
        assertEquals(List.of(Blocks.LAVA.getName(), "14,000", "32,000"), List.of(line.getArgs()));
    }

    @Test void bothLinesAreInTheLanguageFile() throws IOException {
        try (var in = OilReadingTest.class.getResourceAsStream("/assets/skydock/lang/en_us.json")) {
            assertNotNull(in);
            JsonObject lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("%s: %s / %s mB", lang.get("message.skydock.oil_tank_level").getAsString());
            assertEquals("Empty: 0 / %s mB", lang.get("message.skydock.oil_tank_empty").getAsString());
        }
    }
}
