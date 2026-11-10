package dev.skydock.race;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RaceNetworkTest {
    static final UUID COURSE = new UUID(3, 3), PILOT = new UUID(2, 2);

    @Test void gateSettingsRoundTrip() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        var sent = new RaceNetwork.Configure(3, new BlockPos(1, 64, -2), 4, 11, 9, "Red Loop", 3);
        RaceNetwork.Configure.CODEC.encode(buf, sent);
        assertEquals(sent, RaceNetwork.Configure.CODEC.decode(buf)); assertEquals(0, buf.readableBytes());
    }
    @Test void theRacePayloadCarriesItsTag() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        CompoundTag data = new CompoundTag(); data.putString("Kind", "clear");
        RaceNetwork.Race.CODEC.encode(buf, new RaceNetwork.Race(data));
        assertEquals(data, RaceNetwork.Race.CODEC.decode(buf).data()); assertEquals(0, buf.readableBytes());
    }
    @Test void runStateRoundTripsThroughItsTag() {
        var gates = List.of(new RaceNetwork.GateView(new BlockPos(0, 64, 0), 6, Direction.EAST, 0), new RaceNetwork.GateView(new BlockPos(125, 64, 0), 9, Direction.SOUTH, 1));
        var run = new RaceNetwork.RunState("run", COURSE, "Red Loop", 2, 3, 12_345, 4_100, 4_050, OptionalInt.of(-42), 1, gates, new int[]{7, 8}, "scout");
        var back = RaceNetwork.RunState.load(run.save());
        assertEquals(List.of("run", "Red Loop", 2, 3, 12_345, 4_100, 4_050, -42, 1, "scout"),
                List.of(back.kind(), back.name(), back.lap(), back.laps(), back.elapsed(), back.last(), back.best(), back.split().getAsInt(), back.next(), back.ghostTier()));
        assertEquals(gates, back.gates()); assertArrayEquals(new int[]{7, 8}, back.ghost()); assertEquals(COURSE, back.course());
        CompoundTag end = new RaceNetwork.RunState("end", COURSE, "", 1, 1, 0, -1, -1, OptionalInt.empty(), 0, List.of(), new int[0], "").save();
        assertFalse(end.contains("Split")); assertFalse(end.contains("Gates")); assertFalse(end.contains("Ghost"));
        var endBack = RaceNetwork.RunState.load(end);
        assertTrue(endBack.split().isEmpty()); assertEquals(-1, endBack.last()); assertEquals(-1, endBack.best()); assertEquals(0, endBack.ghost().length);
    }
    @Test void boardViewRoundTrips() {
        var rows = Map.of("scout", List.of(new RaceSavedData.Row(PILOT, "Ann", "Swift", 9_000, 2_900, 12)));
        var board = new RaceNetwork.BoardView(new BlockPos(5, 70, 5), "Red Loop", 3, "gui.skydock.race_status_missing", 4, true, false, 3_000, true, "silver", rows);
        assertEquals(board, RaceNetwork.BoardView.load(board.save())); assertEquals("board", board.save().getString("Kind"));
    }
}
