package dev.skydock.chart;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.Telegraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A chart table's chart id and its plotted route. The id is minted on first use and travels with the dropped item, so a broken and
 * replaced table shows the same map; the waypoints and route speed stay in the block's own data and ride with the hull.
 */
public final class ChartTableBlockEntity extends BlockEntity {
    private UUID chartId;
    private final List<BlockPos> waypoints = new ArrayList<>();
    private int routeSpeed = Telegraph.HALF;

    public ChartTableBlockEntity(BlockPos pos, BlockState state) { this(SkydockBlocks.CHART_TABLE_ENTITY.get(), pos, state); }
    ChartTableBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** The table's chart, or null until one is minted. */
    public UUID chartId() { return chartId; }
    /** The table's chart, minting one the first time. */
    public UUID mintChartId() {
        if (chartId == null) { chartId = UUID.randomUUID(); setChanged(); }
        return chartId;
    }

    public List<BlockPos> waypoints() { return Collections.unmodifiableList(waypoints); }
    /** Appends a waypoint unless the route is full. */
    public boolean add(BlockPos waypoint) {
        if (waypoints.size() >= Route.MAX_WAYPOINTS) return false;
        waypoints.add(waypoint.immutable()); setChanged();
        return true;
    }
    /** Moves a waypoint horizontally, keeping its altitude. */
    public boolean move(int index, int x, int z) {
        if (!inRange(index)) return false;
        waypoints.set(index, new BlockPos(x, waypoints.get(index).getY(), z)); setChanged();
        return true;
    }
    public boolean remove(int index) {
        if (!inRange(index)) return false;
        waypoints.remove(index); setChanged();
        return true;
    }
    /** Changes a waypoint's altitude by {@code delta}, kept where a hull of {@code hullHeight} fits inside the world. */
    public boolean raise(int index, int delta, int minBuild, int maxBuild, int hullHeight) {
        if (!inRange(index)) return false;
        BlockPos w = waypoints.get(index);
        waypoints.set(index, new BlockPos(w.getX(), Route.clampAltitude(w.getY() + delta, minBuild, maxBuild, hullHeight), w.getZ())); setChanged();
        return true;
    }
    public int routeSpeed() { return routeSpeed; }
    public void routeSpeed(int step) { routeSpeed = Route.clampSpeed(step); setChanged(); }

    private boolean inRange(int index) { return index >= 0 && index < waypoints.size(); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (chartId != null) tag.putUUID("ChartId", chartId);
        if (!waypoints.isEmpty()) {
            ListTag list = new ListTag();
            for (BlockPos w : waypoints) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("X", w.getX()); entry.putInt("Y", w.getY()); entry.putInt("Z", w.getZ());
                list.add(entry);
            }
            tag.put("Waypoints", list);
        }
        if (routeSpeed != Telegraph.HALF) tag.putInt("RouteSpeed", routeSpeed);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        chartId = tag.hasUUID("ChartId") ? tag.getUUID("ChartId") : null;
        waypoints.clear();
        ListTag list = tag.getList("Waypoints", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && waypoints.size() < Route.MAX_WAYPOINTS; i++) {
            CompoundTag entry = list.getCompound(i);
            if (entry.contains("X", Tag.TAG_INT) && entry.contains("Y", Tag.TAG_INT) && entry.contains("Z", Tag.TAG_INT))
                waypoints.add(new BlockPos(entry.getInt("X"), entry.getInt("Y"), entry.getInt("Z")));
        }
        routeSpeed = tag.contains("RouteSpeed", Tag.TAG_INT) ? Route.clampSpeed(tag.getInt("RouteSpeed")) : Telegraph.HALF;
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        CustomData data = input.get(DataComponents.CUSTOM_DATA);
        if (data != null) { CompoundTag tag = data.copyTag(); chartId = tag.hasUUID("ChartId") ? tag.getUUID("ChartId") : null; }
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (chartId != null) { CompoundTag tag = new CompoundTag(); tag.putUUID("ChartId", chartId); builder.set(DataComponents.CUSTOM_DATA, CustomData.of(tag)); }
    }
    /** The route stays on the server; a client only needs to know which chart the table shows. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (chartId != null) tag.putUUID("ChartId", chartId);
        return tag;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
