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
import dev.architectury.registry.menu.MenuRegistry;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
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
import java.util.function.Function;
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
    /** Ticks between two acts from one screen, so a held or scripted button cannot run the services every tick. */
    public static final int ACT_COOLDOWN = 10;

    /** A service number read from the client, held to {@link #PUMP}..{@link #GANTRY}. */
    static int bounded(int service) { return Mth.clamp(service, PUMP, GANTRY); }

    /** Whether a screen that last acted at {@code lastAct} may act again at {@code now}. */
    static boolean ready(long now, long lastAct) { return now - lastAct >= ACT_COOLDOWN; }

    /**
     * Whether {@code service} may be done at a block: the service is one of the two, the player stands in the level it was opened in, the
     * block there ({@code there}) is that service's ({@code pump} or {@code gantry}), and it is within reach.
     */
    static boolean mayUse(int service, ResourceKey<Level> opened, ResourceKey<Level> standing, BlockState there, Block pump, Block gantry, boolean inReach) {
        if (!opened.equals(standing) || !inReach) return false;
        return service == PUMP ? there.is(pump) : service == GANTRY && there.is(gantry);
    }

    /**
     * {@link #mayUse(int, ResourceKey, ResourceKey, BlockState, Block, Block, boolean)} for {@code player} at {@code pos}, opened in
     * {@code opened}: a living, non-spectating player, a loaded block, and the vanilla menu distance
     * ({@link Container#DEFAULT_DISTANCE_BUFFER} beyond the player's block reach).
     */
    public static boolean mayUse(Player player, ResourceKey<Level> opened, BlockPos pos, int service) {
        Level level = player.level();
        return player.isAlive() && !player.isSpectator() && level.isLoaded(pos)
                && mayUse(service, opened, level.dimension(), level.getBlockState(pos), SkydockBlocks.FUEL_PUMP.get(), SkydockBlocks.REPAIR_GANTRY.get(),
                        player.canInteractWithBlock(pos, Container.DEFAULT_DISTANCE_BUFFER));
    }

    /** {@link #mayUse(Player, ResourceKey, BlockPos, int)} in the level the player stands in. */
    private static boolean mayUseHere(ServerPlayer player, BlockPos pos, int service) { return mayUse(player, player.level().dimension(), pos, service); }

    /** Opens the screen for {@code service} at {@code pos}, titled with the block's name, and sends it the quote; nothing when out of reach. */
    public static void open(ServerPlayer player, BlockPos pos, int service) {
        if (!mayUseHere(player, pos, service)) return;
        BlockPos at = pos.immutable();
        Component title = player.level().getBlockState(at).getBlock().getName();
        MenuRegistry.openExtendedMenu(player, new SimpleMenuProvider((id, inventory, ignored) -> new HarbourServiceMenu(id, inventory, at, service), title),
                buffer -> { buffer.writeBlockPos(at); buffer.writeVarInt(service); });
        if (player.containerMenu instanceof HarbourServiceMenu menu) HarbourNetwork.send(player, menu.containerId, quote(player, at, service));
    }

    /** The quote for {@code service}'s screen: {@link #pumpQuote} or {@link #gantryQuote}. */
    public static CompoundTag quote(ServerPlayer player, BlockPos pos, int service) {
        return service == GANTRY ? gantryQuote(player, pos) : pumpQuote(player, pos);
    }

    /** The screen's button: a Fill or a Repair all, with the service's sound at the block when it did something. */
    static void act(ServerPlayer player, BlockPos pos, int service) {
        boolean done = switch (service) {
            case PUMP -> fill(player, pos);
            case GANTRY -> repairAll(player, pos);
            default -> false;
        };
        if (done) player.level().playSound(null, pos, (service == PUMP ? SkydockSounds.HARBOUR_PUMP : SkydockSounds.HARBOUR_REPAIR).get(), SoundSource.BLOCKS, 1, 1);
    }

    /**
     * The arguments of {@code quote}'s {@code Refusal}: the fee and balance for {@code message.skydock.harbour_fee_short}; for
     * {@code message.skydock.gantry_needs} the name ({@code itemName} of its id) of the first row's item marked {@code Missing}, or of the
     * first row when none is; none for any other key.
     */
    public static Object[] refusalArgs(CompoundTag quote, Function<String, String> itemName) {
        switch (quote.getString("Refusal")) {
            case "message.skydock.harbour_fee_short" -> { return new Object[]{quote.getInt("Fee"), quote.getInt("Balance")}; }
            case "message.skydock.gantry_needs" -> {
                ListTag rows = quote.getList("Rows", Tag.TAG_COMPOUND);
                for (int i = 0; i < rows.size(); i++) if (rows.getCompound(i).getBoolean("Missing")) return new Object[]{itemName.apply(rows.getCompound(i).getString("Item"))};
                return new Object[]{rows.isEmpty() ? "" : itemName.apply(rows.getCompound(0).getString("Item"))};
            }
            default -> { return new Object[0]; }
        }
    }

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

    /**
     * Runs paid work and refunds the part of {@code quoted} it did not use: {@code cost} of its result, or all of it when the work throws.
     */
    static <T> T refunding(CargoProfile profile, int quoted, java.util.function.Supplier<T> work, java.util.function.ToIntFunction<T> cost) {
        T result = null;
        try {
            result = work.get();
            return result;
        } finally {
            profile.spent -= quoted - (result == null ? 0 : cost.applyAsInt(result));
        }
    }

    /**
     * Charges {@code plan}'s fee, then brings each store whose planned level is above {@code levels} up to it with {@code fills}; the
     * number filled, or -1, filling nothing, when the balance is short. A fill that throws refunds the whole fee, as the gantry does.
     */
    static int paidFill(CargoProfile profile, Fill plan, double[] levels, List<DoubleConsumer> fills) {
        if (!charge(profile, plan.fee())) return -1;
        return refunding(profile, plan.fee(), () -> {
            int filled = 0;
            for (int i = 0; i < fills.size(); i++)
                if (plan.stores()[i] > levels[i]) { fills.get(i).accept(plan.stores()[i]); filled++; }
            return filled;
        }, n -> plan.fee());
    }

    /** One store a Fill can top up: its level and limit in full-load ticks, and how to bring it to a target level. */
    private record Store(double level, double limit, DoubleConsumer fillTo) {}

    /**
     * The stores aboard {@code ship} the pump fills, in a fixed order, whether an aether drive is aboard, and whether a turbine is aboard
     * in a pack with no fuel oil to fill it with.
     */
    private record Stores(List<Store> stores, boolean aether, boolean unfuelled) {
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
        boolean aether = false, unfuelled = false;
        for (BlockPos p : ship.enginePositions()) {
            BlockEntity be = at(yard, ship, p);
            if (be instanceof EngineBlockEntity engine) stores.add(new Store(engine.burnStore(), HarbourFees.FILL_TO, target -> engine.topUp(HarbourFees.FILL_TO)));
            else if (be instanceof EngineControllerBlockEntity c && design(c) != null) {
                switch (design(c).era()) {
                    case STEAM -> stores.add(new Store(c.burnStore(), HarbourFees.FILL_TO, target -> c.topUp(HarbourFees.FILL_TO)));
                    case AETHER -> aether = true;
                    case TURBINE -> unfuelled |= !FuelOils.available();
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
        return new Stores(stores, aether, unfuelled);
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

    private static String refusal(Fill plan, Stores stores) { return refusal(plan, stores.stores().isEmpty(), stores.aether(), stores.unfuelled()); }

    /**
     * The refusal for a Fill: for a ship with no store to fill but with engines, what the pump cannot sell, rather than that it has no
     * engines. A turbine in a pack with no fuel oil is told no oil is sold here; an aether drive, that crystals are not sold.
     */
    static String refusal(Fill plan, boolean nothingToFill, boolean aether, boolean unfuelled) {
        if (nothingToFill && unfuelled) return "message.skydock.pump_no_fuel_oil";
        if (nothingToFill && aether) return "message.skydock.pump_no_crystals";
        return plan.refusal();
    }

    /**
     * The pump's Fill for {@code player}: tops up the stores of the moored ship it serves and charges the fee; true when it filled and
     * charged. Every refusal (no ship, no engines, nothing to add, short of balance) is told and changes nothing.
     */
    public static boolean fill(ServerPlayer player, BlockPos pump) {
        if (!mayUseHere(player, pump, PUMP)) return false;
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
        int filled = paidFill(profile, plan, stores.levels(), stores.stores().stream().map(Store::fillTo).toList());
        if (filled < 0) { ShipManager.tell(player, "message.skydock.harbour_fee_short", plan.fee(), profile.balance()); return false; }
        data.keep(player.getUUID(), profile);
        data.setDirty();
        CargoService.sync(player);
        ShipManager.refresh(server, ship);
        ShipManager.tell(player, filled == 1 ? "message.skydock.pump_filled_one" : "message.skydock.pump_filled", filled, Math.round(plan.added() / 1200), plan.fee());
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
        Optional<Ship> found = yard == null || !mayUseHere(player, pump, PUMP) ? Optional.empty() : shipAt(player, pump);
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
        if (!mayUseHere(player, gantry, GANTRY)) return false;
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
            case "message.skydock.gantry_needs" -> { ShipManager.tell(player, "message.skydock.gantry_needs", dev.skydock.storage.Stores.name(firstShort(needs))); return false; }
            default -> { ShipManager.tell(player, refusal); return false; }
        }
        if (!charge(profile, quoted)) { ShipManager.tell(player, "message.skydock.harbour_fee_short", quoted, profile.balance()); return false; }
        // Never more blocks than were paid for; what did not come back is refunded, all of it if the restore throws.
        ShipRepair.Result result = refunding(profile, quoted, () -> ShipRepair.restoreAll(player, ship, needs.restorable()), r -> labourFor(r.restored()));
        int fee = labourFor(result.restored());
        CargoService.syncInventory(player);
        data.keep(player.getUUID(), profile);
        data.setDirty();
        CargoService.sync(player);
        if (result.restored() > 0) ShipManager.tell(player, "message.skydock.gantry_repaired", result.restored(), fee);
        // Only what was at hand is attempted, so blocks left for want of materials are counted from the quote, not the restore.
        boolean lacking = !result.lacking().isEmpty() || needs.restorable() < needs.missing();
        switch (afterRepair(result.restored(), lacking)) {
            case "message.skydock.gantry_needs" -> ShipManager.tell(player, "message.skydock.gantry_needs",
                    dev.skydock.storage.Stores.name(result.lacking().isEmpty() ? firstShort(needs) : result.lacking().get(0)));
            case "message.skydock.gantry_failed" -> ShipManager.tell(player, "message.skydock.gantry_failed");
            default -> {}
        }
        return result.restored() > 0;
    }

    /**
     * The line after a Repair all ({@code ""} for none): what to bring when materials ran short, or, when blocks were missing and at hand
     * yet none could be placed, that nothing was restored and nothing charged.
     */
    static String afterRepair(int restored, boolean lacking) {
        if (lacking) return "message.skydock.gantry_needs";
        return restored == 0 ? "message.skydock.gantry_failed" : "";
    }

    /**
     * The gantry screen's quote (§9.9): {@code Service} {@link #GANTRY}; {@code Rows}, one per needed item ({@code Item} its id,
     * {@code Count} the items needed, a double slab adding two, {@code Missing} when fewer are at hand, {@code Short} how many fewer); {@code Restorable}, {@code Missing} (the blocks
     * gone from the hull), {@code Fee} (the labour for those blocks), {@code Balance} and {@code Refusal} ({@code ""} when Repair all would go ahead).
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
        Optional<Ship> found = yard == null || !mayUseHere(player, gantry, GANTRY) ? Optional.empty() : shipAt(player, gantry);
        if (found.isEmpty()) {
            quote.putInt("Restorable", 0); quote.putInt("Missing", 0); quote.putInt("Fee", 0); quote.putString("Refusal", "message.skydock.harbour_no_ship");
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
            row.putInt("Short", Math.max(0, count - needs.atHand().getOrDefault(item, 0)));
            rows.add(row);
        });
        int fee = labourFor(needs.restorable());
        quote.putInt("Restorable", needs.restorable());
        quote.putInt("Missing", needs.missing());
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
