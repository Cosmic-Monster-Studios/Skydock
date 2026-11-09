package dev.skydock.engine;

import dev.skydock.block.DockBlockEntity;
import dev.skydock.block.Era;
import dev.skydock.block.FuelBurner;
import dev.skydock.block.FuelSlots;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.data.DockFrame;
import dev.skydock.engine.EngineShape.Role;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The engine controller's screen: its fuel or crystal slots (the turbine has none) over the player's inventory, and data slots for the
 * fuel, the output aboard, the formed design and, while unformed, the parts still missing for the nearest design
 * ({@link Forming#nearest}). The server refreshes the data every tick and the missing counts when the menu opens and once a second.
 */
public final class EngineControlsMenu extends AbstractContainerMenu {
    /** Fuel bar, 0-1000 of a full store ({@link #fullStore}). */
    public static final int FUEL = 0;
    /** The ship's output aboard × 100, signed; 0 in the world. */
    public static final int OUTPUT = 1;
    /** The formed design's index in {@link EngineDesign#of} + 1; 0 unformed. */
    public static final int DESIGN = 2;
    public static final int MISSING_CASING = 3, MISSING_WORKING = 4, MISSING_OUTLET = 5;
    /** 1 when the pack has fuel oil. */
    public static final int OIL_AVAILABLE = 6;
    /** Five unblocked nozzle counts by job (main, reverse, side, lift, trim) and the blocked nozzles of the engine's duct network. */
    public static final int NOZZLES = 7, JOBS = 5, BLOCKED = NOZZLES + JOBS;
    /** Tenths of a minute of full-load burning held, rounded down. */
    public static final int FUEL_TENTHS = BLOCKED + 1;
    /** The turbine's oil in mB, for the sight glass. */
    public static final int OIL = FUEL_TENTHS + 1;
    /** The design the missing counts are for, as {@link #DESIGN}; 0 when formed. */
    public static final int TARGET = OIL + 1;
    /** The engines on the formed engine's duct network, itself included; 0 when it is on none. */
    public static final int ENGINES = TARGET + 1;
    public static final int COUNT = ENGINES + 1;
    /** How far from the controller, on any axis, a world engine's duct network is looked for. */
    static final int WORLD_REACH = 32;
    /** How many chunks around a world engine are searched for the dock whose berth it stands in: the widest berth spans six. */
    private static final int DOCK_CHUNKS = 7;
    /** Furnace ticks in the reference steam fuel, coal, which sets a steam engine's full store. */
    static final double COAL_TICKS = 1600;
    private static final int REFRESH_TICKS = 20;

    public final BlockPos pos;
    public final Era era;
    private final Container container;
    private final SimpleContainerData data = new SimpleContainerData(COUNT);
    private final int engineSlots;
    private final @Nullable EngineControllerBlockEntity controller;
    private @Nullable Ship ship;
    private long lastSlowRefresh = Long.MIN_VALUE;
    /** Fewest ticks between two coal-shovel sounds from one screen. */
    private static final int SHOVEL_TICKS = 10;
    /** The fuel items in the steam engine's slots as of the last tick or slot change (-1 before the first), and when the shovel last sounded. */
    private int heldFuel = -1;
    private long lastShovel = Long.MIN_VALUE;

    /** The client's menu, from the controller's position and era the server wrote. */
    public EngineControlsMenu(int id, Inventory inventory, FriendlyByteBuf extra) {
        this(id, inventory, extra.readBlockPos(), era(extra.readVarInt()), null);
    }

    public EngineControlsMenu(int id, Inventory inventory, EngineControllerBlockEntity controller) {
        this(id, inventory, controller.getBlockPos(), controller.era(), controller);
    }

    private EngineControlsMenu(int id, Inventory inventory, BlockPos pos, Era era, @Nullable EngineControllerBlockEntity controller) {
        super(SkydockBlocks.ENGINE_CONTROLS_MENU.get(), id);
        this.pos = pos;
        this.era = era;
        this.controller = controller;
        engineSlots = EngineControllerBlockEntity.slots(era);
        container = controller != null ? controller : new SimpleContainer(engineSlots);
        checkContainerSize(container, engineSlots);
        Predicate<ItemStack> accepts = accepts(era);
        int left = 141 - engineSlots * 9;
        for (int slot = 0; slot < engineSlots; slot++) addSlot(new Slot(container, slot, left + slot * 18, 68) {
            @Override public boolean mayPlace(ItemStack stack) { return accepts.test(stack); }
            @Override public void setChanged() {
                super.setChanged();
                fuelPutIn();
            }
        });
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column + row * 9 + 9, 60 + column * 18, 105 + row * 18));
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 60 + column * 18, 163));
        addDataSlots(data);
        if (controller != null) {
            refresh();
            if (era == Era.STEAM) heldFuel = fuelItems();
            container.startOpen(inventory.player);
        }
    }

    /** What the era's slots take: furnace fuel for steam, aether crystals for the breech, nothing for the turbine. */
    static Predicate<ItemStack> accepts(Era era) {
        return switch (era) {
            case STEAM -> FuelBurner::isFuel;
            case TURBINE -> stack -> false;
            case AETHER -> CrystalRackBlockEntity::isCrystal;
        };
    }

    /** The era a client reads from the wire; an unknown value reads as steam. */
    static Era era(int ordinal) {
        Era[] eras = Era.values();
        return ordinal >= 0 && ordinal < eras.length ? eras[ordinal] : Era.STEAM;
    }

    /**
     * Furnace ticks of energy in a full store of {@code era}: steam, its five slots of coal; aether, its six slots of crystals; the
     * turbine, its tank full of the oil it holds ({@code oilPerMb} furnace ticks per mB, 0 when empty).
     */
    static double fullStore(Era era, double oilPerMb) {
        return switch (era) {
            case STEAM -> EngineControllerBlockEntity.slots(Era.STEAM) * 64 * COAL_TICKS;
            case TURBINE -> EngineControllerBlockEntity.TURBINE_TANK * Math.max(0, oilPerMb);
            case AETHER -> EngineControllerBlockEntity.slots(Era.AETHER) * 64.0 * FuelStores.CRYSTAL_TICKS;
        };
    }

    /** The fuel bar for {@code energy} furnace ticks held against a {@code full} store, 0-1000; a richer fuel than the reference reads full. */
    static int fuelBar(double energy, double full) {
        if (!(energy > 0) || !(full > 0)) return 0;
        return (int) Math.min(1000, Math.round(energy / full * 1000));
    }

    /** Tenths of a minute in {@code ticks}, rounded down so the screen never shows more than is there, and capped to the wire. */
    static int fuelTenths(double ticks) {
        if (!(ticks > 0)) return 0;
        return (int) Math.min(Short.MAX_VALUE, Math.floor(ticks / 120));
    }

    /** An output as signed hundredths, clamped to the wire. */
    static int outputSlot(double output) {
        if (Double.isNaN(output)) return 0;
        return (int) Math.clamp(Math.round(output * 100), Short.MIN_VALUE, Short.MAX_VALUE);
    }

    /** {@code design}'s index in its era + 1, or 0 for none or another era's. */
    static int designSlot(Era era, @Nullable EngineDesign design) {
        return design == null ? 0 : EngineDesign.of(era).indexOf(design) + 1;
    }

    /** The design a {@link #designSlot} value names, or null for 0 or a value out of range. */
    static @Nullable EngineDesign designOf(Era era, int slot) {
        List<EngineDesign> designs = EngineDesign.of(era);
        return slot >= 1 && slot <= designs.size() ? designs.get(slot - 1) : null;
    }

    /** Every tick on the server: the fuel, oil and output now, and once a second the ship and the missing parts. */
    @Override public void broadcastChanges() {
        if (controller != null) {
            refresh();
            // The engine burns and hoppers feed it between clicks; only a slot change made through this screen shovels.
            if (era == Era.STEAM) heldFuel = fuelItems();
        }
        super.broadcastChanges();
    }

    /** A slot of this screen changed: a steam engine holding more fuel than before sounds the coal shovel, at most every {@value #SHOVEL_TICKS} ticks. */
    private void fuelPutIn() {
        EngineControllerBlockEntity engine = controller;
        if (engine == null || era != Era.STEAM || engine.getLevel() == null) return;
        int now = fuelItems();
        long time = engine.getLevel().getGameTime();
        if (heldFuel >= 0 && shovelSounds(heldFuel, now, time, lastShovel)) {
            lastShovel = time;
            engine.playSound(dev.skydock.block.SkydockSounds.ENGINE_STEAM_COAL_SHOVEL.get());
        }
        heldFuel = now;
    }

    /** Fuel items in the engine's slots. */
    private int fuelItems() {
        int count = 0;
        for (int slot = 0; slot < engineSlots; slot++) count += container.getItem(slot).getCount();
        return count;
    }

    /** Whether the engine's fuel going from {@code before} to {@code after} items at {@code now} shovels, the shovel having last sounded at {@code last}. */
    static boolean shovelSounds(int before, int after, long now, long last) {
        return after > before && (last == Long.MIN_VALUE || now - last >= SHOVEL_TICKS || now < last);
    }

    private void refresh() {
        EngineControllerBlockEntity engine = controller;
        if (engine == null || engine.isRemoved()) return;
        EngineDesign design = EngineControllerBlock.design(engine.getBlockState());
        int designSlot = designSlot(era, design);
        long now = engine.getLevel() == null ? 0 : engine.getLevel().getGameTime();
        // A forming or unforming shows its new lines at once, not up to a second later.
        boolean changed = designSlot != data.get(DESIGN);
        if (changed || lastSlowRefresh == Long.MIN_VALUE || now - lastSlowRefresh >= REFRESH_TICKS || now < lastSlowRefresh) {
            lastSlowRefresh = now;
            slowRefresh(engine, design);
        }
        double held = engine.fuelTicks();
        OilStore oil = engine.oilStore();
        double energy = design == null ? 0 : held * EngineControllerBlockEntity.burnPerTick(1, design);
        data.set(FUEL, fuelBar(energy, fullStore(era, oil == null ? 0 : FuelOils.energy(oil.fluid()))));
        data.set(FUEL_TENTHS, fuelTenths(held));
        data.set(DESIGN, designSlot);
        data.set(OIL, oil == null ? 0 : Math.min(Short.MAX_VALUE, oil.amount()));
        data.set(OIL_AVAILABLE, FuelOils.available() ? 1 : 0);
        data.set(OUTPUT, ship == null ? 0 : outputSlot(ship.output));
    }

    /**
     * The engine's ship (null in the world), its duct network's nozzles once formed and, while unformed, the nearest design's missing parts:
     * at most {@link Forming#MAX_READS} block reads, or in the world at most {@link DriveNetworks#MAX_CELLS} for the network.
     */
    private void slowRefresh(EngineControllerBlockEntity engine, @Nullable EngineDesign design) {
        ship = engine.getLevel() instanceof ServerLevel level && level.dimension().equals(ShipManager.SHIPYARD)
                ? ShipManager.byYard(level.getServer(), engine.getBlockPos()) : null;
        DriveNetworks.Network network = design == null ? null : network(engine);
        int[] nozzles = nozzleSlots(network);
        for (int i = 0; i < nozzles.length; i++) data.set(NOZZLES + i, nozzles[i]);
        data.set(ENGINES, engineSlot(network));
        Forming.Nearest nearest = design == null ? engine.nearest() : null;
        data.set(TARGET, nearest == null ? 0 : designSlot(era, nearest.design()));
        data.set(MISSING_CASING, nearest == null ? 0 : nearest.missing().counts().get(Role.CASING));
        data.set(MISSING_WORKING, nearest == null ? 0 : nearest.missing().counts().get(Role.WORKING));
        data.set(MISSING_OUTLET, nearest == null ? 0 : nearest.missing().counts().get(Role.OUTLET));
    }

    /**
     * The formed engine's duct network: aboard, from the ship's own per-revision networks over its north-frame hull; in the world, a
     * capped flood whose jobs are read in the frame of the dock whose berth the engine stands in.
     */
    private @Nullable DriveNetworks.Network network(EngineControllerBlockEntity engine) {
        BlockPos at = engine.getBlockPos();
        DriveNetworks nets;
        if (ship != null) {
            at = at.subtract(ship.yard);
            nets = ship.driveNetworks();
        } else if (engine.getLevel() != null) {
            nets = DriveNetworks.around(at, engine.getLevel()::getBlockState, WORLD_REACH, DriveNetworks.Kinds.TAGS,
                    toShip(dockFacing(docksNear(engine.getLevel(), at), at)));
        } else return null;
        int i = nets.networkOf(at);
        return i < 0 ? null : nets.networks().get(i);
    }

    /** The frames of the docks whose chunks lie within {@link #DOCK_CHUNKS} chunks of {@code at}, among the loaded ones. */
    private static List<DockFrame> docksNear(Level level, BlockPos at) {
        List<DockFrame> frames = new ArrayList<>();
        ChunkPos center = new ChunkPos(at);
        for (int x = center.x - DOCK_CHUNKS; x <= center.x + DOCK_CHUNKS; x++) for (int z = center.z - DOCK_CHUNKS; z <= center.z + DOCK_CHUNKS; z++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk != null) for (var entity : chunk.getBlockEntities().values()) if (entity instanceof DockBlockEntity dock) frames.add(dock.frame());
        }
        return frames;
    }

    /** The facing of the first dock whose berth holds {@code at}, or null when it stands in none. */
    static @Nullable Direction dockFacing(List<DockFrame> docks, BlockPos at) {
        for (DockFrame dock : docks) if (dock.envelope().contains(Vec3.atCenterOf(at))) return dock.facing();
        return null;
    }

    /** The turn from the world into the hull's north frame: the inverse of the berth's rotation, none outside a dock. */
    static Rotation toShip(@Nullable Direction dockFacing) {
        return dockFacing == null ? Rotation.NONE : DockFrame.inverse(DockFrame.rotation(dockFacing));
    }

    /** The screen's nozzle slots for {@code n}: the unblocked main, reverse, side, lift and trim counts, then the blocked; all 0 for none. */
    static int[] nozzleSlots(@Nullable DriveNetworks.Network n) {
        int[] slots = new int[JOBS + 1];
        if (n == null) return slots;
        dev.skydock.ship.NozzleJob[] jobs = dev.skydock.ship.NozzleJob.values();
        for (int i = 0; i < JOBS; i++) slots[i] = Math.min(Short.MAX_VALUE, n.count(jobs[i], false));
        slots[JOBS] = Math.min(Short.MAX_VALUE, n.blocked());
        return slots;
    }

    /** What the screen's nozzle line says for a formed engine. */
    public enum NozzleLine {
        /** On no duct network: it burns but pushes nothing. */
        NO_NETWORK,
        /** Its network reaches no nozzle: it pushes nothing. */
        NONE,
        /** The nozzle counts by job. */
        COUNTS
    }

    /** The nozzle line for an engine on a network of {@code engines} engines with {@code unblocked} and {@code blocked} nozzles. */
    public static NozzleLine nozzleLine(int engines, int unblocked, int blocked) {
        if (engines <= 0) return NozzleLine.NO_NETWORK;
        return unblocked <= 0 && blocked <= 0 ? NozzleLine.NONE : NozzleLine.COUNTS;
    }

    /** Whether the screen adds the amber line for nozzles blowing into a block: only on a network, and only when there are any. */
    public static boolean showsBlocked(int engines, int blocked) { return engines > 0 && blocked > 0; }

    /** The engines on {@code n}, 0 for none. */
    static int engineSlot(@Nullable DriveNetworks.Network n) { return n == null ? 0 : Math.min(Short.MAX_VALUE, n.engines().size()); }

    /** The fuel bar's fill, 0 to 1. */
    public double fuelBar() { return Math.clamp(data.get(FUEL), 0, 1000) / 1000.0; }
    /** Minutes of full-load burning held. */
    public double fuelMinutes() { return Math.max(0, data.get(FUEL_TENTHS)) / 10.0; }
    /** The ship's output aboard in percent, as sent; 0 in the world. */
    public int outputPercent() { return data.get(OUTPUT); }
    /** The formed design, or null while unformed. */
    public @Nullable EngineDesign design() { return designOf(era, data.get(DESIGN)); }
    /** The design the missing counts are for, or null when formed. */
    public @Nullable EngineDesign target() { return designOf(era, data.get(TARGET)); }
    /** The parts of {@code role} still missing from {@link #target}; 0 for the controller. */
    public int missing(Role role) {
        return switch (role) {
            case CASING -> data.get(MISSING_CASING);
            case WORKING -> data.get(MISSING_WORKING);
            case OUTLET -> data.get(MISSING_OUTLET);
            case CONTROLLER -> 0;
        };
    }
    public boolean oilAvailable() { return data.get(OIL_AVAILABLE) != 0; }
    /** The turbine's oil, in mB. */
    public int oil() { return Math.max(0, data.get(OIL)); }
    /** The unblocked nozzles of job {@code job} (0 main, 1 reverse, 2 side, 3 lift, 4 trim) the engine's network feeds. */
    public int nozzles(int job) { return job >= 0 && job < JOBS ? data.get(NOZZLES + job) : 0; }
    /** The engine's network's nozzles that blow into a block. */
    public int blocked() { return data.get(BLOCKED); }
    /** The engines on the formed engine's network, itself included; 0 when it is on none. */
    public int engines() { return Math.max(0, data.get(ENGINES)); }

    @Override public boolean stillValid(Player player) { return controller == null || controller.stillValid(player); }

    /** Shift-click: the engine's slots empty into the inventory, and fuel or crystals from the inventory go into the engine's slots. */
    @Override public ItemStack quickMoveStack(Player player, int index) {
        return FuelSlots.quickMove(slots, index, engineSlots, accepts(era), this::moveItemStackTo);
    }

    @Override public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }
}
