package dev.skydock.engine;

import dev.architectury.registry.fuel.FuelRegistry;
import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import dev.skydock.block.FuelBurner;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import dev.skydock.engine.EngineShape.Role;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipEdits;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * The block entity of all three engine controllers. It holds the era's fuel store (steam 5 fuel slots, aether 6 crystal slots, the
 * turbine an 8,000 mB oil tank) and the energy drawn but not yet burned ({@code Burn}, furnace ticks). Hoppers reach the slots, and
 * pipes the turbine's tank, through every face but the engine's south face, here and through the formed engine's body cells. A formed
 * engine burns only aboard, through the ship's engine loop; in the world it idles, lit while it holds fuel. A turbine never burns, nor
 * shows lit, in a pack without fuel oil, whatever energy it holds.
 */
public final class EngineControllerBlockEntity extends BlockEntity implements Burner, WorldlyContainer {
    /**
     * Called for every cell whose block changes when an engine forms or unforms, which swaps blocks without block entities and so
     * without the loader noticing; the loader module sets it to refresh what pipes see there.
     */
    public static BiConsumer<ServerLevel, BlockPos> capabilitiesChanged = (level, pos) -> {};
    /** True while a controller swaps its engine's cells, so the cells it replaces do not unform the engine again. */
    public static boolean changing;
    private static final int[] NONE = {};
    private NonNullList<ItemStack> items;
    /** Ticks between two fuel checks (the lit flag and the out-of-fuel sputter). */
    private static final int FUEL_CHECK_TICKS = EngineFuel.WINDOW;
    private EngineFuel fuel = new EngineFuel();
    private boolean checkRequested;
    /** Whether the engine shows lit; aboard this flag, not the block's {@code LIT}, carries it (saved and in the update tag). */
    private boolean lit;
    private int sinceFuelCheck;
    /** The turbine's tank, one object for the block entity's life so a capability built on it never goes stale; unused by other eras. */
    private final FluidTank tank = new FluidTank(TURBINE_TANK, this::setChanged);
    /** The turbine's sight glass, sent to watching players when its shown level changes. */
    private final SightGlass glass = new SightGlass();
    /** Fewest ticks between two cartridge sounds from one breech. */
    private static final int CARTRIDGE_TICKS = 10;
    /** The crystals in the breech at the last change, and when the cartridge last sounded; neither is saved. */
    private int heldCrystals;
    private long lastCartridge = Long.MIN_VALUE;
    /** The least fill, in mB, that sounds the refuel cue. */
    static final int REFUEL_MB = 250;
    /** Fewest ticks between two refuel sounds from pipes into one turbine. */
    private static final int REFUEL_TICKS = 20;
    /** When a pipe's fill last sounded the refuel cue; not saved. */
    private long lastRefuel = Long.MIN_VALUE;
    /** The tank as pipes reach it: each fill of at least {@value #REFUEL_MB} mB sounds the refuel cue, at most once a second. */
    private final OilStore piped = new OilStore() {
        @Override public int capacity() { return tank.capacity(); }
        @Override public int amount() { return tank.amount(); }
        @Override public net.minecraft.world.level.material.Fluid fluid() { return tank.fluid(); }
        @Override public int fill(net.minecraft.world.level.material.Fluid fluid, int mb, boolean simulate) {
            int filled = tank.fill(fluid, mb, simulate);
            if (!simulate) refuelled(filled, true);
            return filled;
        }
        @Override public int drain(int mb, boolean simulate) { return tank.drain(mb, simulate); }
    };
    /** A turbine controller's tank, in millibuckets. */
    public static final int TURBINE_TANK = 8000;

    public EngineControllerBlockEntity(BlockPos pos, BlockState state) {
        super(SkydockBlocks.ENGINE_CONTROLLER_ENTITY.get(), pos, state);
        items = NonNullList.withSize(slots(era(state)), ItemStack.EMPTY);
    }

    /** The number of item slots a controller of {@code era} has. */
    static int slots(Era era) {
        return switch (era) {
            case STEAM -> 5;
            case TURBINE -> 0;
            case AETHER -> 6;
        };
    }

