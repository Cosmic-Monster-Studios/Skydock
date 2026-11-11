package dev.skydock.harbour;

import dev.skydock.block.EngineBlockEntity;
import dev.skydock.block.Era;
import dev.skydock.cargo.CargoProfile;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoService;
import dev.skydock.engine.CrystalRackBlockEntity;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.FuelOils;
import dev.skydock.engine.FuelStores;
import dev.skydock.engine.OilStore;
import dev.skydock.engine.OilTankBlockEntity;
import dev.skydock.part.FuelBunkerBlockEntity;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipRepair;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleConsumer;
import java.util.function.Predicate;

/**
 * A harbour's services to a moored ship: the Fuel Pump's Fill and the quote its screen shows (§9.9). The pump serves the nearest moored
 * ship its user may operate whose hull lies within {@link HarbourFees#SERVICE_RANGE} of it. A Fill tops up every steam and old engine's
 * burn store and, in a pack with fuel oil, every formed turbine's tank and every Oil Tank, each to {@link HarbourFees#FILL_TO} full-load
 * ticks, and charges one reputation per {@link HarbourFees#TICKS_PER_REPUTATION} ticks added. It never fills item slots or Fuel Bunkers,
 * so pumped fuel cannot be taken out as items, and never sells aether crystals. The Repair Gantry's Repair all restores the whole hull
 * on the Shipwright's Hammer's terms ({@link ShipRepair#restoreAll}) plus a labour fee of {@link #labourFor} the blocks restored.
 */
public final class HarbourServices {
    private HarbourServices() {}
    /** The quote's {@code Service}: which screen it is for. */
    public static final int PUMP = 0, GANTRY = 1;

    /**
     * A planned Fill: each store's level afterwards (in full-load ticks), the ticks added, the fee, and the refusal key ({@code ""} when
     * the Fill goes ahead). A refused Fill leaves every store as it was.
     */
    public record Fill(double[] stores, double added, int fee, String refusal) {}

    /** Every store to {@code fillTo}. */
    static Fill fillPlan(double[] stores, double fillTo, int balance) {
        double[] limits = new double[stores.length];
        java.util.Arrays.fill(limits, fillTo);
        return fillPlan(stores, limits, balance);
    }

    /** Store {@code i} to {@code limits[i]} (never lowered): refused with no stores, with nothing to add, or with the fee above {@code balance}. */
    static Fill fillPlan(double[] stores, double[] limits, int balance) {
        if (stores.length == 0) return new Fill(stores.clone(), 0, 0, "message.skydock.pump_no_engines");
        double[] after = new double[stores.length];
        double added = 0;
        for (int i = 0; i < stores.length; i++) { after[i] = Math.max(stores[i], limits[i]); added += after[i] - stores[i]; }
        int fee = HarbourFees.pump(added);
        if (fee == 0) return new Fill(stores.clone(), 0, 0, "message.skydock.pump_full");
        if (fee > balance) return new Fill(stores.clone(), added, fee, "message.skydock.harbour_fee_short");
        return new Fill(after, added, fee, "");
    }

    /** Full-load ticks that {@code mb} of an oil giving {@code ticksPerMb} furnace ticks per mB runs an engine burning {@code burnPerTick}; 0 with nothing to burn it. */
    static double oilTicks(int mb, double ticksPerMb, double burnPerTick) {
        return burnPerTick <= 0 ? 0 : mb * ticksPerMb / burnPerTick;
    }

    /** Millibuckets that add {@code addTicks} full-load ticks at {@code burnPerTick}, rounded up, and never more than {@code space}. */
    static int oilMb(double addTicks, double ticksPerMb, double burnPerTick, int space) {
        if (addTicks <= 0 || ticksPerMb <= 0) return 0;
        return (int) Math.max(0, Math.min(space, Math.ceil(addTicks * burnPerTick / ticksPerMb - 1e-9)));
    }

    /** The nearest of {@code ships} that is moored, passes {@code mayOperate} and whose hull lies within {@code range} of {@code at}. */
    static Optional<Ship> servicedShip(Collection<Ship> ships, Predicate<Ship> mayOperate, Vec3 at, double range) {
        return ships.stream().filter(s -> s.moored && mayOperate.test(s) && s.hullWorldBounds().distanceToSqr(at) <= range * range)
                .min(Comparator.comparingDouble(s -> s.hullWorldBounds().distanceToSqr(at)));
    }

