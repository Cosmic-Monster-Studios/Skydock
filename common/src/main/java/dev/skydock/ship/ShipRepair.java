package dev.skydock.ship;

import dev.skydock.data.ShipPattern;
import dev.skydock.engine.EngineControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * The Shipwright's Hammer: restores blueprint cells the hull has lost, paying for them in materials. A lost engine cell is paid for
 * with its part and comes back so that a formed controller only ever stands over its whole body (as a body while its controller stands
 * formed, else as its part); an engine whose shape is all parts again then re-forms aboard.
 */
public final class ShipRepair {
    public static final int PER_USE = 16, REACH = 8;
    private static final int FLAGS = dev.skydock.cargo.PodLoading.FLAGS;
    private ShipRepair() {}

    /** Blueprint cells that are empty now and not blocked, nearest {@code nearLocal} first (ties by y, x, z), at most {@code limit}. */
    public static List<BlockPos> missing(Map<BlockPos, ?> blueprint, Predicate<BlockPos> emptyNow, Predicate<BlockPos> blocked, Vec3 nearLocal, int limit) {
        List<BlockPos> cells = new ArrayList<>();
        for (BlockPos pos : blueprint.keySet()) if (emptyNow.test(pos) && !blocked.test(pos)) cells.add(pos.immutable());
        cells.sort(Comparator.<BlockPos>comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(nearLocal))
                .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        return cells.size() > limit ? new ArrayList<>(cells.subList(0, Math.max(0, limit))) : cells;
    }

    /** Whether the player is on or within {@link #REACH} blocks of the hull. */
    public static boolean near(ServerPlayer player, Ship ship) { return ship.hullWorldBounds().inflate(REACH).contains(player.position()); }

    /** What one restore pass did: how many cells came back, and each item that ran short (once each, in the order met). */
    public record Result(int restored, List<Item> lacking) {}

    /**
     * What restoring a hull would take: {@code missing} cells (skipped ones excluded), {@code needed} items per kind ({@link ShipPattern#itemCount}: two for a double
     * slab), {@code atHand} of each needed item in the stores aboard plus the inventory, and how many cells a restore would bring back
     * with what is at hand ({@code restorable}).
     */
    public record Needs(int missing, Map<Item, Integer> needed, Map<Item, Integer> atHand, int restorable) {}