    private static Era era(BlockState state) {
        return state.getBlock() instanceof EngineControllerBlock controller ? controller.era() : Era.STEAM;
    }

    public Era era() { return era(getBlockState()); }

    /** The engine's south face, which no hopper or pipe reaches. */
    public Direction facing() { return getBlockState().getValue(EngineControllerBlock.FACING); }

    /** The turbine's oil tank; null for the other eras. */
    public @Nullable OilStore oilStore() { return era() == Era.TURBINE ? tank : null; }

    /**
     * The turbine's oil tank as a pipe on {@code side} reaches it: every face but the engine's south face, and nothing once removed. A
     * fill through it sounds the refuel cue ({@link #refuelled}).
     */
    public @Nullable OilStore oilStore(@Nullable Direction side) {
        return !isRemoved() && side != facing() && era() == Era.TURBINE ? piped : null;
    }

    /**
     * {@code mb} of oil went into the turbine's tank, by bucket or, {@code piped}, through a pipe: a fill of at least {@value #REFUEL_MB}
     * mB sounds the refuel cue, a pipe's at most once every {@value #REFUEL_TICKS} ticks.
     */
    public void refuelled(int mb, boolean piped) {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        if (!refuelSounds(mb, piped, now, lastRefuel)) return;
        if (piped) lastRefuel = now;
        playAt(server, SkydockSounds.ENGINE_TURBINE_REFUEL.get());
    }

    /** Whether a fill of {@code mb} at {@code now} sounds, a pipe's refuel cue having last sounded at {@code last}. */
    static boolean refuelSounds(int mb, boolean piped, long now, long last) {
        if (mb < REFUEL_MB) return false;
        return !piped || last == Long.MIN_VALUE || now - last >= REFUEL_TICKS || now < last;
    }

    /** Plays {@code sound} where the engine is, on the server; aboard, at its cell on the ship. */
    public void playSound(net.minecraft.sounds.SoundEvent sound) {
        if (level instanceof ServerLevel server) playAt(server, sound);
    }

    /** Furnace ticks of energy drawn into the engine and not yet burned. */
    public double burn() { return fuel.burner.remaining; }

    /** Whether the engine shows lit, as of the last fuel check. */
    public boolean lit() { return lit; }

    /** Sets the energy drawn into the engine, in furnace ticks, as for a ship spawned ready to fly. */
    public void presetBurn(double furnaceTicks) {
        fuel.burner.remaining = Double.isFinite(furnaceTicks) && furnaceTicks > 0 ? furnaceTicks : 0;
        setChanged();
    }

    /** Full-load ticks of energy drawn into a formed steam engine and not yet burned; 0 for a turbine, an aether drive or an unformed controller. */
    public double burnStore() {
        EngineDesign design = design();
        return design == null || design.era() != Era.STEAM ? 0 : fuel.burner.remaining / burnPerTick(1, design);
    }

    /**
     * Tops a formed steam engine's drawn energy up to {@code fillTo} full-load ticks, as a harbour pump does, and returns the full-load ticks
     * added. The slots are never touched. A turbine takes oil through its {@link #oilStore()} instead; an aether drive takes nothing.
     */
    public double topUp(double fillTo) {
        EngineDesign design = design();
        if (design == null || design.era() != Era.STEAM) return 0;
        double perTick = burnPerTick(1, design), before = fuel.burner.remaining;
        fuel.burner.remaining = topUpBurn(before, fillTo, perTick);
        if (fuel.burner.remaining == before) return 0;
        setChanged();
        return (fuel.burner.remaining - before) / perTick;
    }

    /** The {@code Burn} (furnace ticks) after topping {@code burn} up to {@code fillTo} full-load ticks at {@code burnPerTick}; never lower. */
    static double topUpBurn(double burn, double fillTo, double burnPerTick) {
        return burn + Math.max(0, fillTo - burn / burnPerTick) * burnPerTick;
    }

    /** Furnace ticks a formed {@code design} burns in one tick at {@code load} (1 = full): its thrust over its efficiency. */
    public static double burnPerTick(double load, EngineDesign design) {
        return load * design.thrust() / design.fuelEfficiency();
    }

