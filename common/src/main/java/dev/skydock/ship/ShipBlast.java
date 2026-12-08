package dev.skydock.ship;

import dev.skydock.data.ExplosionRules;
import dev.skydock.data.MassTable;
import dev.skydock.gun.GunRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Map;

/**
 * Explosions in the world against ships. A hull lives in the shipyard, so a vanilla blast never reaches its blocks: each blast is
 * handed here once vanilla has finished with it. Every ship within reach is struck at the cell nearest the blast, the way a cannon
 * shot strikes (toughness points spent nearest first, armour dented), and pushed away from it by an impulse over its mass. Both
 * weaken with distance; tuning is the mass rules' {@code explosion} object. Creatures aboard are hurt by vanilla as anywhere else.
 */
public final class ShipBlast {
    private ShipBlast() {}

    /**
     * A blast of {@code power} (its vanilla radius) at {@code center} in {@code world}. {@code breaks} is whether it breaks blocks at
     * all (a creeper with mob griefing off, or a wind charge, only pushes); {@code cause} is who set it off, if anyone.
     */
    public static void explode(ServerLevel world, Vec3 center, float power, boolean breaks, Entity cause) {
        if (world.dimension() == ShipManager.SHIPYARD || !(power > 0)) return;
        ExplosionRules rules = MassTable.explosion();
        double reach = rules.reachPerPower() * power;
        if (!(reach > 0)) return;
        MinecraftServer server = world.getServer();
        boolean collision = world.getGameRules().getBoolean(ShipDamage.RULE);
        ServerPlayer player = cause instanceof ServerPlayer p ? p : null;
        for (Ship ship : List.copyOf(ShipManager.ships(world))) {
            if (!ship.hullWorldBounds().inflate(reach).contains(center)) continue;
            Vec3 local = ship.worldToBlock(center);
            BlockPos cell = nearestCell(ship.blocks, local);
            if (cell == null) continue;
            double strength = falloff(gap(cell, local), reach);
            if (!(strength > 0)) continue;
            Vec3 away = away(ship.blockToWorld(Vec3.atCenterOf(cell)), ship.hullWorldBounds().getCenter(), center);
            if (breaks && mayBreak(collision, server.isPvpAllowed(), world.getGameRules().getBoolean(GunRules.PVP_RULE),
                    ship.kind != ShipKind.PLAYER, player == null ? null : ShipManager.permitted(player, ship), ship.wrecked)) {
                boolean credits = player != null && ship.kind != ShipKind.PLAYER;
                int before = credits ? dev.skydock.pirate.PirateDirector.cells(ship) : 0;
                ShipDamage.strike(server, world, ship, cell, away, strikeRules(rules, ship, power, strength));
                if (credits) dev.skydock.pirate.PirateDirector.credit(server, ship, player.getUUID(), before - dev.skydock.pirate.PirateDirector.cells(ship));
            }
            if (!ship.moored && !ship.landed) {
                ShipManager.wake(server, ship);
                ship.velocity = ship.velocity.add(shove(rules.shovePerPower() * power * strength, ship.mass, away));
            }
        }
    }

    /** How much of a blast reaches {@code distance} blocks away: all of it at the heart, none at {@code reach}, in a line between. */
    static double falloff(double distance, double reach) {
        if (!(reach > 0)) return 0;
        return Math.max(0, Math.min(1, 1 - Math.max(0, distance) / reach));
    }

    /** Blocks from {@code local} (ship-local, cell units) to the nearest face of {@code cell}: 0 inside it. */
    static double gap(BlockPos cell, Vec3 local) {
        double dx = Math.max(0, Math.abs(local.x - (cell.getX() + .5)) - .5);
        double dy = Math.max(0, Math.abs(local.y - (cell.getY() + .5)) - .5);
        double dz = Math.max(0, Math.abs(local.z - (cell.getZ() + .5)) - .5);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** The hull cell nearest {@code local} (ship-local), ties broken by y, x then z so a blast always picks the same one; null for no cells. */
    static BlockPos nearestCell(Map<BlockPos, BlockState> blocks, Vec3 local) {
        BlockPos best = null;
        double bestGap = Double.POSITIVE_INFINITY;
        for (var entry : blocks.entrySet()) {
            if (entry.getValue() == null || entry.getValue().isAir()) continue;
            BlockPos cell = entry.getKey();
            double g = gap(cell, local), d = Vec3.atCenterOf(cell).distanceToSqr(local);
            if (best == null || g < bestGap - 1e-9 || Math.abs(g - bestGap) <= 1e-9 && (d < Vec3.atCenterOf(best).distanceToSqr(local) - 1e-9
                    || Math.abs(d - Vec3.atCenterOf(best).distanceToSqr(local)) <= 1e-9 && order(cell, best) < 0)) {
                best = cell; bestGap = g;
            }
        }
        return best;
    }
    private static int order(BlockPos a, BlockPos b) {
        if (a.getY() != b.getY()) return Integer.compare(a.getY(), b.getY());
        if (a.getX() != b.getX()) return Integer.compare(a.getX(), b.getX());
        return Integer.compare(a.getZ(), b.getZ());
    }

    /** The unit direction (world) a blast at {@code center} drives the hull: from the blast to the struck cell, else to the hull's middle, else up. */
    static Vec3 away(Vec3 struck, Vec3 hullMiddle, Vec3 center) {
        Vec3 out = struck.subtract(center);
        if (out.lengthSqr() < 1e-4) out = hullMiddle.subtract(center);
        return out.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : out.normalize();
    }

    /** The velocity (blocks/tick) an {@code impulse} in kilogram blocks per second gives a hull of {@code mass} kilograms along {@code away}. */
    static Vec3 shove(double impulse, double mass, Vec3 away) {
        if (!(impulse > 0) || !(mass > 0)) return Vec3.ZERO;
        return away.scale(impulse / mass / 20);
    }

    /**
     * Whether a blast may break a ship's cells. A wreck never, so its loot is kept for the crews who sank it. A player's blast always
     * breaks an NPC hull, breaks the player's own or team's ship under the collision gamerule, and another player's only with ship PvP
     * on as well, as their cannon would. A blast nobody set off (a creeper, a ghast, a bed) breaks any hull under the collision gamerule.
     * {@code playerOwnOrTeam} is null when no player caused the blast.
     */
    static boolean mayBreak(boolean collision, boolean serverPvp, boolean shipPvp, boolean targetNpc, Boolean playerOwnOrTeam, boolean wrecked) {
        if (wrecked) return false;
        if (playerOwnOrTeam == null) return collision;
        if (targetNpc) return true;
        return collision && (playerOwnOrTeam || serverPvp && shipPvp);
    }

    /** The strike a blast of {@code power} makes on {@code ship} at {@code strength} (0 to 1, after distance). The break was already allowed. */
    static ShipDamage.StrikeRules strikeRules(ExplosionRules rules, Ship ship, double power, double strength) {
        return new ShipDamage.StrikeRules(rules.damagePerPower() * power * strength, rules.maxCells(),
                Math.min(8, rules.radiusPerPower() * power * strength), strength >= .5 ? rules.armourDents() : 0, ShipDamage.drops(ship), true);
    }
}
