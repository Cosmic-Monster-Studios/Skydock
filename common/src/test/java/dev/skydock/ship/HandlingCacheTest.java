package dev.skydock.ship;

import dev.skydock.data.DockTier;
import dev.skydock.network.ShipState;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** A ship's handling is recomputed only when its hull or mass changes, and the server and a client agree on it. */
class HandlingCacheTest {
    static HolderLookup.Provider registries;

    @BeforeAll static void boot() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        registries = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.BLOCK.asLookup()));
    }

    /** A Scout deck with a side and a lift nozzle that no engine feeds, three fins and two stabilisers. */
    static Ship hull(double mass) {
        Ship ship = new Ship(); ship.id = UUID.randomUUID(); ship.tier = DockTier.SCOUT; ship.dimension = Level.OVERWORLD; ship.dockFacing = Direction.NORTH;
        ship.dock = BlockPos.ZERO; ship.yard = new BlockPos(256, 64, 0);
        ship.pose = new ShipPose(10.5, 90, -4.5, 0); ship.previousPose = ship.pose;
        for (int x = 0; x < 8; x++) for (int z = 0; z < 12; z++) ship.blocks.put(new BlockPos(x, 0, z), StandIns.PLANKS);
        ship.blocks.put(new BlockPos(0, 1, 5), StandIns.nozzle(Direction.WEST));
        ship.blocks.put(new BlockPos(3, 1, 0), StandIns.nozzle(Direction.DOWN));
        for (int z = 9; z <= 11; z++) ship.blocks.put(new BlockPos(7, 1, z), StandIns.FIN);
        ship.blocks.put(new BlockPos(2, 1, 6), StandIns.STABILISER);
        ship.blocks.put(new BlockPos(5, 1, 6), StandIns.STABILISER);
        ship.mass = mass;
        return ship;
    }

    static ShipState roundTrip(ShipState state) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ShipState.CODEC.encode(buf, state);
        return ShipState.CODEC.decode(buf);
    }

    @Test void launchRefreshAndClientAgree() {
        Ship server = hull(61_234.567);
        Handling launched = server.handling(StandIns.CLASSIFIER);              // as launch leaves it: blocks and mass, no refresh yet
        // The jets face sideways and down but reach no engine, so they give no turn, slide or climb.
        assertEquals(new Handling(3, 2, 0, 0, Handling.authority(2, 61_234.567)), launched);
        assertEquals(1, HullStats.of(server.blocks.values(), StandIns.CLASSIFIER).nozzles(NozzleJob.SIDE), "the dock's count by facing still sees it");
        server.revision++;                                                     // a refresh that changed some other cell
        assertEquals(launched, server.handling(StandIns.CLASSIFIER));
        Ship client = Ship.load(server.save(registries, true), registries);
        roundTrip(ShipState.of(server, 7)).apply(client);
        Handling seen = client.handling(StandIns.CLASSIFIER);
        assertEquals(List.of(3, 2, 0, 0), List.of(seen.fins(), seen.stabilisers(), seen.sideNozzles(), seen.liftNozzles()));
        assertEquals(launched.authority(), seen.authority(), 1e-6, "the client's mass arrives as a float");
    }

    @Test void lostPartsAndNewMassRecomputeIt() {
        Ship ship = hull(50_000);
        assertEquals(1, ship.handling(StandIns.CLASSIFIER).authority());
        ship.blocks.put(new BlockPos(5, 1, 6), Blocks.AIR.defaultBlockState()); ship.revision++;   // a crash broke a stabiliser
        assertEquals(1, ship.handling(StandIns.CLASSIFIER).stabilisers()); assertEquals(.5, ship.handling(StandIns.CLASSIFIER).authority(), 1e-12);
        ship.mass = 100_000;                                                   // a pose packet; no revision change
        assertEquals(.25, ship.handling(StandIns.CLASSIFIER).authority(), 1e-12);
    }

    @Test void anUnchangedHullKeepsTheSameRecord() {
        Ship ship = hull(50_000); Handling first = ship.handling(StandIns.CLASSIFIER);
        ship.mass = 50_000.0;                                                  // a refresh that changed nothing rewrites the same mass
        assertSame(first, ship.handling(StandIns.CLASSIFIER));
        ship.mass = Double.NaN; Handling nan = ship.handling(StandIns.CLASSIFIER);
        ship.mass = Double.NaN; assertSame(nan, ship.handling(StandIns.CLASSIFIER), "a NaN mass keys like any other");
    }

    @Test void aHullWithoutPartsHasNoHandling() {
        Ship ship = hull(0); ship.blocks.replaceAll((p, s) -> StandIns.PLANKS);
        assertEquals(Handling.NONE, ship.handling(StandIns.CLASSIFIER)); assertEquals(Handling.NONE, ship.handling());
    }
}