    /** Pays {@code fee} from {@code profile}'s balance, as a shop purchase does (the rank is never lowered); false, paying nothing, when short. */
    static boolean charge(CargoProfile profile, int fee) {
        if (profile.balance() < fee) return false;
        profile.spent += fee;
        return true;
    }

    /** One store a Fill can top up: its level and limit in full-load ticks, and how to bring it to a target level. */
    private record Store(double level, double limit, DoubleConsumer fillTo) {}

    /** The stores aboard {@code ship} the pump fills, in a fixed order, and whether an aether drive is aboard. */
    private record Stores(List<Store> stores, boolean aether) {
        double[] levels() { return stores.stream().mapToDouble(Store::level).toArray(); }
        double[] limits() { return stores.stream().mapToDouble(Store::limit).toArray(); }
    }

    private static @Nullable BlockEntity at(ServerLevel yard, Ship ship, BlockPos cell) { return yard.getBlockEntity(ship.yard.offset(cell)); }

    /** The formed turbines aboard, while the pack has fuel oil (a turbine burns nothing without it). */
    private static List<EngineControllerBlockEntity> turbines(ServerLevel yard, Ship ship) {
        List<EngineControllerBlockEntity> out = new ArrayList<>();
        if (!FuelOils.available()) return out;
        for (BlockPos p : ship.enginePositions())
            if (at(yard, ship, p) instanceof EngineControllerBlockEntity c && design(c) != null && design(c).era() == Era.TURBINE) out.add(c);
        return out;
    }
    private static @Nullable EngineDesign design(EngineControllerBlockEntity c) { return EngineControllerBlock.design(c.getBlockState()); }

    /** The mean full-load burn rate of {@code turbines}, at which an Oil Tank's level is counted (registry C49); 0 with none. */
    private static double meanTurbineRate(List<EngineControllerBlockEntity> turbines) {
        return turbines.stream().mapToDouble(c -> EngineControllerBlockEntity.burnPerTick(1, design(c))).average().orElse(0);
    }

    /**
     * Gathers, in order: (1) each old engine's and formed steam engine's burn store; (2) while the pack has fuel oil, each formed turbine's
     * tank at its own rate; (3) while it has fuel oil and a turbine is aboard, each Oil Tank at the turbines' mean rate. Crystal Racks and
     * aether breeches are never gathered.
     */
    private static Stores gather(ServerLevel yard, Ship ship) {
        List<Store> stores = new ArrayList<>();
        boolean aether = false;
        for (BlockPos p : ship.enginePositions()) {
            BlockEntity be = at(yard, ship, p);
            if (be instanceof EngineBlockEntity engine) stores.add(new Store(engine.burnStore(), HarbourFees.FILL_TO, target -> engine.topUp(HarbourFees.FILL_TO)));
            else if (be instanceof EngineControllerBlockEntity c && design(c) != null) {
                switch (design(c).era()) {
                    case STEAM -> stores.add(new Store(c.burnStore(), HarbourFees.FILL_TO, target -> c.topUp(HarbourFees.FILL_TO)));
                    case AETHER -> aether = true;
                    case TURBINE -> {}
                }
            }
        }
        List<EngineControllerBlockEntity> turbines = turbines(yard, ship);
        for (EngineControllerBlockEntity c : turbines) {
            Store store = oil(c.oilStore(), EngineControllerBlockEntity.burnPerTick(1, design(c)), c);
            if (store != null) stores.add(store);
        }
        if (!turbines.isEmpty()) {
            double rate = meanTurbineRate(turbines);
            for (BlockPos p : ship.oilTankPositions()) if (at(yard, ship, p) instanceof OilTankBlockEntity tank) {
                Store store = oil(tank.oilStore(), rate, null);
                if (store != null) stores.add(store);
            }
        }
        return new Stores(stores, aether);
    }

