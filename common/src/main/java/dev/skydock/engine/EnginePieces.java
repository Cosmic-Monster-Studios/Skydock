package dev.skydock.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.skydock.block.SkydockBlocks;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** The moving and glowing pieces of every engine, registered as hidden piece blocks {@code <engine id>_<piece>} from the slicer's index. */
public final class EnginePieces {
    private static final Map<String, RegistrySupplier<Block>> PIECES;

    static {
        Map<String, RegistrySupplier<Block>> pieces = new LinkedHashMap<>();
        for (JsonElement e : index().getAsJsonArray("engines")) {
            String engine = e.getAsJsonObject().get("id").getAsString();
            for (JsonElement p : e.getAsJsonObject().getAsJsonArray("pieces")) {
                String id = engine + "_" + p.getAsString();
                pieces.put(id, SkydockBlocks.piece(id));
            }
        }
        PIECES = Collections.unmodifiableMap(pieces);
    }

    private EnginePieces() {}

    /** Registers the pieces; called once before the block registry is filled. */
    public static void init() {}

    /** The piece block {@code <engineId>_<piece>}. */
    public static Block get(String engineId, String piece) {
        RegistrySupplier<Block> block = PIECES.get(engineId + "_" + piece);
        if (block == null) throw new IllegalArgumentException("no engine piece " + engineId + "_" + piece);
        return block.get();
    }

    /** Whether the piece block {@code <engineId>_<piece>} is listed in the slicer's index. */
    public static boolean has(String engineId, String piece) { return PIECES.containsKey(engineId + "_" + piece); }

    private static JsonObject index() {
        try (InputStream in = EnginePieces.class.getResourceAsStream("/skydock/engines/index.json")) {
            if (in == null) throw new IllegalStateException("missing skydock/engines/index.json");
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
