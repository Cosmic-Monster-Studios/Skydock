package dev.skydock.race;

import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.skydock.Skydock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/** Race protocol: the server pushes run state and start-gate boards in one tagged payload; the client asks to save gate settings. */
public final class RaceNetwork {
    public static Consumer<Race> clientReceiver = ignored -> {};
    private RaceNetwork() {}

    /** A run update ({@code Kind} {@code run}/{@code end}/{@code clear}) or a start gate's board ({@code board}). */
    public record Race(CompoundTag data) implements CustomPacketPayload {
        public static final Type<Race> TYPE = new Type<>(Skydock.id("race"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Race> CODEC = StreamCodec.of(
                (buffer, packet) -> buffer.writeNbt(packet.data),
                buffer -> { CompoundTag data = buffer.readNbt(); return new Race(data == null ? new CompoundTag() : data); });
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** The gate screen's Save: every value is re-validated and clamped on the server. */
    public record Configure(int containerId, BlockPos gate, int number, int channel, int radius, String name, int laps) implements CustomPacketPayload {
        public static final int MAX_NAME = 64;
        public static final Type<Configure> TYPE = new Type<>(Skydock.id("gate_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Configure> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeVarInt(packet.containerId); buffer.writeBlockPos(packet.gate); buffer.writeVarInt(packet.number);
            buffer.writeVarInt(packet.channel); buffer.writeVarInt(packet.radius); buffer.writeUtf(packet.name, MAX_NAME); buffer.writeVarInt(packet.laps);
        }, buffer -> new Configure(buffer.readVarInt(), buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readUtf(MAX_NAME), buffer.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A gate of the running course, for the client to draw. */
    public record GateView(BlockPos pos, int radius, Direction facing, int number) {}

    /** The racer's run: lap, clock, split, next gate, the course's gates and the ghost to race. {@code last}/{@code best} are -1 when none. */
    public record RunState(String kind, UUID course, String name, int lap, int laps, int elapsed, int last, int best, OptionalInt split, int next,
                           List<GateView> gates, int[] ghost, String ghostTier) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Kind", kind);
            if (course != null) tag.putUUID("Course", course);
            tag.putString("Name", name); tag.putInt("Lap", lap); tag.putInt("Laps", laps); tag.putInt("Elapsed", elapsed);
            tag.putInt("Last", last); tag.putInt("Best", best);
            split.ifPresent(s -> tag.putInt("Split", s));
            tag.putInt("Next", next);
            if (!gates.isEmpty()) {
                ListTag list = new ListTag();
                for (GateView g : gates) {
                    CompoundTag c = new CompoundTag();
                    c.putInt("X", g.pos().getX()); c.putInt("Y", g.pos().getY()); c.putInt("Z", g.pos().getZ());
                    c.putInt("Radius", g.radius()); c.putString("Facing", g.facing().getSerializedName()); c.putInt("Number", g.number());
                    list.add(c);
                }
                tag.put("Gates", list);
            }
            if (ghost.length > 0) tag.putIntArray("Ghost", ghost);
            tag.putString("GhostTier", ghostTier);
            return tag;
        }

        public static RunState load(CompoundTag tag) {
            List<GateView> gates = new ArrayList<>();
            for (Tag t : tag.getList("Gates", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) t;
                Direction facing = Direction.byName(c.getString("Facing"));
                gates.add(new GateView(new BlockPos(c.getInt("X"), c.getInt("Y"), c.getInt("Z")), Courses.clampRadius(c.getInt("Radius")),
                        facing == null || facing.getAxis().isVertical() ? Direction.NORTH : facing, c.getInt("Number")));
            }
            return new RunState(tag.getString("Kind"), tag.hasUUID("Course") ? tag.getUUID("Course") : null, tag.getString("Name"),
                    tag.getInt("Lap"), tag.getInt("Laps"), tag.getInt("Elapsed"), intOr(tag, "Last", -1), intOr(tag, "Best", -1),
                    tag.contains("Split", Tag.TAG_INT) ? OptionalInt.of(tag.getInt("Split")) : OptionalInt.empty(),
                    tag.getInt("Next"), List.copyOf(gates), tag.getIntArray("Ghost"), tag.getString("GhostTier"));
        }
    }

    /** A start gate's board and settings, for its screen; {@code status} is a lang key and {@code medal} the viewer's medal or "". */
    public record BoardView(BlockPos gate, String name, int laps, String status, int statusArg, boolean editable, boolean owner, int length,
                            boolean medals, String medal, Map<String, List<RaceSavedData.Row>> boards) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Kind", "board");
            tag.putLong("Gate", gate.asLong()); tag.putString("Name", name); tag.putInt("Laps", laps);
            tag.putString("Status", status); tag.putInt("StatusArg", statusArg);
            tag.putBoolean("Editable", editable); tag.putBoolean("Owner", owner); tag.putInt("Length", length);
            tag.putBoolean("Medals", medals); tag.putString("Medal", medal);
            ListTag list = new ListTag();
            boards.forEach((tier, rows) -> {
                ListTag rowList = new ListTag();
                for (RaceSavedData.Row r : rows) {
                    CompoundTag c = new CompoundTag();
                    c.putUUID("Player", r.player()); c.putString("PlayerName", r.playerName()); c.putString("Ship", r.ship());
                    c.putInt("Time", r.time()); c.putInt("BestLap", r.bestLap()); c.putLong("Day", r.day());
                    rowList.add(c);
                }
                CompoundTag b = new CompoundTag(); b.putString("Tier", tier); b.put("Rows", rowList); list.add(b);
            });
            tag.put("Boards", list);
            return tag;
        }

        public static BoardView load(CompoundTag tag) {
            Map<String, List<RaceSavedData.Row>> boards = new LinkedHashMap<>();
            for (Tag t : tag.getList("Boards", Tag.TAG_COMPOUND)) {
                CompoundTag b = (CompoundTag) t;
                List<RaceSavedData.Row> rows = new ArrayList<>();
                for (Tag rt : b.getList("Rows", Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) rt;
                    if (rows.size() >= RaceSavedData.BOARD_ROWS || !c.hasUUID("Player")) continue;
                    rows.add(new RaceSavedData.Row(c.getUUID("Player"), c.getString("PlayerName"), c.getString("Ship"), c.getInt("Time"), c.getInt("BestLap"), c.getLong("Day")));
                }
                boards.put(b.getString("Tier"), List.copyOf(rows));
            }
            return new BoardView(BlockPos.of(tag.getLong("Gate")), tag.getString("Name"), tag.getInt("Laps"), tag.getString("Status"), tag.getInt("StatusArg"),
                    tag.getBoolean("Editable"), tag.getBoolean("Owner"), tag.getInt("Length"), tag.getBoolean("Medals"), tag.getString("Medal"), boards);
        }
    }

    private static int intOr(CompoundTag tag, String key, int fallback) { return tag.contains(key, Tag.TAG_INT) ? tag.getInt(key) : fallback; }

    public static void init() {
        if (Platform.getEnvironment() == Env.CLIENT) {
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, Race.TYPE, Race.CODEC, (packet, context) -> context.queue(() -> clientReceiver.accept(packet)));
        } else NetworkManager.registerS2CPayloadType(Race.TYPE, Race.CODEC);
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, Configure.TYPE, Configure.CODEC, (packet, context) -> context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player) Races.configure(player, packet);
        }));
    }

    public static void send(ServerPlayer player, CompoundTag data) { NetworkManager.sendToPlayer(player, new Race(data)); }

    public static void configure(int containerId, BlockPos gate, int number, int channel, int radius, String name, int laps) {
        NetworkManager.sendToServer(new Configure(containerId, gate, number, channel, radius, name, laps));
    }
}
