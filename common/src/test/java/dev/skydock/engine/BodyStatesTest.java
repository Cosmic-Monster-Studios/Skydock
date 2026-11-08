package dev.skydock.engine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.block.Era;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every body cell and facing, and every controller state, has a model that exists; cells turn, collide and outline with their engine. */
class BodyStatesTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/skydock");
    private static final List<String> FACINGS = List.of("north", "east", "south", "west");
    /** Slices are authored facing south; the controller's own model faces north. */
    private static final Map<String, Integer> SLICE_Y = Map.of("south", 0, "west", 90, "north", 180, "east", 270);
    private static final Map<String, Integer> OWN_Y = Map.of("north", 0, "east", 90, "south", 180, "west", 270);
    private static final Map<Era, String> CONTROLLERS = Map.of(Era.STEAM, "steam_engine_controls", Era.TURBINE, "turbine_engine_controls", Era.AETHER, "aether_engine_breech");

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static JsonObject variants(String block) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve("blockstates/" + block + ".json"))).getAsJsonObject().getAsJsonObject("variants");
    }

    private static void modelExists(String model) {
        assertTrue(model.startsWith("skydock:block/"), model);
        assertTrue(Files.isRegularFile(ASSETS.resolve("models/block/" + model.substring("skydock:block/".length()) + ".json")), model + " is missing");
    }

    private static int y(JsonObject variant) {
        return variant.has("y") ? variant.get("y").getAsInt() : 0;
    }

    @Test void everyCellAndFacingHasAModel() throws IOException {
        for (EngineDesign d : EngineDesign.ALL) {
            JsonObject variants = variants(d.id());
            assertEquals(d.cells() * 4, variants.size(), d.id());
            for (int n = 0; n < d.cells(); n++) for (String facing : FACINGS) {
                JsonObject v = variants.getAsJsonObject("cell=" + n + ",facing=" + facing);
                assertTrue(v != null, d.id() + " cell " + n + " " + facing);
                assertEquals("skydock:block/" + d.id() + "/cell_" + n, v.get("model").getAsString());
                assertEquals(SLICE_Y.get(facing), y(v), d.id() + " " + facing);
                modelExists(v.get("model").getAsString());
            }
        }
    }

    @Test void controllersHaveAFormedModelPerDesign() throws IOException {
        for (Era era : Era.values()) {
            String block = CONTROLLERS.get(era);
            JsonObject variants = variants(block);
            assertEquals(4 * 3 * 2, variants.size(), block);
            for (String facing : FACINGS) for (int formed = 0; formed <= 2; formed++) for (boolean lit : new boolean[] {false, true}) {
                JsonObject v = variants.getAsJsonObject("facing=" + facing + ",formed=" + formed + ",lit=" + lit);
                assertTrue(v != null, block + " " + facing + " " + formed + " " + lit);
                EngineDesign design = EngineDesign.forController(era, formed);
                if (design == null) {
                    assertEquals("skydock:block/" + block, v.get("model").getAsString());
                    assertEquals(OWN_Y.get(facing), y(v), block + " " + facing);
                } else {
                    assertEquals("skydock:block/" + design.id() + "/cell_" + EngineShape.of(design).controller().index(), v.get("model").getAsString());
                    assertEquals(SLICE_Y.get(facing), y(v), block + " " + facing);
                }
                modelExists(v.get("model").getAsString());
            }
        }
    }

    @Test void everyPieceInTheIndexHasAStateAndAModel() throws IOException {
        JsonObject index = JsonParser.parseString(Files.readString(Path.of("src/main/resources/skydock/engines/index.json"))).getAsJsonObject();
        assertEquals(EngineDesign.ALL.size(), index.getAsJsonArray("engines").size());
        for (var e : index.getAsJsonArray("engines")) {
            String id = e.getAsJsonObject().get("id").getAsString();
            assertTrue(EngineDesign.byId(id).isPresent(), id);
            for (var p : e.getAsJsonObject().getAsJsonArray("pieces")) {
                String piece = id + "_" + p.getAsString();
                modelExists(variants(piece).getAsJsonObject("").get("model").getAsString());
            }
        }
    }

    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** Assembly, launch, redock and export turn whole hulls: every cell must land where the turned controller expects it. */
    @Test void rotateTurnsTheFacingLikeTheController() {
        assertEquals(Direction.WEST, EngineBodyBlock.turned(Direction.SOUTH, Rotation.CLOCKWISE_90));
        BlockPos controller = new BlockPos(5, 64, -3);
        for (EngineDesign d : EngineDesign.ALL) {
            EngineShape shape = EngineShape.of(d);
            for (Direction facing : HORIZONTAL) for (Rotation r : Rotation.values()) for (EngineShape.Cell cell : shape.cells())
                assertEquals(shape.world(controller, facing, cell).rotate(r), shape.world(controller.rotate(r), EngineBodyBlock.turned(facing, r), cell),
                        d.id() + " " + facing + " " + r + " cell " + cell.index());
        }
    }

    @Test void collisionBoxesTurnWithTheCell() {
        AABB northStrip = new AABB(0, 0, 0, 1, .5, .25);
        assertBox(new AABB(.75, 0, 0, 1, .5, 1), EngineBodyBlock.turn(northStrip, Rotation.CLOCKWISE_90), "a quarter turn moves north to east");
        assertBox(new AABB(0, 0, .75, 1, .5, 1), EngineBodyBlock.turn(northStrip, Rotation.CLOCKWISE_180), "a half turn moves north to south");
        assertBox(new AABB(0, 0, 0, .25, .5, 1), EngineBodyBlock.turn(northStrip, Rotation.COUNTERCLOCKWISE_90), "a quarter turn back moves north to west");
        for (EngineDesign d : EngineDesign.ALL) for (EngineShape.Cell cell : EngineShape.of(d).cells()) {
            assertEquals(cell.boxes(), EngineBodyBlock.collision(cell, Direction.SOUTH), d.id() + " cell " + cell.index() + " south is the map's own frame");
            assertEquals(cell.boxes().size(), EngineBodyBlock.collision(cell, Direction.EAST).size());
        }
    }

    /** The outline is the whole engine, so cells holding only moving or glowing pieces (no collision) can still be aimed at and broken. */
    @Test void everyCellOutlinesTheWholeEngine() {
        for (EngineDesign d : EngineDesign.ALL) {
            EngineShape shape = EngineShape.of(d);
            for (Direction facing : HORIZONTAL) {
                AABB world = null;
                for (EngineShape.Cell cell : shape.cells()) {
                    AABB box = EngineBodyBlock.outline(shape, cell, facing);
                    String at = d.id() + " " + facing + " cell " + cell.index();
                    assertTrue(box.minX <= 0 && box.minY <= 0 && box.minZ <= 0 && box.maxX >= 1 && box.maxY >= 1 && box.maxZ >= 1, at + " holds its cell");
                    boolean across = facing.getAxis() == Direction.Axis.X;
                    assertEquals(across ? d.length() : d.width(), box.getXsize(), 1e-9, at + " x");
                    assertEquals(d.height(), box.getYsize(), 1e-9, at + " y");
                    assertEquals(across ? d.width() : d.length(), box.getZsize(), 1e-9, at + " z");
                    BlockPos pos = shape.world(BlockPos.ZERO, facing, cell);
                    AABB inWorld = box.move(pos.getX(), pos.getY(), pos.getZ());
                    if (world == null) world = inWorld;
                    assertBox(world, inWorld, at + " outlines the same engine");
                }
            }
        }
    }

    private static void assertBox(AABB expected, AABB actual, String message) {
        assertEquals(expected.minX, actual.minX, 1e-9, message); assertEquals(expected.minY, actual.minY, 1e-9, message);
        assertEquals(expected.minZ, actual.minZ, 1e-9, message); assertEquals(expected.maxX, actual.maxX, 1e-9, message);
        assertEquals(expected.maxY, actual.maxY, 1e-9, message); assertEquals(expected.maxZ, actual.maxZ, 1e-9, message);
    }
}
