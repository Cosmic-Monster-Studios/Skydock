package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.data.DockFrame;
import dev.skydock.engine.DriveNetworks.Kinds;
import dev.skydock.engine.DriveNetworks.Network;
import dev.skydock.engine.DriveNetworks.Nozzle;
import dev.skydock.ship.NozzleJob;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Engines reach the nozzles their ducts lead to, era by era, with vanilla blocks standing in for ducts, jets, outlets and controllers. */
class DriveNetworksTest {
    private static final AABB WIDE = new AABB(-100, -100, -100, 100, 100, 100);

    @BeforeAll static void boot() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static BlockState air() { return Blocks.AIR.defaultBlockState(); }
    private static BlockState chain() { return Blocks.CHAIN.defaultBlockState(); }
    private static BlockState bars() { return Blocks.IRON_BARS.defaultBlockState(); }
    private static BlockState dispenser(Direction blows) { return Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, blows); }
    private static BlockState dropper(Direction blows) { return Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, blows); }
    private static BlockState outlet(Era era) {
        return (era == Era.STEAM ? Blocks.CHISELED_STONE_BRICKS : Blocks.CHISELED_DEEPSLATE).defaultBlockState();
    }

    /** The stand-in kinds; a furnace is an engine only at a position the test lists. */
    private static Kinds kinds(Map<BlockPos, Kinds.Engine> engines) {
        return new Kinds() {
            public Era duct(BlockState s) { return s.is(Blocks.CHAIN) ? Era.STEAM : s.is(Blocks.IRON_BARS) ? Era.TURBINE : null; }
            public Era nozzle(BlockState s) { return s.is(Blocks.DISPENSER) ? Era.STEAM : s.is(Blocks.DROPPER) ? Era.TURBINE : null; }
            public Direction blows(BlockState s) { return nozzle(s) == null ? null : s.getValue(DispenserBlock.FACING); }
            public double capacity(BlockState s) { return s.is(Blocks.DISPENSER) ? 2.0 : s.is(Blocks.DROPPER) ? 3.0 : 0; }
            public Era outlet(BlockState s) {
                return s.is(Blocks.CHISELED_STONE_BRICKS) ? Era.STEAM : s.is(Blocks.CHISELED_DEEPSLATE) ? Era.TURBINE : null;
            }
            public Engine engine(BlockPos pos, BlockState s) { return s.is(Blocks.FURNACE) ? engines.get(pos) : null; }
            public BlockPos controllerOf(BlockPos pos, BlockState s) {
                if (outlet(s) == null) return null;
                for (Map.Entry<BlockPos, Engine> e : engines.entrySet()) if (e.getValue().outlets().contains(pos)) return e.getKey();
                return null;
            }
        };
    }

    /** A hull under construction: blocks plus the engines the stand-in kinds report. */
    private static final class Hull {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final Map<BlockPos, Kinds.Engine> engines = new HashMap<>();

        Hull put(BlockPos pos, BlockState state) { blocks.put(pos, state); return this; }
        Hull remove(BlockPos pos) { blocks.remove(pos); return this; }
        /** A furnace at {@code controller} whose engine has the given outlet cells, each an outlet stand-in of its era. */
        Hull engine(BlockPos controller, Era era, double thrust, BlockPos... outlets) {
            blocks.put(controller, Blocks.FURNACE.defaultBlockState());
            for (BlockPos o : outlets) blocks.put(o, outlet(era));
            engines.put(controller, new Kinds.Engine(era, thrust, List.of(outlets)));
            return this;
        }
        Function<BlockPos, BlockState> at() { return p -> blocks.getOrDefault(p, air()); }
        DriveNetworks build() { return build(WIDE); }
        DriveNetworks build(AABB hull) { return DriveNetworks.build(blocks, at(), hull, kinds(engines)); }
    }

    private static final BlockPos C = new BlockPos(0, 64, 0), O = C.south();

    private static Nozzle nozzleAt(DriveNetworks n, BlockPos cell) {
        for (Network net : n.networks()) for (Nozzle z : net.nozzles()) if (z.cell().equals(cell)) return z;
        return null;
    }

    @Test void jobsFollowWhereEachNozzleBlows() {
        BlockPos outlet = new BlockPos(0, 64, 0), controller = new BlockPos(5, 64, 0);
        Hull hull = new Hull().engine(controller, Era.STEAM, 2.0, outlet);
        for (Direction d : Direction.values()) hull.put(outlet.relative(d), dispenser(d));
        DriveNetworks n = hull.build();
        assertEquals(1, n.networks().size());
        assertEquals(Era.STEAM, n.networks().get(0).era());
        assertEquals(6, n.networks().get(0).nozzles().size());
        Map<Direction, NozzleJob> expected = Map.of(Direction.SOUTH, NozzleJob.MAIN, Direction.NORTH, NozzleJob.REVERSE,
                Direction.EAST, NozzleJob.SIDE, Direction.WEST, NozzleJob.SIDE, Direction.DOWN, NozzleJob.LIFT, Direction.UP, NozzleJob.TRIM);
        for (Direction d : Direction.values()) {
            Nozzle z = nozzleAt(n, outlet.relative(d));
            assertEquals(expected.get(d), z.job(), d.toString());
            assertFalse(z.blocked(), d.toString());
            assertEquals(2.0, z.capacity());
        }
    }

    @Test void aBuriedNozzleIsBlocked() {
        BlockPos jet = O.east();
        Hull hull = new Hull().engine(C, Era.STEAM, 2.0, O).put(jet, dispenser(Direction.SOUTH)).put(jet.south(), Blocks.OAK_PLANKS.defaultBlockState());
        DriveNetworks n = hull.build();
        Network net = n.networks().get(0);
        assertTrue(nozzleAt(n, jet).blocked());
        assertEquals(0, net.capacity(NozzleJob.MAIN));
        assertEquals(0, net.count(NozzleJob.MAIN, false));
        assertEquals(1, net.blocked());

        hull.remove(jet.south()).put(jet.south().east(), Blocks.OAK_PLANKS.defaultBlockState());
        net = hull.build().networks().get(0);
        assertEquals(2.0, net.capacity(NozzleJob.MAIN));
        assertEquals(1, net.count(NozzleJob.MAIN, false));
        assertEquals(0, net.blocked());
    }

    @Test void aNozzleTouchingAnOutletJoinsWithoutADuct() {
        DriveNetworks n = new Hull().engine(C, Era.STEAM, 2.0, O).put(O.south(), dispenser(Direction.SOUTH)).build();
        assertEquals(1, n.networks().size());
        assertEquals(List.of(C), n.networks().get(0).engines());
        assertEquals(2.0, n.forwardCapacity());
    }

    @Test void aDuctRunJoinsAFarNozzle() {
        // Five chains: two east of the outlet, then a bend and three south; the jet sits at the end blowing south.
        Hull hull = new Hull().engine(C, Era.STEAM, 2.0, O);
        BlockPos p = O;
        for (int i = 0; i < 2; i++) hull.put(p = p.east(), chain());
        for (int i = 0; i < 3; i++) hull.put(p = p.south(), chain());
        BlockPos jet = p.south();
        hull.put(jet, dispenser(Direction.SOUTH));
        DriveNetworks n = hull.build();
        assertEquals(1, n.networks().size());
        assertEquals(List.of(jet), n.networks().get(0).nozzles().stream().map(Nozzle::cell).toList());
        assertEquals(2.0, n.networks().get(0).capacity(NozzleJob.MAIN));
    }

    @Test void aNozzleNeverJoinsThroughTheFaceItBlowsFrom() {
        // The chain is south of the jet, and the jet blows south: it cannot feed it.
        BlockPos duct = O.east(), jet = duct.north();
        DriveNetworks n = new Hull().engine(C, Era.STEAM, 2.0, O).put(duct, chain()).put(jet, dispenser(Direction.SOUTH)).build();
        assertEquals(1, n.networks().size());
        assertTrue(n.networks().get(0).nozzles().isEmpty());
        assertEquals(null, nozzleAt(n, jet));

        // Turned to blow west, the same jet is fed through its south face.
        n = new Hull().engine(C, Era.STEAM, 2.0, O).put(duct, chain()).put(jet, dispenser(Direction.WEST)).build();
        assertEquals(NozzleJob.SIDE, nozzleAt(n, jet).job());
    }

    @Test void twoEnginesWhoseDuctsTouchShareOneNetwork() {
        BlockPos c2 = new BlockPos(6, 64, 0), o2 = c2.south();
        Hull hull = new Hull().engine(C, Era.STEAM, 2.0, O).engine(c2, Era.STEAM, 3.5, o2);
        for (int x = 1; x < 6; x++) hull.put(new BlockPos(x, 64, 1), chain());
        hull.put(O.south(), dispenser(Direction.SOUTH)).put(o2.south(), dispenser(Direction.SOUTH));
        DriveNetworks n = hull.build();
        assertEquals(1, n.networks().size());
        assertEquals(List.of(C, c2), n.networks().get(0).engines());
        assertEquals(0, n.networkOf(C));
        assertEquals(n.networkOf(C), n.networkOf(c2));
        assertEquals(-1, n.networkOf(O));
        assertEquals(4.0, n.forwardCapacity());
    }

    @Test void ductsOfDifferentErasNeverJoin() {
        BlockPos c2 = new BlockPos(6, 64, 0), o2 = c2.south();
        Hull hull = new Hull().engine(C, Era.STEAM, 2.0, O).engine(c2, Era.TURBINE, 4.5, o2);
        for (int x = 1; x <= 3; x++) hull.put(new BlockPos(x, 64, 1), chain());
        for (int x = 4; x <= 5; x++) hull.put(new BlockPos(x, 64, 1), bars());
        // A turbine jet fed only by the steam chain.
        BlockPos jet = new BlockPos(2, 64, 2);
        hull.put(jet, dropper(Direction.SOUTH));
        DriveNetworks n = hull.build();
        assertEquals(2, n.networks().size());
        assertEquals(Era.STEAM, n.networks().get(n.networkOf(C)).era());
        assertEquals(Era.TURBINE, n.networks().get(n.networkOf(c2)).era());
        assertTrue(n.networkOf(C) != n.networkOf(c2));
        assertEquals(null, nozzleAt(n, jet));
    }

    @Test void aBrokenDuctSplitsTheNetwork() {
        BlockPos near = O.west(), d1 = O.east(), d2 = d1.east(), d3 = d2.east(), far = d3.east();
        Hull hull = new Hull().engine(C, Era.STEAM, 2.0, O).put(near, dispenser(Direction.SOUTH))
                .put(d1, chain()).put(d2, chain()).put(d3, chain()).put(far, dispenser(Direction.SOUTH));
        DriveNetworks whole = hull.build();
        assertEquals(4.0, whole.forwardCapacity());
        assertTrue(nozzleAt(whole, far) != null);

        DriveNetworks broken = hull.remove(d2).build();
        assertEquals(1, broken.networks().size());
        assertEquals(null, nozzleAt(broken, far));
        assertEquals(2.0, broken.forwardCapacity());

        // A run with jets but no engine is no network at all.
        DriveNetworks orphan = new Hull().put(d1, chain()).put(d2, chain()).put(far.east(), dispenser(Direction.SOUTH)).build();
        assertEquals(DriveNetworks.NONE.networks(), orphan.networks());
    }

    @Test void forwardThrustCapsEachNetworkByItsAftNozzles() {
        BlockPos o1 = C.south();
        Hull hull = new Hull().engine(C, Era.TURBINE, 7.0, o1).put(o1.east(), dropper(Direction.SOUTH)).put(o1.west(), dropper(Direction.SOUTH));
        Map<BlockPos, Double> thrust = new HashMap<>();
        thrust.put(C, 7.0);
        assertEquals(6.0, hull.build().forwardThrust(thrust::get), 1e-9);

        hull.put(o1.above(), dropper(Direction.SOUTH));
        assertEquals(7.0, hull.build().forwardThrust(thrust::get), 1e-9);

        hull.remove(o1.above());
        BlockPos c2 = new BlockPos(20, 64, 0), o2 = c2.south();
        hull.engine(c2, Era.TURBINE, 4.5, o2);
        for (Direction d : List.of(Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN)) hull.put(o2.relative(d), dropper(Direction.SOUTH));
        thrust.put(c2, 4.5);
        DriveNetworks n = hull.build();
        assertEquals(2, n.networks().size());
        assertEquals(18.0, n.forwardCapacity(), 1e-9);
        assertEquals(10.5, n.forwardThrust(thrust::get), 1e-9);
    }

    @Test void offCentreNeedsAQuarterOfTheLength() {
        AABB hull = new AABB(-10, 0, 0, 10, 100, 20);
        BlockPos c = new BlockPos(0, 64, 5), o = new BlockPos(0, 64, 5);
        Hull h = new Hull().engine(c.above(), Era.STEAM, 2.0, o);
        // Jets at z 4 and z 6, both on the outlet's east side via a short chain.
        BlockPos duct = o.east();
        h.put(duct, chain());
        BlockPos fore = duct.north().east(), aft = duct.south().east();
        h.put(duct.north(), chain()).put(duct.south(), chain()).put(fore, dispenser(Direction.EAST)).put(aft, dispenser(Direction.EAST));
        assertEquals(4, fore.getZ());
        assertEquals(6, aft.getZ());
        DriveNetworks n = h.build(hull);
        assertTrue(nozzleAt(n, fore).offCentre());
        assertFalse(nozzleAt(n, aft).offCentre());
        Network net = n.networks().get(0);
        assertEquals(1, net.count(NozzleJob.SIDE, true));
        assertEquals(2, net.count(NozzleJob.SIDE, false));
    }

    @Test void jobsFollowTheDockFrame() {
        // In an east berth the bow points east, so a jet blowing west blows aft, and one blowing east blows ahead.
        var back = DockFrame.inverse(DockFrame.rotation(Direction.EAST));
        BlockPos aft = O.south(), fore = O.below();
        DriveNetworks n = new Hull().engine(C, Era.STEAM, 2.0, O)
                .put(aft, dispenser(Direction.WEST).rotate(back))
                .put(fore, dispenser(Direction.EAST).rotate(back)).build();
        assertEquals(NozzleJob.MAIN, nozzleAt(n, aft).job());
        assertEquals(NozzleJob.REVERSE, nozzleAt(n, fore).job());
    }

    @Test void theWorldScreenReadsJobsInTheFrameOfAnEastFacingDock() {
        // An engine standing in an east-facing berth: its bow points east, so a jet blowing west is aft and one blowing east is fore.
        DockFrame east = new DockFrame(new BlockPos(5, 60, 0), Direction.EAST, dev.skydock.data.DockTier.SCOUT);
        DockFrame elsewhere = new DockFrame(new BlockPos(200, 60, 0), Direction.NORTH, dev.skydock.data.DockTier.SCOUT);
        assertEquals(Direction.EAST, EngineControlsMenu.dockFacing(List.of(elsewhere, east), C));
        assertEquals(null, EngineControlsMenu.dockFacing(List.of(elsewhere), C), "outside every berth");
        Hull world = new Hull().engine(C, Era.STEAM, 2.0, O).put(O.west(), dispenser(Direction.WEST)).put(O.east(), dispenser(Direction.EAST));
        DriveNetworks docked = DriveNetworks.around(C, world.at(), 32, kinds(world.engines), EngineControlsMenu.toShip(Direction.EAST));
        assertArrayEquals(new int[] {1, 1, 0, 0, 0, 0}, EngineControlsMenu.nozzleSlots(docked.networks().get(docked.networkOf(C))), "one main, one reverse");
        assertEquals(NozzleJob.MAIN, nozzleAt(docked, O.west()).job());
        assertEquals(NozzleJob.REVERSE, nozzleAt(docked, O.east()).job());
        // Read in the world frame both would be side jets.
        DriveNetworks raw = DriveNetworks.around(C, world.at(), 32, kinds(world.engines));
        assertArrayEquals(new int[] {0, 0, 2, 0, 0, 0}, EngineControlsMenu.nozzleSlots(raw.networks().get(raw.networkOf(C))));
        // A north dock, or none, keeps the world frame.
        assertEquals(net.minecraft.world.level.block.Rotation.NONE, EngineControlsMenu.toShip(Direction.NORTH));
        assertEquals(net.minecraft.world.level.block.Rotation.NONE, EngineControlsMenu.toShip(null));
    }

    @Test void aroundFloodsTheWorldAndAnyBlockBlocks() {
        Map<BlockPos, Kinds.Engine> engines = Map.of(C, new Kinds.Engine(Era.STEAM, 2.0, List.of(O)));
        Map<BlockPos, BlockState> world = new HashMap<>();
        world.put(C, Blocks.FURNACE.defaultBlockState());
        world.put(O, outlet(Era.STEAM));
        BlockPos buried = O.south(), clear = O.east();
        world.put(buried, dispenser(Direction.SOUTH));
        world.put(buried.south(), Blocks.DIRT.defaultBlockState());
        world.put(clear, dispenser(Direction.SOUTH));
        DriveNetworks n = DriveNetworks.around(C, p -> world.getOrDefault(p, air()), 32, kinds(engines));
        assertEquals(1, n.networks().size());
        assertTrue(nozzleAt(n, buried).blocked());
        assertFalse(nozzleAt(n, clear).blocked());
        assertEquals(0, n.networkOf(C));
        assertEquals(2.0, n.forwardCapacity());

        // A solid cube of chain, far wider than the reach: the flood stays inside the reach and reads a bounded number of cells.
        AtomicInteger reads = new AtomicInteger();
        Set<BlockPos> seen = new HashSet<>();
        List<BlockPos> outside = new ArrayList<>();
        Function<BlockPos, BlockState> cube = p -> {
            reads.incrementAndGet();
            seen.add(p);
            if (Math.max(Math.abs(p.getX() - C.getX()), Math.max(Math.abs(p.getY() - C.getY()), Math.abs(p.getZ() - C.getZ()))) > 32) outside.add(p);
            if (p.equals(C)) return Blocks.FURNACE.defaultBlockState();
            if (p.equals(O)) return outlet(Era.STEAM);
            return Math.abs(p.getX()) <= 60 && Math.abs(p.getY() - 64) <= 60 && Math.abs(p.getZ()) <= 60 ? chain() : air();
        };
        DriveNetworks big = DriveNetworks.around(C, cube, 32, kinds(engines));
        assertEquals(1, big.networks().size());
        assertEquals(DriveNetworks.MAX_CELLS, reads.get(), "the cap is reached, never passed");
        assertEquals(reads.get(), seen.size(), "each cell is read once");
        assertTrue(outside.isEmpty(), "read outside the reach: " + outside.size());

        // A controller that is no formed engine gives nothing.
        assertEquals(DriveNetworks.NONE, DriveNetworks.around(C.above(), p -> world.getOrDefault(p, air()), 32, kinds(engines)));
    }

    /** A second engine whose outlet the flood reaches joins in whole: its other outlets and the jets only they feed are counted too. */
    @Test void aroundSeedsEveryEngineWhoseOutletItReaches() {
        BlockPos c2 = new BlockPos(6, 64, 0), joined = c2.south(), other = c2.south().east();
        Map<BlockPos, Kinds.Engine> engines = Map.of(C, new Kinds.Engine(Era.STEAM, 2.0, List.of(O)),
                c2, new Kinds.Engine(Era.STEAM, 3.5, List.of(joined, other)));
        Map<BlockPos, BlockState> world = new HashMap<>();
        world.put(C, Blocks.FURNACE.defaultBlockState());
        world.put(c2, Blocks.FURNACE.defaultBlockState());
        world.put(O, outlet(Era.STEAM));
        world.put(joined, outlet(Era.STEAM));
        world.put(other, outlet(Era.STEAM));
        for (int x = 1; x < 6; x++) world.put(new BlockPos(x, 64, 1), chain());
        BlockPos near = O.below(), far = other.below();
        world.put(near, dispenser(Direction.DOWN));
        world.put(far, dispenser(Direction.DOWN));
        Function<BlockPos, BlockState> at = p -> world.getOrDefault(p, air());

        for (BlockPos from : List.of(C, c2)) {
            DriveNetworks n = DriveNetworks.around(from, at, 32, kinds(engines));
            assertEquals(1, n.networks().size(), "from " + from);
            assertEquals(List.of(C, c2), n.networks().get(0).engines(), "from " + from);
            assertEquals(List.of(near, far), n.networks().get(0).nozzles().stream().map(Nozzle::cell).toList(), "from " + from);
            assertEquals(4.0, n.networks().get(0).capacity(NozzleJob.LIFT), "from " + from);
        }

        // With the duct broken, each engine sees only its own jets.
        world.remove(new BlockPos(3, 64, 1));
        DriveNetworks alone = DriveNetworks.around(C, at, 32, kinds(engines));
        assertEquals(List.of(C), alone.networks().get(0).engines());
        assertEquals(List.of(near), alone.networks().get(0).nozzles().stream().map(Nozzle::cell).toList());

        // An outlet whose lookup names a block that is no formed engine adds nothing.
        world.put(new BlockPos(3, 64, 1), chain());
        world.put(c2, Blocks.STONE.defaultBlockState());
        DriveNetworks stale = DriveNetworks.around(C, at, 32, kinds(engines));
        assertEquals(List.of(C), stale.networks().get(0).engines());
        assertEquals(List.of(near), stale.networks().get(0).nozzles().stream().map(Nozzle::cell).toList());
    }

    @Test void joinsMatchesTheFlood() {
        Kinds k = kinds(Map.of());
        List<BlockState> standIns = new ArrayList<>(List.of(chain(), bars(), outlet(Era.STEAM), outlet(Era.TURBINE),
                Blocks.OAK_PLANKS.defaultBlockState(), Blocks.FURNACE.defaultBlockState(), air()));
        for (Direction d : Direction.values()) { standIns.add(dispenser(d)); standIns.add(dropper(d)); }

        for (BlockState a : standIns) for (BlockState b : standIns) for (Direction side : Direction.values()) {
            String what = a + " " + side + " " + b;
            boolean joins = DriveNetworks.joins(a, side, b, k);
            assertEquals(expected(k, a, side, b), joins, what);
            assertEquals(joins, DriveNetworks.joins(b, side.getOpposite(), a, k), "symmetric: " + what);
        }

        // The flood links exactly what joins says: from a duct or outlet the engine reaches, to every neighbour on every free side.
        for (BlockState a : standIns) {
            Era era = k.duct(a) != null ? k.duct(a) : k.outlet(a);
            if (era == null) continue;
            boolean isOutlet = k.outlet(a) != null;
            BlockPos at = isOutlet ? O : O.above();
            for (BlockState b : standIns) {
                if (b.isAir() || b.is(Blocks.FURNACE) || b.is(Blocks.OAK_PLANKS)) continue;
                for (Direction side : Direction.values()) {
                    BlockPos bp = at.relative(side);
                    if (bp.equals(O) || bp.equals(C) || bp.equals(O.below())) continue;
                    Hull hull = new Hull().engine(C, era, 2.0, O);
                    if (!isOutlet) hull.put(at, a);
                    hull.put(bp, b);
                    Era bEra = k.nozzle(b) != null ? null : k.duct(b) != null ? k.duct(b) : k.outlet(b);
                    // A duct or outlet shows it is linked through a probe jet of its own era just beyond it, blowing away.
                    BlockPos probe = bp.relative(side);
                    if (bEra != null) hull.put(probe, bEra == Era.STEAM ? dispenser(side) : dropper(side));
                    BlockPos watched = bEra == null ? bp : probe;
                    boolean linked = nozzleAt(hull.build(), watched) != null;
                    String what = a + " " + side + " " + b;
                    assertEquals(DriveNetworks.joins(a, side, b, k), linked, what);
                }
            }
        }
    }

    /** The joining rule written out: duct to its own era's ducts, outlets and jets; outlet to its era's ducts and jets; never through a jet's blowing face. */
    private static boolean expected(Kinds k, BlockState a, Direction side, BlockState b) {
        Era ad = k.duct(a), ao = k.outlet(a), an = k.nozzle(a), bd = k.duct(b), bo = k.outlet(b), bn = k.nozzle(b);
        if (ad != null) return ad == bd || ad == bo || ad == bn && side.getOpposite() != k.blows(b);
        if (ao != null) return ao == bd || ao == bn && side.getOpposite() != k.blows(b);
        if (an != null) return (an == bd || an == bo) && side != k.blows(a);
        return false;
    }
    @Test void ductsAreTheDuctCellsANetworkFloodsAndNoOthers() {
        // Outlet O, chains east then south to a jet; a stray chain off on its own and a chain past the jet are not reached.
        Hull hull = new Hull().engine(C, Era.STEAM, 2.0, O);
        BlockPos a = O.east(), b = a.east(), c = b.south(), jet = c.south();
        hull.put(a, chain()).put(b, chain()).put(c, chain()).put(jet, dispenser(Direction.SOUTH));
        hull.put(jet.east(), chain()).put(new BlockPos(20, 64, 20), chain());
        // A turbine duct touching the steam run is another era and is not reached either.
        hull.put(a.north(), bars());
        DriveNetworks n = hull.build();
        assertEquals(Set.of(a, b, c), n.ducts(hull.at(), kinds(hull.engines)));
        assertEquals(Set.of(), new Hull().build().ducts(hull.at(), kinds(hull.engines)), "no networks, no ducts");
    }
    @Test void aFormedControllersNetworkIsKeyedByItsOwnPositionSoTheScreenFindsIt() {
        // Jets: the screen lists counts, aboard (build) and in the world (around).
        Hull jets = new Hull().engine(C, Era.STEAM, 2.0, O).put(O.east(), chain()).put(O.east().south(), dispenser(Direction.SOUTH))
                .put(O.south(), dispenser(Direction.DOWN));
        for (DriveNetworks n : List.of(jets.build(), DriveNetworks.around(C, jets.at(), 32, kinds(jets.engines)))) {
            int i = n.networkOf(C);
            assertTrue(i >= 0, "the controller's own position finds its network");
            Network net = n.networks().get(i);
            int[] slots = EngineControlsMenu.nozzleSlots(net);
            assertArrayEquals(new int[] {1, 0, 0, 1, 0, 0}, slots);
            assertEquals(EngineControlsMenu.NozzleLine.COUNTS, EngineControlsMenu.nozzleLine(EngineControlsMenu.engineSlot(net), 2, slots[5]));
        }
        // Ducts but no jets: still on a network, which reaches nothing.
        Hull dry = new Hull().engine(C, Era.STEAM, 2.0, O).put(O.east(), chain()).put(O.east().east(), chain());
        for (DriveNetworks n : List.of(dry.build(), DriveNetworks.around(C, dry.at(), 32, kinds(dry.engines)))) {
            int i = n.networkOf(C);
            assertTrue(i >= 0, "an engine with no jets is still on its own network");
            Network net = n.networks().get(i);
            assertArrayEquals(new int[6], EngineControlsMenu.nozzleSlots(net));
            assertEquals(1, EngineControlsMenu.engineSlot(net));
            assertEquals(EngineControlsMenu.NozzleLine.NONE, EngineControlsMenu.nozzleLine(EngineControlsMenu.engineSlot(net), 0, 0));
        }
    }
}
