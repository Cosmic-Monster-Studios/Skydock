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
    private static dev.skydock.ship.Ship flyingShip(boolean route, net.minecraft.core.BlockPos table) {
        dev.skydock.ship.Ship ship = new dev.skydock.ship.Ship();
        ship.autopilot = new dev.skydock.ship.Autopilot.Controller() {
            @Override public dev.skydock.ship.Autopilot.Mode mode() { return route ? dev.skydock.ship.Autopilot.Mode.ROUTE : dev.skydock.ship.Autopilot.Mode.GLIDE; }
            @Override public void tick(net.minecraft.server.MinecraftServer server, net.minecraft.server.level.ServerLevel level, dev.skydock.ship.Ship s) {}
        };
        ship.routeTable = table; return ship;
    }
    @Test void everyTableAboardLearnsThatARouteFliesButOnlyItsOwnIsEngaged() {
        var flying = new net.minecraft.core.BlockPos(1, 2, 3); var other = new net.minecraft.core.BlockPos(5, 2, 3);
        var ship = flyingShip(true, flying);
        CompoundTag own = new CompoundTag(), away = new CompoundTag();
        ChartNetwork.routeFlags(own, ship, flying); ChartNetwork.routeFlags(away, ship, other);
        assertTrue(own.getBoolean("RouteFlying")); assertTrue(own.getBoolean("Engaged"));
        assertTrue(away.getBoolean("RouteFlying")); assertFalse(away.getBoolean("Engaged"));
    }
    @Test void noRouteFlyingMeansNoFlagOnAnyTable() {
        var ship = flyingShip(false, null);
        CompoundTag t = new CompoundTag(); ChartNetwork.routeFlags(t, ship, new net.minecraft.core.BlockPos(1, 2, 3));
        assertFalse(t.getBoolean("RouteFlying")); assertFalse(t.getBoolean("Engaged"));
        assertFalse(RouteController.flying(new dev.skydock.ship.Ship()));
    }
    @Test void anOpenChartIsToldAtOnceWhenTheRouteStartsOrEnds() {
        var flying = new net.minecraft.core.BlockPos(1, 2, 3); var other = new net.minecraft.core.BlockPos(5, 2, 3);
        int engaged = ChartNetwork.routeState(flyingShip(true, flying), flying), elsewhere = ChartNetwork.routeState(flyingShip(true, flying), other);
        int none = ChartNetwork.routeState(flyingShip(false, null), flying);
        assertEquals(none, ChartNetwork.routeState(null, flying));   // a world table, or a ship gone: no route
        assertNotEquals(engaged, none); assertNotEquals(elsewhere, none); assertNotEquals(engaged, elsewhere);
        // A route that ended (or started) since the last state sent is due now; an unchanged one waits for the regular push.
        assertTrue(ChartNetwork.routeChanged(engaged, none)); assertTrue(ChartNetwork.routeChanged(none, elsewhere));
        assertFalse(ChartNetwork.routeChanged(engaged, engaged));
        assertFalse(ChartNetwork.routeChanged(ChartNetwork.UNSENT, none));   // nothing sent yet: the opening push carries it
    }
}
