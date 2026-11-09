package dev.skydock.chart;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ChartNetworkTest {
    static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY); codec.encode(buf, value);
        T back = codec.decode(buf); assertEquals(0, buf.readableBytes()); return back;
    }
    @Test void actionsRoundTrip() { var a = new ChartNetwork.Action(7, ChartNetwork.MOVE, 3, -30_000_000, -64, 29_999_999); assertEquals(a, roundTrip(ChartNetwork.Action.CODEC, a)); }
    @Test void tilesRoundTripByteForByte() {
        byte[] a = new byte[ChartTiles.TILE_BYTES], b = new byte[ChartTiles.TILE_BYTES]; a[0] = 5; b[16383] = -7;
        var back = roundTrip(ChartNetwork.Tiles.CODEC, new ChartNetwork.Tiles(new UUID(1, 2), List.of(ChartTiles.key(-3, 4), ChartTiles.key(0, 0), ChartTiles.key(9, -9)), List.of(new ChartNetwork.Tile(-3, 4, a), new ChartNetwork.Tile(0, 0, b))));
        assertEquals(new UUID(1, 2), back.chart()); assertEquals(List.of(ChartTiles.key(-3, 4), ChartTiles.key(0, 0), ChartTiles.key(9, -9)), back.held()); assertEquals(-3, back.tiles().get(0).x()); assertEquals(4, back.tiles().get(0).z());
        assertArrayEquals(a, back.tiles().get(0).colors()); assertArrayEquals(b, back.tiles().get(1).colors());
    }
    static RegistryFriendlyByteBuf tiles(int count) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY); buf.writeUUID(new UUID(5, 6)); buf.writeVarInt(0); buf.writeVarInt(count);
        for (int i = 0; i < count; i++) { buf.writeVarInt(i); buf.writeVarInt(0); buf.writeByteArray(new byte[ChartTiles.TILE_BYTES]); }
        return buf;
    }
    @Test void aTileOfAnyOtherSizeAndTooManyTilesAreRejected() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeUUID(UUID.randomUUID()); buf.writeVarInt(0); buf.writeVarInt(1); buf.writeVarInt(0); buf.writeVarInt(0); buf.writeByteArray(new byte[100]);
        assertThrows(RuntimeException.class, () -> ChartNetwork.Tiles.CODEC.decode(buf));
        assertThrows(RuntimeException.class, () -> ChartNetwork.Tiles.CODEC.decode(tiles(17)));   // 17 well-formed tiles: only the count rejects them
        assertEquals(16, ChartNetwork.Tiles.CODEC.decode(tiles(16)).tiles().size());
    }
    @Test void aHeldListLongerThanAChartIsRejectedBeforeAnythingIsRead() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeUUID(UUID.randomUUID()); buf.writeVarInt(ChartTiles.MAX_TILES + 1);
        for (int i = 0; i <= ChartTiles.MAX_TILES; i++) buf.writeLong(i);
        buf.writeVarInt(0);
        assertThrows(RuntimeException.class, () -> ChartNetwork.Tiles.CODEC.decode(buf));
    }
    @Test void stateRoundTrips() {
        CompoundTag t = new CompoundTag(); t.putBoolean("Engaged", true); t.putInt("RouteSpeed", 3);
        var s = new ChartNetwork.State(4, t); assertEquals(s, roundTrip(ChartNetwork.State.CODEC, s));
    }
    @Test void tilesBesideTheShipsAreSentOnceAndThenOnlyWhenTheyChange() {
        List<Long> keys = List.of(ChartTiles.key(0, 0), ChartTiles.key(1, 1), ChartTiles.key(-1, 0), ChartTiles.key(2, 0));
        Map<Long, Integer> revisions = Map.of(keys.get(0), 3, keys.get(1), 1, keys.get(2), 1, keys.get(3), 1), sent = new HashMap<>();
        assertEquals(Set.copyOf(keys.subList(0, 3)), Set.copyOf(ChartNetwork.toSend(keys, revisions::get, sent, 512, 512)));
        sent.put(keys.get(0), 3); sent.put(keys.get(1), 1); sent.put(keys.get(2), 0);
        assertEquals(List.of(keys.get(2)), ChartNetwork.toSend(keys, revisions::get, sent, 512, 512));
    }
}
