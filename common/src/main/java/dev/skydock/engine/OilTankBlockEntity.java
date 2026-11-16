package dev.skydock.engine;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.network.PartNetwork;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;

/**
 * An Oil Tank's 32,000 mB of one fuel oil, which turbines aboard draw once their own tanks run short. Buckets and pipes fill it; breaking
 * it loses the oil, as a cauldron loses its water. An empty-hand use reads it, and its sight glass shows its level. NBT {@code Fluid: {Id, Amount}}, also in the update tag for the sight glass.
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

    /** The level the sight glass shows, 0 empty to {@link SightGlass#STEPS} full. */
    public int glassLevel() { return SightGlass.level(tank.amount(), tank.capacity()); }

    /**
     * One server tick: the sight glass reaches clients when the level it shows changed, at most every ten ticks. Aboard a ship it goes
     * to the players tracking the ship as a part event, since none of them watches the shipyard.
     */
    void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        if (!server.dimension().equals(ShipManager.SHIPYARD)) { glass.send(this, tank); return; }
        if (!glass.dueAboard(glassLevel(), server.getGameTime())) return;
        Ship ship = ShipManager.byYard(server.getServer(), worldPosition);
        if (ship != null) PartNetwork.send(server.getServer(), ship, worldPosition.subtract(ship.yard), PartNetwork.OIL_LEVEL, glassLevel());
    }

    /** Tells {@code player}, who has just been sent {@code ship}'s whole hull, the level of every Oil Tank aboard. */
    public static void sendLevels(ServerPlayer player, Ship ship) {
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD);
        if (yard == null) return;
        for (BlockPos cell : ship.oilTankPositions())
            if (yard.getBlockEntity(ship.yard.offset(cell)) instanceof OilTankBlockEntity tank) PartNetwork.sendTo(player, ship, cell, PartNetwork.OIL_LEVEL, tank.glassLevel());
    }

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
