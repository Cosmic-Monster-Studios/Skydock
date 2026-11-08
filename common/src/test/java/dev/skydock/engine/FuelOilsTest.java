package dev.skydock.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.ToIntBiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fuel oils come from other mods: the table keeps the oils whose fluid is registered, a bad value rejects its whole file, a tank holds
 * one oil at a time and loads safely when its oil's mod is gone, and a turbine burns exactly the oil it uses. Vanilla lava stands in for
 * a tagged oil and water for an untagged fluid; tag membership goes through the test seam, since unit tests bind no tags.
 */
class FuelOilsTest {
    private static final ResourceLocation LAVA = ResourceLocation.withDefaultNamespace("lava");
    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("water");
    private static final EngineDesign MEDIUM = EngineDesign.byId("turbine_engine_medium").orElseThrow();
    private static final Predicate<Fluid> REAL_TAG = FuelOils.tagged;

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @AfterEach void restore() {
        FuelOils.tagged = REAL_TAG;
        FuelOils.use(Map.of());
    }

    private static Map<ResourceLocation, JsonElement> files(String... jsons) {
        Map<ResourceLocation, JsonElement> files = new TreeMap<>();
        for (int i = 0; i < jsons.length; i++) files.put(ResourceLocation.fromNamespaceAndPath("test", "file" + i), JsonParser.parseString(jsons[i]));
        return files;
    }

    /** Lava tagged at 50 ticks per mB, water untagged. */
    private static void lavaOil() {
        FuelOils.tagged = f -> f.isSame(Fluids.LAVA);
        FuelOils.use(Map.of(LAVA, 50.0));
    }

    @Test void parseKeepsUsableFluidsAndSkipsAbsentOnes() {
        Map<ResourceLocation, Double> table = FuelOils.parse(files("{\"fluids\": {\"minecraft:lava\": 50, \"modern_industrialization:diesel\": 50}}"),
                id -> id.equals(LAVA));
        assertEquals(Map.of(LAVA, 50.0), table);
    }

    @Test void aBadValueRejectsTheWholeFile() {
        for (String bad : List.of("0", "-3", "\"lots\"", "\"NaN\"", "\"Infinity\"", "true", "{}", "[]", "null")) {
            List<ResourceLocation> rejected = new ArrayList<>();
            Map<ResourceLocation, Double> table = FuelOils.parse(files("{\"fluids\": {\"minecraft:lava\": 50, \"minecraft:water\": " + bad + "}}"),
                    id -> true, (file, error) -> rejected.add(file));
            assertEquals(Map.of(), table, bad);
            assertEquals(1, rejected.size(), bad + " is logged");
        }
        for (String bad : List.of("{\"fluids\": []}", "{\"fluids\": 5}", "{}", "[]", "{\"fluids\": {\"not an id!\": 5}}")) {
            List<ResourceLocation> rejected = new ArrayList<>();
            assertEquals(Map.of(), FuelOils.parse(files(bad), id -> true, (file, error) -> rejected.add(file)), bad);
            assertEquals(1, rejected.size(), bad + " is logged");
        }
        // A rejected file leaves the others standing.
        assertEquals(Map.of(LAVA, 50.0), FuelOils.parse(files("{\"fluids\": {\"minecraft:lava\": 50}}", "{\"fluids\": {\"minecraft:water\": 0}}"),
                id -> true, (file, error) -> {}));
    }

    @Test void laterFilesOverrideEarlierOnes() {
        assertEquals(Map.of(LAVA, 20.0, WATER, 5.0), FuelOils.parse(files("{\"fluids\": {\"minecraft:lava\": 50, \"minecraft:water\": 5}}",
                "{\"fluids\": {\"minecraft:lava\": 20}}"), id -> true));
    }

    @Test void theTankTakesOnlyOneFuelOilAtATime() {
        FuelOils.tagged = f -> f.isSame(Fluids.LAVA);
        FuelOils.use(Map.of(LAVA, 50.0, WATER, 30.0));
        FluidTank tank = new FluidTank(8000);
        assertEquals(0, tank.fill(Fluids.WATER, 1000, false), "untagged water is no oil");
        assertEquals(0, tank.fill(Fluids.EMPTY, 1000, false));
        assertEquals(8000, tank.fill(Fluids.LAVA, 9000, false));
        assertEquals(8000, tank.amount());
        assertEquals(Fluids.LAVA, tank.fluid());
        assertEquals(0, tank.fill(Fluids.LAVA, 1, false), "full");
        FuelOils.tagged = f -> true;
        assertEquals(500, tank.drain(500, false));
        assertEquals(0, tank.fill(Fluids.WATER, 100, false), "a second oil is refused while lava is in it");
        assertEquals(500, tank.drain(500, true));
        assertEquals(7500, tank.amount(), "a simulated drain changes nothing");
        assertEquals(7500, tank.drain(9000, false));
        assertEquals(Fluids.EMPTY, tank.fluid(), "an emptied tank holds no fluid");
        assertEquals(100, tank.fill(Fluids.WATER, 100, false), "and takes any oil again");
        assertEquals(100, tank.fill(Fluids.FLOWING_WATER, 100, true), "a flowing fluid counts as its source");
    }

