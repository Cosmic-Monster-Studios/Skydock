package dev.skydock.client;

import dev.skydock.race.GhostTrack;
import dev.skydock.race.RaceNetwork;
import dev.skydock.ship.ShipPose;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** The racer's client copy of their run: what it keeps between packets, which gates are behind, and where the ghost flies. */
class ClientRaceTest {
    static final UUID COURSE = new UUID(3, 3);
    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    static RaceNetwork.RunState run(int next, List<RaceNetwork.GateView> gates, int[] ghost) {
        return new RaceNetwork.RunState("run", COURSE, "Red Loop", 1, 3, 1_000, -1, -1, OptionalInt.empty(), next, gates, ghost, "scout");
    }
    static List<RaceNetwork.GateView> gates() {
        return List.of(new RaceNetwork.GateView(new BlockPos(100, 64, 100), 6, Direction.EAST, 0),
                new RaceNetwork.GateView(new BlockPos(120, 64, 100), 6, Direction.EAST, 1),
                new RaceNetwork.GateView(new BlockPos(140, 64, 100), 6, Direction.EAST, 2));
    }
    static RaceNetwork.RunState end() {
        return new RaceNetwork.RunState("end", COURSE, "Red Loop", 3, 3, 12_345, 4_100, 4_050, OptionalInt.empty(), 0, List.of(), new int[0], "");
    }

    @Test void aRunArrivesAndUpdatesWithoutLosingItsGatesOrGhost() {
        ClientRace.clear();
        ClientRace.receive(new RaceNetwork.Race(run(1, gates(), new int[]{1, 2}).save()), 0);
        ClientRace.receive(new RaceNetwork.Race(run(2, List.of(), new int[0]).save()), 20);
        var now = ClientRace.run(20).orElseThrow();
        assertEquals(2, now.next()); assertEquals(3, now.gates().size()); assertArrayEquals(new int[]{1, 2}, now.ghost());
    }
    @Test void aFinishedResultShowsForFiveSeconds() {
        ClientRace.clear(); ClientRace.receive(new RaceNetwork.Race(end().save()), 1000);
        assertTrue(ClientRace.run(1100).isPresent()); assertTrue(ClientRace.run(1101).isEmpty());
    }
    @Test void passedGatesAreThoseBehindTheNextOneThisLap() {
        assertTrue(ClientRace.passed(1, 3)); assertFalse(ClientRace.passed(3, 3)); assertFalse(ClientRace.passed(0, 2));
        assertTrue(ClientRace.passed(5, 0), "heading home, every ring is behind");
        ClientRace.clear(); ClientRace.receive(new RaceNetwork.Race(run(2, gates(), new int[0]).save()), 0);
        assertTrue(ClientRace.isPassed(new BlockPos(120, 64, 100))); assertFalse(ClientRace.isPassed(new BlockPos(140, 64, 100)));
        assertTrue(ClientRace.isNext(new BlockPos(140, 64, 100))); assertFalse(ClientRace.isPassed(new BlockPos(100, 64, 100)), "the start is never passed");
        assertFalse(ClientRace.isPassed(BlockPos.ZERO)); assertFalse(ClientRace.isNext(BlockPos.ZERO));
    }
    @Test void theGhostFliesFromTheStartGate() {
        ClientRace.clear();
        List<GhostTrack.Sample> s = List.of(new GhostTrack.Sample(0, 10, 0, 90), new GhostTrack.Sample(5, 10, 0, 90));
        ClientRace.receive(new RaceNetwork.Race(run(1, gates(), GhostTrack.pack(s)).save()), 0);   // start gate at (100, 64, 100)
        assertEquals(new ShipPose(105, 74, 100, 90), ClientRace.ghostPose(.5).orElseThrow());
        assertTrue(ClientRace.ghostPose(.6).isEmpty());
    }
    @Test void clearingForgetsTheRunAndTheBoard() {
        ClientRace.receive(new RaceNetwork.Race(run(1, gates(), new int[0]).save()), 0); ClientRace.clear();
        assertTrue(ClientRace.run(0).isEmpty()); assertTrue(ClientRace.board().isEmpty());
    }
}
