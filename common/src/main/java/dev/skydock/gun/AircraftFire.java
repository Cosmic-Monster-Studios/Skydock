package dev.skydock.gun;

import com.google.common.collect.MapMaker;
import dev.skydock.Skydock;
import dev.skydock.data.MassTable;
import dev.skydock.data.WeaponRules;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipDamage;
import dev.skydock.ship.ShipKind;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipRaycast;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Immersive Aircraft's weapons against ships. A hull's blocks live in the shipyard, so the other mod's bullets would fly through it, and
 * its bombs do not say who dropped them. Each round is noted here as its weapon fires it: a bullet or bolt is then tested against hulls
 * before every tick it flies, and a bomb's blast is its pilot's, whatever that mod's own setting says about breaking terrain. The mod is
 * optional and Skydock is not built against it, so its methods are called by name.
 */
public final class AircraftFire {
    /** Who fired a round, and with which weapon (its item id). */
    public record Round(UUID pilot, ResourceLocation weapon) {}

    public static final ResourceLocation CROSSBOW = ResourceLocation.fromNamespaceAndPath("immersive_aircraft", "heavy_crossbow");

    /** Rounds in the air on the server, by identity: an entity equals another of its number, and a client's copy shares it. */
    private static final Map<Entity, Round> ROUNDS = new MapMaker().weakKeys().makeMap();
    private static boolean warned;

    private AircraftFire() {}

    /** Notes {@code round} as fired by {@code weapon}, an Immersive Aircraft weapon. One nobody can be named for is left as that mod made it. */
    public static void fired(Object weapon, Entity round) {
        if (!(round.level() instanceof ServerLevel)) return;
        try {
            Entity pilot = pilot(weapon, round);
            if (pilot != null && weapon.getClass().getMethod("getStack").invoke(weapon) instanceof ItemStack stack)
                ROUNDS.put(round, new Round(pilot.getUUID(), BuiltInRegistries.ITEM.getKey(stack.getItem())));
        } catch (ReflectiveOperationException | LinkageError ex) {
            if (!warned) Skydock.LOGGER.warn("Immersive Aircraft's weapons cannot be read, so they do not strike ships", ex);
            warned = true;
        }
    }
    private static Entity pilot(Object weapon, Entity round) throws ReflectiveOperationException {
        if (round instanceof Projectile projectile && projectile.getOwner() != null) return projectile.getOwner();
        try {
            if (weapon.getClass().getMethod("getOperator").invoke(weapon) instanceof Entity operator) return operator;
        } catch (NoSuchMethodException older) { /* Versions before gunner seats: the pilot fires everything. */ }
        return weapon.getClass().getMethod("getEntity").invoke(weapon) instanceof Entity aircraft ? aircraft.getControllingPassenger() : null;
    }

    /** What is known of {@code round}; null for anything an aircraft did not fire. */
    public static Round of(Entity round) { return round == null ? null : ROUNDS.get(round); }

    /** The player who fired {@code round}, if still here and alive. */
    public static ServerPlayer pilot(ServerLevel world, Round round) {
        ServerPlayer player = world.getServer().getPlayerList().getPlayer(round.pilot());
        return player != null && player.isAlive() ? player : null;
    }

    /** The rules {@code weapon} strikes by: a mass file's, else its own here, never the deck cannon's. */
    public static WeaponRules rules(ResourceLocation weapon) { return MassTable.weapon(weapon, weapon.equals(CROSSBOW) ? WeaponRules.BOLT : WeaponRules.LIGHT); }

    /**
     * The points a round of {@code damage} spends on a cell that costs {@code toughness}, given {@code roll} from 0 to 1. A round too light
     * for the cell breaks it by chance, its share of the cost, so a fast gun wears a hull down at the rate its points add up to and no
     * wear needs remembering.
     */
    static double spend(double damage, double toughness, double roll) {
        return damage >= toughness ? damage : damage > 0 && Double.isFinite(toughness) && roll < damage / toughness ? toughness : 0;
    }

    /**
     * Tests a bullet or bolt against the hulls along the way it flies this tick, before it does. Returns true when it struck one and is
     * gone; when terrain or a creature is nearer, the round's own tick deals with that.
     */
    public static boolean strikes(Entity round) {
        if (!(round instanceof Projectile projectile) || !(round.level() instanceof ServerLevel world)) return false;
        Round fired = ROUNDS.get(round);
        if (fired == null || round.isRemoved()) return false;
        Vec3 from = round.position(), delta = round.getDeltaMovement(), to = from.add(delta);
        if (delta.lengthSqr() == 0) return false;
        BlockHitResult terrain = world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, round));
        double terrainAt = terrain.getType() == HitResult.Type.MISS ? Double.NaN : from.distanceTo(terrain.getLocation());
        Optional<ShipRaycast.Hit> hull = ShipRaycast.clip(world, from, to, ship -> true);
        double hullAt = hull.map(ShipRaycast.Hit::distance).orElse(Double.NaN);
        double creatureAt = Double.NaN;
        if (hull.isPresent()) {
            Entity owner = projectile.getOwner();
            EntityHitResult creature = ProjectileUtil.getEntityHitResult(world, round, from, to, round.getBoundingBox().expandTowards(delta).inflate(1),
                    e -> e.isAlive() && !e.isSpectator() && e.isPickable() && (owner == null || e != owner && !e.isPassengerOfSameVehicle(owner) && e != owner.getRootVehicle()));
            if (creature != null) creatureAt = creature.getEntity().getBoundingBox().inflate(.3).clip(from, to).map(from::distanceTo).orElse(0.0);
        }
        int kind = AetherShot.nearest(terrainAt, hullAt, creatureAt);
        // A bolt stuck in the ground keeps the speed it landed with, so it must not strike a ship that later passes by.
        if (kind == 0) ROUNDS.remove(round);
        if (kind != 1) return false;

        ShipRaycast.Hit hit = hull.get();
        Ship target = hit.ship();
        GameRules gamerules = world.getGameRules();
        ServerPlayer player = pilot(world, fired);
        if (player != null && GunRules.mayBreak(gamerules.getBoolean(ShipDamage.RULE), world.getServer().isPvpAllowed(), gamerules.getBoolean(GunRules.PVP_RULE),
                target.kind != ShipKind.PLAYER, ShipManager.permitted(player, target), false, false, target.wrecked)) {
            WeaponRules rules = rules(fired.weapon());
            double points = spend(rules.damage(), ShipDamage.strikeCost(target, hit.cell()), world.random.nextDouble());
            if (points > 0) AetherShot.strike(world, hit, delta.normalize(), player,
                    new WeaponRules(points, rules.radius(), rules.maxCells(), rules.armourDents(), rules.creatureDamage()));
        }
        Vec3 at = hit.location();
        world.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, .1, .1, .1, .2);
        world.playSound(null, at.x, at.y, at.z, SoundEvents.ARROW_HIT, SoundSource.NEUTRAL, .8f, 1.1f + world.random.nextFloat() * .2f);
        ROUNDS.remove(round);
        round.discard();
        return true;
    }
}
