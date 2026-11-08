package dev.skydock.engine;

import com.google.gson.JsonParser;
import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The shape maps the slicer writes agree with the design table, and turn with their controller. */
class EngineShapeTest {
    @Test void everyMapMatchesItsDesign() {
        for (EngineDesign d : EngineDesign.ALL) {
            EngineShape shape = EngineShape.of(d);
            assertEquals(d.cells(), shape.cells().size(), d.id());
            assertEquals(1, shape.counts().get(EngineShape.Role.CONTROLLER), d.id());
            assertEquals(BlockPos.ZERO, shape.controller().offset(), d.id());
            for (EngineShape.Cell c : shape.cells()) {
                assertTrue(c.offset().getZ() <= 0 && c.offset().getZ() > -d.length(), d.id() + " " + c.index());
                assertTrue(c.offset().getY() >= 0 && c.offset().getY() < d.height(), d.id() + " " + c.index());
                assertTrue(Math.abs(c.offset().getX()) <= d.width() / 2, d.id() + " " + c.index());
                if (c.role() == EngineShape.Role.OUTLET) assertEquals(1 - d.length(), c.offset().getZ(), d.id() + " outlet on the north face");
                assertTrue(c.boxes().size() <= 8);
                c.boxes().forEach(b -> assertTrue(b.minX >= 0 && b.maxX <= 1 && b.minY >= 0 && b.maxY <= 1 && b.minZ >= 0 && b.maxZ <= 1, d.id() + " " + c.index()));
            }
            assertTrue(shape.counts().get(EngineShape.Role.OUTLET) > 0 && shape.counts().get(EngineShape.Role.WORKING) > 0, d.id());
            assertEquals(d.cells(), shape.counts().values().stream().mapToInt(Integer::intValue).sum(), d.id());
        }
    }

    @Test void theRoleCountsAreTheSlicersOwn() {
        assertEquals(List.of(38, 6, 2, 1), counts("steam_engine_small"));
        assertEquals(List.of(91, 16, 4, 1), counts("steam_engine_medium"));
        assertEquals(List.of(97, 10, 4, 1), counts("turbine_engine_medium"));
        assertEquals(List.of(211, 25, 4, 1), counts("turbine_engine_large"));
        assertEquals(List.of(253, 17, 3, 1), counts("aether_engine_large"));
    }

    private static List<Integer> counts(String id) {
        var counts = EngineShape.of(EngineDesign.byId(id).orElseThrow()).counts();
        return List.of(EngineShape.Role.values()).stream().map(counts::get).toList();
    }

    @Test void worldPositionsTurnWithTheController() {
        EngineShape shape = EngineShape.of(EngineDesign.byId("steam_engine_small").orElseThrow());
        EngineShape.Cell north = shape.cells().stream().filter(c -> c.offset().equals(new BlockPos(0, 0, -1))).findFirst().orElseThrow();
        BlockPos at = new BlockPos(10, 64, 10);
        assertEquals(new BlockPos(10, 64, 9), shape.world(at, Direction.SOUTH, north));
        assertEquals(new BlockPos(10, 64, 11), shape.world(at, Direction.NORTH, north));
        assertEquals(new BlockPos(9, 64, 10), shape.world(at, Direction.EAST, north));
        assertEquals(new BlockPos(11, 64, 10), shape.world(at, Direction.WEST, north));
        assertEquals(at, shape.world(at, Direction.EAST, shape.controller()));
    }

    @Test void designsMatchTheTable() {
        assertEquals(List.of("steam_engine_small", "steam_engine_medium", "turbine_engine_medium", "turbine_engine_large", "aether_engine_large"),
                EngineDesign.ALL.stream().map(EngineDesign::id).toList());
        row("steam_engine_small", EngineKind.STEAM_SMALL, Era.STEAM, 1, 4, 4, 3, 47, 2.0, .48, 1.10, 2400);
        row("steam_engine_medium", EngineKind.STEAM_MEDIUM, Era.STEAM, 2, 7, 6, 4, 112, 3.5, .50, 1.20, 6000);
        row("turbine_engine_medium", EngineKind.OIL_TURBINE, Era.TURBINE, 1, 7, 5, 4, 112, 4.5, .552, 1.35, 5000);
        row("turbine_engine_large", EngineKind.OIL_TURBINE, Era.TURBINE, 2, 11, 6, 5, 241, 7.0, .58, 1.45, 11000);
        row("aether_engine_large", EngineKind.AETHER_DRIVE, Era.AETHER, 1, 9, 8, 7, 274, 11.0, .624, 1.60, 14000);
        assertEquals("steam_engine_small", EngineDesign.forController(Era.STEAM, 1).id());
        assertEquals("steam_engine_medium", EngineDesign.forController(Era.STEAM, 2).id());
        assertEquals("turbine_engine_medium", EngineDesign.forController(Era.TURBINE, 1).id());
        assertEquals("turbine_engine_large", EngineDesign.forController(Era.TURBINE, 2).id());
        assertEquals("aether_engine_large", EngineDesign.forController(Era.AETHER, 1).id());
        assertNull(EngineDesign.forController(Era.STEAM, 0));
        assertNull(EngineDesign.forController(Era.AETHER, 0));
        assertNull(EngineDesign.forController(Era.AETHER, 2));
        assertEquals(List.of("steam_engine_small", "steam_engine_medium"), EngineDesign.of(Era.STEAM).stream().map(EngineDesign::id).toList());
        assertEquals(List.of("turbine_engine_medium", "turbine_engine_large"), EngineDesign.of(Era.TURBINE).stream().map(EngineDesign::id).toList());
        assertEquals(List.of("aether_engine_large"), EngineDesign.of(Era.AETHER).stream().map(EngineDesign::id).toList());
        assertTrue(EngineDesign.byId("engine").isEmpty());
    }

    private static void row(String id, EngineKind kind, Era era, int formed, int width, int height, int length, int cells,
                            double thrust, double maxSpeed, double fuelEfficiency, double mass) {
        assertEquals(new EngineDesign(id, kind, era, formed, width, height, length, cells, thrust, maxSpeed, fuelEfficiency, mass),
                EngineDesign.byId(id).orElseThrow());
    }

    @Test void parseRejectsAMapWithoutExactlyOneController() {
        String two = """
                {"id": "steam_engine_small", "size": [4, 4, 3], "cells": [
                  {"index": 0, "offset": [0, 0, 0], "role": "controller", "boxes": []},
                  {"index": 1, "offset": [0, 0, -1], "role": "controller", "boxes": [[0, 0, 0, 16, 16, 16]]}]}""";
        String none = """
                {"id": "steam_engine_small", "size": [4, 4, 3], "cells": [
                  {"index": 0, "offset": [0, 0, 0], "role": "casing", "boxes": []}]}""";
        assertThrows(IllegalArgumentException.class, () -> EngineShape.parse(JsonParser.parseString(two).getAsJsonObject()));
        assertThrows(IllegalArgumentException.class, () -> EngineShape.parse(JsonParser.parseString(none).getAsJsonObject()));
        String one = """
                {"id": "steam_engine_small", "size": [4, 4, 3], "cells": [
                  {"index": 0, "offset": [0, 0, 0], "role": "controller", "boxes": [[0, 0, 0, 16, 8, 16]]},
                  {"index": 1, "offset": [0, 0, -1], "role": "outlet", "boxes": []}]}""";
        EngineShape shape = EngineShape.parse(JsonParser.parseString(one).getAsJsonObject());
        assertEquals(0.5, shape.controller().boxes().get(0).maxY);
        assertEquals(EngineShape.Role.OUTLET, shape.cells().get(1).role());
    }
}
