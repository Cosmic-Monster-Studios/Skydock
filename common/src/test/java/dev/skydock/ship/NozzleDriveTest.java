package dev.skydock.ship;

import dev.skydock.block.Era;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.DriveNetworks.Network;
import dev.skydock.engine.DriveNetworks.Nozzle;
import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Physics drives through the jets: per-network loads and thrust, the widened burn gate, and a landed heavy ship hovering off. */
class NozzleDriveTest {
    private static final BlockPos A = new BlockPos(0, 64, 0), B = new BlockPos(20, 64, 0), C = new BlockPos(40, 64, 0);

    private static Nozzle jet(int x, NozzleJob job) { return new Nozzle(new BlockPos(x, 64, 5), job, 2.0, false, job == NozzleJob.SIDE); }

    /** A steam engine at A with two aft jets and four lift jets; two engines at B and C sharing one aft jet and two side jets. */
    private static DriveNetworks nets() {
        Network lifter = new Network(Era.STEAM, List.of(A),
                List.of(jet(0, NozzleJob.MAIN), jet(1, NozzleJob.MAIN), jet(2, NozzleJob.LIFT), jet(3, NozzleJob.LIFT), jet(4, NozzleJob.LIFT), jet(5, NozzleJob.LIFT)));
        Network slider = new Network(Era.STEAM, List.of(B, C), List.of(jet(20, NozzleJob.MAIN), jet(21, NozzleJob.SIDE), jet(22, NozzleJob.SIDE)));
        return new DriveNetworks(List.of(lifter, slider));
    }

    @Test void aFlankHoverBurnsTwiceTheLiftLoad() {
        assertEquals(.70, ShipPhysics.burnLoad(0, 0, 0, false, true, true, 1, 0), 1e-12);
        assertEquals(.35, ShipPhysics.burnLoad(0, 0, 0, false, false, true, 0, -1), 1e-12, "a full slide burns as a full climb");
    }

    @Test void withoutVectoringTheEightArgumentLoadIsTheFiveArgumentOne() {
        for (double a = -1; a <= 1; a += .25) for (double s = -1; s <= 1; s += .25) for (double d = -1; d <= 1; d += .5)
            for (boolean cruise : new boolean[] {false, true}) for (boolean flank : new boolean[] {false, true}) for (double climb = -1; climb <= 1; climb += .5)
                assertEquals(ShipPhysics.burnLoad(a, s, d, cruise, flank), ShipPhysics.burnLoad(a, s, d, cruise, flank, false, climb, -climb), 0);
    }

    @Test void networkThrustSumsOnlyBurnedEngines() {
        assertArrayEquals(new double[] {2.0, 4.5}, ShipPhysics.networkThrust(nets(), Map.of(A, 2.0, C, 4.5)), 0);
        assertArrayEquals(new double[] {0, 9.0}, ShipPhysics.networkThrust(nets(), Map.of(B, 4.5, C, 4.5)), 0);
        assertArrayEquals(new double[0], ShipPhysics.networkThrust(DriveNetworks.NONE, Map.of(A, 2.0)), 0, "an engine on no network pushes nothing");
    }

    @Test void onlyNetworksWithABurnedEngineAreLive() {
        DriveNetworks nets = nets();
        List<NozzleState> each = List.of(NozzleState.of(nets.networks().get(0)), NozzleState.of(nets.networks().get(1)));
        NozzleState[] live = ShipPhysics.liveNetworks(nets, each, Map.of(C, 4.5));
        assertEquals(NozzleState.NONE, live[0]); assertEquals(each.get(1), live[1]);
        // A 2.0 engine whose network did not burn adds nothing; the burned pair is capped by its one 2.0 aft jet.
        assertEquals(1.0 + 2.0, Vectoring.drive(1.0, ShipPhysics.networkThrust(nets, Map.of(B, 4.5, C, 4.5)), live, false), 1e-12);
    }

