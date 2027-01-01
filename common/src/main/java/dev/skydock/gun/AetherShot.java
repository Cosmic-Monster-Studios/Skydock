package dev.skydock.gun;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipAttachmentAccess;
import dev.skydock.ship.ShipDamage;
import dev.skydock.ship.ShipKind;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipRaycast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/**
 * A deck cannon's aether bolt. It flies straight at {@link CannonAim#SPEED} blocks a tick, with no gravity, for {@link CannonAim#RANGE}
 * blocks. Each server tick it tests terrain, hulls other than the firing ship and creatures other than that ship's crew along the
 * tick's segment; the nearest hit wins. A hull hit strikes the ship and a creature hit hurts it, each only as {@link GunRules} allow;
 * terrain is never touched. Every hit sparks on nearby clients. Shots are never saved.
 */
public final class AetherShot extends Entity {
    public static final int MAX_LIVE = 64;
    /** The shots in flight on the server, across every level; each level holds at most {@link #MAX_LIVE}. */
    private static final Set<AetherShot> LIVE = new HashSet<>();
    /** The deck cannon's weapon id; every shot strikes by the rules the mass files give its weapon. */
    public static final ResourceLocation CANNON = dev.skydock.Skydock.id("aether_cannon");
    private UUID ship = new UUID(0, 0), shooter, hunted;
    private ResourceLocation weapon = CANNON;
    private double travelled;

