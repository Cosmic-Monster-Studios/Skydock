package dev.skydock.gun;

import dev.skydock.block.SkydockSounds;
import dev.skydock.network.PartNetwork;
import dev.skydock.ship.CrewStation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.ShipRaycast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Fire input: a gunner fires the cannon they man at what they look at, and the pilot fires every loaded cannon nobody mans whose arc
 * covers where they look, each aimed at the first terrain or hull along the pilot's view.
 */
public final class PilotFire {
    /** How far out of a cannon's cell its muzzle lies. */
    private static final double MUZZLE = .6;
    /** The game tick of each player's last fire input the server heard. */
    private static final Map<UUID, Long> LAST_INPUT = new HashMap<>();
    private PilotFire() {}

    /** Handles one fire input from {@code player}: as the gunner of a manned cannon when {@code manned}, else as a pilot. */
    public static void fire(ServerPlayer player, boolean manned) {
        ServerLevel world = player.serverLevel();
        long now = world.getGameTime();
        if (!CannonAim.ready(now, LAST_INPUT.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2), CannonAim.INPUT_GAP)) return;
        LAST_INPUT.put(player.getUUID(), now);
        if (manned) fireManned(player, world, now); else firePilot(player, world, now);
    }

    /** Forgets a player's input clock when they leave. */
    public static void forget(UUID player) { LAST_INPUT.remove(player); }
    /** Forgets every player's input clock when the server stops. */
    public static void stopped(MinecraftServer server) { LAST_INPUT.clear(); }

    /** The cannons of {@code cannons}, in map order, whose arc contains the ship-local look and that nobody in {@code manned} mans. */
    static List<BlockPos> bearing(Map<BlockPos, Direction> cannons, Collection<BlockPos> manned, float yaw, float pitch) {
        List<BlockPos> out = new ArrayList<>();
        for (Map.Entry<BlockPos, Direction> e : cannons.entrySet())
            if (!manned.contains(e.getKey()) && CannonAim.inArc(e.getValue(), yaw, pitch)) out.add(e.getKey());
        return out;
    }

    private static void fireManned(ServerPlayer player, ServerLevel world, long now) {
        for (Ship ship : ShipManager.ships(world)) {
            BlockPos cell = CrewStation.manned(ship, player.getUUID());
            if (cell == null || !ShipManager.permitted(player, ship)) continue;
            Direction facing = ship.state(cell).getOptionalValue(HorizontalDirectionalBlock.FACING).orElse(null);
            if (facing == null) return;
            // The muzzle sits below the gunner's eye, so the bolt is aimed from it at what they look at rather than along their view.
            Vec3 look = ShipPose.rotate(player.getViewVector(1), -ship.pose.yaw());
            Vec3 target = ship.worldToBlock(aimPoint(player, world, ship));
            Vec3 dir = CannonAim.converge(facing, muzzle(cell, Vec3.atLowerCornerOf(facing.getNormal())), target, look);
            if (shoot(player, world, ship, cell, dir, now) == Shot.EMPTY) empty(player);
            return;
        }
    }

    private static void firePilot(ServerPlayer player, ServerLevel world, long now) {
        Ship ship = null;
        for (Ship s : ShipManager.ships(world)) if (player.getUUID().equals(s.pilot)) { ship = s; break; }
        if (ship == null) return;
        Map<BlockPos, Direction> cannons = new LinkedHashMap<>();
        for (BlockPos cell : ship.cannonPositions())
            ship.state(cell).getOptionalValue(HorizontalDirectionalBlock.FACING).ifPresent(facing -> cannons.put(cell, facing));
        List<BlockPos> bearing = bearing(cannons, ship.seated.values(), player.getYRot() - (float) ship.pose.yaw(), player.getXRot());
        if (bearing.isEmpty()) return;
        Vec3 target = aimPoint(player, world, ship);
        List<Shot> shots = new ArrayList<>();
        for (BlockPos cell : bearing) {
            Direction facing = cannons.get(cell);
            Vec3 v = ship.worldToBlock(target).subtract(muzzle(cell, Vec3.atLowerCornerOf(facing.getNormal())));
            Vec3 dir = CannonAim.aim(facing, CannonAim.yawOf(v), CannonAim.pitchOf(v));
            shots.add(shoot(player, world, ship, cell, dir, now));
        }
        if (tellsEmpty(shots)) empty(player);
    }

    /**
     * The nearest of the first terrain, the first other hull and the first creature off the firing ship along the player's view within
     * range, else a point {@link CannonAim#FALLBACK} out.
     */
    private static Vec3 aimPoint(ServerPlayer player, ServerLevel world, Ship ship) {
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
        Vec3 end = eye.add(look.scale(CannonAim.RANGE));
        Vec3 best = null;
        BlockHitResult terrain = world.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (terrain.getType() != HitResult.Type.MISS) best = terrain.getLocation();
        var hull = ShipRaycast.clip(world, eye, end, s -> s != ship);
        if (hull.isPresent() && (best == null || hull.get().location().distanceToSqr(eye) < best.distanceToSqr(eye))) best = hull.get().location();
        // Crew aboard the firing ship stand in the view of its guns, so only creatures off its hull draw the aim.
        Vec3 reach = best != null ? best : end;
        AABB hullBox = ship.hullWorldBounds();
        EntityHitResult creature = ProjectileUtil.getEntityHitResult(player, eye, reach, new AABB(eye, reach).inflate(1),
                e -> !e.isSpectator() && e.isPickable() && !hullBox.contains(e.position()), eye.distanceToSqr(reach));
        if (creature != null) best = creature.getLocation();
        return best != null ? best : eye.add(look.scale(CannonAim.FALLBACK));
    }

    /** The local muzzle of the cannon at {@code cell} pointing along {@code dir}. */
    private static Vec3 muzzle(BlockPos cell, Vec3 dir) { return Vec3.atCenterOf(cell).add(dir.scale(MUZZLE)); }

    /** What one cannon did: {@code NONE} when its block entity is missing (a lost yard, an edit race), so it could not be asked. */
    enum Shot { NONE, EMPTY, RELOADING, CAPPED, FIRED }

    /**
     * Whether the pilot is told the guns hold no charges: only when at least one bearing cannon was empty and none fired, reloads
     * or was held by the shot cap. A cannon that could not be found ({@code NONE}) says nothing, since it may not be empty.
     */
    static boolean tellsEmpty(Collection<Shot> shots) {
        boolean empty = false;
        for (Shot shot : shots) {
            if (shot == Shot.EMPTY) empty = true;
            else if (shot != Shot.NONE) return false;
        }
        return empty;
    }

    /** Fires the cannon at {@code cell} along the local unit {@code dir} if it is ready and holds a charge. */
    private static Shot shoot(ServerPlayer player, ServerLevel world, Ship ship, BlockPos cell, Vec3 dir, long now) {
        MinecraftServer server = world.getServer();
        ShipManager.wake(server, ship);
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        if (yard == null || !(yard.getBlockEntity(ship.yard.offset(cell)) instanceof CannonBlockEntity cannon)) return Shot.NONE;
        if (cannon.charges() <= 0) return Shot.EMPTY;
        if (!CannonAim.ready(now, cannon.lastFired, CannonAim.RELOAD)) return Shot.RELOADING;
        Vec3 muzzle = ship.blockToWorld(muzzle(cell, dir));
        AetherShot shot = AetherShot.fire(world, muzzle, ShipPose.rotate(dir, ship.pose.yaw()), ship.velocity, ship.id, player, null,
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(ship.state(cell).getBlock()));
        if (shot == null) return Shot.CAPPED;
        cannon.takeCharge();
        cannon.lastFired = now;
        world.playSound(null, muzzle.x, muzzle.y, muzzle.z, SkydockSounds.CANNON_FIRE.get(), SoundSource.NEUTRAL, 1f, .9f + world.random.nextFloat() * .2f);
        PartNetwork.send(server, ship, cell, PartNetwork.CANNON_FIRE, 0);
        return Shot.FIRED;
    }

    private static void empty(ServerPlayer player) { player.displayClientMessage(Component.translatable("message.skydock.cannon_empty"), true); }
}