    @Test void anUnknownFluidLoadsAsAnEmptyTank() {
        CompoundTag unknown = new CompoundTag();
        CompoundTag fluid = new CompoundTag();
        fluid.putString("Id", "nomod:oil");
        fluid.putInt("Amount", 4000);
        unknown.put("Fluid", fluid);
        FluidTank empty = FluidTank.load(unknown, 8000);
        assertEquals(0, empty.amount());
        assertEquals(Fluids.EMPTY, empty.fluid());

        CompoundTag over = new CompoundTag();
        CompoundTag lava = new CompoundTag();
        lava.putString("Id", "minecraft:lava");
        lava.putInt("Amount", 99999);
        over.put("Fluid", lava);
        FluidTank clamped = FluidTank.load(over, 8000);
        assertEquals(8000, clamped.amount());
        assertEquals(Fluids.LAVA, clamped.fluid());

        CompoundTag bad = new CompoundTag();
        CompoundTag garbage = new CompoundTag();
        garbage.putString("Id", "Not An Id!");
        garbage.putInt("Amount", -5);
        bad.put("Fluid", garbage);
        assertEquals(0, FluidTank.load(bad, 8000).amount());
        assertEquals(0, FluidTank.load(new CompoundTag(), 8000).amount());

        CompoundTag saved = new CompoundTag();
        clamped.save(saved);
        assertEquals(8000, FluidTank.load(saved, 32000).amount(), "a saved tank loads back");
        CompoundTag none = new CompoundTag();
        empty.save(none);
        assertFalse(none.contains("Fluid"), "an empty tank writes nothing");
    }

    @Test void readingInPlaceKeepsTheSameTank() {
        FluidTank tank = new FluidTank(8000);
        CompoundTag tag = new CompoundTag();
        FluidTank.load(new CompoundTag(), 8000).save(tag);
        CompoundTag lava = new CompoundTag();
        lava.putString("Id", "minecraft:lava");
        lava.putInt("Amount", 3000);
        tag.put("Fluid", lava);
        tank.read(tag);
        assertEquals(3000, tank.amount());
        tank.read(new CompoundTag());
        assertEquals(0, tank.amount(), "reading a tag without Fluid empties it");
    }

    @Test void bestIsTheHighestEnergyUsableOil() {
        FuelOils.tagged = f -> true;
        FuelOils.use(Map.of(LAVA, 50.0, WATER, 30.0));
        assertEquals(Optional.of(Fluids.LAVA), FuelOils.best());
        FuelOils.use(Map.of(LAVA, 30.0, WATER, 30.0));
        assertEquals(Optional.of(Fluids.LAVA), FuelOils.best(), "ties go to the lower registry id");
        FuelOils.tagged = f -> f.isSame(Fluids.WATER);
        FuelOils.use(Map.of(LAVA, 50.0, WATER, 30.0));
        assertEquals(Optional.of(Fluids.WATER), FuelOils.best(), "an untagged oil is not usable");
        FuelOils.tagged = f -> false;
        assertEquals(Optional.empty(), FuelOils.best());
    }

    @Test void theLootConditionFollowsAvailable() {
        assertFalse(FuelOilCondition.INSTANCE.test(null), "an empty table");
        lavaOil();
        assertTrue(FuelOilCondition.INSTANCE.test(null));
        assertEquals(FuelOilCondition.TYPE, FuelOilCondition.INSTANCE.getType());
    }

    @Test void aPackWithoutOilHasNoFuelOil() {
        FuelOils.tagged = f -> true;
        Map<ResourceLocation, Double> table = FuelOils.parse(files("{\"fluids\": {\"modern_industrialization:diesel\": 50, \"minecraft:lava\": 50}}"),
                id -> false);
        assertEquals(Map.of(), table);
        FuelOils.use(table);
        assertFalse(FuelOils.available());
        assertEquals(0, FuelOils.energy(Fluids.LAVA));
        FuelOils.use(Map.of(LAVA, 50.0));
        FuelOils.tagged = f -> false;
        assertFalse(FuelOils.available(), "a table entry whose fluid is not tagged is no fuel oil");
        assertEquals(0, FuelOils.energy(Fluids.LAVA));
    }

    @Test void availableIsWorkedOutOncePerTickOrReload() {
        lavaOil();
        assertTrue(FuelOils.available());
        FuelOils.tagged = f -> false;
        assertTrue(FuelOils.available(), "the answer holds for the rest of the tick");
        FuelOils.newTick();
        assertFalse(FuelOils.available(), "and is worked out again on the next");
        FuelOils.tagged = f -> true;
        FuelOils.use(Map.of(LAVA, 50.0));
        assertTrue(FuelOils.available(), "a reload works it out again at once");
    }