    /** Restores up to {@link #PER_USE} missing cells for one hammer use and returns how many came back. */
    public static int repair(ServerPlayer player, Ship ship, ItemStack hammer) {
        if (!ShipManager.permitted(player, ship)) { ShipManager.tell(player, "message.skydock.device_not_permitted"); return 0; }
        if (!ship.phase.equals("active") || !ship.dimension.equals(player.level().dimension()) || !near(player, ship)) { ShipManager.tell(player, "message.skydock.repair_too_far"); return 0; }
        var server = player.getServer(); ShipManager.wake(server, ship);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD), world = player.serverLevel(); if (yard == null) return 0;
        List<BlockPos> cells = cells(yard, world, ship, ship.worldToBlock(player.position()));
        if (cells.isEmpty()) { ShipManager.tell(player, "message.skydock.repair_nothing"); return 0; }
        Result result = restoreCells(server, yard, ship, player, stores(yard, ship), cells, () -> !hammer.isEmpty(),
                () -> hammer.hurtAndBreak(1, player, EquipmentSlot.MAINHAND), PER_USE);
        int restored = result.restored();
        if (restored > 0) ShipManager.tell(player, "message.skydock.repaired", restored);
        else if (!result.lacking().isEmpty()) ShipManager.tell(player, "message.skydock.repair_needs_materials", result.lacking().get(0).getDescription());
        else ShipManager.tell(player, "message.skydock.repair_nothing");
        return restored;
    }

    /**
     * What restoring every missing cell of {@code ship} would take, counted with the same cells, skip rule, stores and item counts
     * {@link #restoreAll} uses, so the quote never names fewer blocks than the restore brings back.
     */
    public static Needs needs(ServerPlayer player, Ship ship) {
        var server = player.getServer();
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD), world = player.serverLevel();
        if (yard == null) return new Needs(0, Map.of(), Map.of(), 0);
        List<BlockPos> cells = cells(yard, world, ship, ship.worldToBlock(player.position()));
        List<Container> stores = stores(yard, ship);
        Map<Item, Integer> atHand = new LinkedHashMap<>();
        for (BlockPos p : cells) atHand.putIfAbsent(ShipPattern.itemFor(ship.blueprint.get(p)), 0);
        for (Container store : stores) for (int i = 0; i < store.getContainerSize(); i++) count(atHand, store.getItem(i));
        for (ItemStack stack : player.getInventory().items) count(atHand, stack);
        return tally(cells, p -> ShipPattern.itemFor(ship.blueprint.get(p)), p -> ShipPattern.itemCount(ship.blueprint.get(p)), atHand);
    }
    private static void count(Map<Item, Integer> atHand, ItemStack stack) {
        if (!stack.isEmpty() && atHand.containsKey(stack.getItem()) && usable(stack, stack.getItem())) atHand.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }

    /**
     * Whether {@code stack} may pay for a block of {@code item}: it is that item and holds nothing. A loaded shulker box, a filled bundle
     * or a container item carrying its block entity's data is never spent on a hull, so its contents are never lost.
     */
    static boolean usable(ItemStack stack, Item item) {
        if (!stack.is(item)) return false;
        var contents = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (contents != null && contents.nonEmptyItems().iterator().hasNext()) return false;
        var bundle = stack.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) return false;
        return !stack.has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
    }

    /**
     * The quote's pure core: {@code needed} sums {@code countOf} per item over {@code sorted}; {@code restorable} is what a dry run of
     * {@link #restoreEach} restores, taking from a copy of {@code atHand} with every placement succeeding.
     */
    static Needs tally(List<BlockPos> sorted, Function<BlockPos, Item> itemOf, ToIntFunction<BlockPos> countOf, Map<Item, Integer> atHand) {
        Map<Item, Integer> needed = new LinkedHashMap<>();
        for (BlockPos p : sorted) needed.merge(itemOf.apply(p), countOf.applyAsInt(p), Integer::sum);
        Map<Item, Integer> left = new HashMap<>(atHand);
        Result dry = restoreEach(sorted, itemOf, countOf, item -> {
            int have = left.getOrDefault(item, 0);
            if (have <= 0) return false;
            left.put(item, have - 1); return true;
        }, p -> true, item -> left.merge(item, 1, Integer::sum));
        return new Needs(sorted.size(), needed, Map.copyOf(atHand), dry.restored());
    }

    /**
     * The Repair Gantry's restore: every missing cell of {@code ship} the materials at hand pay for, on the hammer's terms (the same cells,
     * skip rule, item counts, stores and placement, engines re-formed after), with no hammer. It checks neither permission nor range: its
     * caller does.
     */
    public static Result restoreAll(ServerPlayer player, Ship ship) { return restoreAll(player, ship, Integer.MAX_VALUE); }

    /** {@link #restoreAll}, bringing back at most {@code limit} cells. */
    public static Result restoreAll(ServerPlayer player, Ship ship, int limit) {
        var server = player.getServer(); ShipManager.wake(server, ship);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD), world = player.serverLevel();
        if (yard == null) return new Result(0, List.of());
        List<BlockPos> cells = cells(yard, world, ship, ship.worldToBlock(player.position()));
        if (cells.isEmpty()) return new Result(0, List.of());
        return restoreCells(server, yard, ship, player, stores(yard, ship), cells, () -> true, () -> {}, limit);
    }

    /**
     * Restores {@code sorted} cells, each paid for with {@code countOf} of its item all or nothing ({@link #takeAll}): a kind that runs
     * short is recorded in {@code lacking} (once) and skipped for the rest of the pass; a cell that will not place hands its items back
     * and fails its kind too. {@code take} and {@code giveBack} move one item per call.
     */
    static Result restoreEach(List<BlockPos> sorted, Function<BlockPos, Item> itemOf, ToIntFunction<BlockPos> countOf,
                              Predicate<Item> take, Predicate<BlockPos> place, Consumer<Item> giveBack) {
        return restoreEach(sorted, itemOf, countOf, () -> true, take, place, giveBack, Integer.MAX_VALUE);
    }

    /** {@link #restoreEach}, attempting nothing once {@code ready} is false (a broken hammer) and stopping after {@code limit} cells. */
    private static Result restoreEach(List<BlockPos> sorted, Function<BlockPos, Item> itemOf, ToIntFunction<BlockPos> countOf, BooleanSupplier ready,
                                      Predicate<Item> take, Predicate<BlockPos> place, Consumer<Item> giveBack, int limit) {
        List<Item> lacking = new ArrayList<>();
        int restored = restore(sorted, itemOf, (p, item) -> {
            if (!ready.getAsBoolean()) return false;
            int n = countOf.applyAsInt(p);
            if (!takeAll(n, () -> take.test(item), () -> giveBack.accept(item))) { if (!lacking.contains(item)) lacking.add(item); return false; }
            if (!place.test(p)) { for (int i = 0; i < n; i++) giveBack.accept(item); return false; }
            return true;
        }, limit);
        return new Result(restored, List.copyOf(lacking));
    }

    /** Whether a cell is never restored, by the hammer, the gantry or the quote: its block has no item form, or a creature stands in it. */
    static boolean skipped(Item item, boolean occupied) { return item == Items.AIR || occupied; }

    /** The cells a restore works on: empty now and not {@link #skipped}, nearest {@code near} (ship-local) first. */
    private static List<BlockPos> cells(ServerLevel yard, ServerLevel world, Ship ship, Vec3 near) {
        return missing(ship.blueprint, p -> yard.getBlockState(ship.yard.offset(p)).isAir(),
                p -> skipped(ShipPattern.itemFor(ship.blueprint.get(p)), occupied(world, ship, p)), near, Integer.MAX_VALUE);
    }

    /** The containers aboard that a restore takes materials from, before the player's inventory. */
    private static List<Container> stores(ServerLevel yard, Ship ship) {
        List<Container> stores = new ArrayList<>();
        for (BlockPos p : ship.blocks.keySet()) if (yard.getBlockEntity(ship.yard.offset(p)) instanceof Container container && isStorage(container)) stores.add(container);
        return stores;
    }

    /**
     * The per-cell restore the hammer and the gantry share: each cell comes back as {@link EngineControllerBlockEntity#repairState} says
     * (an engine body only round a formed controller, else its part), then neighbours are updated, the ship refreshed and every engine
     * whose shape is whole again re-formed. {@code placed} runs after each block goes in (the hammer's wear).
     */
    private static Result restoreCells(net.minecraft.server.MinecraftServer server, ServerLevel yard, Ship ship, ServerPlayer player, List<Container> stores,
                                       List<BlockPos> cells, BooleanSupplier ready, Runnable placed, int limit) {
        Map<BlockPos, BlockState> done = new LinkedHashMap<>();
        Result result = restoreEach(cells, p -> ShipPattern.itemFor(ship.blueprint.get(p)), p -> ShipPattern.itemCount(ship.blueprint.get(p)), ready,
                item -> take(stores, player, item), p -> {
                    BlockPos at = ship.yard.offset(p);
                    BlockState state = placedState(ship.blueprint.get(p), at, yard::getBlockState);
                    // Same flags as ShipTransfer: no drops land in the shipyard, neighbours are updated once the batch is in.
                    if (!yard.setBlock(at, state, FLAGS)) return false;
                    placed.run(); done.put(p, state); return true;
                }, item -> give(player, item), limit);
        done.forEach((p, state) -> yard.updateNeighborsAt(ship.yard.offset(p), state.getBlock()));
        if (!done.isEmpty()) {
            ShipManager.refresh(server, ship);
            reform(server, yard, ship, done.keySet());
        }
        return result;
    }
    /**
     * The state a lost cell is restored as: its {@link ShipPattern#restoredState base} (no growth, fill or contents, so one item never
     * buys a ripe crop or a lava cauldron), then as {@link EngineControllerBlockEntity#repairState} places an engine cell.
     */
    static BlockState placedState(BlockState planned, BlockPos at, Function<BlockPos, BlockState> world) {
        return EngineControllerBlockEntity.repairState(ShipPattern.restoredState(planned), at, world);
    }
    /** Re-forms each engine a restored cell belongs to whose shape is all parts again (deviation 17), one hull edit per engine. */
    private static void reform(net.minecraft.server.MinecraftServer server, ServerLevel yard, Ship ship, Set<BlockPos> restored) {
        Set<BlockPos> controllers = new LinkedHashSet<>();
        for (BlockPos p : restored) {
            BlockPos controller = EngineControllerBlockEntity.controllerOf(ship.blueprint.get(p), p);
            if (controller != null) controllers.add(controller);
        }
        for (BlockPos controller : controllers)
            if (yard.getBlockEntity(ship.yard.offset(controller)) instanceof EngineControllerBlockEntity engine) engine.reformAboard(server, ship);
    }

    /**
     * Walks {@code sorted} (nearest first) and restores cells until {@code limit} succeed. A kind whose attempt fails
     * (unaffordable) is skipped for the rest of the batch, so it cannot block farther cells of other kinds.
     */
    static <K> int restore(List<BlockPos> sorted, java.util.function.Function<BlockPos, K> kind, java.util.function.BiPredicate<BlockPos, K> attempt, int limit) {
        Set<K> failed = new HashSet<>(); int restored = 0;
        for (BlockPos cell : sorted) {
            if (restored >= limit) break;
            K k = kind.apply(cell);
            if (failed.contains(k)) continue;
            if (attempt.test(cell, k)) restored++; else failed.add(k);
        }
        return restored;
    }
    /** Takes {@code n} of one item, all or nothing: when a {@code take} fails, {@code give} hands back each one already taken. */
    static boolean takeAll(int n, java.util.function.BooleanSupplier take, Runnable give) {
        for (int i = 0; i < n; i++) if (!take.getAsBoolean()) { for (int j = 0; j < i; j++) give.run(); return false; }
        return true;
    }
    private static void give(ServerPlayer player, Item item) { if (!player.getInventory().add(new ItemStack(item))) player.drop(new ItemStack(item), false); }
    /** Chests, barrels and the like; engine fuel slots, fuel bunkers and furnaces are machines, not stores. */
    private static boolean isStorage(Container container) {
        return !(container instanceof dev.skydock.block.EngineBlockEntity) && !(container instanceof EngineControllerBlockEntity) && !(container instanceof dev.skydock.part.FuelBunkerBlockEntity) && !(container instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity)
                && !(container instanceof net.minecraft.world.level.block.entity.HopperBlockEntity) && !(container instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity)
                && !(container instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity) && !(container instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity);
    }
    private static boolean occupied(ServerLevel world, Ship ship, BlockPos cell) {
        AABB box = ship.transform().toWorld(new AABB(cell).move(ship.center().scale(-1)));
        return !world.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator()).isEmpty();
    }
    /** One of {@code item}, from containers aboard first and then the player's inventory. */
    private static boolean take(List<Container> stores, ServerPlayer player, Item item) {
        for (Container store : stores) if (take(store, item)) return true;
        var items = player.getInventory().items;
        for (ItemStack stack : items) if (usable(stack, item)) { stack.shrink(1); player.getInventory().setChanged(); return true; }
        return false;
    }
    private static boolean take(Container store, Item item) {
        for (int i = 0; i < store.getContainerSize(); i++) {
            ItemStack stack = store.getItem(i);
            if (usable(stack, item)) { stack.shrink(1); store.setChanged(); return true; }
        }
        return false;
    }
}
