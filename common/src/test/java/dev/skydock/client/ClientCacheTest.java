package dev.skydock.client;

import dev.skydock.cargo.CargoNetwork;
import dev.skydock.cargo.CargoProfile;
import dev.skydock.cargo.CargoRanks;
import dev.skydock.cargo.CrateRank;
import dev.skydock.cargo.Rank;
import dev.skydock.chart.ChartNetwork;
import dev.skydock.chart.ChartTiles;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** The per-world client caches that leaving a world clears. */
class ClientCacheTest {
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void dockSnapshotsAreForgottenOnClear() {
        CompoundTag data = new CompoundTag(); data.putInt("Container", 3); data.putLong("Dock", new BlockPos(10, 64, -4).asLong()); data.putString("Tier", "SKIFF");
        DockView.receive(data);
        assertNotNull(DockView.get(3, new BlockPos(10, 64, -4)));
        DockView.clear();
        assertNull(DockView.get(3, new BlockPos(10, 64, -4)), "a later world reusing container 3 at this dock sees no stale snapshot");
    }

    @Test void syncedCargoStateIsForgottenOnClear() {
        CargoProfile profile = new CargoProfile(); profile.reputation = 900;
        CompoundTag tag = profile.save(); ListTag ranks = new ListTag(); ranks.add(new Rank(1, "rank.other", 0, 50, 90, 1, CrateRank.TIN, 3).save()); tag.put("Ranks", ranks);
        ClientCargo.receive(new CargoNetwork.Sync(tag, List.of(new CargoNetwork.Destination(4, Level.OVERWORLD, BlockPos.ZERO))));
        assertEquals(900, ClientCargo.profile().reputation); assertNotNull(ClientCargo.pad(4));
        ClientCargo.clear();
        assertEquals(0, ClientCargo.profile().reputation); assertNull(ClientCargo.pad(4));
        assertEquals(CargoRanks.defaults(), ClientCargo.ranks()); assertTrue(ClientCargo.shop().isEmpty());
    }

    @Test void knownSitesArriveWithTheSyncAndAreForgottenOnClear() {
        GlobalPos at = GlobalPos.of(Level.OVERWORLD, new BlockPos(700, 70, 0));
        CompoundTag tag = new CargoProfile().save(); ListTag sites = new ListTag(); CompoundTag site = new CompoundTag();
        site.put("Pos", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, at).getOrThrow()); site.putLong("Pad", new BlockPos(700, 64, 4).asLong());
        sites.add(site); sites.add(new CompoundTag());   // unreadable: skipped
        tag.put("Terminals", sites);
        ClientCargo.receive(new CargoNetwork.Sync(tag, List.of()));
        assertEquals(List.of(new ClientCargo.Site(at, new BlockPos(700, 64, 4), false, false)), ClientCargo.sites());
        ClientCargo.clear(); assertTrue(ClientCargo.sites().isEmpty());
    }

    @Test void aSyncNamingMoreSitesThanTheCapKeepsOnlyTheCap() {
        CompoundTag tag = new CargoProfile().save(); ListTag sites = new ListTag();
        for (int i = 0; i < 500; i++) {
            CompoundTag site = new CompoundTag();
            site.put("Pos", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, GlobalPos.of(Level.OVERWORLD, new BlockPos(i, 70, 0))).getOrThrow()); site.putLong("Pad", 0);
            sites.add(site);
        }
        tag.put("Terminals", sites);
        ClientCargo.receive(new CargoNetwork.Sync(tag, List.of()));
        assertEquals(dev.skydock.cargo.CargoService.KNOWN_SITES, ClientCargo.sites().size());
        ClientCargo.clear();
    }

    @Test void chartTilesAndStateAreForgottenOnClear() {
        UUID chart = new UUID(3, 4); byte[] colours = new byte[ChartTiles.TILE_BYTES]; colours[9] = 6;
        ClientCharts.receiveTiles(new ChartNetwork.Tiles(chart, List.of(new ChartNetwork.Tile(1, -2, colours))));
        CompoundTag state = new CompoundTag(); state.putInt("RouteSpeed", 1); ClientCharts.receiveState(new ChartNetwork.State(5, state));
        assertEquals(6, ClientCharts.tile(chart, ChartTiles.key(1, -2))[9]); assertEquals(1, ClientCharts.state(5).getInt("RouteSpeed"));
        ClientCharts.receiveTiles(new ChartNetwork.Tiles(new UUID(8, 8), List.of()));   // another chart opened
        assertNull(ClientCharts.tile(chart, ChartTiles.key(1, -2)));
        ClientCharts.clear(); assertNull(ClientCharts.state(5));
    }

    @Test void chartTilesStayAcrossReopensAndAChangedTileBumpsItsRevision() {
        UUID chart = new UUID(5, 6);
        ClientCharts.receiveTiles(new ChartNetwork.Tiles(chart, List.of(new ChartNetwork.Tile(0, 0, new byte[ChartTiles.TILE_BYTES]))));
        int revision = ClientCharts.revision(chart, ChartTiles.key(0, 0)), version = ClientCharts.version();
        ClientCharts.receiveState(new ChartNetwork.State(9, new CompoundTag()));   // a reopen: a new container, the same chart
        assertNull(ClientCharts.state(5), "only the newest container's state is held");
        assertEquals(Set.of(ChartTiles.key(0, 0)), ClientCharts.keys(chart));
        ClientCharts.receiveTiles(new ChartNetwork.Tiles(chart, List.of(new ChartNetwork.Tile(0, 0, new byte[ChartTiles.TILE_BYTES]))));
        assertNotEquals(revision, ClientCharts.revision(chart, ChartTiles.key(0, 0))); assertTrue(ClientCharts.version() > version);
        ClientCharts.clear();
    }

    @Test void atMostSixteenChartTilesAreHeld() {
        UUID chart = new UUID(7, 7);
        for (int i = 0; i < 20; i++) ClientCharts.receiveTiles(new ChartNetwork.Tiles(chart, List.of(new ChartNetwork.Tile(i, 0, new byte[ChartTiles.TILE_BYTES]))));
        assertEquals(ChartTiles.MAX_TILES, ClientCharts.keys(chart).size());
        assertNull(ClientCharts.tile(chart, ChartTiles.key(0, 0)), "the oldest tile goes first");
        assertNotNull(ClientCharts.tile(chart, ChartTiles.key(19, 0)));
        ClientCharts.clear();
    }

    @Test void perShipClientStateIsPrunedAndCleared() {
        Map<UUID, Integer> blink = ClientShipState.map(); UUID kept = UUID.randomUUID(), gone = UUID.randomUUID(); blink.put(kept, 1); blink.put(gone, 2);
        ClientShipState.retain(Set.of(kept)); assertEquals(Set.of(kept), blink.keySet());
        ClientShipState.clear(); assertTrue(blink.isEmpty());
    }
}