    /**
     * An oil store as a pump store at {@code burnPerTick}, topped with its own oil, or with {@link FuelOils#best()} when empty; null when it
     * holds an oil no longer usable or the pack has none to give. A turbine's fill sounds its refuel cue.
     */
    private static @Nullable Store oil(@Nullable OilStore store, double burnPerTick, @Nullable EngineControllerBlockEntity turbine) {
        if (store == null) return null;
        Fluid fluid = store.amount() > 0 ? store.fluid() : FuelOils.best().orElse(null);
        if (fluid == null) return null;
        double energy = FuelOils.energy(fluid);
        if (energy <= 0) return null;
        int amount = store.amount(), space = Math.max(0, store.capacity() - amount);
        double level = oilTicks(amount, energy, burnPerTick);
        double limit = Math.min(HarbourFees.FILL_TO, level + oilTicks(space, energy, burnPerTick));
        return new Store(level, limit, target -> {
            int filled = store.fill(fluid, oilMb(target - level, energy, burnPerTick, space), false);
            if (turbine != null) turbine.refuelled(filled, false);
        });
    }

    /** The ship the pump at {@code pump} serves for {@code player}. */
    private static Optional<Ship> shipAt(ServerPlayer player, BlockPos pump) {
        return servicedShip(ShipManager.ships(player.serverLevel()), s -> ShipManager.permitted(player, s), Vec3.atCenterOf(pump), HarbourFees.SERVICE_RANGE);
    }

    /** The refusal for a ship with no store to fill: an aether-only ship is told crystals are not sold. */
    private static String refusal(Fill plan, Stores stores) {
        return stores.stores().isEmpty() && stores.aether() ? "message.skydock.pump_no_crystals" : plan.refusal();
    }

    /**
     * The pump's Fill for {@code player}: tops up the stores of the moored ship it serves and charges the fee; true when it filled and
     * charged. Every refusal (no ship, no engines, nothing to add, short of balance) is told and changes nothing.
     */
    public static boolean fill(ServerPlayer player, BlockPos pump) {
        MinecraftServer server = player.server;
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        Optional<Ship> found = yard == null ? Optional.empty() : shipAt(player, pump);
        if (found.isEmpty()) { ShipManager.tell(player, "message.skydock.harbour_no_ship"); return false; }
        Ship ship = found.get();
        ShipManager.wake(server, ship);
        Stores stores = gather(yard, ship);
        CargoSavedData data = CargoSavedData.get(server);
        CargoProfile profile = data.peek(player.getUUID());
        Fill plan = fillPlan(stores.levels(), stores.limits(), profile.balance());
        String refusal = refusal(plan, stores);
        if (!refusal.isEmpty()) {
            if (refusal.equals("message.skydock.harbour_fee_short")) ShipManager.tell(player, "message.skydock.harbour_fee_short", plan.fee(), profile.balance());
            else ShipManager.tell(player, refusal);
            return false;
        }
        int filled = 0;
        for (int i = 0; i < stores.stores().size(); i++) {
            Store store = stores.stores().get(i);
            if (plan.stores()[i] > store.level()) { store.fillTo().accept(plan.stores()[i]); filled++; }
        }
        charge(profile, plan.fee());
        data.keep(player.getUUID(), profile);
        data.setDirty();
        CargoService.sync(player);
        ShipManager.refresh(server, ship);
        ShipManager.tell(player, "message.skydock.pump_filled", filled, Math.round(plan.added() / 1200), plan.fee());
        return true;
    }

