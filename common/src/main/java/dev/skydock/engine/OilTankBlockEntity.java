package dev.skydock.engine;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/**
 * An Oil Tank's 32,000 mB of one fuel oil, which turbines aboard draw once their own tanks run short. Buckets and pipes fill it; breaking
 * it loses the oil, as a cauldron loses its water. NBT {@code Fluid: {Id, Amount}}, also in the update tag for the sight glass.
 */
public final class OilTankBlockEntity extends BlockEntity implements OilStore {
    public static final int CAPACITY = 32_000;
    private final FluidTank tank = new FluidTank(CAPACITY, this::setChanged);
    private final SightGlass glass = new SightGlass();

    public OilTankBlockEntity(BlockPos pos, BlockState state) { super(SkydockBlocks.OIL_TANK_ENTITY.get(), pos, state); }

    /** The tank itself, one object for the block entity's life, so a capability built on it never goes stale. */
    public OilStore oilStore() { return tank; }

    @Override public int capacity() { return tank.capacity(); }
    @Override public int amount() { return tank.amount(); }
    @Override public Fluid fluid() { return tank.fluid(); }
    @Override public int fill(Fluid fluid, int mb, boolean simulate) { return tank.fill(fluid, mb, simulate); }
    @Override public int drain(int mb, boolean simulate) { return tank.drain(mb, simulate); }

    /** One server tick: the sight glass reaches clients when the level it shows changed, at most every ten ticks. */
    void serverTick() { glass.send(this, tank); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tank.save(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank.read(tag);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tank.save(tag);
        return tag;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
