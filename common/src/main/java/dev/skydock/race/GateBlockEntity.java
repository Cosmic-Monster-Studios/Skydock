package dev.skydock.race;

import dev.skydock.block.SkydockBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.util.UUID;

/** A start or ring gate's settings; the owner and team stay on the server, the record above a start gate is sent but never saved. */
public final class GateBlockEntity extends BlockEntity {
    public UUID owner;
    public String team = "";
    public int number = 1, channel, radius = RaceGeometry.DEFAULT_RADIUS, laps = 1;
    public String courseName = "";
    /** The course record in centiseconds, -1 when none; filled on the client from the update tag only. */
    public int recordTime = -1;
    public String recordHolder = "";
    private final Courses.Role role;

    public GateBlockEntity(BlockPos pos, BlockState state) {
        this(SkydockBlocks.GATE_ENTITY.get(), pos, state, state.getBlock() instanceof GateBlock gate ? gate.role : Courses.Role.RING);
    }

    GateBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, Courses.Role role) {
        super(type, pos, state);
        this.role = role;
    }

    public Courses.Role role() { return role; }
    public boolean start() { return role == Courses.Role.START; }

    public void claim(Player player) {
        owner = player.getUUID(); team = player.getTeam() == null ? "" : player.getTeam().getName(); setChanged();
    }

    public Direction facing() { return getBlockState().getOptionalValue(HorizontalDirectionalBlock.FACING).orElse(Direction.NORTH); }

    /** This gate as the race registry holds it. */
    public Courses.Gate gate(ResourceKey<Level> dimension) {
        return new Courses.Gate(GlobalPos.of(dimension, worldPosition), owner, team, role, channel, number, radius, facing());
    }

    public static AABB renderBox(GateBlockEntity gate) { return RaceGeometry.ringBox(gate.worldPosition, gate.radius, gate.facing()); }

    private void writeSettings(CompoundTag tag) {
        tag.putInt("Number", number); tag.putInt("Channel", channel); tag.putInt("Radius", radius);
        if (start()) { tag.putString("CourseName", courseName); tag.putInt("Laps", laps); }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putString("Team", team);
        writeSettings(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        team = tag.getString("Team");
        number = Courses.clampNumber(tag.getInt("Number"));
        channel = Courses.clampChannel(tag.getInt("Channel"));
        radius = tag.contains("Radius") ? Courses.clampRadius(tag.getInt("Radius")) : RaceGeometry.DEFAULT_RADIUS;
        courseName = start() ? Courses.cleanName(tag.getString("CourseName")) : "";
        laps = start() ? Courses.clampLaps(tag.getInt("Laps")) : 1;
        recordTime = tag.contains("RecordTime") ? tag.getInt("RecordTime") : -1;
        recordHolder = tag.getString("RecordHolder");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeSettings(tag);
        if (start() && level instanceof ServerLevel server)
            RaceSavedData.get(server.getServer()).courseAt(GlobalPos.of(level.dimension(), worldPosition), owner).flatMap(RaceSavedData.Course::record).ifPresent(r -> {
                tag.putInt("RecordTime", r.time()); tag.putString("RecordHolder", r.playerName());
            });
        return tag;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
