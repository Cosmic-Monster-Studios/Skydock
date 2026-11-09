package dev.skydock.part;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.ShipNames;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The name a nameplate shows in the world; aboard a flying ship the plate shows the ship's own name instead. */
public final class NameplateBlockEntity extends BlockEntity {
    private static final String KEY = "ShipName";
    private String shipName = "";

    public NameplateBlockEntity(BlockPos pos, BlockState state) { this(SkydockBlocks.NAMEPLATE_ENTITY.get(), pos, state); }
    NameplateBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    public String shipName() { return shipName; }
    /** Sets the name, cleaned as saved text, and sends it to the players watching the plate. */
    public void setShipName(String name) {
        shipName = ShipNames.sanitize(name);
        setChanged();
        if (level instanceof ServerLevel) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ShipNames.write(tag, KEY, shipName);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        shipName = ShipNames.read(tag, KEY);
    }
    /** Always holds the key, even for no name: the client drops an empty update tag unread, which would leave a cleared name showing. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString(KEY, shipName);
        return tag;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