    /** The engine this controller has formed, or null while unformed. */
    private @Nullable EngineDesign design() { return EngineControllerBlock.design(getBlockState()); }

    // Burner: meaningful only while formed; an unformed controller never burns.
    @Override public @Nullable EngineKind kind() { EngineDesign d = design(); return d == null ? null : d.kind(); }
    @Override public double thrust() { EngineDesign d = design(); return d == null ? 0 : d.thrust(); }
    @Override public double maxSpeed() { EngineDesign d = design(); return d == null ? 0 : d.maxSpeed(); }
    @Override public double fuelEfficiency() { EngineDesign d = design(); return d == null ? 0 : d.fuelEfficiency(); }

    /**
     * Burns {@link #burnPerTick} furnace ticks, drawing the next fuel from the engine's own store and then the ship's: a steam engine
     * takes one item from its slots, else from the fuel bunkers; a turbine drains the Oil Tanks; the aether drive takes a crystal from
     * the Crystal Racks. An engine that finds nothing left lets go of the fraction of a tick it still held, so it reads empty.
     */
    @Override public boolean burn(double load, FuelStores stores) {
        EngineDesign design = design();
        if (design == null || load <= 0) return false;
        double perTick = burnPerTick(load, design);
        double before = fuel.burner.remaining;
        long now = level == null ? 0 : level.getGameTime();
        boolean burned;
        if (design.era() == Era.TURBINE) {
            // No fuel oil in the pack: the turbine stands cold, keeping whatever it holds.
            if (!FuelOils.available()) return false;
            burned = fuel.burnOil(perTick, tank, stores.oil(), now);
        } else {
            burned = fuel.burn(perTick, () -> nextFuel(design, stores), now);
        }
        if (burned || before != fuel.burner.remaining) setChanged();
        return burned;
    }

    /** Furnace ticks of the next fuel: one slot item or bunker item (steam) or one crystal from the breech or a rack (aether); 0 when none. Turbines draw oil. */
    private int nextFuel(EngineDesign design, FuelStores stores) {
        return switch (design.era()) {
            case STEAM -> {
                int slot = FuelBurner.takeOne(items, FuelRegistry::get);
                yield slot > 0 ? slot : stores.solid().getAsInt();
            }
            case TURBINE -> 0;
            case AETHER -> {
                int breech = CrystalRackBlockEntity.takeOne(items);
                yield breech > 0 ? breech : stores.crystal().getAsInt();
            }
        };
    }

    /**
     * Ticks of full-load burning held here: the energy drawn plus every furnace-fuel item or crystal in the slots, or the oil in the turbine's
     * tank; 0 while unformed, and 0 for a turbine in a pack without fuel oil, which cannot burn what it holds.
     */
    @Override public double fuelTicks() {
        EngineDesign design = design();
        return design == null ? 0 : fuelTicks(design);
    }

    private double fuelTicks(EngineDesign design) {
        if (design.era() == Era.TURBINE && !FuelOils.available()) return 0;
        double total = fuel.burner.remaining;
        if (design.era() == Era.TURBINE) total += tank.amount() * FuelOils.energy(tank.fluid());
        if (design.era() == Era.STEAM) for (ItemStack stack : items) total += (double) FuelRegistry.get(stack) * stack.getCount();
        if (design.era() == Era.AETHER) total += (double) CrystalRackBlockEntity.count(items) * FuelStores.CRYSTAL_TICKS;
        return total / burnPerTick(1, design);
    }

    /** Asks for a shape check on the next server tick; any number of requests in one tick make one check. */
    public void requestCheck() { checkRequested = true; }

    /** Whether a shape check is waiting, clearing the request. */
    boolean takeCheckRequest() {
        boolean requested = checkRequested;
        checkRequested = false;
        return requested;
    }

    /** One server tick: at most one shape check, however many parts changed nearby, and once a second a fuel check. */
    void serverTick() {
        if (takeCheckRequest()) check();
        if (era() == Era.TURBINE) glass.send(this, tank);
        if (++sinceFuelCheck >= FUEL_CHECK_TICKS) {
            sinceFuelCheck = 0;
            checkFuel();
        }
    }

