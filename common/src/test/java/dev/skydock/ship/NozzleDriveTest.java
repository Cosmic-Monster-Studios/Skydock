package dev.skydock.ship;

import dev.skydock.block.Era;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.DriveNetworks.Network;
import dev.skydock.engine.DriveNetworks.Nozzle;
import dev.skydock.engine.NozzleState;
import dev.skydock.engine.Vectoring;
import net.minecraft.core.BlockPos;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Physics drives through the jets: per-network loads and thrust, the widened burn gate, and a landed heavy ship hovering off. */
class NozzleDriveTest {
    private static final BlockPos A = new BlockPos(0, 64, 0), B = new BlockPos(20, 64, 0), C = new BlockPos(40, 64, 0);

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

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
        boolean wanted = ShipPhysics.hoverWanted(-.1, four.lift(), true, true, .5);
        assertTrue(wanted);
        assertTrue(ShipPhysics.gate(false, four, ShipPhysics.nozzleClimb(wanted, .5), 0, true, -.1, wanted), "climbing, landed, b = -.1: it lifts off");
        boolean lapsed = Vectoring.hoverWanted(-.1, four.lift(), false);
        assertFalse(ShipPhysics.gate(true, four, ShipPhysics.nozzleClimb(lapsed, 0), 0, true, -.1, lapsed), "an unheld heavy landed ship stays down");
        assertFalse(ShipPhysics.gate(true, four, 1, 0, true, -.3, Vectoring.hoverWanted(-.3, 4, true)), "too heavy to hover stays down");
        assertEquals(1, ShipPhysics.nozzleClimb(true, -1), 0); assertEquals(-.4, ShipPhysics.nozzleClimb(false, -.4), 0);
    }

    @Test void aLandedOverweightShipBurnsNothingWhileThePilotSitsIdle() {
        NozzleState four = new NozzleState(4, 0, 0, 0, 4, 0);
        for (double climb : new double[] {0, .01, -1}) {
            boolean idle = ShipPhysics.hoverWanted(-.1, four.lift(), true, true, climb);
            assertFalse(idle, "landed, climb " + climb + ": no hover");
            assertFalse(ShipPhysics.gate(false, four, ShipPhysics.nozzleClimb(idle, climb), 0, true, -.1, idle), "and nothing burns: climb " + climb);
            assertFalse(ShipPhysics.gate(true, four, ShipPhysics.nozzleClimb(idle, climb), 0, true, -.1, idle), "throttle alone moves no landed heavy ship");
        }
        assertTrue(ShipPhysics.hoverWanted(-.1, four.lift(), true, false, 0), "in the air it hovers with no input");
        assertTrue(ShipPhysics.hoverWanted(-.1, four.lift(), true, true, .02), "a climb, the pilot's or a glide's, lifts it off");
    }

    @Test void aHeldAirborneShipTooHeavyToHoverBurnsItsLiftJetsAndSinksAtHalfRate() {
        NozzleState four = new NozzleState(4, 0, 0, 0, 4, 0), three = new NozzleState(3, 0, 0, 0, 3, 0);
        double b = -.3;
        assertFalse(ShipPhysics.hoverWanted(b, 4, true, false, 0), "it does not hover");
        // Held and airborne: the lift jets burn with no input, and the sink is half.
        assertTrue(ShipPhysics.sinkSlowed(b, 4, true, false));
        double climb = ShipPhysics.nozzleClimb(true, 0);
        assertTrue(ShipPhysics.gate(false, four, climb, 0, false, b, false), "the gate opens with no input");
        assertEquals(.5 * Vectoring.vertical(b, 0, NozzleState.NONE, false), Vectoring.vertical(b, 0, four, true), 1e-12, "half the unpowered sink");
        // At exactly -.25 the rule applies too.
        assertTrue(ShipPhysics.sinkSlowed(-.25, 4, true, false));
        // Landed: no idle burn.
        assertFalse(ShipPhysics.sinkSlowed(b, 4, true, true));
        assertFalse(ShipPhysics.gate(false, four, ShipPhysics.nozzleClimb(false, 0), 0, true, b, false), "landed heavy ship burns nothing");
        // Not held: unpowered, full sink.
        assertFalse(ShipPhysics.sinkSlowed(b, 4, false, false));
        assertFalse(ShipPhysics.gate(false, four, ShipPhysics.nozzleClimb(false, 0), 0, false, b, false));
        assertEquals(Vectoring.vertical(b, 0, NozzleState.NONE, false), Vectoring.vertical(b, 0, four, false), 1e-12, "full sink unpowered");
        // Three lift jets: unchanged.
        assertFalse(ShipPhysics.sinkSlowed(b, 3, true, false));
        assertFalse(ShipPhysics.gate(false, three, ShipPhysics.nozzleClimb(false, 0), 0, false, b, false));
        // A buoyant or hoverable ship is not this rule's.
        assertFalse(ShipPhysics.sinkSlowed(-.1, 4, true, false)); assertFalse(ShipPhysics.sinkSlowed(.2, 4, true, false));
    }

    @Test void whileALandedShipStaysPutItsOtherEnginesDoNotBurn() {
        // A lifts on a dry network; B, on a network with no lift jets, has fuel.
        List<Double> liftLoads = new java.util.ArrayList<>(), otherLoads = new java.util.ArrayList<>();
        Map<BlockPos, dev.skydock.engine.Burner> burners = new java.util.LinkedHashMap<>();
        burners.put(B, burner(otherLoads, true));
        burners.put(A, burner(liftLoads, false));
        ShipPhysics.Burned stuck = ShipPhysics.burnFromGround(burners, p -> 1, dev.skydock.engine.FuelStores.NONE, A::equals, b -> b.burnedAt().containsKey(A));
        assertEquals(List.of(1.0), liftLoads, "the lift engine tries");
        assertTrue(otherLoads.isEmpty(), "the other engine is never asked to burn");
        assertNull(stuck.best());
        // With the lift engine fuelled it hovers, and the rest burn too.
        liftLoads.clear();
        burners.put(A, burner(liftLoads, true));
        ShipPhysics.Burned off = ShipPhysics.burnFromGround(burners, p -> 1, dev.skydock.engine.FuelStores.NONE, A::equals, b -> b.burnedAt().containsKey(A));
        assertEquals(List.of(1.0), otherLoads);
        assertEquals(Map.of(A, 2.0, B, 2.0), off.burnedAt());
        assertEquals(4.0, off.multiblock(), 0);
    }

    /** A multiblock steam burner with thrust 2 that burns when {@code fuelled}, recording each load. */
    private static dev.skydock.engine.Burner burner(List<Double> loads, boolean fuelled) {
        return new dev.skydock.engine.Burner() {
            public dev.skydock.block.EngineKind kind() { return dev.skydock.block.EngineKind.STEAM_SMALL; }
            public double thrust() { return 2.0; }
            public double maxSpeed() { return .48; }
            public boolean direct() { return false; }
            public double fuelEfficiency() { return 1; }
            public boolean burn(double load, dev.skydock.engine.FuelStores stores) { loads.add(load); return fuelled; }
            public double fuelTicks() { return fuelled ? 1 : 0; }
        };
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

    @Test void aLandedHeavyShipWhoseLiftJetsCannotHoverItThisTickStaysPut() {
        // Four reachable lift jets on two networks: the gate opens to hover off, but one engine is dry, so only two jets are live.
        Network fore = new Network(Era.STEAM, List.of(A), List.of(jet(2, NozzleJob.LIFT), jet(3, NozzleJob.LIFT), jet(6, NozzleJob.MAIN)));
        Network aft = new Network(Era.STEAM, List.of(B), List.of(jet(4, NozzleJob.LIFT), jet(5, NozzleJob.LIFT), jet(7, NozzleJob.MAIN)));
        DriveNetworks nets = new DriveNetworks(List.of(fore, aft));
        List<NozzleState> each = List.of(NozzleState.of(fore), NozzleState.of(aft));
        NozzleState fitted = each.get(0).plus(each.get(1));
        boolean wanted = Vectoring.hoverWanted(-.1, fitted.lift(), true);
        assertTrue(ShipPhysics.gate(true, fitted, ShipPhysics.nozzleClimb(wanted, 0), 0, true, -.1, wanted), "the gate lets it try");
        NozzleState live = NozzleState.NONE;
        for (NozzleState jets : ShipPhysics.liveNetworks(nets, each, Map.of(A, 2.0))) live = live.plus(jets);
        assertEquals(2, live.lift());
        assertTrue(ShipPhysics.landedHold(true, -.1, live.lift(), true), "no horizontal thrust or slide");
        assertTrue(Vectoring.vertical(-.1, 0, live, true) < 0, "and it does not hover");
        assertFalse(ShipPhysics.landedHold(true, -.1, fitted.lift(), true), "with all four live it hovers off");
        assertFalse(ShipPhysics.landedHold(false, -.1, 0, true), "in the air the hold never applies");
        assertFalse(ShipPhysics.landedHold(true, .2, 0, true), "a buoyant landed ship drives");
    }

    @Test void theGlideReadsTheReachableJetsAndTheThrustPhysicsDrives() {
        BlockPos old = new BlockPos(3, 1, 3);
        Ship ship = new Ship(); ship.tier = dev.skydock.data.DockTier.SCOUT; ship.mass = 4000; ship.lift = 5000;
        ship.blocks.put(old, StandIns.ENGINE); ship.blocks.put(A, StandIns.PLANKS); ship.blocks.put(B, StandIns.PLANKS); ship.blocks.put(C, StandIns.PLANKS);
        DriveNetworks nets = nets();
        NozzleState reach = NozzleState.fitted(nets);
        Map<BlockPos, Double> thrusts = Map.of(old, 1.0, A, 2.0, B, 4.5, C, 4.5);
        java.util.List<BlockPos> engines = List.of(old, A, B, C);
        // Network one: 2.0 through 4.0 of aft jets; network two: 9.0 through one 2.0 jet. Plus the old engine's 1.0 directly.
        double expected = 1.0 + 2.0 + 2.0;
        assertEquals(expected, Glide.Craft.thrust(engines, old::equals, thrusts::get, nets), 1e-12);
        List<NozzleState> each = List.of(NozzleState.of(nets.networks().get(0)), NozzleState.of(nets.networks().get(1)));
        Map<BlockPos, Double> burned = Map.of(A, 2.0, B, 4.5, C, 4.5);
        assertEquals(Vectoring.drive(1.0, ShipPhysics.networkThrust(nets, burned), ShipPhysics.liveNetworks(nets, each, burned), false),
                Glide.Craft.thrust(engines, old::equals, thrusts::get, nets), 1e-12, "the glide's thrust is physics' full-ahead drive");
        assertEquals(1.0, Glide.Craft.thrust(List.of(old, A), old::equals, thrusts::get, DriveNetworks.NONE), 1e-12, "an engine on no network pushes nothing");
        Glide.Craft craft = Glide.Craft.of(ship, nets, reach, 3, old::equals, thrusts::get);
        assertEquals(List.of(3, 2, 2, 4), List.of(craft.fins(), craft.sideNozzles(), craft.turnSide(), craft.liftNozzles()));
        Glide.Craft offCentre = Glide.Craft.of(ship, nets, new NozzleState(0, 0, 1, 2, 0, 0), 0, old::equals, thrusts::get);
        assertEquals(List.of(2, 1, 0), List.of(offCentre.sideNozzles(), offCentre.turnSide(), offCentre.liftNozzles()), "slides on every side jet, turns on the off-centre ones");
        assertEquals(1, Glide.Craft.of(ship, DriveNetworks.NONE, NozzleState.NONE, 0, p -> false, thrusts::get).thrust(), 0, "at least 1");
        assertEquals(.25, craft.buoyancy(), 1e-12);
    }
}
