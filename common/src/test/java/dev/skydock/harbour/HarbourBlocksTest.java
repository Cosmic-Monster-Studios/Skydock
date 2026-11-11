package dev.skydock.harbour;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** The harbour's own blocks ship as world furniture: unbreakable, uncrafted, never flown, each with a model and a name. */
class HarbourBlocksTest {
    private static final String RES = "src/main/resources";
    private static final List<String> IDS = List.of("harbour_master", "fuel_pump", "repair_gantry", "harbour_beacon", "harbour_balloon");
    private static final Set<String> TURNED = Set.of("harbour_master", "fuel_pump", "repair_gantry");

    private static JsonObject json(String path) {
        try { return JsonParser.parseString(Files.readString(Path.of(RES, path))).getAsJsonObject(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static Set<String> values(String path) {
        Set<String> out = new HashSet<>();
        for (var v : json(path).getAsJsonArray("values")) out.add(v.getAsString());
        return out;
    }

    @Test void harbourBlocksCannotFlyAboardShips() {
        Set<String> forbidden = values("data/skydock/tags/block/forbidden.json");
        for (String id : IDS) assertTrue(forbidden.contains("skydock:" + id), id);
        assertTrue(forbidden.contains("skydock:harbour_mooring_post"));
    }
    @Test void harbourBlocksResistTheWither() {
        Set<String> immune = values("data/minecraft/tags/block/wither_immune.json");
        for (String id : IDS) assertTrue(immune.contains("skydock:" + id), id);
        assertTrue(immune.contains("skydock:harbour_mooring_post"));
        assertTrue(immune.contains("skydock:cargo_pod"), "cargo pods stay immune");
        assertFalse(json("data/minecraft/tags/block/wither_immune.json").get("replace").getAsBoolean(), "vanilla's immune blocks stay immune");
    }
    @Test void harbourBlocksDropNothingAndCannotBeCrafted() {
        for (String id : IDS) {
            assertTrue(json("data/skydock/loot_table/blocks/" + id + ".json").getAsJsonArray("pools").isEmpty(), id);
            assertFalse(Files.exists(Path.of(RES, "data/skydock/recipe/" + id + ".json")), id + " has no recipe");
        }
    }
    @Test void harbourBlocksHaveAModelAndAName() {
        JsonObject lang = json("assets/skydock/lang/en_us.json");
        for (String id : IDS) {
            assertTrue(Files.exists(Path.of(RES, "assets/skydock/blockstates/" + id + ".json")), id);
            assertTrue(lang.has("block.skydock." + id), id);
            assertTrue(Files.exists(Path.of(RES, "assets/skydock/models/item/" + id + ".json")), id + " item model");
            Set<String> variants = TURNED.contains(id) ? Set.of("facing=north", "facing=east", "facing=south", "facing=west") : Set.of("");
            assertEquals(variants, json("assets/skydock/blockstates/" + id + ".json").getAsJsonObject("variants").keySet(), id + " variants");
        }
    }
    @SuppressWarnings("unchecked")
    @Test void noMonsterSpawnsOnABalloon() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        // The corner balloons' tops are open sky the deck lamps do not reach, so the balloon itself refuses spawns.
        var field = BlockBehaviour.Properties.class.getDeclaredField("isValidSpawn"); field.setAccessible(true);
        var spawns = (BlockBehaviour.StateArgumentPredicate<EntityType<?>>) field.get(HarbourBalloons.properties());
        for (EntityType<?> type : List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER))
            assertFalse(spawns.test(Blocks.WHITE_WOOL.defaultBlockState(), null, BlockPos.ZERO, type), type.toShortString());
    }
}
