package dev.skydock.block;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import dev.skydock.data.MassTable;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipBlockView;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LiftClusterTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** MassTable.apply is protected, so the rules are loaded the way the reload listener would. */
    private static void load(Map<ResourceLocation, JsonElement> files) {
        try {
            Method apply = MassTable.class.getDeclaredMethod("apply", Map.class, ResourceManager.class, ProfilerFiller.class);
            apply.setAccessible(true);
            apply.invoke(new MassTable(), files, null, InactiveProfiler.INSTANCE);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    @Test void aClusterShowsWhatItsBlocksLift() {
        load(Map.of(Skydock.id("test"), JsonParser.parseString("{\"lift\": {\"minecraft:white_wool\": 1500}}")));
        try {
            Ship ship = new Ship();
            ship.blocks.put(new BlockPos(0, 0, 0), Blocks.WHITE_WOOL.defaultBlockState());
            ship.blocks.put(new BlockPos(1, 0, 0), Blocks.WHITE_WOOL.defaultBlockState());
            ship.blocks.put(new BlockPos(2, 0, 0), Blocks.STONE.defaultBlockState());
            assertEquals(3000, LiftCellBlock.clusterLift(new ShipBlockView(ship), Set.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0), new BlockPos(2, 0, 0))));
        } finally {
            load(Map.of());
        }
    }
}