    /**
     * The pump screen's quote (§9.9): {@code Service} {@link #PUMP}; {@code Rows}, one per engine, Fuel Bunker, Oil Tank and Crystal Rack
     * ({@code Name} a lang key, {@code Ticks} its full-load ticks, {@code NotSold} when the pump never fills it); {@code Added}, {@code Fee},
     * {@code Balance} and {@code Refusal} ({@code ""} when a Fill would go ahead).
     */
    static CompoundTag pumpQuote(ServerPlayer player, BlockPos pump) {
        CompoundTag quote = new CompoundTag();
        quote.putInt("Service", PUMP);
        MinecraftServer server = player.server;
        int balance = CargoSavedData.get(server).peek(player.getUUID()).balance();
        quote.putInt("Balance", balance);
        ListTag rows = new ListTag();
        quote.put("Rows", rows);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        Optional<Ship> found = yard == null ? Optional.empty() : shipAt(player, pump);
        if (found.isEmpty()) {
            quote.putDouble("Added", 0); quote.putInt("Fee", 0); quote.putString("Refusal", "message.skydock.harbour_no_ship");
            return quote;
        }
        Ship ship = found.get();
        ShipManager.wake(server, ship);
        boolean oil = FuelOils.available();
        List<Double> solidRates = new ArrayList<>(), crystalRates = new ArrayList<>();
        for (BlockPos p : ship.enginePositions()) {
            BlockEntity be = at(yard, ship, p);
            if (be instanceof EngineBlockEntity engine) {
                rows.add(row(engine.getBlockState().getBlock().getDescriptionId(), engine.fuelTicks(), false));
                solidRates.add(1 / engine.tier().fuelEfficiency);
            } else if (be instanceof EngineControllerBlockEntity c && design(c) != null) {
                EngineDesign design = design(c);
                double rate = EngineControllerBlockEntity.burnPerTick(1, design);
                switch (design.era()) {
                    case STEAM -> solidRates.add(rate);
                    case AETHER -> crystalRates.add(rate);
                    case TURBINE -> {}
                }
                boolean notSold = design.era() == Era.AETHER || design.era() == Era.TURBINE && !oil;
                rows.add(row("block.skydock." + design.id(), c.fuelTicks(), notSold));
            }
        }
        double[] solid = solidRates.stream().mapToDouble(Double::doubleValue).toArray(), crystal = crystalRates.stream().mapToDouble(Double::doubleValue).toArray();
        for (BlockPos p : ship.bunkerPositions()) if (at(yard, ship, p) instanceof FuelBunkerBlockEntity bunker)
            rows.add(row("block.skydock.fuel_bunker", FuelStores.fullLoadTicks(bunker.burnTime(), solid), true));
        List<EngineControllerBlockEntity> turbines = turbines(yard, ship);
        double turbineRate = meanTurbineRate(turbines);
        for (BlockPos p : ship.oilTankPositions()) if (at(yard, ship, p) instanceof OilTankBlockEntity tank)
            rows.add(row("block.skydock.oil_tank", oilTicks(tank.amount(), FuelOils.energy(tank.fluid()), turbineRate), turbines.isEmpty()));
        for (BlockPos p : ship.crystalRackPositions()) if (at(yard, ship, p) instanceof CrystalRackBlockEntity rack)
            rows.add(row("block.skydock.crystal_rack", FuelStores.fullLoadTicks((double) rack.crystals() * FuelStores.CRYSTAL_TICKS, crystal), true));
        Stores stores = gather(yard, ship);
        Fill plan = fillPlan(stores.levels(), stores.limits(), balance);
        quote.putDouble("Added", plan.added());
        quote.putInt("Fee", plan.fee());
        quote.putString("Refusal", refusal(plan, stores));
        return quote;
    }

    /** The gantry's labour fee for {@code restored} blocks: {@link HarbourFees#labour}, and nothing when nothing came back. */
    static int labourFor(int restored) { return restored <= 0 ? 0 : HarbourFees.labour(restored); }

    /** Why Repair all will not start ({@code ""} when it will): nothing missing, nothing at hand to restore, or a fee above the balance. */
    static String gantryRefusal(int missing, int restorable, int fee, int balance) {
        if (missing == 0) return "message.skydock.gantry_nothing";
        if (restorable == 0) return "message.skydock.gantry_needs";
        if (fee > balance) return "message.skydock.harbour_fee_short";
        return "";
    }

    /** The first item {@code needs} is short of, which the gantry names; the first needed item if none reads short. */
    private static Item firstShort(ShipRepair.Needs needs) {
        for (Map.Entry<Item, Integer> e : needs.needed().entrySet()) if (needs.atHand().getOrDefault(e.getKey(), 0) < e.getValue()) return e.getKey();
        return needs.needed().keySet().iterator().next();
    }

