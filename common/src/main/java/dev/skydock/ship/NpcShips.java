package dev.skydock.ship;

import dev.skydock.Skydock;
import dev.skydock.block.EngineBlockEntity;
import dev.skydock.cargo.CargoPodItem;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoService;
import dev.skydock.cargo.Contract;
import dev.skydock.cargo.Delivery;
import dev.skydock.cargo.PodCargo;
import dev.skydock.cargo.PodLoading;
import dev.skydock.data.DockTier;
import dev.skydock.data.ShipPattern;
import dev.skydock.engine.EngineBodyBlock;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineControllerBlockEntity;
import dev.skydock.engine.EngineDesign;
import dev.skydock.network.ShipNetwork;
import dev.skydock.pirate.Wrecks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Ships no player owns: pirates. Each lives in a shipyard region of its own, taken from the NPC free list, and is never saved as a ship;
 * a restart removes every one, wipes its region and settles the pods it stole.
 */
public final class NpcShips {
    /** Full-load ticks of flight each formed engine of a spawned pirate holds. */
    static final double FUEL = 12_000;
    private NpcShips() {}

    /** The energy, in furnace ticks, that gives a formed {@code design} {@link #FUEL} ticks at full load. */
    static double presetBurn(EngineDesign design) { return FUEL * EngineControllerBlockEntity.burnPerTick(1, design); }

    /**
     * A pirate ship built from {@code pattern}, every cell included, at {@code pose} in {@code dimension}. Its berth is inert: a dock at
     * the pose facing north, which nothing reserves. It has no yard yet. It is named by the name key of the pattern it stands for: its
     * own, or its original's for a steam twin.
     */
    public static Ship prototype(ShipPattern pattern, ResourceKey<Level> dimension, ShipPose pose) {
        Ship ship = new Ship();
        ship.kind = ShipKind.PIRATE; ship.owner = null; ship.team = ""; ship.tier = pattern.tier(); ship.dimension = dimension;
        ship.dock = BlockPos.containing(pose.x(), pose.y(), pose.z()); ship.dockFacing = Direction.NORTH;
        for (ShipPattern.Block block : pattern.blocks()) { ship.blocks.put(block.pos(), block.state()); ship.blueprint.put(block.pos(), block.state()); }
        // the pivot first: setting it rebases a pose that is already there
        ship.initializePivot();
        ship.pose = pose; ship.previousPose = pose;
        ship.moored = false; ship.phase = "active";
        // a steam twin flies under its original's name, so players meet one pirate whatever the pack
        ship.name = "pattern.skydock." + pattern.unlockId().getPath() + ".name";
        return ship;
    }

    /** The first cell, in pattern order, that {@code container} accepts. */
    static Optional<BlockPos> lootCell(List<ShipPattern.Block> blocks, Predicate<BlockPos> container) {
        for (ShipPattern.Block block : blocks) if (container.test(block.pos())) return Optional.of(block.pos());
        return Optional.empty();
    }

    /**
     * Spawns a pirate from {@code pattern} at {@code pose} in {@code level}: it takes a region, pastes the hull into it wiped clean, fuels
     * its engines and stocks its loot container. Null when there is no room at the pose, the shipyard is full, or anything fails, in
     * which case whatever was done is undone.
     */
    public static Ship spawn(MinecraftServer server, ServerLevel level, ShipPattern pattern, ShipPose pose) {
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (yard == null) return null;
        ShipSavedData data = ShipSavedData.get(server);
        Ship ship = prototype(pattern, level.dimension(), pose);
        if (!ShipManager.roomFor(level, ship, pose)) return null;
        int region = data.takeNpcRegion();
        if (region < 0) return null;
        ship.yard = ShipSavedData.yardOf(region);
        data.npcLive.put(ship.id, new ShipSavedData.NpcRegion(ship.id, region, ship.tier, new ArrayList<>()));
        try {
            // the region is on disk as taken before a block goes into it, so a crash from here on still wipes it at the next start
            ShipTransfer.flush(server);
            wipe(yard, ship.yard, ship.tier);
            ShipTransfer.pasteStates(ship, yard);
            presetEngines(yard, ship);
            ResourceKey<net.minecraft.world.level.storage.loot.LootTable> table = ResourceKey.create(Registries.LOOT_TABLE, Skydock.id("pirate/" + ship.tier.key()));
            lootCell(pattern.blocks(), p -> yard.getBlockEntity(ship.yard.offset(p)) instanceof RandomizableContainer)
                    .ifPresent(p -> ((RandomizableContainer) yard.getBlockEntity(ship.yard.offset(p))).setLootTable(table, level.getRandom().nextLong()));
            data.ships.put(ship.id, ship);
            ShipManager.refresh(server, ship); ShipManager.fleetChanged(); ShipManager.forceTickets(server, ship);
            ShipNetwork.syncPlayers(server);
            return ship;
        } catch (RuntimeException e) {
            Skydock.LOGGER.error("Could not spawn pirate ship {} from pattern {}; undoing it", ship.id, pattern.id(), e);
            try { remove(server, ship); }
            catch (RuntimeException again) { Skydock.LOGGER.error("Could not undo the pirate ship {}", ship.id, again); }
            return null;
        }
    }
    /** Every formed engine gets {@link #FUEL} full-load ticks; an old single-block engine gets {@link #FUEL} furnace ticks. */
    private static void presetEngines(ServerLevel yard, Ship ship) {
        for (BlockPos p : ship.enginePositions()) {
            BlockPos at = ship.yard.offset(p);
            BlockEntity entity = yard.getBlockEntity(at);
            if (entity instanceof EngineControllerBlockEntity controller) {
                BlockState state = yard.getBlockState(at);
                if (!(state.getBlock() instanceof EngineControllerBlock block) || state.getValue(EngineControllerBlock.FORMED) <= 0) continue;
                EngineDesign design = EngineDesign.forController(block.era(), state.getValue(EngineControllerBlock.FORMED));
                if (design == null) continue;
                controller.presetBurn(presetBurn(design));
                controller.setChanged();
            } else if (entity instanceof EngineBlockEntity engine) engine.presetBurn(FUEL);
        }
    }

