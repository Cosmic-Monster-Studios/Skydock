package dev.skydock.harbour;

import dev.skydock.cargo.CargoProfile;
import dev.skydock.data.DockTier;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.Level;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class HarbourServicesTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    /** A Dreadnought hull with stone at cells (33, 0, 17) and (63, 0, 79), at {@code pose}, moored. */
    private static Ship hull(ShipPose pose) {
        Ship ship = new Ship(); ship.tier = DockTier.DREADNOUGHT; ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(4096, 64, 0);
        ship.blocks.put(new BlockPos(33, 0, 17), Blocks.STONE.defaultBlockState());
        ship.blocks.put(new BlockPos(63, 0, 79), Blocks.STONE.defaultBlockState());
        ship.pose = ship.previousPose = pose; ship.moored = true;
        return ship;
    }

    @Test void aFillTopsEveryTankTo24000Ticks() {
        HarbourServices.Fill f = HarbourServices.fillPlan(new double[]{0, 12000, 30000}, HarbourFees.FILL_TO, 100);
        assertArrayEquals(new double[]{24000, 24000, 30000}, f.stores()); assertEquals(36000, f.added()); assertEquals(8, f.fee()); assertEquals("", f.refusal());
    }
    @Test void aShortBalanceChangesNoTank() {
        HarbourServices.Fill f = HarbourServices.fillPlan(new double[]{0}, HarbourFees.FILL_TO, 4);
        assertEquals("message.skydock.harbour_fee_short", f.refusal()); assertEquals(5, f.fee()); assertArrayEquals(new double[]{0}, f.stores());
    }
    @Test void eachStoreFillsOnlyToItsOwnLimit() {
        HarbourServices.Fill f = HarbourServices.fillPlan(new double[]{0, 0, 23000}, new double[]{24000, 5000, 24000}, 100);
        assertArrayEquals(new double[]{24000, 5000, 24000}, f.stores()); assertEquals(30000, f.added()); assertEquals(7, f.fee());
    }
    @Test void oilIsCountedInMinutesOfFlight() {
        double medium = 4.5 / 1.35;   // a turbine medium at full load burns 3.33 furnace ticks a tick
        assertEquals(15_000, HarbourServices.oilTicks(1000, 50, medium), 1e-6, "a bucket of diesel runs a turbine medium for 12.5 minutes");
        assertEquals(1600, HarbourServices.oilMb(24_000, 50, medium, 8000), "20 minutes of diesel is 1,600 mB");
        assertEquals(3200, HarbourServices.oilMb(24_000, 25, medium, 8000), "a weaker oil takes twice the millibuckets");
        assertEquals(500, HarbourServices.oilMb(24_000, 50, medium, 500), "never more than the tank's space");
        assertEquals(0, HarbourServices.oilTicks(1000, 50, 0), "no turbine aboard: oil counts for nothing");
    }
    @Test void fullTanksAndEnginelessShipsAreRefusedForFree() {
        assertEquals("message.skydock.pump_full", HarbourServices.fillPlan(new double[]{24000, 25000}, HarbourFees.FILL_TO, 0).refusal());
        assertEquals("message.skydock.pump_no_engines", HarbourServices.fillPlan(new double[0], HarbourFees.FILL_TO, 50).refusal());
    }
    @Test void chargingSpendsBalanceAndNeverLowersRank() {
        CargoProfile p = new CargoProfile(); p.reputation = 450; int rank = p.peakRank();
        assertTrue(HarbourServices.charge(p, 8)); assertEquals(442, p.balance()); assertEquals(rank, p.peakRank());
        assertFalse(HarbourServices.charge(p, 443)); assertEquals(442, p.balance());
    }
    @Test void aDreadnoughtMooredAlongsideIsServedByItsHull() {
        Vec3 pump = new Vec3(.5, 233.5, .5); Ship ship = hull(new ShipPose(0, 233, 40, 0)); // cells x 33..63, z 17..79 of a Dreadnought berth
        assertTrue(ship.hullWorldBounds().getCenter().distanceTo(pump) > 32, "its centre is out of range");
        assertTrue(Math.sqrt(ship.hullWorldBounds().distanceToSqr(pump)) < 32, "its near side is in range");
        assertEquals(Optional.of(ship), HarbourServices.servicedShip(List.of(ship), s -> true, pump, HarbourFees.SERVICE_RANGE));
    }
    @Test void onlyAMooredShipItsUserMayOperateIsServed() {
        Vec3 pump = new Vec3(.5, 233.5, .5); Ship flying = hull(new ShipPose(0, 233, 40, 0)), theirs = hull(new ShipPose(0, 233, 41, 0)), mine = hull(new ShipPose(0, 233, 45, 0));
        flying.moored = false;
        assertEquals(Optional.of(mine), HarbourServices.servicedShip(List.of(flying, theirs, mine), s -> s != theirs, pump, 32));
        assertEquals(Optional.empty(), HarbourServices.servicedShip(List.of(hull(new ShipPose(0, 233, 200, 0))), s -> true, pump, 32));
    }
    @Test void theLabourFeeCountsOnlyRestoredBlocks() {
        assertEquals(0, HarbourServices.labourFor(0), "nothing restored, nothing charged"); assertEquals(2, HarbourServices.labourFor(1)); assertEquals(3, HarbourServices.labourFor(3));
    }
    @Test void theGantrySaysWhyItWillNotStart() {
        assertEquals("message.skydock.gantry_nothing", HarbourServices.gantryRefusal(0, 0, 0, 100));
        assertEquals("message.skydock.gantry_needs", HarbourServices.gantryRefusal(4, 0, 0, 100));
        assertEquals("message.skydock.harbour_fee_short", HarbourServices.gantryRefusal(4, 4, 4, 3));
        assertEquals("", HarbourServices.gantryRefusal(4, 2, 2, 2));
    }
    @Test void aRepairThatPlacesNothingSaysSoHonestly() {
        assertEquals("message.skydock.gantry_needs", HarbourServices.afterRepair(0, true), "short of materials");
        assertEquals("message.skydock.gantry_needs", HarbourServices.afterRepair(3, true));
        assertEquals("message.skydock.gantry_failed", HarbourServices.afterRepair(0, false), "every placement failed: blocks are still missing");
        assertEquals("", HarbourServices.afterRepair(3, false), "the restored line says it all");
    }
    @Test void theUnusedFeeIsRefundedEvenWhenTheRestoreThrows() {
        CargoProfile p = new CargoProfile(); p.reputation = 100;
        assertTrue(HarbourServices.charge(p, 10));
        assertEquals(4, HarbourServices.refunding(p, 10, () -> 4, n -> n), "the work's own result comes back");
        assertEquals(96, p.balance(), "only the labour for what was done stays spent");
        assertTrue(HarbourServices.charge(p, 10));
        assertThrows(IllegalStateException.class, () -> HarbourServices.refunding(p, 10, () -> { throw new IllegalStateException("onPlace"); }, (Integer n) -> n));
        assertEquals(96, p.balance(), "a restore that throws costs nothing");
    }
    @Test void thePumpChargesBeforeItFillsAndRefundsAFillThatThrows() {
        CargoProfile p = new CargoProfile(); p.reputation = 100;
        HarbourServices.Fill plan = HarbourServices.fillPlan(new double[]{0, 24000, 12000}, HarbourFees.FILL_TO, p.balance());
        assertEquals(8, plan.fee());
        double[] levels = {0, 24000, 12000}; List<Double> filled = new java.util.ArrayList<>();
        java.util.function.DoubleConsumer fill = target -> { assertEquals(92, p.balance(), "paid before any store fills"); filled.add(target); };
        assertEquals(2, HarbourServices.paidFill(p, plan, levels, List.of(fill, fill, fill)), "the full store is left alone");
        assertEquals(List.of(24000.0, 24000.0), filled); assertEquals(92, p.balance(), "the fee stays paid");

        CargoProfile poor = new CargoProfile(); poor.reputation = 7; filled.clear();
        assertEquals(-1, HarbourServices.paidFill(poor, plan, levels, List.of(filled::add, filled::add, filled::add)), "a short balance");
        assertTrue(filled.isEmpty(), "fills nothing"); assertEquals(7, poor.balance());

        java.util.function.DoubleConsumer broken = target -> { throw new IllegalStateException("a modded tank"); };
        assertThrows(IllegalStateException.class, () -> HarbourServices.paidFill(p, plan, levels, List.of(t -> {}, t -> {}, broken)));
        assertEquals(92, p.balance(), "a fill that throws costs nothing");
    }
    @Test void aTurbineInAPackWithoutFuelOilIsToldOilIsNotSold() {
        HarbourServices.Fill none = HarbourServices.fillPlan(new double[0], HarbourFees.FILL_TO, 100);
        assertEquals("message.skydock.pump_no_engines", HarbourServices.refusal(none, true, false, false), "truly no engines");
        assertEquals("message.skydock.pump_no_fuel_oil", HarbourServices.refusal(none, true, false, true), "a turbine with no oil to sell, not no engines");
        assertEquals("message.skydock.pump_no_fuel_oil", HarbourServices.refusal(none, true, true, true));
        assertEquals("message.skydock.pump_no_crystals", HarbourServices.refusal(none, true, true, false));
        HarbourServices.Fill some = HarbourServices.fillPlan(new double[]{0}, HarbourFees.FILL_TO, 100);
        assertEquals("", HarbourServices.refusal(some, false, false, true), "a steam engine aboard is still filled");
    }
    @Test void aQuoteSurvivesTheWire() {
        CompoundTag data = new CompoundTag(); data.putInt("Service", HarbourServices.GANTRY); data.putInt("Fee", 7); data.putString("Refusal", "");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        HarbourNetwork.Quote.CODEC.encode(buffer, new HarbourNetwork.Quote(12, data));
        assertEquals(new HarbourNetwork.Quote(12, data), HarbourNetwork.Quote.CODEC.decode(buffer)); assertEquals(0, buffer.readableBytes());
    }
    @Test void aRefusalCarriesItsArguments() {
        CompoundTag pump = new CompoundTag(); pump.putString("Refusal", "message.skydock.harbour_fee_short"); pump.putInt("Fee", 5); pump.putInt("Balance", 4);
        assertArrayEquals(new Object[]{5, 4}, HarbourServices.refusalArgs(pump, id -> id));
        CompoundTag gantry = new CompoundTag(); gantry.putString("Refusal", "message.skydock.gantry_needs"); ListTag rows = new ListTag();
        for (String[] row : new String[][]{{"minecraft:oak_planks", "false"}, {"minecraft:glass", "true"}, {"minecraft:stone", "true"}}) {
            CompoundTag r = new CompoundTag(); r.putString("Item", row[0]); r.putInt("Count", 1); r.putBoolean("Missing", Boolean.parseBoolean(row[1])); rows.add(r);
        }
        gantry.put("Rows", rows);
        assertArrayEquals(new Object[]{"minecraft:glass"}, HarbourServices.refusalArgs(gantry, id -> id));
        CompoundTag full = new CompoundTag(); full.putString("Refusal", "message.skydock.pump_full");
        assertEquals(0, HarbourServices.refusalArgs(full, id -> id).length);
    }
    @Test void onlyTheServicesOwnBlockInThePlayersLevelAndReachServesIt() {
        // Stand-ins for the pump and gantry blocks, which cannot be built outside the mod's registration.
        net.minecraft.world.level.block.Block PUMP = Blocks.FURNACE, GANTRY = Blocks.ANVIL;
        var pump = PUMP.defaultBlockState(); var gantry = GANTRY.defaultBlockState();
        assertTrue(HarbourServices.mayUse(HarbourServices.PUMP, Level.OVERWORLD, Level.OVERWORLD, pump, PUMP, GANTRY, true));
        assertTrue(HarbourServices.mayUse(HarbourServices.GANTRY, Level.OVERWORLD, Level.OVERWORLD, gantry, PUMP, GANTRY, true));
        assertFalse(HarbourServices.mayUse(HarbourServices.GANTRY, Level.OVERWORLD, Level.OVERWORLD, pump, PUMP, GANTRY, true), "a pump never does the gantry's work");
        assertFalse(HarbourServices.mayUse(HarbourServices.PUMP, Level.OVERWORLD, Level.OVERWORLD, Blocks.STONE.defaultBlockState(), PUMP, GANTRY, true), "the pump has gone");
        assertFalse(HarbourServices.mayUse(HarbourServices.PUMP, Level.OVERWORLD, Level.NETHER, pump, PUMP, GANTRY, true), "the player has changed level");
        assertFalse(HarbourServices.mayUse(HarbourServices.PUMP, Level.OVERWORLD, Level.OVERWORLD, pump, PUMP, GANTRY, false), "out of reach");
        assertFalse(HarbourServices.mayUse(2, Level.OVERWORLD, Level.OVERWORLD, gantry, PUMP, GANTRY, true), "no third service");
        assertFalse(HarbourServices.mayUse(-1, Level.OVERWORLD, Level.OVERWORLD, pump, PUMP, GANTRY, true));
    }
    @Test void aServiceAndItsClicksAreBounded() {
        assertEquals(HarbourServices.PUMP, HarbourServices.bounded(-7)); assertEquals(HarbourServices.GANTRY, HarbourServices.bounded(9)); assertEquals(HarbourServices.GANTRY, HarbourServices.bounded(1));
        assertTrue(HarbourServices.ready(0, -HarbourServices.ACT_COOLDOWN), "a fresh screen may act at once");
        assertFalse(HarbourServices.ready(105, 100), "a second click within the cooldown does nothing");
        assertTrue(HarbourServices.ready(100 + HarbourServices.ACT_COOLDOWN, 100));
    }
}