    /**
     * The gantry's Repair all for {@code player}: restores what the materials at hand pay for on the moored ship it serves. The labour fee
     * for every block the quote counts is paid before anything is placed, and the part for blocks that did not come back is refunded, so
     * no block is restored unpaid; true when any block came back. Every refusal is told and changes nothing.
     */
    public static boolean repairAll(ServerPlayer player, BlockPos gantry) {
        MinecraftServer server = player.server;
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        Optional<Ship> found = yard == null ? Optional.empty() : shipAt(player, gantry);
        if (found.isEmpty()) { ShipManager.tell(player, "message.skydock.harbour_no_ship"); return false; }
        Ship ship = found.get();
        ShipManager.wake(server, ship);
        ShipRepair.Needs needs = ShipRepair.needs(player, ship);
        CargoSavedData data = CargoSavedData.get(server);
        CargoProfile profile = data.peek(player.getUUID());
        int quoted = labourFor(needs.restorable());
        String refusal = gantryRefusal(needs.missing(), needs.restorable(), quoted, profile.balance());
        switch (refusal) {
            case "" -> {}
            case "message.skydock.harbour_fee_short" -> { ShipManager.tell(player, "message.skydock.harbour_fee_short", quoted, profile.balance()); return false; }
            case "message.skydock.gantry_needs" -> { ShipManager.tell(player, "message.skydock.gantry_needs", firstShort(needs).getDescription()); return false; }
            default -> { ShipManager.tell(player, refusal); return false; }
        }
        if (!charge(profile, quoted)) { ShipManager.tell(player, "message.skydock.harbour_fee_short", quoted, profile.balance()); return false; }
        // Never more blocks than were paid for; what did not come back is refunded below.
        ShipRepair.Result result = ShipRepair.restoreAll(player, ship, needs.restorable());
        int fee = labourFor(result.restored());
        profile.spent -= quoted - fee;
        CargoService.syncInventory(player);
        data.keep(player.getUUID(), profile);
        data.setDirty();
        CargoService.sync(player);
        if (result.restored() > 0) ShipManager.tell(player, "message.skydock.gantry_repaired", result.restored(), fee);
        if (!result.lacking().isEmpty()) ShipManager.tell(player, "message.skydock.gantry_needs", result.lacking().get(0).getDescription());
        else if (result.restored() == 0) ShipManager.tell(player, "message.skydock.gantry_nothing");
        return result.restored() > 0;
    }

    /**
     * The gantry screen's quote (§9.9): {@code Service} {@link #GANTRY}; {@code Rows}, one per needed item ({@code Item} its id,
     * {@code Count} the items needed, a double slab adding two, {@code Missing} when fewer are at hand); {@code Restorable}, {@code Fee}
     * (the labour for those blocks), {@code Balance} and {@code Refusal} ({@code ""} when Repair all would go ahead).
     */
    static CompoundTag gantryQuote(ServerPlayer player, BlockPos gantry) {
        CompoundTag quote = new CompoundTag();
        quote.putInt("Service", GANTRY);
        MinecraftServer server = player.server;
        int balance = CargoSavedData.get(server).peek(player.getUUID()).balance();
        quote.putInt("Balance", balance);
        ListTag rows = new ListTag();
        quote.put("Rows", rows);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        Optional<Ship> found = yard == null ? Optional.empty() : shipAt(player, gantry);
        if (found.isEmpty()) {
            quote.putInt("Restorable", 0); quote.putInt("Fee", 0); quote.putString("Refusal", "message.skydock.harbour_no_ship");
            return quote;
        }
        Ship ship = found.get();
        ShipManager.wake(server, ship);
        ShipRepair.Needs needs = ShipRepair.needs(player, ship);
        needs.needed().forEach((item, count) -> {
            CompoundTag row = new CompoundTag();
            row.putString("Item", BuiltInRegistries.ITEM.getKey(item).toString());
            row.putInt("Count", count);
            row.putBoolean("Missing", needs.atHand().getOrDefault(item, 0) < count);
            rows.add(row);
        });
        int fee = labourFor(needs.restorable());
        quote.putInt("Restorable", needs.restorable());
        quote.putInt("Fee", fee);
        quote.putString("Refusal", gantryRefusal(needs.missing(), needs.restorable(), fee, balance));
        return quote;
    }

    private static CompoundTag row(String name, double ticks, boolean notSold) {
        CompoundTag row = new CompoundTag();
        row.putString("Name", name);
        row.putDouble("Ticks", ticks);
        if (notSold) row.putBoolean("NotSold", true);
        return row;
    }
}