    /** Removes a live NPC ship and wipes and frees its region. The caller settles or releases its stolen pods first. */
    public static void remove(MinecraftServer server, Ship ship) {
        ShipSavedData data = ShipSavedData.get(server);
        ShipManager.closeMenus(server, ship);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (yard != null && ship.yard != null) wipe(yard, ship.yard, ship.tier);
        data.ships.remove(ship.id); ShipManager.fleetChanged();
        ShipManager.releaseTickets(server, ship);
        ShipSavedData.NpcRegion entry = data.npcLive.remove(ship.id);
        if (entry != null) data.freeNpcRegion(entry.region());
        data.setDirty();
        ShipNetwork.syncPlayers(server);
    }

    /** At server start: every NPC ship left from the last run is gone, so its stolen pods are settled and its region wiped and freed. */
    public static void startup(MinecraftServer server) {
        ShipSavedData data = ShipSavedData.get(server);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        for (ShipSavedData.NpcRegion entry : List.copyOf(data.npcLive.values())) {
            try {
                settleAndTell(server, entry.stolen());
                if (yard != null) wipe(yard, ShipSavedData.yardOf(entry.region()), entry.tier());
            } catch (RuntimeException e) {
                // the region still goes to the free list: the next pirate to take it wipes it before pasting
                Skydock.LOGGER.error("Could not clear the pirate region {} of ship {}", entry.region(), entry.ship(), e);
            }
        }
        data.releaseLive();
        data.setDirty();
        Wrecks.clear();
    }

    /**
     * Clears every block in the tier envelope at {@code corner}, block entities first, without drops. It runs as a transfer clear does,
     * so a formed engine is not unformed cell by cell into a hull edit; pipes beside a wiped engine body are told its tank is gone.
     */
    static void wipe(ServerLevel yard, BlockPos corner, DockTier tier) {
        List<BlockPos> bodies = new ArrayList<>();
        boolean was = ShipTransfer.changing;
        ShipTransfer.changing = true;
        try {
            wipe(corner, tier, s -> sectionHasBlocks(yard, s), p -> !yard.getBlockState(p).isAir(),
                    p -> { if (yard.getBlockState(p).getBlock() instanceof EngineBodyBlock) bodies.add(p); yard.removeBlockEntity(p); },
                    p -> yard.setBlock(p, Blocks.AIR.defaultBlockState(), PodLoading.FLAGS));
        } finally { ShipTransfer.changing = was; }
        for (BlockPos p : bodies) EngineControllerBlockEntity.capabilitiesChanged.accept(yard, p);
    }
    private static boolean sectionHasBlocks(ServerLevel yard, SectionPos section) {
        int index = yard.getSectionIndexFromSectionY(section.y());
        if (index < 0 || index >= yard.getSectionsCount()) return false;
        return !yard.getChunk(section.x(), section.z()).getSection(index).hasOnlyAir();
    }
    /**
     * Walks the envelope {@code [corner, corner + (width, height, length))} section by section, skipping sections {@code hasBlocks}
     * calls empty, and for each {@code solid} cell calls {@code removeEntity} and then {@code clear}.
     */
    static void wipe(BlockPos corner, DockTier tier, Predicate<SectionPos> hasBlocks, Predicate<BlockPos> solid, Consumer<BlockPos> removeEntity, Consumer<BlockPos> clear) {
        int x0 = corner.getX(), y0 = corner.getY(), z0 = corner.getZ(), x1 = x0 + tier.width, y1 = y0 + tier.height, z1 = z0 + tier.length;
        for (int sx = SectionPos.blockToSectionCoord(x0); sx <= SectionPos.blockToSectionCoord(x1 - 1); sx++)
            for (int sy = SectionPos.blockToSectionCoord(y0); sy <= SectionPos.blockToSectionCoord(y1 - 1); sy++)
                for (int sz = SectionPos.blockToSectionCoord(z0); sz <= SectionPos.blockToSectionCoord(z1 - 1); sz++) {
                    if (!hasBlocks.test(SectionPos.of(sx, sy, sz))) continue;
                    for (int x = Math.max(x0, sx << 4); x < Math.min(x1, (sx + 1) << 4); x++)
                        for (int y = Math.max(y0, sy << 4); y < Math.min(y1, (sy + 1) << 4); y++)
                            for (int z = Math.max(z0, sz << 4); z < Math.min(z1, (sz + 1) << 4); z++) {
                                BlockPos p = new BlockPos(x, y, z);
                                if (solid.test(p)) { removeEntity.accept(p); clear.accept(p); }
                            }
                }
    }

