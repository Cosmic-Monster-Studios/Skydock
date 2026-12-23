package dev.skydock.ship;

import dev.skydock.Skydock;
import dev.skydock.block.*;
import dev.skydock.network.ShipNetwork;
import dev.skydock.storage.Stores;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import org.jetbrains.annotations.Nullable;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;

public final class ShipInteractions {
    public record Hit(Ship ship, BlockHitResult localHit, double distance) {}
    /**
     * A screen open on the block at {@code pos} aboard. {@code cells}: what another mod's screen may look up through its player's level
     * ({@link RemoteCells}), empty for a block that is not storage; null for a vanilla or Skydock block, whose screen looks nothing up.
     */
    record RemoteMenu(UUID ship, BlockPos pos, BlockState state, AbstractContainerMenu menu, @Nullable Set<BlockPos> cells) {}
    private static final Map<UUID, RemoteMenu> menus = new HashMap<>();
    private static final Map<UUID, Long> lastUse = new HashMap<>();
    public static void clear() { menus.clear(); lastUse.clear(); ShipNetwork.reset(); }

    public static Hit pick(Player player) {
        Vec3 start = player.getEyePosition(), end = start.add(player.getLookAngle().scale(player.blockInteractionRange()));
        return pick(player, start, end);
    }
    private static Hit pick(Player player, Vec3 start, Vec3 end) {
        BlockHitResult terrain = player.level().clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double nearest = terrain.getType() == HitResult.Type.MISS ? start.distanceToSqr(end) : start.distanceToSqr(terrain.getLocation());
        // A closer entity keeps normal use/attack priority (boarding and combat remain vanilla).
        for (var entity : player.level().getEntities(player, player.getBoundingBox().expandTowards(end.subtract(start)).inflate(1), e -> e.isPickable())) {
            Optional<Vec3> hit = entity.getBoundingBox().inflate(entity.getPickRadius()).clip(start, end);
            if (hit.isPresent()) nearest = Math.min(nearest, start.distanceToSqr(hit.get()));
        }
        Hit result = null;
        for (Ship ship : ShipManager.ships(player.level())) {
            Hit hit = pickHull(ship, start, end, nearest);
            if (hit != null) { nearest = hit.distance; result = hit; }
        }
        return result;
    }
    /**
     * The first block of {@code ship}'s hull that the world segment from {@code start} to {@code end} strikes, if it is nearer than
     * {@code nearest} (squared distance), else null. Every hull cell along the segment is tried, so a block in front of another, or
     * one the eye starts inside, is the one struck. A deployed boarding-ramp tread nearer than any hull block stops the segment too:
     * its hit is a {@code MISS}-type result on the cell holding the tread, which {@link #use} ignores.
     */
    static Hit pickHull(Ship ship, Vec3 start, Vec3 end, double nearest) {
        AABB segment = new AABB(start, end).inflate(.01);
        List<AABB> treads = ship.rampBoxes();
        // A far tread lies outside the tier envelope.
        if (!ship.bounds().inflate(1).intersects(segment) && (treads.isEmpty() || !ship.collisionWorldBounds().inflate(1).intersects(segment))) return null;
        Vec3 localStart = ship.worldToBlock(start), localEnd = ship.worldToBlock(end);
        ShipBlockView view = new ShipBlockView(ship);
        AABB range = new AABB(localStart, localEnd).inflate(1);
        Hit result = null;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(range.minX, range.minY, range.minZ), BlockPos.containing(range.maxX, range.maxY, range.maxZ))) {
            BlockState state = ship.state(pos); if (state.isAir()) continue;
            BlockHitResult hit = state.getShape(view, pos).clip(localStart, localEnd, pos);
            if (hit == null) continue;
            double d = localStart.distanceToSqr(hit.getLocation());
            if (d < nearest) { nearest = d; result = new Hit(ship, hit.withPosition(pos.immutable()), d); }
        }
        Vec3 center = ship.center();
        for (AABB tread : treads) {
            AABB local = tread.move(center.x, 0, center.z);
            BlockHitResult hit = AABB.clip(List.of(local), localStart, localEnd, BlockPos.ZERO);
            if (hit == null) continue;
            double d = localStart.distanceToSqr(hit.getLocation());
            if (d < nearest) { nearest = d; result = new Hit(ship, BlockHitResult.miss(hit.getLocation(), hit.getDirection(), BlockPos.containing(local.getCenter())), d); }
        }
        return result;
    }
    public static void useViewed(ServerPlayer player, UUID id, double tick, Vec3 localEye, Vec3 localRay) {
        Ship ship = ShipManager.get(player.getServer(), id);
        if (ship == null || !ship.phase.equals("active") || !ship.dimension.equals(player.level().dimension()) || !ship.history.contains(tick)) return;
        if (!Double.isFinite(tick) || !finite(localEye) || !finite(localRay) || localRay.lengthSqr() < .01
                || localRay.length() > player.blockInteractionRange() + .001) return;
        if (!viewMatches(ship.history.sample(tick), ship.pose, ship.center(), localEye, localRay, player.getEyePosition(), player.getLookAngle())) return;
        Vec3 start = ship.blockToWorld(localEye), end = start.add(ShipPose.rotate(localRay, ship.pose.yaw()));
        // The reported eye may be up to 1.5 blocks from the real one, which must not put the cast beyond a wall.
        if (!clearOfTerrain(player.level(), player.getEyePosition(), start, net.minecraft.world.phys.shapes.CollisionContext.of(player))) return;
        Hit hit = pick(player, start, end);
        if (hit != null && hit.ship.id.equals(id) && acceptUse(player)) use(player, hit);
    }
    /**
     * Whether the eye and ray a client reports, in the hull's block frame as it saw the hull at pose {@code viewed}, belong to the
     * player whose real eye and look the server has. A player off the hull keeps their place in the world while it moves, so the
     * viewed ray is checked in the world at the viewed pose. A player the hull carries (pilot, seated or standing crew) is kept in
     * the hull's frame at its current pose, which the viewed pose trails while it moves, so the ray is also checked there.
     */
    static boolean viewMatches(ShipPose viewed, ShipPose now, Vec3 center, Vec3 localEye, Vec3 localRay, Vec3 eye, Vec3 look) {
        return viewMatchesAt(viewed, center, localEye, localRay, eye, look) || viewMatchesAt(now, center, localEye, localRay, eye, look);
    }
    private static boolean viewMatchesAt(ShipPose pose, Vec3 center, Vec3 localEye, Vec3 localRay, Vec3 eye, Vec3 look) {
        return pose.toWorld(localEye.subtract(center)).distanceToSqr(eye) <= 2.25 && ShipPose.rotate(localRay.normalize(), pose.yaw()).dot(look) >= .95;
    }
    /** Whether no terrain block lies between the player's real eye and the start of the cast built from the eye their client reported. */
    static boolean clearOfTerrain(net.minecraft.world.level.BlockGetter level, Vec3 eye, Vec3 start, net.minecraft.world.phys.shapes.CollisionContext context) {
        return level.clip(new ClipContext(eye, start, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, context)).getType() == HitResult.Type.MISS;
    }
    private static boolean finite(Vec3 v) { return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z); }
    private static boolean acceptUse(ServerPlayer player) {
        long tick = player.level().getGameTime();
        if (tick - lastUse.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2) < 3) return false;
        lastUse.put(player.getUUID(), tick); return true;
    }
    public static void useFromLook(ServerPlayer player) {
        if (!acceptUse(player)) return;
        Hit hit = pick(player); if (hit == null) return;
        use(player, hit);
    }
    public static void use(ServerPlayer player, Hit hit) {
        // A boarding-ramp tread stops the click and does nothing.
        if (hit.localHit.getType() == HitResult.Type.MISS) return;
        Ship ship = hit.ship; BlockPos local = hit.localHit.getBlockPos();
        if (ship.kind != ShipKind.PLAYER) { useNpc(player, ship, local, hit.localHit); return; }
        if (!ShipManager.permitted(player, ship)) { ShipManager.tell(player, "message.skydock.device_not_permitted"); return; }
        ShipManager.wake(player.getServer(), ship);
        BlockState state = ship.state(local);
        ItemStack held = player.getMainHandItem();
        // The hammer on a dented armour plate mends a dent instead of restoring blocks.
        if (held.is(SkydockBlocks.SHIPWRIGHT_HAMMER.get()) && state.is(SkydockBlocks.ARMOUR_PLATE.get()) && dev.skydock.part.ArmourPlateBlock.mend(player, ship, local)) return;
        if (held.is(SkydockBlocks.SHIPWRIGHT_HAMMER.get())) { ShipRepair.repair(player, ship, held); return; }
        if (held.isEmpty() && state.is(SkydockBlocks.CARGO_POD.get())) { dev.skydock.cargo.PodLoading.take(player, ship, local); return; }
        DeviceBlock.Kind kind = deviceKind(state);
        // On a device a pod or the anchor stays out of the way, so the helm and seats still work with it in hand.
        if (kind == null && held.is(SkydockBlocks.CARGO_POD_ITEM.get())) { dev.skydock.cargo.PodLoading.place(player, ship, hit); return; }
        if (kind == null && held.is(SkydockBlocks.WARP_ANCHOR.get())) { dev.skydock.item.WarpAnchorItem.bind(player, held, ship.dimension, ship.dock, ship.name); return; }
        if (state.getBlock() instanceof dev.skydock.part.RivetedPlatingBlock) {
            Optional<dev.skydock.part.PlatingColor> paint = dev.skydock.part.PlatingColor.paint(held, state.getValue(dev.skydock.part.RivetedPlatingBlock.COLOR));
            if (paint.isPresent()) {
                // A refused edit (a cell that is not a key, a hull that is not editable) spends nothing.
                if (ShipEdits.setState(player.getServer(), ship, local, state.setValue(dev.skydock.part.RivetedPlatingBlock.COLOR, paint.get()))) {
                    Vec3 at = ship.blockToWorld(Vec3.atCenterOf(local));
                    player.level().playSound(null, at.x, at.y, at.z, dev.skydock.part.RivetedPlatingBlock.paintSound(held), SoundSource.BLOCKS, 1f, 1f);
                    if (dev.skydock.part.PlatingColor.spends(held, player.getAbilities().instabuild)) held.shrink(1);
                }
                return;
            }
        }
        if (player.isShiftKeyDown() && kind != null) {
            AbstractContainerMenu before = player.containerMenu;
            dev.skydock.menu.DeviceMenu.openShip(player, ship, local, kind);
            if (player.containerMenu != before) menus.put(player.getUUID(), new RemoteMenu(ship.id, local.immutable(), state, player.containerMenu, null));
            return;
        }
        if (activate(player, ship, local, kind, hit.localHit.getLocation())) return;
        openRemoteBlockMenu(player, ship, local, state, hit.localHit);
    }
    /**
     * Nobody uses an NPC ship. Its loot container opens, through the real block in the shipyard, to whoever {@link ShipManager#mayLoot}
     * allows; everything else aboard says whose ship it is, or that the crews who sank the wreck have first claim on it.
     */
    private static void useNpc(ServerPlayer player, Ship ship, BlockPos local, BlockHitResult localHit) {
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD);
        if (yard != null && opensAsLoot(yard.getBlockEntity(ship.yard.offset(local)))) {
            if (ShipManager.mayLoot(player, ship)) { ShipManager.wake(player.getServer(), ship); openRemoteBlockMenu(player, ship, local, ship.state(local), localHit); return; }
            if (ship.wrecked && dev.skydock.pirate.Wrecks.creditedOnly(ship.id, player.getServer().overworld().getGameTime())) {
                ShipManager.tell(player, "message.skydock.pirate_loot_credited"); return;
            }
        }
        ShipManager.tell(player, "message.skydock.pirate_hull");
    }
    /** Only a loot container opens on an NPC ship: not a cannon, an engine controller, a bunker or a rack, which are containers too. */
    static boolean opensAsLoot(net.minecraft.world.level.block.entity.BlockEntity entity) {
        return entity instanceof net.minecraft.world.RandomizableContainer;
    }
    private static DeviceBlock.Kind deviceKind(BlockState state) {
        if (state.is(SkydockBlocks.HELM.get())) return DeviceBlock.Kind.HELM;
        if (state.is(SkydockBlocks.CLAMP.get())) return DeviceBlock.Kind.CLAMP;
        if (state.is(SkydockBlocks.SEAT.get())) return DeviceBlock.Kind.SEAT;
        if (state.is(SkydockBlocks.LIFT_CELLS)) return DeviceBlock.Kind.LIFT;
        if (state.is(SkydockBlocks.BALLAST.get())) return DeviceBlock.Kind.BALLAST;
        if (state.is(SkydockBlocks.ENGINE_TELEGRAPH.get())) return DeviceBlock.Kind.TELEGRAPH;
        if (state.is(SkydockBlocks.SHIPS_BELL.get())) return DeviceBlock.Kind.BELL;
        if (state.is(SkydockBlocks.AETHER_CANNON.get())) return DeviceBlock.Kind.CANNON;
        return null;
    }
    /** {@code hitLocation} is where the use struck the block in the ship's frame; null for a use from a menu. */
    private static boolean activate(ServerPlayer player, Ship ship, BlockPos local, DeviceBlock.Kind kind, Vec3 hitLocation) {
        if (ship.kind != ShipKind.PLAYER) return true;           // nobody works an NPC ship's devices
        if (kind == DeviceBlock.Kind.TELEGRAPH) return ringTelegraph(player, ship, local, hitLocation);
        if (kind == DeviceBlock.Kind.BELL) { dev.skydock.part.ShipsBell.ringAboard(player.getServer(), ship, local); return true; }
        if (kind == DeviceBlock.Kind.CANNON) { if (!loadCannon(player, ship, local, hitLocation)) manCannon(player, ship, local); return true; }
        if (kind == DeviceBlock.Kind.HELM) {
            if (player.getUUID().equals(ship.pilot)) { ShipManager.release(player); return true; }
            if (ship.pilot != null) { ShipManager.tell(player, "message.skydock.helm_occupied"); return true; }
            // A held unmooring still hands over the helm: the ship stays moored until the ramps clear, or the hold runs out and drops the pilot.
            if (ship.moored) Moorings.requestUnmoor(player.getServer(), ship, player, true);
            ship.pilot = player.getUUID(); ship.pilotHelm = local.immutable(); ship.lastInputTick = player.level().getGameTime();
            ship.pilotAnchor = ship.worldToBlock(player.position());
            ship.seated.remove(player.getUUID());
            if (player.getAbilities().flying) { player.getAbilities().flying = false; player.onUpdateAbilities(); }
            ShipManager.tell(player, Component.translatable("message.skydock.helm_engaged", Component.keybind("key.forward"), Component.keybind("key.back"),
                    Component.keybind("key.left"), Component.keybind("key.right"), Component.keybind("key.jump"), Component.keybind("key.sneak"),
                    Component.keybind("key.skydock.telegraph_ahead"), Component.keybind("key.skydock.telegraph_astern"),
                    Component.keybind("key.skydock.cruise"), Component.keybind("key.skydock.release"))); return true;
        }
        if (kind == DeviceBlock.Kind.CLAMP) {
            // The clamp releases anywhere; it secures only where Moorings allows.
            if (ship.moored) {
                if (Moorings.requestUnmoor(player.getServer(), ship, player) == Moorings.Unmoor.NOW) ShipManager.tell(player, "message.skydock.clamp_released");
                return true;
            }
            if (!Moorings.canMoor(player.serverLevel(), ship)) { ShipManager.tell(player, "message.skydock.clamp_too_far"); return true; }
            Moorings.moor(player.getServer(), ship); ShipManager.tell(player, "message.skydock.clamp_secured"); return true;
        }
        if (kind == DeviceBlock.Kind.SEAT) {
            if (local.equals(ship.seated.get(player.getUUID()))) { ship.seated.remove(player.getUUID()); ShipManager.tell(player, "message.skydock.seat_stand"); return true; }
            if (ship.seated.containsValue(local)) { ShipManager.tell(player, "message.skydock.seat_occupied"); return true; }
            ship.seated.put(player.getUUID(), local.immutable()); ShipManager.tell(player, Component.translatable("message.skydock.seated", Component.keybind("key.skydock.release"))); return true;
        }
        return kind == DeviceBlock.Kind.LIFT || kind == DeviceBlock.Kind.BALLAST;
    }
    /**
     * A direct use with Aether Charges in either hand (the main hand first, as in the world) loads the cannon's block entity in the
     * shipyard; returns whether it did, so a use with charges never also mans the cannon.
     */
    private static boolean loadCannon(ServerPlayer player, Ship ship, BlockPos local, Vec3 hitLocation) {
        if (hitLocation == null) return false;
        ItemStack held = player.getMainHandItem().is(SkydockBlocks.AETHER_CHARGE.get()) ? player.getMainHandItem() : player.getOffhandItem();
        if (!held.is(SkydockBlocks.AETHER_CHARGE.get())) return false;
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD);
        if (yard == null || !(yard.getBlockEntity(ship.yard.offset(local)) instanceof dev.skydock.gun.CannonBlockEntity cannon)) return true;
        dev.skydock.gun.AetherCannonBlock.tellLoaded(player, cannon.load(held, player.getAbilities().instabuild));
        return true;
    }
    /** Mans the cannon like a seat, from the cell behind its breech, or stands down from it; the pilot stays at the helm. */
    private static void manCannon(ServerPlayer player, Ship ship, BlockPos local) {
        if (local.equals(ship.seated.get(player.getUUID()))) { ship.seated.remove(player.getUUID()); ShipManager.tell(player, "message.skydock.cannon_stand"); return; }
        if (ship.seated.containsValue(local)) { ShipManager.tell(player, "message.skydock.cannon_occupied"); return; }
        if (player.getUUID().equals(ship.pilot)) { ShipManager.tell(player, "message.skydock.cannon_pilot"); return; }
        if (CrewStation.blocked(ship, local)) { ShipManager.tell(player, "message.skydock.cannon_blocked"); return; }
        ship.seated.put(player.getUUID(), local.immutable());
        ShipManager.tell(player, Component.translatable("message.skydock.cannon_manned", Component.keybind("key.attack"), Component.keybind("key.skydock.fire"),
                Component.keybind("key.skydock.release")));
    }
    /** Any permitted crew member rings the telegraph from anywhere aboard: the upper half of the block ahead, the lower half astern. Always handled. */
    private static boolean ringTelegraph(ServerPlayer player, Ship ship, BlockPos local, Vec3 hitLocation) {
        MinecraftServer server = player.getServer();
        if (hitLocation == null || server == null) return true;
        if (!Telegraph.ready(server.overworld().getGameTime(), ship.telegraphTick, 4)) return true;
        // Only a ship at STOP is ever refused, so the block can always ring back toward STOP.
        String refusal = Telegraph.refusal(ship.moored, ship.engines, ship.telegraph);
        if (refusal != null) { ShipManager.tell(player, refusal); return true; }
        ShipManager.stepTelegraph(server, ship, Telegraph.blockDelta(hitLocation.y - local.getY()), ship.blockToWorld(Vec3.atCenterOf(local)));
        player.displayClientMessage(Component.translatable("message.skydock.telegraph_rung", Component.translatable(Telegraph.key(ship.telegraph))), true);
        return true;
    }
    public static boolean activateFromMenu(ServerPlayer player, UUID shipId, BlockPos local, DeviceBlock.Kind expected) {
        Ship ship = ShipManager.get(player.getServer(), shipId);
        if (ship == null || !ship.phase.equals("active") || !ship.dimension.equals(player.level().dimension()) || !ShipManager.permitted(player, ship)
                || player.position().distanceToSqr(ship.blockToWorld(Vec3.atCenterOf(local))) >= 64) return false;
        ShipManager.wake(player.getServer(), ship);
        if (deviceKind(ship.state(local)) != expected) return false;
        return activate(player, ship, local, expected, null);
    }
    private static void openRemoteBlockMenu(ServerPlayer player, Ship ship, BlockPos local, BlockState state, BlockHitResult localHit) {
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD);
        BlockPos at = ship.yard.offset(local); BlockState actual = yard.getBlockState(at);
        // The shipyard's dimension type disables beds and anchors, and vanilla answers that by exploding them inside the hull.
        if (actual.getBlock() instanceof net.minecraft.world.level.block.BedBlock || actual.getBlock() instanceof net.minecraft.world.level.block.RespawnAnchorBlock) {
            ShipManager.tell(player, "message.skydock.bed_docked_only"); return;
        }
        if (actual.is(SkydockBlocks.DOCKED_STORAGE)) { ShipManager.tell(player, "message.skydock.opens_docked_only"); return; }
        BlockHitResult remapped = new BlockHitResult(localHit.getLocation().add(Vec3.atLowerCornerOf(ship.yard)), localHit.getDirection(), at, localHit.isInside());
        AbstractContainerMenu before = player.containerMenu;
        // Use the real block, preserving its menu, slots and BE tick: the held item on it first (a bucket into a tank), then the block
        // alone. Item placement is deliberately absent: the one thing ever set down beside a hull block here is a garden crop.
        boolean held = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
        boolean garden = Gardening.open(player, ship);
        Runnable use = () -> useAboard(player.isSecondaryUseActive(), held, ShipEdits.editable(ship),
                hand -> yard.getBlockState(at).useItemOn(player.getItemInHand(hand), yard, player, hand, remapped),
                () -> yard.getBlockState(at).useWithoutItem(yard, player, remapped),
                () -> garden && Gardening.pick(player, ship, yard, local), hand -> garden && Gardening.use(player, ship, yard, hand, remapped));
        if (yard.getBlockEntity(at) != null && Skydock.anotherMods(BuiltInRegistries.BLOCK.getKey(actual.getBlock()))) useModded(player, ship, yard, local, actual, use);
        else {
            use.run();
            if (player.containerMenu != before) menus.put(player.getUUID(), new RemoteMenu(ship.id, local.immutable(), actual, player.containerMenu, null));
        }
        resyncAfterUse(ship, actual, yard.getBlockState(at), () -> { ShipManager.refresh(player.getServer(), ship); ShipNetwork.syncPlayers(player.getServer()); });
    }
    /**
     * A use on another mod's block. The client is told which cells its screen will look up before the use can open one, and hears
     * otherwise when none opened. A block that is not storage is used without them: its screen may not open aboard.
     */
    private static void useModded(ServerPlayer player, Ship ship, ServerLevel yard, BlockPos local, BlockState state, Runnable use) {
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        Set<BlockPos> cells = Stores.isStorage(state) ? cells(ship.yard.offset(local), yard::getBlockState) : Set.of();
        ShipNetwork.openCells(player, yard, cells);
        try { inCells(player, ship, cells, use); }
        finally {
            if (player.containerMenu != player.inventoryMenu) menus.put(player.getUUID(), new RemoteMenu(ship.id, local.immutable(), state, player.containerMenu, cells));
            else ShipNetwork.closeCells(player);
            cells.forEach(HullWatch.SERVER::look);
        }
    }
    /** The cells a screen opened on {@code at} looks up: that one and each neighbour of the same block, which is how a double chest finds its other half. */
    static Set<BlockPos> cells(BlockPos at, Function<BlockPos, BlockState> states) {
        Set<BlockPos> cells = new LinkedHashSet<>(List.of(at.immutable())); Block block = states.apply(at).getBlock();
        for (Direction side : Direction.values()) if (states.apply(at.relative(side)).is(block)) cells.add(at.relative(side));
        return cells;
    }
    /** Runs {@code body} with {@code cells} findable through the player's own level; true when it looked one up. */
    private static boolean inCells(ServerPlayer player, Ship ship, Set<BlockPos> cells, Runnable body) {
        if (cells.isEmpty()) { body.run(); return false; }
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD);
        return RemoteCells.run(new RemoteCells.Scope(player, player.level(), cells, yard::getBlockEntity, yard::getBlockState, at -> near(player, ship, at.subtract(ship.yard))), body);
    }
    /** Whether {@code player} is close enough to the block at {@code local} to keep its screen open. */
    private static boolean near(Player player, Ship ship, BlockPos local) { return player.position().distanceToSqr(ship.blockToWorld(Vec3.atCenterOf(local))) < 64; }
    /** Whether every cell a screen looks up still holds its block: a chest that lost its other half may show items that are gone. */
    static boolean unbroken(Set<BlockPos> cells, Block block, Function<BlockPos, BlockState> states) { return cells.stream().allMatch(cell -> states.apply(cell).is(block)); }
    /** What a mod's packet makes of the screen its player had open aboard. */
    enum After { KEEP, ADOPT, CLEAR }
    /**
     * {@code was} is the screen that was open when the packet came, {@code open} the one open since, if any. {@code found}: the packet
     * looked the ship's block up, as another tab of the same chest does to open. {@code now} differs from {@code was} when the packet was
     * itself a use aboard, which put what it opened on record: on a slow connection a held use repeats before the first screen is seen.
     */
    static After after(RemoteMenu was, @Nullable RemoteMenu now, @Nullable AbstractContainerMenu open, boolean found) {
        if (open == was.menu) return After.KEEP;
        if (now != null && now != was) return now.cells == null ? After.CLEAR : After.KEEP;
        return found && open != null ? After.ADOPT : After.CLEAR;
    }
    /**
     * Runs a mod's packet from {@code player}. While they have a mod's screen open aboard its block stays findable, so its buttons work,
     * and a screen the packet opens in its place is the ship's too if opening it took the ship's block. A screen that may no longer be
     * open is closed first, and the packet then finds what it would anywhere.
     */
    public static void duringPacket(ServerPlayer player, Runnable packet) {
        RemoteMenu remote = menus.get(player.getUUID());
        if (remote == null || remote.cells == null || remote.menu != player.containerMenu || RemoteCells.running(player)) { packet.run(); return; }
        if (!validRemoteMenu(player, remote.menu)) { player.closeContainer(); packet.run(); return; }
        boolean found = false;
        try { found = inCells(player, ShipManager.get(player.getServer(), remote.ship), remote.cells, packet); }
        finally {
            switch (after(remote, menus.get(player.getUUID()), player.containerMenu == player.inventoryMenu ? null : player.containerMenu, found)) {
                case KEEP -> {}
                case ADOPT -> menus.put(player.getUUID(), new RemoteMenu(remote.ship, remote.pos, remote.state, player.containerMenu, remote.cells));
                case CLEAR -> { menus.remove(player.getUUID(), remote); ShipNetwork.closeCells(player); }
            }
        }
    }
    /**
     * {@code menu} leaves {@code player}'s screen. Another mod's, opened aboard, puts its things away with its block still findable, is
     * forgotten, and the client drops its stand-ins, unless a packet of theirs closed it: {@link #duringPacket} settles both once it knows
     * what replaced it, as the next tab reads the stand-ins. Any other closes as always.
     */
    public static void closing(ServerPlayer player, AbstractContainerMenu menu) {
        RemoteMenu remote = menus.get(player.getUUID());
        if (remote == null || remote.menu != menu || remote.cells == null) { menu.removed(player); return; }
        Ship ship = ShipManager.get(player.getServer(), remote.ship); boolean switching = RemoteCells.running(player);
        try { inCells(player, ship, ship == null ? Set.of() : remote.cells, () -> menu.removed(player)); }
        finally { remote.cells.forEach(HullWatch.SERVER::look); if (!switching) { menus.remove(player.getUUID(), remote); ShipNetwork.closeCells(player); } }
    }
    /** Closes every screen open on a block aboard {@code ship}: its blocks are about to move, or are stuck half-way. */
    static void closeAboard(MinecraftServer server, UUID ship) { sweep(menus, (id, remote) -> !remote.ship.equals(ship), (id, remote) -> close(server, id, remote)); }
    private static void close(MinecraftServer server, UUID id, RemoteMenu remote) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null && player.containerMenu == remote.menu) player.closeContainer();
    }
    /** Closes every entry of {@code open} that does not {@code stay}. Closing one may change the map, and an entry that was replaced meanwhile is kept. */
    static <K, V> void sweep(Map<K, V> open, BiPredicate<K, V> stays, BiConsumer<K, V> close) {
        Map.copyOf(open).forEach((key, value) -> { if (!stays.test(key, value)) { close.accept(key, value); open.remove(key, value); } });
    }
    /**
     * A use on a block aboard in vanilla's order, with {@link Gardening} standing in for the item's own use against the face: each
     * hand's item on the block, for the main hand a ripe crop's picking and the block on its own when the item passes to it, then the
     * hand's item in the garden. Sneaking with anything in hand skips the block and the picking but not the garden item, as in the
     * world. A hull that cannot be edited gets only the block's own use, so no held item changes it. True when a step claimed the use.
     */
    static boolean useAboard(boolean secondary, boolean held, boolean editable,
                             java.util.function.Function<net.minecraft.world.InteractionHand, net.minecraft.world.ItemInteractionResult> itemUse,
                             java.util.function.Supplier<net.minecraft.world.InteractionResult> plainUse,
                             java.util.function.BooleanSupplier pick, java.util.function.Predicate<net.minecraft.world.InteractionHand> gardenUse) {
        if (!editable) return plainUse.get().consumesAction();
        for (var hand : net.minecraft.world.InteractionHand.values()) {
            if (!(secondary && held)) {
                var result = itemUse.apply(hand);
                if (result.consumesAction()) return true;
                if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == net.minecraft.world.InteractionHand.MAIN_HAND
                        && (pick.getAsBoolean() || plainUse.get().consumesAction())) return true;
            }
            if (gardenUse.test(hand)) return true;
        }
        return false;
    }
    /** A use that changed the block state bumps the revision and resyncs at once; a use that changed none sends nothing. */
    static boolean resyncAfterUse(Ship ship, BlockState before, BlockState after, Runnable resync) {
        if (before == after) return false;
        ship.revision++; resync.run(); return true;
    }
    public static boolean validRemoteMenu(Player player, AbstractContainerMenu menu) {
        RemoteMenu remote = menus.get(player.getUUID());
        if (remote == null || remote.menu != menu || player.getServer() == null) return false;
        Ship ship = ShipManager.get(player.getServer(), remote.ship);
        if (ship == null || !ship.phase.equals("active") || !ship.dimension.equals(player.level().dimension()) || !(ship.kind == ShipKind.PLAYER ? ShipManager.permitted(player, ship) : ShipManager.mayLoot(player, ship))) return false;
        ShipManager.wake(player.getServer(), ship);
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD);
        return yard != null && yard.getBlockState(ship.yard.offset(remote.pos)).is(remote.state.getBlock()) && player.isAlive() && near(player, ship, remote.pos)
                && (remote.cells == null || unbroken(remote.cells, remote.state.getBlock(), yard::getBlockState));
    }
    public static boolean menuStillValid(Player player, AbstractContainerMenu menu) {
        RemoteMenu remote = menus.get(player.getUUID());
        return remote != null && remote.menu == menu ? validRemoteMenu(player, menu) : menu.stillValid(player);
    }
    public static void tick(MinecraftServer server) {
        sweep(menus, (id, remote) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            return player != null && player.containerMenu == remote.menu && validRemoteMenu(player, remote.menu);
        }, (id, remote) -> close(server, id, remote));
        // A seated player is carried to the seat every tick, so one far from the hull left by teleport or ender pearl.
        for (ServerLevel level : server.getAllLevels()) for (Ship ship : ShipManager.ships(level)) ship.seated.keySet().removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || !player.isAlive() || player.level() != level || ShipAttachment.strayed(ship.hullWorldBounds(), player.position())) return true;
            // A block placed in a gunner's crew cell would hold them inside it, so they stand down instead.
            if (CrewStation.crowdedOut(ship, id)) { ShipManager.tell(player, "message.skydock.cannon_blocked"); return true; }
            return false;
        });
    }
}
