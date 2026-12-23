package dev.skydock.client;

import dev.architectury.event.events.client.*;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import dev.architectury.registry.menu.MenuRegistry;
import dev.skydock.Skydock;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.network.DockNetwork;
import dev.skydock.network.PartNetwork;
import dev.skydock.network.ShipNetwork;
import dev.skydock.network.ShipState;
import dev.skydock.ship.*;
import net.minecraft.client.*;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class SkydockClient {
    public static final Map<UUID, Ship> SHIPS = new LinkedHashMap<>();
    private static final Map<UUID, Ship> pending = new HashMap<>();
    /** Hulls being assembled from a {@code blocks_delta}, built on a copy of the ship at the delta's From revision. */
    private static final Map<UUID, Ship> pendingDeltas = new HashMap<>();
    /** Ships whose copy missed a revision; a full resync is requested until their whole hull arrives. */
    private static final Set<UUID> stale = new HashSet<>();
    private static final Map<UUID, ShipMotion> motions = new HashMap<>();
    private static final KeyMapping RELEASE = new KeyMapping("key.skydock.release", 82, "key.categories.skydock");
    private static final KeyMapping CRUISE = new KeyMapping("key.skydock.cruise", 67, "key.categories.skydock");
    private static final KeyMapping ALTITUDE_HOLD = new KeyMapping("key.skydock.altitude_hold", 72, "key.categories.skydock");
    private static final KeyMapping HEADING_LOCK = new KeyMapping("key.skydock.heading_lock", 74, "key.categories.skydock");
    private static boolean inWorld;
    /** Entity collision asks for the level's ships on every move; rebuilt only when the ship map changes. */
    private static List<Ship> levelShips;
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> levelShipsDimension;
    private static long tick;
    private static float carriedYaw;
    public static void init() {
        dev.architectury.registry.ReloadListenerRegistry.register(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> Minecraft.getInstance().execute(() -> { ShipRenderer.clear(); dev.skydock.client.part.PieceQuads.clear(); EngineGhost.invalidate(); }), dev.skydock.Skydock.id("hull_meshes"));
        ShipNetwork.clientReceiver = SkydockClient::receive;
        ShipNetwork.poseReceiver = SkydockClient::receivePose;
        ShipNetwork.cellsReceiver = SkydockClient::receiveCells;
        DockNetwork.clientReceiver = DockView::receive;
        PartNetwork.clientReceiver = ClientPartEvents::receive;
        dev.skydock.cargo.CargoNetwork.clientReceiver = ClientCargo::receive;
        dev.skydock.harbour.HarbourNetwork.clientReceiver = HarbourServiceScreen::receive;
        dev.skydock.chart.ChartNetwork.tilesReceiver = ClientCharts::receiveTiles;
        dev.skydock.chart.ChartNetwork.stateReceiver = ClientCharts::receiveState;
        dev.skydock.gun.GunNetwork.clientReceiver = ShotImpacts::receive;
        dev.skydock.race.RaceNetwork.clientReceiver = ClientRace::receive;
        dev.skydock.gun.GunNetwork.loadedReceiver = loaded -> { Ship ship = SHIPS.get(loaded.ship()); if (ship != null) ship.loadedCannons = loaded.applyTo(ship.loadedCannons); };
        ShipManager.ClientShipAccess.provider = level -> {
            if (levelShips == null || levelShipsDimension != level.dimension()) {
                levelShips = SHIPS.values().stream().filter(s -> s.dimension.equals(level.dimension())).toList();
                levelShipsDimension = level.dimension();
            }
            return levelShips;
        };
        SkydockBlocks.DOCK_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, DockScreen::new));
        SkydockBlocks.DEVICE_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, DeviceScreen::new));
        SkydockBlocks.ENGINE_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, EngineScreen::new));
        SkydockBlocks.ENGINE_CONTROLS_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, EngineControlsScreen::new));
        SkydockBlocks.FUEL_BUNKER_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, FuelBunkerScreen::new));
        SkydockBlocks.CRYSTAL_RACK_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, CrystalRackScreen::new));
        SkydockBlocks.TERMINAL_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, TerminalScreen::new));
        SkydockBlocks.HARBOUR_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, HarbourServiceScreen::new));
        SkydockBlocks.CHART_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, ChartScreen::new));
        SkydockBlocks.GATE_MENU.listen(type -> MenuRegistry.registerScreenFactory(type, GateScreen::new));
        dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(SkydockBlocks.POD, PodEntityRenderer::new);
        dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(SkydockBlocks.AETHER_SHOT, AetherShotRenderer::new);
        SkydockBlocks.CRATE_ENTITY.listen(type -> dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(type, CrateRenderer::new));
        SkydockBlocks.GATE_ENTITY.listen(type -> dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register(type, GateRenderer::new));
        ShipPartRenderers.init();
        ClientLifecycleEvent.CLIENT_SETUP.register(mc -> ShipRenderLayers.install());
        KeyMappingRegistry.register(RELEASE);
        KeyMappingRegistry.register(CRUISE);
        KeyMappingRegistry.register(ALTITUDE_HOLD);
        KeyMappingRegistry.register(HEADING_LOCK);
        ShipCamera.init();
        HelmKeys.init();
        ScrollInput.init();
        ClientTickEvent.CLIENT_PRE.register(SkydockClient::tick);
        ClientTickEvent.CLIENT_POST.register(SkydockClient::moveShips);
        HudStatus.registerDefaults();
        Gunnery.init();
        LandingHud.init();
        DockingGhosts.init();
        PirateHud.init();
        HarbourHud.init();
        SearchlightBeams.init();
        AetherShotRenderer.init();
        dev.skydock.engine.EngineControllerBlock.clientGhost = EngineGhost::use;
        TranslucentPass.register(EngineGhost::draw);
        ClientRace.init();
        ClientGuiEvent.RENDER_HUD.register(HudStatus::render);
    }
    /** Resolved name of a binding, so help text follows the player's own controls instead of the defaults. */
    public static String keyLabel(KeyMapping mapping) { return mapping.getTranslatedKeyMessage().getString(); }
    public static String thrustKeys() { var options = Minecraft.getInstance().options; return keyLabel(options.keyUp) + "/" + keyLabel(options.keyDown); }
    public static String turnKeys() { var options = Minecraft.getInstance().options; return keyLabel(options.keyLeft) + "/" + keyLabel(options.keyRight); }
    public static String altitudeKeys() { var options = Minecraft.getInstance().options; return keyLabel(options.keyJump) + "/" + keyLabel(options.keyShift); }
    public static String cruiseKey() { return keyLabel(CRUISE); }
    public static String releaseKey() { return keyLabel(RELEASE); }
    /** Client ticks counted while in a world, paused or not; keys per-tick budgets such as {@link ParticleBudget#spend}. */
    public static long clientTick() { return tick; }
    public static Ship piloted() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        return SHIPS.values().stream().filter(s -> player.getUUID().equals(s.pilot)).findFirst().orElse(null);
    }
    /** {@code ship}'s newest pose from the server, ahead of the drawn {@link Ship#pose}, which trails it to interpolate smoothly. */
    public static ShipPose latestPose(Ship ship) {
        ShipMotion motion = motions.get(ship.id);
        return motion == null ? ship.pose : motion.latest(ship.pose);
    }
    public static boolean seated() { return seatedShip() != null; }
    public static Ship seatedShip() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        return SHIPS.values().stream().filter(s -> s.seated.containsKey(player.getUUID())).findFirst().orElse(null);
    }
    public static float carriedYaw() { return carriedYaw; }
    public static ShipMovementFrame.Frame movementFrame(LocalPlayer player) {
        Ship ship = ShipManager.attachedShip(player);
        if (ship == null) {
            ship = SHIPS.values().stream().filter(candidate -> candidate.dimension.equals(player.level().dimension())
                    && ShipCollision.grabs(candidate, candidate.pose, player.getBoundingBox(), ShipCollision.climber(player))).findFirst().orElse(null);
            if (ship != null) ShipManager.attach(player, ship);
        }
        ShipMotion motion = ship == null ? null : motions.get(ship.id);
        return motion == null ? ShipMovementFrame.Frame.none(0) : ShipManager.movementFrame(player, motion.time());
    }
    public static boolean useViewedShip() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        ShipInteractions.Hit hit = ShipInteractions.pick(player);
        if (hit == null) return false;
        Ship ship = hit.ship(); ShipMotion motion = motions.get(ship.id);
        if (motion != null) ShipNetwork.use(ship.id, motion.time(), ship.worldToBlock(player.getEyePosition()),
                ShipPose.rotate(player.getLookAngle().scale(player.blockInteractionRange()), -ship.pose.yaw()));
        return true;
    }
    static Ship aboard() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        return SHIPS.values().stream().filter(s -> s.dimension.equals(player.level().dimension()) && ShipManager.permitted(player, s)
                && s.pose.toWorld(s.hullBounds()).inflate(1).contains(player.position())).findFirst().orElse(null);
    }
    private static void tick(Minecraft mc) {
        HudStatus.invalidate();
        if (mc.level == null || mc.player == null) {
            // Every per-world client cache goes on disconnect, so nothing from this world shows in the next.
            if (inWorld) { SHIPS.clear(); levelShips = null; pending.clear(); pendingDeltas.clear(); stale.clear(); motions.clear(); ShipRenderer.clear(); RemoteCells.clear(); ClientShipState.clear(); DockView.clear(); ClientCargo.clear(); ClientCharts.clear(); ChartScreen.releaseTextures(); ShipCamera.reset(); CollisionForecast.syncMinSpeed(Double.NaN); EngineGhost.hide(); ClientRace.clear(); }
            carriedYaw = 0;
            inWorld = false; return;
        }
        if (!inWorld) { ShipNetwork.input(3, 0, 0, 0); inWorld = true; }
        tick++;
        // The server accepts one hello per 40 ticks, so a resync request that landed too soon is repeated.
        if (!stale.isEmpty() && tick % 60 == 0) ShipNetwork.input(3, 0, 0, 0);
        if (mc.screen == null && RELEASE.consumeClick()) ShipNetwork.input(2, 0, 0, 0);
        if (mc.screen == null && CRUISE.consumeClick()) ShipNetwork.input(4, 0, 0, 0);
        boolean piloting = piloted() != null;
        if (mc.screen == null && ALTITUDE_HOLD.consumeClick() && piloting) ShipNetwork.input(5, 0, 0, 0);
        if (mc.screen == null && HEADING_LOCK.consumeClick() && piloting) ShipNetwork.input(6, 0, 0, 0);
        HelmKeys.tick(mc);
        CollisionForecast.tick(mc);
        EngineGhost.tick(mc);
        ShipCamera.tick(mc);
        Ship pilot = piloted();
        if (pilot != null && tick % 2 == 0) {
            float thrust = mc.screen == null ? axis(mc.options.keyUp.isDown(), mc.options.keyDown.isDown()) : 0;
            float turn = mc.screen == null ? axis(mc.options.keyRight.isDown(), mc.options.keyLeft.isDown()) : 0;
            float climb = mc.screen == null ? axis(mc.options.keyJump.isDown(), mc.options.keyShift.isDown()) : 0;
            ShipNetwork.input(0, thrust, turn, climb);
        }
        if (tick % 20 == 0) ShipRenderer.findDocks(mc);
    }
    private static void moveShips(Minecraft mc) {
        carriedYaw = 0;
        if (mc.level == null || mc.player == null) return;
        float yawBeforeCarry = mc.player.getYRot();
        // Vanilla has now recorded entity old positions. Deck and rider share the same render interval.
        for (Ship ship : SHIPS.values()) {
            if (ship.landingTicks > 0) ship.landingTicks--;
            ship.previousPose = ship.pose;
            ShipMotion motion = motions.get(ship.id);
            if (motion != null) {
                ship.pose = motion.advance();
                if (ship.dimension.equals(mc.level.dimension())) { ShipManager.carry(mc.level, ship, ship.previousPose); hangPods(mc.level, ship); }
            }
        }
        ShipEffects.tick(mc);
        carriedYaw = net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - yawBeforeCarry);
    }
    /** Pods netted to {@code ship} hang from their net cells on the hull's own timeline, from its previous pose to this one. */
    private static void hangPods(net.minecraft.world.level.Level level, Ship ship) {
        for (dev.skydock.cargo.PodEntity pod : level.getEntitiesOfClass(dev.skydock.cargo.PodEntity.class, ship.hullWorldBounds().inflate(4), p -> ship.id.equals(p.netShip()))) {
            Vec3 now = dev.skydock.cargo.PodEntity.hangPoint(ship, ship.pose, pod.netCell(), pod.getBbHeight());
            Vec3 before = dev.skydock.cargo.PodEntity.hangPoint(ship, ship.previousPose, pod.netCell(), pod.getBbHeight());
            pod.setPos(now);
            pod.xo = pod.xOld = before.x; pod.yo = pod.yOld = before.y; pod.zo = pod.zOld = before.z;
        }
    }
    private static float axis(boolean positive, boolean negative) { return (positive ? 1 : 0) - (negative ? 1 : 0); }
    private static void receive(CompoundTag data) {
        Minecraft mc = Minecraft.getInstance(); if (mc.level == null) return;
        if (data.getString("Kind").equals("deck_correction")) {
            Ship ship = SHIPS.get(data.getUUID("Id"));
            if (ship != null && mc.player != null) {
                Vec3 local = new Vec3(data.getDouble("LocalX"), data.getDouble("LocalY"), data.getDouble("LocalZ"));
                mc.player.setPos(ship.blockToWorld(local));
                ShipManager.attach(mc.player, ship);
                mc.player.setOldPosAndRot();
            }
            return;
        }
        if (data.getString("Kind").equals("manifest")) {
            Set<UUID> active = new HashSet<>(); for (Tag e : data.getList("Ships", Tag.TAG_COMPOUND)) active.add(((CompoundTag) e).getUUID("Id"));
            SHIPS.keySet().retainAll(active); levelShips = null; pending.keySet().retainAll(active); pendingDeltas.keySet().retainAll(active); stale.retainAll(active); motions.keySet().retainAll(active); ShipRenderer.retain(active); ClientShipState.retain(active);
            if (data.contains("MinSpeed")) CollisionForecast.syncMinSpeed(data.getDouble("MinSpeed"));
            return;
        }
        UUID id = data.getUUID("Id");
        if (data.getString("Kind").equals("blocks")) {
            if (data.getInt("Part") == 0) pending.put(id, Ship.load(data, mc.level.registryAccess()));
            Ship ship = pending.get(id); if (ship == null) return;
            applyCells(ship, data, false);
            if (data.getInt("Part") + 1 == data.getInt("Parts")) { pending.remove(id); stale.remove(id); install(mc, id, ship, data); }
            return;
        }
        if (data.getString("Kind").equals("blocks_delta")) {
            if (data.getInt("Part") == 0) {
                Ship base = SHIPS.get(id);
                if (base == null || base.revision != data.getInt("From")) { pendingDeltas.remove(id); requestResync(id); return; }
                pendingDeltas.put(id, dev.skydock.network.HullDiff.onto(Ship.load(data, mc.level.registryAccess()), base));
            }
            Ship ship = pendingDeltas.get(id); if (ship == null) return;
            applyCells(ship, data, true);
            if (data.getInt("Part") + 1 == data.getInt("Parts")) {
                pendingDeltas.remove(id);
                Ship base = SHIPS.get(id);
                if (base == null || base.revision != data.getInt("From")) { requestResync(id); return; }
                install(mc, id, ship, data);
            }
        }
    }
    /** Stands in for the cells another mod's screen aboard is about to look up. One that cannot be built is left out, and that screen finds nothing there. */
    private static void receiveCells(ShipNetwork.Cells use) {
        var level = Minecraft.getInstance().level;
        if (level == null || !use.aboard()) { RemoteCells.clear(); return; }
        Map<BlockPos, BlockEntity> entities = new HashMap<>(); Map<BlockPos, BlockState> states = new HashMap<>();
        for (ShipNetwork.Cells.Cell cell : use.cells()) try {
            BlockEntity entity = ShipRenderer.standIn(level, cell.pos(), cell.state(), cell.data());
            if (entity != null) { entities.put(cell.pos(), entity); states.put(cell.pos(), cell.state()); }
        } catch (RuntimeException ex) { Skydock.LOGGER.warn("Could not stand in for {} aboard", cell.state().getBlock(), ex); }
        RemoteCells.show(level, entities, states);
    }
    private static void requestResync(UUID id) { if (stale.add(id)) ShipNetwork.input(3, 0, 0, 0); }
    /** A delta replaces only the cells it carries, so a cell's old block-entity data goes unless the delta brings new data. */
    private static void applyCells(Ship ship, CompoundTag data, boolean delta) {
        for (Tag e : data.getList("CellsData", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) e; BlockPos pos = BlockPos.of(entry.getLong("Pos"));
            ship.blocks.put(pos, Block.stateById(entry.getInt("State")));
            if (delta) ship.blockEntities.remove(pos);
            if (entry.contains("Data")) ship.blockEntities.put(pos, entry.getCompound("Data").copy());
        }
    }
    /** Puts a fully received hull in place; replacing the ship object is what makes {@code ShipRenderer} rebuild its mesh. */
    private static void install(Minecraft mc, UUID id, Ship ship, CompoundTag data) {
        ShipMotion motion = motions.computeIfAbsent(id, key -> new ShipMotion());
        motion.accept(data.getLong("Tick"), ship.pose, ship.velocity, ship.yawVelocity);
        Ship old = SHIPS.put(id, ship); levelShips = null;
        if (old != null) { ship.pose = old.pose; ship.previousPose = old.previousPose; ship.seated.putAll(old.seated); ship.loadedCannons = old.loadedCannons; DriveTelemetry.carry(old, ship); ship.landingTicks = old.landingTicks; }
        else ship.landingTicks = ShipCollision.LANDING_TICKS;
        ShipRenderer.invalidate(id);
        if (data.getBoolean("Boarding") && mc.player != null) {
            mc.player.setPos(ship.blockToWorld(new net.minecraft.world.phys.Vec3(data.getDouble("BoardX"), data.getDouble("BoardY"), data.getDouble("BoardZ"))));
            mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO); mc.player.setOnGround(true); mc.player.fallDistance = 0;
            ShipManager.attach(mc.player, ship);
            mc.player.setOldPosAndRot();
            ShipNetwork.boardReady(id);
        }
    }
    private static void receivePose(ShipState state) {
        if (Minecraft.getInstance().level == null) return;
        Ship ship = SHIPS.get(state.id()); if (ship == null) return;
        state.apply(ship);
        motions.computeIfAbsent(state.id(), key -> new ShipMotion()).accept(state.tick(),
                new ShipPose(state.x(), state.y(), state.z(), state.yaw()), ship.velocity, ship.yawVelocity);
    }
}
