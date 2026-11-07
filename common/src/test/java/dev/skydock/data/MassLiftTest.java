package dev.skydock.data;

import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The mass file's per-block lift: listed values, the lift cell default, decorations, and whole-file rejection. */
class MassLiftTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    @AfterEach void restoreDefaults() { new MassTable().apply(Map.of(), null, InactiveProfiler.INSTANCE); }

    private static void load(String json) {
        new MassTable().apply(Map.of(Skydock.id("test"), JsonParser.parseString(json)), null, InactiveProfiler.INSTANCE);
    }

    @Test void aListedBlockLiftsItsListedMass() {
        load("{\"lift\": {\"minecraft:white_wool\": 1500}}");
        assertEquals(1500, MassTable.liftOf(Blocks.WHITE_WOOL.defaultBlockState()));
        assertEquals(0, MassTable.liftOf(Blocks.STONE.defaultBlockState()));
    }

    @Test void liftCellsDefaultToLiftPerCellAndDecoratedOnesLiftNothing() {
        load("{\"lift_per_cell\": 1200}");
        assertEquals(1200, MassTable.liftOf(Skydock.id("lift_cell"), true, false));
        assertEquals(0, MassTable.liftOf(Skydock.id("lift_cell"), true, true));
        assertEquals(0, MassTable.liftOf(Skydock.id("helm"), false, false));
    }

    @Test void aListedLiftWinsOverTheLiftCellDefault() {
        load("{\"lift\": {\"minecraft:white_wool\": 1500}}");
        assertEquals(1500, MassTable.liftOf(ResourceLocation.withDefaultNamespace("white_wool"), true, false));
    }

    @Test void aBadLiftEntryRejectsTheWholeFile() {
        for (String bad : List.of("\"minecraft:no_such_block\": 10", "\"minecraft:white_wool\": 0", "\"minecraft:white_wool\": -5",
                "\"minecraft:white_wool\": \"lots\"", "\"minecraft:white_wool\": 2e9")) {
            load("{\"blocks\": {\"minecraft:stone\": 33}, \"lift\": {\"minecraft:glass\": 700, " + bad + "}}");
            assertEquals(10, MassTable.mass(Blocks.STONE.defaultBlockState()), bad);
            assertEquals(0, MassTable.liftOf(Blocks.GLASS.defaultBlockState()), bad);
        }
    }
}
