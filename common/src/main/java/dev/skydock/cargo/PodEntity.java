package dev.skydock.cargo;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.part.PodNets;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import dev.skydock.ship.ShipPose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * A cargo pod thrown clear of a damaged hull. It tumbles, opens a balloon and drifts down with the wind, then sits
 * where it lands for good: it never despawns and cannot be hurt. Any player may pick it up; falling out of the world loses it.
 * A drifting pod that touches a ship's rope net is caught and hangs from that net cell, riding with the ship, until the net
 * breaks, the ship redocks or is summoned.
 */
public final class PodEntity extends Entity {
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(PodEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> NET_SHIP = SynchedEntityData.defineId(PodEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<BlockPos> NET_CELL = SynchedEntityData.defineId(PodEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private PodCargo cargo;
    private int age;
    private boolean landed;

    public PodEntity(EntityType<? extends PodEntity> type, Level level) { super(type, level); }

    /** Throws the pod at {@code cell} out of the hull: up, and away from what the ship struck. The caller refreshes the ship. */
    public static void eject(ServerLevel world, ServerLevel yard, Ship ship, ShipPose pose, BlockPos cell, Vec3 impactDirection) {
        BlockPos at = ship.yard.offset(cell);
        PodCargo stored = yard.getBlockEntity(at) instanceof CargoPodBlockEntity pod ? pod.cargo() : null;
        yard.setBlock(at, Blocks.AIR.defaultBlockState(), FLAGS);
        PodLoading.forget(ship, cell);
        ship.revision++;
        Vec3 center = pose.toWorld(Vec3.atCenterOf(cell).subtract(ship.center()));
        world.playSound(null, center.x, center.y, center.z, SoundEvents.CHICKEN_EGG, SoundSource.BLOCKS, 2, .5f);
        if (stored == null) return;
        PodEntity entity = new PodEntity(SkydockBlocks.POD.get(), world);
        PodTag tag = stored.tag();
        entity.cargo = new PodCargo(new PodTag(tag.contract(), tag.index(), true), stored.cargoKey(), stored.destination());
        entity.setPos(center.x, center.y - entity.getBbHeight() / 2, center.z);
        entity.setDeltaMovement(ship.velocity.add(0, .4, 0).add(away(impactDirection)));
        world.addFreshEntity(entity);
    }
    /** A 0.3 block per tick kick along the horizontal opposite the impact, or none for a straight vertical blow. */
    static Vec3 away(Vec3 impact) {
        Vec3 flat = new Vec3(-impact.x, 0, -impact.z);
        return flat.lengthSqr() < 1e-8 ? Vec3.ZERO : flat.normalize().scale(.3);
    }

    /** A pod comes to rest only on ground beneath it once the balloon is open; brushing a wall is not landing. */
    public static boolean landsOn(boolean onGround, double vy, int age) { return onGround && vy <= 0 && age >= PodDrift.TUMBLE; }

    public PodCargo cargo() { return cargo; }
    public boolean open() { return entityData.get(OPEN); }

    /** The ship and hull cell a pod hangs from. */
    public record Net(UUID ship, BlockPos cell) {
        void write(CompoundTag tag) { tag.putUUID("NetShip", ship); tag.putLong("NetCell", cell.asLong()); }
        /** Present only when both the ship id and the cell were saved. */
        static Optional<Net> read(CompoundTag tag) {
            if (!tag.hasUUID("NetShip") || !tag.contains("NetCell", net.minecraft.nbt.Tag.TAG_LONG)) return Optional.empty();
            return Optional.of(new Net(tag.getUUID("NetShip"), BlockPos.of(tag.getLong("NetCell"))));
        }
    }
    /** The ship whose net holds this pod, or null when it is free. */
    public UUID netShip() { return entityData.get(NET_SHIP).orElse(null); }
    /** The hull cell of the net holding this pod; meaningful only while {@link #netShip()} is set. */
    public BlockPos netCell() { return entityData.get(NET_CELL); }
    private void net(Net net) { entityData.set(NET_SHIP, Optional.of(net.ship())); entityData.set(NET_CELL, net.cell()); }
    /** Lets go of the net: the pod drifts again under its balloon from where it hung. */
    public void release() {
        entityData.set(NET_SHIP, Optional.empty()); entityData.set(NET_CELL, BlockPos.ZERO);
        landed = false; setDeltaMovement(Vec3.ZERO);
    }
    /** Frees every pod netted to {@code ship}, before the hull leaves its pose. */
    public static void freeNetted(ServerLevel level, Ship ship) {
        for (PodEntity pod : level.getEntitiesOfClass(PodEntity.class, ship.hullWorldBounds().inflate(4), p -> ship.id.equals(p.netShip()))) pod.release();
    }
    /** Where a pod of {@code height} hangs from net {@code cell} at {@code pose}: centred on the cell. */
    public static Vec3 hangPoint(Ship ship, ShipPose pose, BlockPos cell, double height) {
        return pose.toWorld(Vec3.atCenterOf(cell).subtract(ship.center())).subtract(0, height / 2, 0);
    }
    private static boolean isNet(net.minecraft.world.level.block.state.BlockState state) { return state.is(SkydockBlocks.POD_NETS); }
    private static Ship ship(ServerLevel world, UUID id) {
        for (Ship ship : ShipManager.ships(world)) if (ship.id.equals(id)) return ship;
        return null;
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) return;
        if (getY() < world.getMinBuildHeight()) { lose(world); return; }
        UUID netted = netShip();
        if (netted != null) {
            Ship ship = ship(world, netted);
            if (!PodNets.stillNetted(ship, netCell(), PodEntity::isNet)) release();
            else { setPos(hangPoint(ship, ship.pose, netCell(), getBbHeight())); setDeltaMovement(Vec3.ZERO); return; }
        }
        if (!landed) for (Ship ship : ShipManager.ships(world)) {
            if (!ship.hullWorldBounds().intersects(getBoundingBox())) continue;
            Optional<BlockPos> cell = PodNets.find(ship, getBoundingBox(), PodEntity::isNet);
            if (cell.isPresent()) { net(new Net(ship.id, cell.get())); setDeltaMovement(Vec3.ZERO); return; }
        }
        if (landed) {
            setDeltaMovement(Vec3.ZERO);
            if (tickCount % 10 == 0 && world.noCollision(this, getBoundingBox().move(0, -.05, 0))) landed = false;
            else return;
        }
        if (age == PodDrift.TUMBLE) world.playSound(null, getX(), getY(), getZ(), SoundEvents.WOOL_PLACE, SoundSource.NEUTRAL, 1, 1);
        if (age >= PodDrift.TUMBLE && !open()) entityData.set(OPEN, true);
        setDeltaMovement(PodDrift.step(getDeltaMovement(), age, CargoSavedData.get(world.getServer()).wind));
        move(MoverType.SELF, getDeltaMovement());
        if (landsOn(onGround(), getDeltaMovement().y, age)) { landed = true; setDeltaMovement(Vec3.ZERO); }
        if (age % 5 == 0) world.sendParticles(ParticleTypes.END_ROD, getX(), getY() + .5, getZ(), 1, .1, .1, .1, .01);
        age++;
    }
    private void lose(ServerLevel world) {
        if (cargo != null) {
            CargoSavedData data = CargoSavedData.get(world.getServer());
            var holder = data.findContract(cargo.tag().contract());
            if (holder != null) {
                CargoService.applyResult(data, holder.getKey(), holder.getValue(), Delivery.lose(holder.getValue(), cargo.tag().index()));
                net.minecraft.server.level.ServerPlayer online = world.getServer().getPlayerList().getPlayer(holder.getKey());
                if (online != null) CargoService.sync(online);
            }
        }
        discard();
    }
    @Override protected void onBelowWorld() { if (level() instanceof ServerLevel world) lose(world); else super.onBelowWorld(); }

    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (isRemoved()) return InteractionResult.PASS;
        if (cargo != null) {
            ItemStack item = CargoPodItem.create(cargo.tag(), cargo.cargoKey(), cargo.destination());
            if (!player.getInventory().add(item)) player.drop(item, false);
        }
        discard();
        return InteractionResult.CONSUME;
    }
    @Override public boolean isPickable() { return true; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public void checkDespawn() {}
    @Override public boolean shouldBeSaved() { return !isRemoved(); }
    /** The balloon rides about four blocks above the pod, so culling has to keep the pod drawn while only the balloon is in view. */
    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { var box = getBoundingBox(); return box.setMaxY(Math.max(box.maxY, box.minY + 4)).inflate(.25, 0, .25); }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 256 * 256; }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(OPEN, false); builder.define(NET_SHIP, Optional.empty()); builder.define(NET_CELL, BlockPos.ZERO); }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if (cargo != null) tag.put("Cargo", cargo.save());
        tag.putInt("Age", age); tag.putBoolean("Landed", landed);
        UUID netted = netShip();
        if (netted != null) new Net(netted, netCell()).write(tag);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        cargo = PodCargo.load(tag.getCompound("Cargo")).orElse(null);
        age = tag.getInt("Age"); landed = tag.getBoolean("Landed");
        entityData.set(OPEN, age >= PodDrift.TUMBLE);
        Net.read(tag).ifPresentOrElse(this::net, () -> { entityData.set(NET_SHIP, Optional.empty()); entityData.set(NET_CELL, BlockPos.ZERO); });
    }
}