    @Test void eachNetworkBurnsAtItsOwnLoad() {
        DriveNetworks nets = nets();
        List<NozzleState> each = List.of(NozzleState.of(nets.networks().get(0)), NozzleState.of(nets.networks().get(1)));
        // Climbing: the lift network is vectored, the slide network (no lift jets) burns as an old engine would.
        double[] climbing = ShipPhysics.networkLoads(each, 0, 0, 0, false, false, 1, 0);
        assertArrayEquals(new double[] {.35, ShipPhysics.burnLoad(0, 0, 0, false, false)}, climbing, 1e-12);
        double[] sliding = ShipPhysics.networkLoads(each, 0, 0, 0, false, true, 0, .5);
        assertArrayEquals(new double[] {ShipPhysics.burnLoad(0, 0, 0, false, true), .35}, sliding, 1e-12, "a FLANK slide doubles the slide load");
    }

    @Test void aPureSlideOpensTheGate() {
        assertTrue(ShipPhysics.burnGate(false, 0f, 0, 0, 0, .5f));
        assertFalse(ShipPhysics.burnGate(false, 0f, 0, 0, 0, .005f));
        for (float slide : new float[] {-1f, -.2f, 0f, .2f, 1f})
            assertEquals(ShipPhysics.burnGate(false, .5f, 0, 0, 0) || Math.abs(slide) > .01, ShipPhysics.burnGate(false, .5f, 0, 0, 0, slide));
    }

    @Test void aLandedOverweightShipHoversOffWhileHeld() {
        NozzleState four = new NozzleState(4, 0, 0, 0, 4, 0);
        boolean wanted = Vectoring.hoverWanted(-.1, four.lift(), true);
        assertTrue(wanted);
        assertTrue(ShipPhysics.gate(false, four, ShipPhysics.nozzleClimb(wanted, 0), 0, true, -.1, wanted), "nothing pressed, landed, b = -.1: it lifts off");
        boolean lapsed = Vectoring.hoverWanted(-.1, four.lift(), false);
        assertFalse(ShipPhysics.gate(true, four, ShipPhysics.nozzleClimb(lapsed, 0), 0, true, -.1, lapsed), "an unheld heavy landed ship stays down");
        assertFalse(ShipPhysics.gate(true, four, 1, 0, true, -.3, Vectoring.hoverWanted(-.3, 4, true)), "too heavy to hover stays down");
        assertEquals(1, ShipPhysics.nozzleClimb(true, -1), 0); assertEquals(-.4, ShipPhysics.nozzleClimb(false, -.4), 0);
    }

    @Test void withNoJetsTheGateIsTodays() {
        for (boolean asked : new boolean[] {false, true}) for (boolean landed : new boolean[] {false, true}) for (double b = -1; b <= 1; b += .25)
            for (double climb = -1; climb <= 1; climb += .5)
                assertEquals(asked && Touchdown.thrustAllowed(landed, b), ShipPhysics.gate(asked, NozzleState.NONE, climb, climb, landed, b, false));
    }

    @Test void heldMeansSomeoneOrSomethingFliesTheShip() {
        Ship ship = new Ship();
        assertFalse(ShipPhysics.held(ship));
        ship.pilot = UUID.randomUUID(); assertTrue(ShipPhysics.held(ship)); ship.pilot = null;
        ship.cruise = true; assertTrue(ShipPhysics.held(ship)); ship.cruise = false;
        ship.telegraph = Telegraph.SLOW; assertTrue(ShipPhysics.held(ship)); ship.telegraph = Telegraph.STOP;
        assertFalse(ShipPhysics.held(ship));
    }

    @Test void aMooredShipHasNoLiveJets() {
        Ship ship = new Ship(); ship.nozzles = new NozzleState(2, 0, 1, 1, 4, 0);
        ShipPhysics.idle(ship);
        assertEquals(NozzleState.NONE, ship.nozzles);
    }
}
