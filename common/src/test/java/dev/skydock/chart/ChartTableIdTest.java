package dev.skydock.chart;

import dev.skydock.ship.Telegraph;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** A chart table mints its chart id once, carries only that id in its dropped item, and keeps its route in its own data. */
class ChartTableIdTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static ChartTableBlockEntity table() { return new ChartTableBlockEntity(BlockEntityType.CHEST, BlockPos.ZERO, Blocks.CHEST.defaultBlockState()); }

    @Test void aTableWithNoIdMintsOneOnceAndKeepsIt() {
        ChartTableBlockEntity t = table(); assertNull(t.chartId());
        UUID id = t.mintChartId(); assertNotNull(id); assertEquals(id, t.mintChartId()); assertEquals(id, t.chartId());
    }
    @Test void theDroppedItemCarriesTheChartAndOnlyTheChart() {
        ChartTableBlockEntity t = table(); UUID id = t.mintChartId(); t.add(new BlockPos(10, 90, 20));
        CompoundTag data = t.collectComponents().get(DataComponents.CUSTOM_DATA).copyTag();
        assertEquals(id, data.getUUID("ChartId")); assertEquals(Set.of("ChartId"), data.getAllKeys());
        ChartTableBlockEntity placed = table(); placed.applyComponents(t.collectComponents(), DataComponentPatch.EMPTY);
        assertEquals(id, placed.chartId()); assertTrue(placed.waypoints().isEmpty());
    }
    @Test void waypointsAndSpeedTravelWithTheTable() {
        ChartTableBlockEntity t = table(); t.mintChartId(); t.add(new BlockPos(1, 80, 2)); t.add(new BlockPos(-300, 120, 900)); t.routeSpeed(Telegraph.FULL);
        ChartTableBlockEntity back = table(); back.loadAdditional(t.saveWithoutMetadata(RegistryAccess.EMPTY), RegistryAccess.EMPTY);
        assertEquals(t.waypoints(), back.waypoints()); assertEquals(Telegraph.FULL, back.routeSpeed()); assertEquals(t.chartId(), back.chartId());
        t.routeSpeed(Telegraph.HALF); assertFalse(t.saveWithoutMetadata(RegistryAccess.EMPTY).contains("RouteSpeed"));
        assertFalse(table().saveWithoutMetadata(RegistryAccess.EMPTY).contains("ChartId"));
        assertEquals(Telegraph.HALF, table().routeSpeed());
    }
    @Test void aDamagedTableLoadsTwelveWaypointsAndARouteSpeed() {
        ListTag list = new ListTag();
        for (int i = 0; i < 20; i++) { CompoundTag w = new CompoundTag(); w.putInt("X", i); w.putInt("Y", 70); w.putInt("Z", -i); list.add(w); }
        list.add(1, new CompoundTag());   // no coordinates: skipped
        CompoundTag tag = new CompoundTag(); tag.put("Waypoints", list); tag.putInt("RouteSpeed", 9); tag.putString("ChartId", "not a uuid");
        ChartTableBlockEntity t = table(); t.loadAdditional(tag, RegistryAccess.EMPTY);
        assertEquals(Route.MAX_WAYPOINTS, t.waypoints().size()); assertEquals(new BlockPos(1, 70, -1), t.waypoints().get(1));
        assertEquals(Telegraph.FULL, t.routeSpeed()); assertNull(t.chartId());
    }
    @Test void editsKeepTheListInBounds() {
        ChartTableBlockEntity t = table();
        for (int i = 0; i < 12; i++) assertTrue(t.add(new BlockPos(i, 70, 0)));
        assertFalse(t.add(new BlockPos(99, 70, 0)));
        assertTrue(t.move(3, -50, 60)); assertEquals(new BlockPos(-50, 70, 60), t.waypoints().get(3)); assertFalse(t.move(12, 0, 0));
        assertTrue(t.raise(0, 64, -64, 320, 20)); assertEquals(134, t.waypoints().get(0).getY());
        assertTrue(t.raise(0, 400, -64, 320, 20)); assertEquals(300, t.waypoints().get(0).getY());
        assertTrue(t.remove(0)); assertEquals(11, t.waypoints().size()); assertFalse(t.remove(-1));
    }
}