    @Test void theClientClaimsOnlyBucketsTheServerWouldTake() {
        FuelOils.tagged = f -> f.isSame(Fluids.LAVA);
        assertTrue(OilTankBlock.claims(Fluids.EMPTY), "an empty bucket");
        assertTrue(OilTankBlock.claims(Fluids.LAVA), "a bucket of a fuel oil");
        assertFalse(OilTankBlock.claims(Fluids.WATER), "water is placed against the face as usual");
    }

    private static final ToIntBiFunction<Integer, Boolean> NO_STORES = (ticks, simulate) -> 0;

    @Test void aTurbineBurnsADieselBucketIn15000TicksFromItsTank() {
        lavaOil();
        FluidTank tank = new FluidTank(8000);
        assertEquals(1000, tank.fill(Fluids.LAVA, 1000, false));
        EngineFuel fuel = new EngineFuel();
        double perTick = EngineControllerBlockEntity.burnPerTick(1, MEDIUM);
        long ticks = 0;
        while (fuel.burnOil(perTick, tank, NO_STORES, ticks)) ticks++;
        assertEquals(15_000, ticks, 1);
        assertEquals(0, tank.amount());
        assertFalse(fuel.burnOil(perTick, tank, NO_STORES, ticks + 1), "then it fails");
    }

    @Test void aTurbineDrainsOnlyWhatItBurns() {
        lavaOil();
        // 4.5 / 1.35 = 3.33 ticks a tick at full: one mB of lava at 50 ticks lasts 15 ticks, so the second mB stays in the tank meanwhile.
        FluidTank tank = new FluidTank(8000);
        tank.fill(Fluids.LAVA, 2, false);
        EngineFuel fuel = new EngineFuel();
        double perTick = EngineControllerBlockEntity.burnPerTick(1, MEDIUM);
        assertTrue(fuel.burnOil(perTick, tank, NO_STORES, 0));
        assertEquals(1, tank.amount(), "one mB drawn, not ceil(perTick)");

        // A tank holding less than one tick's need, and no stores: nothing is drained and nothing burns.
        FuelOils.use(Map.of(LAVA, 1.0));
        FluidTank thin = new FluidTank(8000);
        thin.fill(Fluids.LAVA, 3, false);
        EngineFuel dry = new EngineFuel();
        assertFalse(dry.burnOil(perTick, thin, NO_STORES, 0));
        assertEquals(3, thin.amount(), "a burn that cannot happen drains nothing");
        int[] asked = {0};
        ToIntBiFunction<Integer, Boolean> shortStores = (ticks, simulate) -> { if (!simulate) asked[0]++; return 0; };
        assertFalse(dry.burnOil(perTick, thin, shortStores, 1));
        assertEquals(0, asked[0], "the ship's stores are only simulated when they cannot cover the tick");
        assertEquals(3, thin.amount());
    }

    @Test void aTurbineTopsUpFromTheShipsTanksWhenItsOwnRunsShort() {
        lavaOil();
        FluidTank own = new FluidTank(8000);
        FluidTank ship = new FluidTank(32000);
        ship.fill(Fluids.LAVA, 10, false);
        ToIntBiFunction<Integer, Boolean> stores = (ticks, simulate) -> FuelStores.drainOil(List.of(ship), ticks, simulate);
        EngineFuel fuel = new EngineFuel();
        double perTick = EngineControllerBlockEntity.burnPerTick(1, MEDIUM);
        long ticks = 0;
        while (fuel.burnOil(perTick, own, stores, ticks)) ticks++;
        assertEquals(150, ticks, 1, "ten mB of the ship's lava, all of it burned");
        assertEquals(0, ship.amount());
    }

    @Test void oilStoresDrainWholeMillibucketsAndSimulateHonestly() {
        lavaOil();
        FluidTank a = new FluidTank(32000), b = new FluidTank(32000);
        a.fill(Fluids.LAVA, 1, false);
        b.fill(Fluids.LAVA, 5, false);
        assertEquals(100, FuelStores.drainOil(List.of(a, b), 60, true), "60 ticks take 1 mB from the first and 1 from the second");
        assertEquals(1, a.amount());
        assertEquals(5, b.amount(), "simulated");
        assertEquals(100, FuelStores.drainOil(List.of(a, b), 60, false));
        assertEquals(0, a.amount());
        assertEquals(4, b.amount());
        assertEquals(200, FuelStores.drainOil(List.of(a, b), 1000, false), "what is left");
        assertEquals(0, FuelStores.drainOil(List.of(a, b), 10, false));
        FluidTank water = new FluidTank(32000);
        FuelOils.tagged = f -> true;
        FuelOils.use(Map.of(WATER, 10.0));
        water.fill(Fluids.WATER, 10, false);
        FuelOils.tagged = f -> f.isSame(Fluids.LAVA);
        assertEquals(0, FuelStores.drainOil(List.of(water), 10, false), "a tank of an oil no longer usable gives nothing");
        assertEquals(10, water.amount(), "and keeps it");
    }
}
