package dev.skydock.engine;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The cells of one engine design, read from the slicer's classpath map {@code skydock/engines/<id>.json} (not a datapack file:
 * the shape must match the baked cell models). Offsets are controller-relative blocks in the frame where the controller faces
 * south; boxes are the cell's collision in block units.
 */
public record EngineShape(EngineDesign design, List<Cell> cells) {
    public enum Role { CASING, WORKING, OUTLET, CONTROLLER }

    public record Cell(int index, BlockPos offset, Role role, List<AABB> boxes) {}

    private static final Map<String, EngineShape> CACHE = new ConcurrentHashMap<>();

    public EngineShape {
        cells = List.copyOf(cells);
    }

    public static EngineShape of(EngineDesign design) {
        return CACHE.computeIfAbsent(design.id(), EngineShape::load);
    }

    private static EngineShape load(String id) {
        String file = "/skydock/engines/" + id + ".json";
        try (InputStream in = EngineShape.class.getResourceAsStream(file)) {
            if (in == null) throw new IllegalStateException("missing engine shape " + file);
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static EngineShape parse(JsonObject json) {
        String id = json.get("id").getAsString();
        EngineDesign design = EngineDesign.byId(id).orElseThrow(() -> new IllegalArgumentException("unknown engine " + id));
        List<Cell> cells = new ArrayList<>();
        int controllers = 0;
        for (JsonElement e : json.getAsJsonArray("cells")) {
            JsonObject c = e.getAsJsonObject();
            int index = c.get("index").getAsInt();
            if (index != cells.size()) throw new IllegalArgumentException(id + ": cell " + index + " out of order");
            JsonArray o = c.getAsJsonArray("offset");
            BlockPos offset = new BlockPos(o.get(0).getAsInt(), o.get(1).getAsInt(), o.get(2).getAsInt());
            Role role = Role.valueOf(c.get("role").getAsString().toUpperCase(Locale.ROOT));
            if (role == Role.CONTROLLER) {
                controllers++;
                if (!offset.equals(BlockPos.ZERO)) throw new IllegalArgumentException(id + ": the controller cell is not at the origin");
            }
            List<AABB> boxes = new ArrayList<>();
            for (JsonElement b : c.getAsJsonArray("boxes")) {
                JsonArray v = b.getAsJsonArray();
                boxes.add(new AABB(v.get(0).getAsDouble() / 16, v.get(1).getAsDouble() / 16, v.get(2).getAsDouble() / 16,
                        v.get(3).getAsDouble() / 16, v.get(4).getAsDouble() / 16, v.get(5).getAsDouble() / 16));
            }
            cells.add(new Cell(index, offset, role, Collections.unmodifiableList(boxes)));
        }
        if (controllers != 1) throw new IllegalArgumentException(id + ": " + controllers + " controller cells, expected exactly one");
        return new EngineShape(design, cells);
    }

    /** The world position of a cell for a controller at {@code controller} facing {@code facing} (horizontal only). */
    public BlockPos world(BlockPos controller, Direction facing, Cell cell) {
        return controller.offset(cell.offset().rotate(rotation(facing)));
    }

    /** The turn from the shape's frame (controller facing south) to a controller facing {@code facing}. */
    static Rotation rotation(Direction facing) {
        return switch (facing) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException("an engine faces a horizontal direction, not " + facing);
        };
    }

    public Cell controller() {
        for (Cell c : cells) if (c.role() == Role.CONTROLLER) return c;
        throw new IllegalStateException(design.id() + " has no controller cell");
    }

    /** The number of cells of each role, zero for a role the engine lacks. */
    public Map<Role, Integer> counts() {
        Map<Role, Integer> counts = new EnumMap<>(Role.class);
        for (Role r : Role.values()) counts.put(r, 0);
        for (Cell c : cells) counts.merge(c.role(), 1, Integer::sum);
        return counts;
    }
}