    public AetherShot(EntityType<? extends AetherShot> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /**
     * Fires a shot from {@code from} along {@code direction} at {@link CannonAim#SPEED} blocks a tick plus the firing ship's velocity.
     * The shot strikes as {@code weapon}'s rules say. Returns null, firing nothing, when the level already holds {@link #MAX_LIVE} shots.
     */
    public static AetherShot fire(ServerLevel world, Vec3 from, Vec3 direction, Vec3 shipVelocity, UUID firingShip, ServerPlayer shooter, UUID hunted,
                                  ResourceLocation weapon) {
        LIVE.removeIf(Entity::isRemoved);
        int live = 0;
        for (AetherShot shot : LIVE) if (shot.level() == world) live++;
        if (!underCap(live)) return null;
        AetherShot shot = new AetherShot(SkydockBlocks.AETHER_SHOT.get(), world);
        shot.ship = firingShip;
        shot.shooter = shooter == null ? null : shooter.getUUID();
        shot.hunted = hunted;
        shot.weapon = weapon;
        shot.setPos(from);
        Vec3 velocity = direction.normalize().scale(CannonAim.SPEED).add(shipVelocity);
        shot.setDeltaMovement(velocity);
        shot.setYRot(CannonAim.yawOf(velocity)); shot.setXRot(CannonAim.pitchOf(velocity));
        if (!world.addFreshEntity(shot)) return null;
        LIVE.add(shot);
        return shot;
    }

    /** Forgets every shot when the server stops. */
    public static void stopped(MinecraftServer server) { LIVE.clear(); }

    /** Whether a shot that has flown {@code travelled} blocks is spent. */
    static boolean spent(double travelled) { return travelled >= CannonAim.RANGE; }

    /** Which of terrain (0), hull (1) and creature (2) is struck first, given each one's distance along the segment ({@code NaN} for a miss); ties go to the lower index, and -1 means all three miss. */
    static int nearest(double terrain, double hull, double creature) {
        double[] distances = {terrain, hull, creature};
        int best = -1;
        for (int i = 0; i < 3; i++) if (!Double.isNaN(distances[i]) && (best < 0 || distances[i] < distances[best])) best = i;
        return best;
    }

    /** Whether a level holding {@code live} shots may fire another. */
    static boolean underCap(int live) { return live < MAX_LIVE; }

    /** How far a shot that has flown {@code travelled} blocks may go on a tick of {@code step} blocks: the step, cut to the range left. */
    static double segment(double travelled, double step) { return Math.max(0, Math.min(step, CannonAim.RANGE - travelled)); }

    @Override public void tick() {
        Vec3 p = position(), delta = getDeltaMovement();
        if (!(level() instanceof ServerLevel world)) { setPos(p.add(delta)); return; }
        double length = delta.length(), step = segment(travelled, length);
        if (step <= 0) { discard(); return; }
        // The last tick flies only the range left, so a shot reaches exactly RANGE blocks and is tested all the way.
        Vec3 to = p.add(delta.scale(step / length));
        travelled += step;
        MinecraftServer server = world.getServer();
        GameRules rules = world.getGameRules();
        boolean collision = rules.getBoolean(ShipDamage.RULE);
        Ship firing = ShipManager.ships(world).stream().filter(s -> s.id.equals(ship)).findFirst().orElse(null);

        BlockHitResult terrain = world.clip(new ClipContext(p, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double terrainAt = terrain.getType() == HitResult.Type.MISS ? Double.NaN : p.distanceTo(terrain.getLocation());
        Optional<ShipRaycast.Hit> hull = ShipRaycast.clip(world, p, to, s -> !s.id.equals(ship));
        double hullAt = hull.map(ShipRaycast.Hit::distance).orElse(Double.NaN);
        EntityHitResult creature = ProjectileUtil.getEntityHitResult(world, this, p, to, getBoundingBox().expandTowards(delta).inflate(1),
                e -> e instanceof LivingEntity l && l.isAlive() && !l.isSpectator() && !crew(l, firing));
        // The vanilla pick reports the creature's feet; the shot lands where the segment enters its (inflated) box.
        double creatureAt = creature == null ? Double.NaN
                : creature.getEntity().getBoundingBox().inflate(.3).clip(p, to).map(p::distanceTo).orElse(0.0);

        int kind = nearest(terrainAt, hullAt, creatureAt);
        if (kind < 0) {
            // A shot entering a chunk that does not tick would freeze there holding a slot, so it goes instead.
            if (spent(travelled) || to.y < world.getMinBuildHeight() || to.y >= world.getMaxBuildHeight() || !world.isPositionEntityTicking(BlockPos.containing(to))) discard();
            else setPos(to);
            return;
        }

        ServerPlayer player = shooter == null ? null : server.getPlayerList().getPlayer(shooter);
        boolean orphaned = GunRules.orphaned(shooter != null, player != null && player.isAlive());
        if (player != null && !player.isAlive()) player = null;
        Vec3 point;
        if (kind == 1) {
            ShipRaycast.Hit hit = hull.get();
            Ship target = hit.ship();
            point = hit.location();
            if (!orphaned && GunRules.mayBreak(collision, server.isPvpAllowed(), rules.getBoolean(GunRules.PVP_RULE), target.kind != ShipKind.PLAYER,
                    player != null && ShipManager.permitted(player, target), hunted != null, target.id.equals(hunted), target.wrecked)) {
                strike(world, hit, delta.normalize(), player, dev.skydock.data.MassTable.weapon(weapon));
            }
            GunNetwork.send(world, point, new GunNetwork.Impact(target.id, target.worldToBlock(point), GunNetwork.HULL));
        } else if (kind == 2) {
            point = p.add(delta.normalize().scale(creatureAt));
            if (!orphaned && GunRules.mayHurt(collision, false, hunted != null, hunted != null && onShip(creature.getEntity(), ShipManager.get(server, hunted)))) {
                Holder<DamageType> type = world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(GunRules.SHOT).orElse(null);
                if (type != null) creature.getEntity().hurt(new DamageSource(type, this, player), (float) dev.skydock.data.MassTable.weapon(weapon).creatureDamage());
            }
            GunNetwork.send(world, point, new GunNetwork.Impact(null, point, GunNetwork.CREATURE));
        } else {
            point = terrain.getLocation();
            GunNetwork.send(world, point, new GunNetwork.Impact(null, point, GunNetwork.TERRAIN));
        }
        if (hunted != null) dev.skydock.pirate.PirateDirector.shotLanded(world, hunted, point);
        world.playSound(null, point.x, point.y, point.z, SkydockSounds.SHOT_IMPACT.get(), SoundSource.NEUTRAL, 1f, .9f + world.random.nextFloat() * .2f);
        discard();
    }

    /** Strikes the hull at {@code hit}, crediting {@code player} (null for a pirate's shot). A pirate credits the cells a shot removed, not the armour it only dented. */
    static void strike(ServerLevel world, ShipRaycast.Hit hit, Vec3 direction, ServerPlayer player, dev.skydock.data.WeaponRules rules) {
        MinecraftServer server = world.getServer();
        Ship target = hit.ship();
        boolean credits = player != null && target.kind != ShipKind.PLAYER;
        int before = credits ? dev.skydock.pirate.PirateDirector.cells(target) : 0;
        ShipDamage.strike(server, world, target, hit.cell(), direction, ShipDamage.strikeRules(target, rules));
        if (credits) dev.skydock.pirate.PirateDirector.credit(server, target, player.getUUID(), before - dev.skydock.pirate.PirateDirector.cells(target));
    }

    /** The firing ship's crew: attached to it, at its helm or seated at one of its stations, as a ram spares them. */
    private boolean crew(LivingEntity entity, Ship firing) {
        if (((ShipAttachmentAccess) entity).skydock$attachment().is(ship)) return true;
        return firing != null && (entity.getUUID().equals(firing.pilot) || firing.seated.containsKey(entity.getUUID()));
    }

    /** Whether {@code entity} is attached to, piloting or seated on {@code ship}; false for no ship. */
    private static boolean onShip(Entity entity, Ship ship) {
        if (ship == null) return false;
        return ((ShipAttachmentAccess) entity).skydock$attachment().is(ship.id) || entity.getUUID().equals(ship.pilot) || ship.seated.containsKey(entity.getUUID());
    }

    @Override public void remove(RemovalReason reason) {
        super.remove(reason);
        LIVE.remove(this);
    }

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < CannonAim.RANGE * CannonAim.RANGE; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putUUID("Ship", ship);
        if (shooter != null) tag.putUUID("Shooter", shooter);
        if (hunted != null) tag.putUUID("Hunted", hunted);
        tag.putDouble("Travelled", travelled);
        tag.putString("Weapon", weapon.toString());
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Ship")) ship = tag.getUUID("Ship");
        shooter = tag.hasUUID("Shooter") ? tag.getUUID("Shooter") : null;
        hunted = tag.hasUUID("Hunted") ? tag.getUUID("Hunted") : null;
        travelled = tag.getDouble("Travelled");
        ResourceLocation saved = ResourceLocation.tryParse(tag.getString("Weapon"));
        weapon = saved == null || tag.getString("Weapon").isEmpty() ? CANNON : saved;
    }
}