    /**
     * Lights the controller while formed and holding fuel or running ({@link EngineFuel#lit}), and sputters when an engine that burned
     * within the last second has stopped with nothing left. In the world the block's {@code LIT} follows, written only when it changes;
     * aboard only the block entity's flag changes, so the hull is not edited.
     */
    private void checkFuel() {
        if (!(level instanceof ServerLevel server)) return;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof EngineControllerBlock)) return;
        double held = fuelTicks();
        long now = server.getGameTime();
        EngineDesign design = design();
        boolean nowLit = fuel.lit(design != null && (design.era() != Era.TURBINE || FuelOils.available()), held, now);
        if (nowLit != lit) { lit = nowLit; setChanged(); }
        if (EngineFuel.writesState(inShipyard(server), state.getValue(EngineControllerBlock.LIT), nowLit)) {
            server.setBlock(worldPosition, state.setValue(EngineControllerBlock.LIT, nowLit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (fuel.sputters(held, now)) playAt(server, SkydockSounds.ENGINE_OUT_OF_FUEL.get());
    }

    /** {@code sound}, heard where the engine is: aboard, at its cell on the ship in the ship's world. */
    private void playAt(ServerLevel server, net.minecraft.sounds.SoundEvent sound) {
        ServerLevel world = server;
        Vec3 at = Vec3.atCenterOf(worldPosition);
        if (inShipyard(server)) {
            Ship ship = ShipManager.byYard(server.getServer(), worldPosition);
            world = ship == null ? null : server.getServer().getLevel(ship.dimension);
            if (world == null) return;
            at = ship.blockToWorld(Vec3.atCenterOf(worldPosition.subtract(ship.yard)));
        }
        world.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, 1, 1);
    }

    /**
     * Forms the largest of the era's engines whose every cell is in place; true when the formed state changed. Forming is a world
     * operation, so nothing happens in the shipyard. A formed controller lets go of its engine only when a loaded cell holds something
     * other than its body or air (a cell lost while this chunk was unloaded); air is tolerated, so one placed formed by an assembly
     * is kept while its other cells arrive.
     */
    public boolean check() {
        if (!(level instanceof ServerLevel server) || inShipyard(server)) return false;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof EngineControllerBlock controller)) return false;
        Direction facing = state.getValue(EngineControllerBlock.FACING);
        EngineDesign formed = EngineControllerBlock.design(state);
        if (formed != null) {
            if (!Forming.lost(loaded(server), worldPosition, facing, formed, (s, c) -> EngineBodyBlock.holds(s, formed, c, facing))) return false;
            unform(null);
            return true;
        }
        if (state.getValue(EngineControllerBlock.FORMED) != 0) return false;
        Optional<EngineDesign> match = Forming.match(loaded(server), worldPosition, facing, controller.era(), (s, role) -> fits(s, role, controller));
        if (match.isEmpty()) return false;
        EngineDesign design = match.get();
        Map<BlockPos, BlockState> bodies = Forming.formStates(worldPosition, facing, design, cell -> EngineBodyBlock.state(design, cell, facing));
        changing = true;
        try {
            // No neighbour updates: the swap must not wake the parts it is replacing, nor the world around a 275-cell engine.
            for (Map.Entry<BlockPos, BlockState> body : bodies.entrySet()) {
                if (server.setBlock(body.getKey(), body.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) capabilitiesChanged.accept(server, body.getKey());
            }
            server.setBlock(worldPosition, state.setValue(EngineControllerBlock.FORMED, design.formed()).setValue(EngineControllerBlock.LIT, fuelTicks(design) > 0),
                    Block.UPDATE_CLIENTS);
        } finally {
            changing = false;
        }
        updateRim(server, bodies.keySet());
        server.playSound(null, worldPosition, SkydockSounds.ENGINE_FORMED.get(), SoundSource.BLOCKS, 1, 1);
        return true;
    }

    /**
     * Tells each loaded block just outside the engine that the body cell beside it changed shape, as a placed block would, so a brass
     * conduit there links to the engine. The cells themselves were swapped without shape updates and are never touched here, so
     * nothing runs through the engine. Unforming in the world needs none of this: its cells are set with every update.
     */
    private void updateRim(ServerLevel server, Set<BlockPos> bodies) {
        Set<BlockPos> footprint = new java.util.HashSet<>(bodies);
        footprint.add(worldPosition);
        for (Forming.Face face : Forming.rim(footprint)) {
            BlockPos cell = face.outside().relative(face.toward());
            if (!server.isLoaded(face.outside()) || !server.isLoaded(cell)) continue;
            server.neighborShapeChanged(face.toward(), server.getBlockState(cell), face.outside(), cell, Block.UPDATE_CLIENTS, Block.UPDATE_LIMIT);
        }
    }

    /** Whether {@code state} fills {@code role} for {@code controller}: its era's part of that role, or the controller block itself. */
    public static boolean fits(BlockState state, Role role, EngineControllerBlock controller) {
        if (role == Role.CONTROLLER) return state.is(controller);
        return state.getBlock() instanceof EnginePartBlock part && part.era() == controller.era() && part.role() == role;
    }

    /** The block at a position, or null while its chunk is not loaded: a check never loads chunks, and an unloaded cell never fits. */
    private static Function<BlockPos, BlockState> loaded(Level level) {
        return p -> level.isLoaded(p) ? level.getBlockState(p) : null;
    }

    private static boolean inShipyard(Level level) { return level.dimension().equals(ShipManager.SHIPYARD); }

    /**
     * Turns the engine back into parts, leaving out {@code broken} (the cell whose loss set this off), and this controller back to
     * unformed. Only cells still holding this engine's body change, so nothing appears in an emptied cell.
     */
    public void unform(@Nullable BlockPos broken) {
        if (!(level instanceof ServerLevel server)) return;
        BlockState state = getBlockState();
        EngineDesign design = EngineControllerBlock.design(state);
        if (design == null) return;
        BlockState unformed = state.setValue(EngineControllerBlock.FORMED, 0).setValue(EngineControllerBlock.LIT, false);
        unformShape(server, worldPosition, state.getValue(EngineControllerBlock.FACING), design, broken, unformed);
    }

    /**
     * A body cell at {@code pos} was lost: its controller unforms the engine; when that controller is gone, unloaded or no longer this
     * engine's, the cells still holding this engine's body turn back into parts by themselves.
     */
    static void cellLost(ServerLevel level, BlockPos pos, EngineDesign design, EngineShape.Cell cell, Direction facing) {
        BlockPos controller = pos.subtract(cell.offset().rotate(EngineShape.rotation(facing)));
        BlockState state = level.isLoaded(controller) ? level.getBlockState(controller) : null;
        if (state != null && design.equals(EngineControllerBlock.design(state)) && state.getValue(EngineControllerBlock.FACING) == facing
                && level.getBlockEntity(controller) instanceof EngineControllerBlockEntity engine) {
            engine.unform(pos);
        } else {
            unformShape(level, controller, facing, design, pos, null);
        }
    }

    /**
     * The unforming swap: every loaded cell of the shape that still holds this engine's body becomes its part, and the controller
     * becomes {@code controllerState} when given (null when the controller is gone or not this engine's). In the shipyard the change
     * goes through the ship's hull edits in one revision; elsewhere each cell is set with neighbour updates, as a placed part would be.
     */
    static void unformShape(ServerLevel level, BlockPos controller, Direction facing, EngineDesign design, @Nullable BlockPos broken,
                            @Nullable BlockState controllerState) {
        Map<BlockPos, BlockState> parts = Forming.unformStates(loaded(level), controller, facing, design, role -> EnginePartBlock.of(design.era(), role),
                broken == null ? Set.of() : Set.of(broken), (s, c) -> EngineBodyBlock.holds(s, design, c, facing));
        changing = true;
        try {
            if (inShipyard(level)) {
                Ship ship = ShipManager.byYard(level.getServer(), controller);
                if (ship == null) return;
                Map<BlockPos, BlockState> local = new LinkedHashMap<>();
                parts.forEach((p, s) -> local.put(p.subtract(ship.yard), s));
                if (controllerState != null) local.put(controller.subtract(ship.yard), controllerState);
                for (BlockPos changed : ShipEdits.changeStates(level.getServer(), ship, local)) {
                    BlockPos at = ship.yard.offset(changed);
                    if (!at.equals(controller)) capabilitiesChanged.accept(level, at);
                }
            } else {
                EngineShape shape = EngineShape.of(design);
                for (EngineShape.Cell c : shape.cells()) {
                    BlockPos at = shape.world(controller, facing, c);
                    BlockState part = parts.get(at);
                    // Read again: a neighbour update from an earlier cell may have broken this one, which then already dropped its part.
                    if (part == null || !EngineBodyBlock.holds(level.getBlockState(at), design, c, facing)) continue;
                    if (level.setBlock(at, part, Block.UPDATE_ALL)) capabilitiesChanged.accept(level, at);
                }
                // Only over the controller still standing formed: a cascade that broke it must not get a fresh one back.
                BlockState now = level.getBlockState(controller);
                if (controllerState != null && now.is(controllerState.getBlock()) && now.getValue(EngineControllerBlock.FORMED) > 0) {
                    level.setBlock(controller, controllerState, Block.UPDATE_ALL);
                }
            }
        } finally {
            changing = false;
        }
    }

    /**
     * Hammer repair's re-forming aboard (deviation 17): when every cell of one of the era's engines around this unformed controller
     * holds its part again, the parts become the engine's body and the controller formed, in one hull edit. True when it formed.
     * Elsewhere forming stays a world operation; this is the only way an engine forms in the shipyard.
     */
    public boolean reformAboard(MinecraftServer server, Ship ship) {
        if (!(level instanceof ServerLevel yard) || !inShipyard(yard) || !ShipEdits.editable(ship)) return false;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof EngineControllerBlock controller) || state.getValue(EngineControllerBlock.FORMED) != 0) return false;
        Direction facing = state.getValue(EngineControllerBlock.FACING);
        Optional<EngineDesign> match = Forming.match(loaded(yard), worldPosition, facing, controller.era(), (s, role) -> fits(s, role, controller));
        if (match.isEmpty()) return false;
        EngineDesign design = match.get();
        Map<BlockPos, BlockState> local = new LinkedHashMap<>();
        Forming.formStates(worldPosition, facing, design, cell -> EngineBodyBlock.state(design, cell, facing))
                .forEach((p, s) -> local.put(p.subtract(ship.yard), s));
        BlockPos self = worldPosition.subtract(ship.yard);
        // Every cell must be one the hull already has, or the edit would form a controller over a partial body.
        if (!ship.blocks.containsKey(self) || !local.keySet().stream().allMatch(ship.blocks::containsKey)) return false;
        // LIT stays as it is aboard: the block entity's lit flag carries it there.
        local.put(self, state.setValue(EngineControllerBlock.FORMED, design.formed()));
        Set<BlockPos> changed;
        changing = true;
        try {
            changed = ShipEdits.changeStates(server, ship, local);
        } finally {
            changing = false;
        }
        for (BlockPos p : changed) if (!p.equals(self)) capabilitiesChanged.accept(yard, ship.yard.offset(p));
        return changed.contains(self);
    }

    /**
     * The state hammer repair puts in a lost hull cell at {@code pos} whose blueprint holds {@code planned}, so a formed controller only
     * ever stands over its whole body: a body cell comes back as its body while its controller stands formed, else as its part; a formed
     * controller comes back formed (and unlit, its fuel gone) only over a whole body, else unformed. Any other block comes back as
     * planned. {@code at} reads the hull in the same frame as {@code pos}.
     */
    public static BlockState repairState(BlockState planned, BlockPos pos, Function<BlockPos, BlockState> at) {
        if (planned.getBlock() instanceof EngineBodyBlock body) {
            EngineDesign design = body.design();
            EngineShape.Cell cell = body.cellOf(planned);
            Direction facing = planned.getValue(EngineBodyBlock.FACING);
            BlockPos controller = pos.subtract(cell.offset().rotate(EngineShape.rotation(facing)));
            boolean formed = Forming.restoresFormed(at, controller, facing, design, cell,
                    s -> design.equals(EngineControllerBlock.design(s)) && s.getValue(EngineControllerBlock.FACING) == facing, (s, c) -> false);
            return formed ? planned : EnginePartBlock.of(design.era(), cell.role());
        }
        EngineDesign design = EngineControllerBlock.design(planned);
        if (design == null) return planned;
        Direction facing = planned.getValue(EngineControllerBlock.FACING);
        boolean formed = Forming.restoresFormed(at, pos, facing, design, EngineShape.of(design).controller(), s -> false,
                (s, c) -> EngineBodyBlock.holds(s, design, c, facing));
        return (formed ? planned : planned.setValue(EngineControllerBlock.FORMED, 0)).setValue(EngineControllerBlock.LIT, false);
    }

    /** The controller position of the formed engine a blueprint cell {@code planned} at {@code pos} belongs to, or null for any other block. */
    public static @Nullable BlockPos controllerOf(BlockState planned, BlockPos pos) {
        if (planned.getBlock() instanceof EngineBodyBlock body) {
            return pos.subtract(body.cellOf(planned).offset().rotate(EngineShape.rotation(planned.getValue(EngineBodyBlock.FACING))));
        }
        return EngineControllerBlock.design(planned) != null ? pos : null;
    }

    /**
     * The hammer's check: forms the engine if it can, then tells {@code player} it is formed or what the nearest design still lacks
     * ({@link Forming#nearest}, as the engine screen shows). Unlike a shape check it reads each design in full, stopping at a complete one,
     * though each block only once (at most {@link Forming#MAX_READS}); it runs only on a hammer click.
     */
    void report(Player player) {
        check();
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof EngineControllerBlock)) return;
        EngineDesign formed = EngineControllerBlock.design(state);
        if (formed != null) {
            player.displayClientMessage(Component.translatable("message.skydock.engine_formed", name(formed)), true);
            return;
        }
        Forming.Nearest nearest = nearest();
        if (nearest == null) return;
        Map<Role, Integer> lacks = nearest.missing().counts();
        player.displayClientMessage(Component.translatable("message.skydock.engine_missing", name(nearest.design()), lacks.get(Role.CASING),
                lacks.get(Role.WORKING), lacks.get(Role.OUTLET)), true);
    }

    /** The era's design this unformed controller is closest to finishing and what it lacks, over loaded cells only; null when formed. */
    @Nullable Forming.Nearest nearest() {
        BlockState state = getBlockState();
        if (level == null || !(state.getBlock() instanceof EngineControllerBlock controller) || state.getValue(EngineControllerBlock.FORMED) != 0) return null;
        return Forming.nearest(loaded(level), worldPosition, state.getValue(EngineControllerBlock.FACING), controller.era(),
                (s, role) -> fits(s, role, controller)).orElse(null);
    }

    /** The block name of {@code design}'s formed engine. */
    public static Component name(EngineDesign design) { return Component.translatable("block.skydock." + design.id()); }

    @Override public void setLevel(Level level) {
        super.setLevel(level);
        if (!level.isClientSide) {
            ControllerIndex.add(level, worldPosition);
            // A part placed or broken while this chunk was unloaded asked no one; look once now it is back.
            requestCheck();
        }
    }

    @Override public void setRemoved() {
        if (level != null && !level.isClientSide) ControllerIndex.remove(level, worldPosition);
        super.setRemoved();
    }

    @Override public void clearRemoved() {
        super.clearRemoved();
        if (level != null && !level.isClientSide) ControllerIndex.add(level, worldPosition);
    }

    // Container: the era's slots.
    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack stack = ContainerHelper.removeItem(items, slot, count);
        if (!stack.isEmpty()) setChanged();
        return stack;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        setChanged();
    }

    /**
     * Also plays the cartridge going in when the breech holds more crystals than at the last change: by hand, through a menu, or a
     * hopper filling a slot or adding to a stack (hoppers call this after growing a stack in place). A hand click filling several
     * slots, or a hopper feeding one crystal at a time, sounds at most once every {@value #CARTRIDGE_TICKS} ticks.
     */
    @Override public void setChanged() {
        super.setChanged();
        if (items.isEmpty() || era() != Era.AETHER) return;
        int crystals = CrystalRackBlockEntity.count(items);
        if (level instanceof ServerLevel server) {
            long now = server.getGameTime();
            if (cartridgeSounds(heldCrystals, crystals, now, lastCartridge)) {
                lastCartridge = now;
                playAt(server, SkydockSounds.ENGINE_AETHER_CARTRIDGE.get());
            }
        }
        heldCrystals = crystals;
    }

    /** Whether the breech's crystals going from {@code before} to {@code after} at {@code now} sounds, the last cartridge having sounded at {@code last}. */
    static boolean cartridgeSounds(int before, int after, long now, long last) {
        return after > before && (last == Long.MIN_VALUE || now - last >= CARTRIDGE_TICKS);
    }
    /** Steam slots take furnace fuel and the aether breech's take aether crystals; the turbine has no slots. */
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (era()) {
            case STEAM -> FuelBurner.isFuel(stack);
            case TURBINE -> false;
            case AETHER -> CrystalRackBlockEntity.isCrystal(stack);
        };
    }

    /**
     * Puts as much of {@code stack} as fits into the breech's slots, filling stacks already there first, and returns how many went in.
     * The cartridge sounds once for the click ({@link #setChanged}). Only aether crystals go in.
     */
    public int insertCrystals(ItemStack stack) {
        if (era() != Era.AETHER || !CrystalRackBlockEntity.isCrystal(stack)) return 0;
        int moved = 0;
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int slot = 0; slot < items.size() && !stack.isEmpty(); slot++) {
                ItemStack held = items.get(slot);
                // First pass tops up stacks already there, the second fills empty slots.
                if (pass == 0 ? held.isEmpty() || !ItemStack.isSameItemSameComponents(held, stack) : !held.isEmpty()) continue;
                int room = getMaxStackSize(stack) - held.getCount();
                if (room <= 0) continue;
                int n = Math.min(room, stack.getCount());
                setItem(slot, stack.copyWithCount(held.getCount() + n));
                stack.shrink(n);
                moved += n;
            }
        }
        return moved;
    }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public void clearContent() { items.clear(); setChanged(); }

    // WorldlyContainer: every face but the engine's south face.
    @Override public int[] getSlotsForFace(Direction side) {
        if (items.isEmpty() || side == getBlockState().getValue(EngineControllerBlock.FACING)) return NONE;
        return IntStream.range(0, items.size()).toArray();
    }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return canPlaceItem(slot, stack); }
    /** Automation takes out only what the slots would not take, such as the empty bucket a lava bucket leaves; never fuel or crystals. */
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return !canPlaceItem(slot, stack); }

    // NBT, §9.1: Items (when the era has slots), Burn (when above zero), Lit (when lit) and Fluid (when the turbine's tank holds oil).
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!items.isEmpty()) ContainerHelper.saveAllItems(tag, items, registries);
        if (fuel.burner.remaining > 0) tag.putDouble("Burn", fuel.burner.remaining);
        if (lit) tag.putBoolean("Lit", true);
        tank.save(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(slots(era()), ItemStack.EMPTY);
        if (!items.isEmpty()) ContainerHelper.loadAllItems(tag, items, registries);
        heldCrystals = CrystalRackBlockEntity.count(items);
        fuel = new EngineFuel();
        fuel.burner.remaining = loadBurn(tag);
        lit = tag.getBoolean("Lit");
        tank.read(tag);
    }

    /** {@code Burn}, never negative and never NaN; absent is zero. */
    static double loadBurn(CompoundTag tag) {
        double value = tag.getDouble("Burn");
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    /** Clients see only what the sight glass and the screen show; inventories never travel. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (fuel.burner.remaining > 0) tag.putDouble("Burn", fuel.burner.remaining);
        if (lit) tag.putBoolean("Lit", true);
        tank.save(tag);
        return tag;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