    /** Holds a chunk loaded under {@code key} with a ship-style ticket, which lapses by itself if never removed. */
    public static void addTicket(MinecraftServer server, ResourceKey<Level> dimension, ChunkPos chunk, UUID key) {
        ServerLevel level = server.getLevel(dimension);
        if (level != null) ShipManager.ticket(level, chunk, key, true);
    }
    public static void removeTicket(MinecraftServer server, ResourceKey<Level> dimension, ChunkPos chunk, UUID key) {
        ServerLevel level = server.getLevel(dimension);
        if (level != null) ShipManager.ticket(level, chunk, key, false);
    }

    /**
     * Loses each stolen pod to its contract, as a pod that fell out of the world is lost. Returns the holders whose contract changed:
     * a pod already delivered or lost, or one whose contract is gone, changes nothing.
     */
    public static Set<UUID> settle(CargoSavedData data, Collection<PodCargo> stolen) { return lost(data, stolen).keySet(); }

    /** The cargo names lost, by holder, in the order their pods were settled. */
    private static Map<UUID, Set<String>> lost(CargoSavedData data, Collection<PodCargo> stolen) {
        Map<UUID, Set<String>> changed = new LinkedHashMap<>();
        for (PodCargo pod : List.copyOf(stolen)) {
            Map.Entry<UUID, Contract> holder = data.findContract(pod.tag().contract());
            if (holder == null) continue;
            Contract contract = holder.getValue(); int index = pod.tag().index();
            // read the change from the contract: lose answers a real loss that does not settle exactly as it answers a repeat
            boolean before = contract.lost.contains(index);
            Delivery.Result result = Delivery.lose(contract, index);
            if (before || !contract.lost.contains(index)) continue;
            CargoService.applyResult(data, holder.getKey(), contract, result);
            changed.computeIfAbsent(holder.getKey(), k -> new LinkedHashSet<>()).add(contract.cargoKey);
        }
        return changed;
    }

    /** Settles the stolen pods and tells each holder: at once when online, else at their next terminal visit. */
    public static void settleAndTell(MinecraftServer server, Collection<PodCargo> stolen) {
        if (stolen.isEmpty()) return;
        CargoSavedData data = CargoSavedData.get(server);
        lost(data, stolen).forEach((holder, cargo) -> {
            ServerPlayer online = server.getPlayerList().getPlayer(holder);
            if (online != null) {
                for (String key : cargo) ShipManager.tell(online, "message.skydock.pirate_cargo_lost", Component.translatable(CargoPodItem.nameKey(key)));
                CargoService.sync(online);
            } else {
                data.profile(holder).pirated.addAll(cargo);
                data.setDirty();
            }
        });
    }

    /** The pods {@code ship} holds, which it gives up: its list is emptied. Empty, and nothing changed, for a ship with no entry. */
    public static List<PodCargo> takeStolen(ShipSavedData data, UUID ship) {
        ShipSavedData.NpcRegion entry = data.npcLive.get(ship);
        if (entry == null) return List.of();
        List<PodCargo> taken = List.copyOf(entry.stolen());
        entry.stolen().clear();
        data.setDirty();
        return taken;
    }
}
