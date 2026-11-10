package dev.skydock.ship;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import static org.junit.jupiter.api.Assertions.*;

class GardensTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static final Predicate<BlockState> CROPS = s -> s.is(Blocks.WHEAT) || s.is(Blocks.NETHER_WART);
    private static BlockState wheat(int age) { return ((CropBlock) Blocks.WHEAT).getStateForAge(age); }
    private static Ship hull(Map<BlockPos, BlockState> cells) { Ship ship = new Ship(); ship.blocks.putAll(cells); return ship; }
    /** A stand-in random tick: records the cell and ages a crop by one. */
    private static Consumer<BlockPos> ager(Map<BlockPos, BlockState> yard, List<BlockPos> ticked) {
        return p -> { ticked.add(p); if (yard.get(p).getBlock() instanceof CropBlock crop) yard.put(p, crop.getStateForAge(crop.getAge(yard.get(p)) + 1)); };
    }
    
    @Test void eligibleOnlyForTaggedCropsStillGrowing() {
        assertTrue(Gardens.eligible(wheat(0), CROPS));
        assertFalse(Gardens.eligible(wheat(7), CROPS), "a ripe crop has nothing left to grow");
        assertFalse(Gardens.eligible(Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, 3), CROPS));
        assertFalse(Gardens.eligible(Blocks.FARMLAND.defaultBlockState(), CROPS), "farmland random-ticks in the world but is no garden block");
        assertFalse(Gardens.eligible(Blocks.STONE.defaultBlockState(), s -> true), "a tagged block that never random-ticks");
    }
    @Test void blocksThatGrowIntoOtherCellsNeverTickEvenWhenTagged() {
        for (Block b : List.of(Blocks.MELON_STEM, Blocks.OAK_SAPLING, Blocks.SUGAR_CANE, Blocks.BAMBOO, Blocks.PITCHER_CROP, Blocks.KELP, Blocks.BUDDING_AMETHYST))
            assertFalse(Gardens.eligible(b.defaultBlockState(), s -> true), b + " grows into another cell");
        for (Block b : List.of(Blocks.TORCHFLOWER_CROP, Blocks.NETHER_WART, Blocks.SWEET_BERRY_BUSH))
            assertTrue(Gardens.eligible(b.defaultBlockState(), s -> true), b + " grows in place");
    }
    @Test void drawsAverageVanillasRandomTickRate() {
        RandomSource random = RandomSource.create(20261104L); long total = 0;
        for (int i = 0; i < 200_000; i++) { int n = Gardens.draws(random, 3); assertTrue(n == 0 || n == 1); total += n; }
        assertEquals(3 * 200 / 4096.0, total / 200_000.0, .003, "randomTickSpeed x 200 / 4096 per pass");
        total = 0;
        for (int i = 0; i < 10_000; i++) { int n = Gardens.draws(random, 40); assertTrue(n == 1 || n == 2, "mean 1.95"); total += n; }
        assertEquals(40 * 200 / 4096.0, total / 10_000.0, .01, "the mean still holds at randomTickSpeed 40");
    }
    @Test void noRandomTicksMeansNoDrawsAndHugeSpeedsAreCapped() {
        assertEquals(0, Gardens.draws(RandomSource.create(1), 0));
        assertEquals(0, Gardens.draws(RandomSource.create(1), -5));
        assertEquals(2, Gardens.draws(RandomSource.create(1), 100), "above 40, two calls per pass, the budget");
        assertEquals(2, Gardens.draws(RandomSource.create(1), Integer.MAX_VALUE));
    }
    @Test void aGardenPassFallsOnceEveryTenSecondsOnAOnceASecondTick() {
        RandomSource random = RandomSource.create(7);
        for (int s = 0; s < 50; s++) {
            UUID id = new UUID(random.nextLong(), random.nextLong()); int passes = 0;
            for (long tick = 1_000_000; tick < 1_001_000; tick++) if (Gardens.due(tick, id)) {
                passes++;
                assertEquals(0, (tick + Math.floorMod(id.hashCode(), 20)) % 20, "ShipManager.tick reaches Gardens.tick only on the ship's once-a-second tick");
            }
            assertEquals(5, passes, "one pass per 200 ticks");
        }
    }
    @Test void gardenStopsAtTheCellCap() {
        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        for (int i = 0; i < 2_100; i++) blocks.put(new BlockPos(i % 50, 1, i / 50), wheat(0));
        assertEquals(new ArrayList<>(blocks.keySet()).subList(0, 2_048), Gardens.cells(blocks, CROPS));
    }
    @Test void aGardenPassBumpsTheRevisionOnceHoweverManyCellsGrow() {
        Ship ship = hull(Map.of(new BlockPos(0, 1, 0), wheat(0), new BlockPos(1, 1, 0), wheat(0), new BlockPos(2, 1, 0), wheat(2), BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState()));
        Map<BlockPos, BlockState> yard = new HashMap<>(ship.blocks);
        assertEquals(3, Gardens.grow(ship, CROPS, () -> 1, yard::get, ager(yard, new ArrayList<>())));
        assertEquals(1, ship.revision);
        assertEquals(wheat(3), ship.blocks.get(new BlockPos(2, 1, 0)));
        assertEquals(yard, Map.copyOf(ship.blocks), "after a pass the hull map matches the shipyard");
    }
    @Test void nothingGrownMeansNoRevisionBump() {
        Ship ship = hull(Map.of(BlockPos.ZERO, wheat(0)));
        assertEquals(0, Gardens.grow(ship, CROPS, () -> 1, ship.blocks::get, p -> {}));
        assertEquals(0, Gardens.grow(ship, CROPS, () -> 0, ship.blocks::get, p -> fail("no draws, no ticks")));
        assertEquals(0, ship.revision, "an unchanged garden is not re-meshed or resent");
    }
    @Test void onlyGrowingGardenCellsAreTicked() {
        Map<BlockPos, BlockState> cells = new LinkedHashMap<>();
        cells.put(new BlockPos(0, 0, 0), Blocks.FARMLAND.defaultBlockState());
        cells.put(new BlockPos(1, 0, 0), Blocks.COPPER_BLOCK.defaultBlockState());
        cells.put(new BlockPos(2, 0, 0), Blocks.OAK_LEAVES.defaultBlockState());
        cells.put(new BlockPos(3, 0, 0), wheat(7));
        cells.put(new BlockPos(0, 1, 0), wheat(0));
        Ship ship = hull(cells); Map<BlockPos, BlockState> yard = new HashMap<>(cells); List<BlockPos> ticked = new ArrayList<>();
        Gardens.grow(ship, CROPS, () -> 3, yard::get, ager(yard, ticked));
        assertEquals(Set.of(new BlockPos(0, 1, 0)), Set.copyOf(ticked), "farmland, copper, leaves and ripe wheat aboard never tick");
    }
    @Test void ticksStopOnceACellStopsGrowing() {
        Ship ship = hull(Map.of(BlockPos.ZERO, wheat(6))); Map<BlockPos, BlockState> yard = new HashMap<>(ship.blocks); List<BlockPos> ticked = new ArrayList<>();
        Gardens.grow(ship, CROPS, () -> 5, yard::get, ager(yard, ticked));
        assertEquals(1, ticked.size());
    }
    @Test void ripeCropsLeaveTheGarden() {
        Ship ship = hull(Map.of(BlockPos.ZERO, wheat(6))); Map<BlockPos, BlockState> yard = new HashMap<>(ship.blocks);
        assertEquals(List.of(BlockPos.ZERO), ship.gardenCells(CROPS));
        assertEquals(List.of(), ship.gardenCells(s -> false), "the cache is per predicate");
        Gardens.grow(ship, CROPS, () -> 1, yard::get, ager(yard, new ArrayList<>()));
        assertEquals(List.of(), ship.gardenCells(CROPS), "the cache follows the bumped revision");
    }
    @Test void shipGardenTagIsTheSixInPlaceCrops() throws IOException {
        JsonObject tag = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/tags/block/ship_garden.json"))).getAsJsonObject();
        assertFalse(tag.get("replace").getAsBoolean());
        Set<String> values = new HashSet<>(); tag.getAsJsonArray("values").forEach(v -> values.add(v.getAsString()));
        assertEquals(Set.of("minecraft:wheat", "minecraft:carrots", "minecraft:potatoes", "minecraft:beetroots", "minecraft:nether_wart", "minecraft:sweet_berry_bush"), values);
    }
    @Test void theGardenGameruleIsOnByDefault() {
        assertEquals("skydockShipGardens", Gardens.RULE.getId());
        assertTrue(new net.minecraft.world.level.GameRules().getBoolean(Gardens.RULE));
    }
    @Test void theGardenGameruleHasANameAndADescription() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/skydock/lang/en_us.json"))).getAsJsonObject();
        assertTrue(lang.has("gamerule.skydockShipGardens") && lang.has("gamerule.skydockShipGardens.description"));
    }
    @Test void gardensGrowWithinTheAttendRange() {
        assertEquals(ShipSleep.ATTEND_RANGE, Gardens.RANGE, "Gardens.tick reuses the attend check of ShipManager.tick");
    }
}
