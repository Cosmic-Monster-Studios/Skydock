package dev.skydock.engine;

import dev.skydock.block.Era;
import dev.skydock.ship.NozzleJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * Which nozzles each formed engine reaches: a flood from the engine's outlet cells through ducts of its era to that era's jets.
 * Engines whose ducts touch share one network and pool their thrust; a network with no engine is no network. Built once per
 * hull revision (bounded by the hull's blocks) or, in the world, by a flood capped at {@link #MAX_CELLS} cells; never per tick.
 */
public record DriveNetworks(List<Network> networks) {
    public static final DriveNetworks NONE = new DriveNetworks(List.of());
    /** The most cells a world flood ({@link #around}) reads. */
    public static final int MAX_CELLS = 4096;
    private static final Comparator<BlockPos> ORDER =
            Comparator.<BlockPos>comparingInt(p -> p.getY()).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ);

    public DriveNetworks {
        networks = List.copyOf(networks);
    }

    /** The engines and jets one duct network joins; {@code engines} and {@code nozzles} are in (y, x, z) order. */
    public record Network(Era era, List<BlockPos> engines, List<Nozzle> nozzles) {
        public Network {
            engines = List.copyOf(engines);
            nozzles = List.copyOf(nozzles);
        }

        /** The summed capacity of the unblocked jets doing {@code job}. */
        public double capacity(NozzleJob job) {
            double sum = 0;
            for (Nozzle n : nozzles) if (!n.blocked && n.job == job) sum += n.capacity;
            return sum;
        }

        /** The unblocked jets doing {@code job}, only the off-centre ones when {@code offCentreOnly}. */
        public int count(NozzleJob job, boolean offCentreOnly) {
            int count = 0;
            for (Nozzle n : nozzles) if (!n.blocked && n.job == job && (n.offCentre || !offCentreOnly)) count++;
            return count;
        }

        /** The jets that blow into a block and so do nothing. */
        public int blocked() {
            int count = 0;
            for (Nozzle n : nozzles) if (n.blocked) count++;
            return count;
        }
    }

    /**
     * One jet: {@code blocked} when the cell it blows into holds a block; {@code offCentre} when it sits at least a quarter of the
     * hull's length ahead of or behind the hull's centre.
     */
    public record Nozzle(BlockPos cell, NozzleJob job, double capacity, boolean blocked, boolean offCentre) {}

    /** What the flood needs to know about a block; production uses {@link #TAGS}, tests vanilla stand-ins. */
    public interface Kinds {
        /** The era of a duct, null when not a duct. */
        Era duct(BlockState s);
        /** The era of a nozzle, null when not a nozzle. */
        Era nozzle(BlockState s);
        /** The way a nozzle blows (its {@code FACING}). */
        Direction blows(BlockState s);
        /** The thrust a nozzle passes at most. */
        double capacity(BlockState s);
        /** The era of an engine body cell whose role is OUTLET, else null. */
        Era outlet(BlockState s);
        /** The engine a formed controller at {@code pos} heads, else null. */
        Engine engine(BlockPos pos, BlockState s);
        /**
         * Where the controller of the engine whose outlet cell {@code s} stands at {@code pos} should be, else null; {@link #around} checks
         * that a formed engine stands there and owns the cell before it joins that engine in.
         */
        default BlockPos controllerOf(BlockPos pos, BlockState s) { return null; }

        /** A formed engine: its era, its thrust and the positions of its outlet cells. */
        record Engine(Era era, double thrust, List<BlockPos> outlets) {
            public Engine {
                outlets = List.copyOf(outlets);
            }
        }

        /**
         * The Skydock blocks: {@link DuctBlock}s, {@link NozzleBlock}s, the OUTLET cells of formed engine bodies and formed controllers.
         * {@link #engine} turns away any other block before it does any work, as a hull build asks it of every block.
         */
        Kinds TAGS = new Kinds() {
            public Era duct(BlockState s) { return s.getBlock() instanceof DuctBlock duct ? duct.era : null; }
            public Era nozzle(BlockState s) { return s.getBlock() instanceof NozzleBlock nozzle ? nozzle.era : null; }
            public Direction blows(BlockState s) { return s.getBlock() instanceof NozzleBlock ? s.getValue(NozzleBlock.FACING) : null; }
            public double capacity(BlockState s) { return s.getBlock() instanceof NozzleBlock nozzle ? NozzleBlock.capacity(nozzle.era) : 0; }
            public Era outlet(BlockState s) {
                return s.getBlock() instanceof EngineBodyBlock body && body.cellOf(s).role() == EngineShape.Role.OUTLET ? body.design().era() : null;
            }
            public BlockPos controllerOf(BlockPos pos, BlockState s) {
                if (!(s.getBlock() instanceof EngineBodyBlock body)) return null;
                return pos.subtract(body.cellOf(s).offset().rotate(EngineShape.rotation(s.getValue(EngineBodyBlock.FACING))));
            }
            public Engine engine(BlockPos pos, BlockState s) {
                if (!(s.getBlock() instanceof EngineControllerBlock)) return null;
                EngineDesign design = EngineControllerBlock.design(s);
                if (design == null) return null;
                EngineShape shape = EngineShape.of(design);
                Direction facing = s.getValue(EngineControllerBlock.FACING);
                List<BlockPos> outlets = new ArrayList<>();
                for (EngineShape.Cell cell : shape.cells()) if (cell.role() == EngineShape.Role.OUTLET) outlets.add(shape.world(pos, facing, cell));
                return new Engine(design.era(), design.thrust(), outlets);
            }
        };
    }

    /** The networks of a hull's {@code blocks}; {@code at} answers the blocked check (air outside the hull), {@code hullBounds} is in the block frame. */
    public static DriveNetworks build(Map<BlockPos, BlockState> blocks, Function<BlockPos, BlockState> at, AABB hullBounds) {
        return build(blocks, at, hullBounds, Kinds.TAGS);
    }

    public static DriveNetworks build(Map<BlockPos, BlockState> blocks, Function<BlockPos, BlockState> at, AABB hullBounds, Kinds kinds) {
        TreeMap<BlockPos, Kinds.Engine> engines = new TreeMap<>(ORDER);
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            Kinds.Engine engine = kinds.engine(e.getKey(), e.getValue());
            if (engine != null) engines.put(e.getKey(), engine);
        }
        if (engines.isEmpty()) return NONE;
        return flood(engines, blocks::get, at, hullBounds, kinds, Rotation.NONE);
    }

    /**
     * The network of the formed controller at {@code controller}, flooded through the world: it reads at most {@link #MAX_CELLS}
     * cells, none farther than {@code reach} from the controller on any axis, and any block in front of a jet blocks it. Off-centre
     * is never set, as the world has no hull. Any other formed engine whose outlet the flood reaches ({@link Kinds#controllerOf}) is
     * seeded too, so its other outlets and the jets only they feed are counted.
     */
    public static DriveNetworks around(BlockPos controller, Function<BlockPos, BlockState> at, int reach) {
        return around(controller, at, reach, Kinds.TAGS);
    }

    public static DriveNetworks around(BlockPos controller, Function<BlockPos, BlockState> at, int reach, Kinds kinds) {
        return around(controller, at, reach, kinds, Rotation.NONE);
    }

    /**
     * As {@link #around}, with each jet's job read in a berth's frame: {@code toShip} turns a world direction into the hull's north frame
     * (the inverse of the dock's rotation), so a jet blowing out of the stern of an east-facing berth counts as aft. Joins and the
     * blocked check stay in the world.
     */
    public static DriveNetworks around(BlockPos controller, Function<BlockPos, BlockState> at, int reach, Kinds kinds, Rotation toShip) {
        BlockState air = Blocks.AIR.defaultBlockState();
        Map<BlockPos, BlockState> seen = new HashMap<>();
        Function<BlockPos, BlockState> read = p -> {
            if (Math.abs(p.getX() - controller.getX()) > reach || Math.abs(p.getY() - controller.getY()) > reach
                    || Math.abs(p.getZ() - controller.getZ()) > reach) return air;
            BlockState s = seen.get(p);
            if (s != null) return s;
            if (seen.size() >= MAX_CELLS) return air;
            s = at.apply(p);
            seen.put(p.immutable(), s);
            return s;
        };
        Kinds.Engine engine = kinds.engine(controller, read.apply(controller));
        if (engine == null) return NONE;
        TreeMap<BlockPos, Kinds.Engine> engines = new TreeMap<>(ORDER);
        engines.put(controller.immutable(), engine);
        joinReached(engines, engine, read, kinds);
        return flood(engines, read, read, null, kinds, toShip);
    }

    /**
     * Walks the same links the flood does from {@code first}'s outlets and adds every formed engine owning an outlet it reaches, walking
     * on from that engine's outlets in turn. It reads through the flood's own memoised reader, so it adds no cells to the cap.
     */
    private static void joinReached(TreeMap<BlockPos, Kinds.Engine> engines, Kinds.Engine first, Function<BlockPos, BlockState> read, Kinds kinds) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(first.outlets());
        Set<BlockPos> visited = new HashSet<>(first.outlets());
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            BlockState s = read.apply(p);
            if (kinds.nozzle(s) != null) continue;
            if (kinds.outlet(s) != null) {
                BlockPos c = kinds.controllerOf(p, s);
                if (c != null && !engines.containsKey(c)) {
                    Kinds.Engine other = kinds.engine(c, read.apply(c));
                    if (other != null && other.outlets().contains(p)) {
                        engines.put(c.immutable(), other);
                        for (BlockPos o : other.outlets()) if (visited.add(o)) queue.add(o);
                    }
                }
            }
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!visited.contains(n) && joins(s, d, read.apply(n), kinds)) {
                    visited.add(n.immutable());
                    queue.add(n);
                }
            }
        }
    }

    /**
     * Whether {@code self} and {@code neighbour}, the block on its {@code side}, are linked: a duct to its era's ducts and outlets,
     * and a duct or outlet to its era's jets on any face of the jet but the one it blows from.
     */
    public static boolean joins(BlockState self, Direction side, BlockState neighbour, Kinds kinds) {
        Era selfNozzle = kinds.nozzle(self);
        if (selfNozzle != null) return feeds(neighbour, kinds) == selfNozzle && side != kinds.blows(self);
        Era feeds = feeds(self, kinds);
        if (feeds == null) return false;
        Era nozzle = kinds.nozzle(neighbour);
        if (nozzle != null) return nozzle == feeds && side.getOpposite() != kinds.blows(neighbour);
        Era duct = kinds.duct(neighbour);
        if (duct != null) return duct == feeds;
        // Outlet to outlet never joins; a duct to an outlet does.
        return kinds.duct(self) == feeds && kinds.outlet(neighbour) == feeds;
    }

    /** The era a duct or outlet carries, null for any other block. */
    private static Era feeds(BlockState s, Kinds kinds) {
        Era duct = kinds.duct(s);
        return duct != null ? duct : kinds.outlet(s);
    }

    /**
     * Breadth-first from each engine's outlets through joined ducts and outlets; jets end a branch. Every cell is claimed by the
     * first engine to reach it, and a later engine reaching a claimed cell merges with its claimant. Each jet's job is read after
     * {@code toShip} turns its blowing direction into the hull's north frame.
     */
    private static DriveNetworks flood(TreeMap<BlockPos, Kinds.Engine> engineMap, Function<BlockPos, BlockState> read,
                                       Function<BlockPos, BlockState> at, AABB hull, Kinds kinds, Rotation toShip) {
        List<BlockPos> positions = new ArrayList<>(engineMap.keySet());
        List<Kinds.Engine> engines = new ArrayList<>(engineMap.values());
        int[] parent = new int[engines.size()];
        for (int i = 0; i < parent.length; i++) parent[i] = i;
        Map<BlockPos, Integer> owner = new HashMap<>();
        Map<BlockPos, BlockState> jets = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (int i = 0; i < engines.size(); i++) {
            for (BlockPos o : engines.get(i).outlets()) {
                Integer claimant = owner.putIfAbsent(o, i);
                if (claimant != null) union(parent, i, claimant);
                else queue.add(o);
            }
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                BlockState s = read.apply(p);
                if (s == null) continue;
                for (Direction d : Direction.values()) {
                    BlockPos n = p.relative(d);
                    BlockState ns = read.apply(n);
                    if (ns == null || !joins(s, d, ns, kinds)) continue;
                    Integer claimant = owner.putIfAbsent(n, i);
                    if (claimant != null) union(parent, i, claimant);
                    else if (kinds.nozzle(ns) != null) jets.put(n, ns);
                    else queue.add(n);
                }
            }
        }

        Map<Integer, List<BlockPos>> members = new TreeMap<>();
        for (int i = 0; i < engines.size(); i++) members.computeIfAbsent(find(parent, i), r -> new ArrayList<>()).add(positions.get(i));
        Map<Integer, List<Nozzle>> nozzles = new HashMap<>();
        for (Map.Entry<BlockPos, BlockState> e : jets.entrySet()) {
            BlockPos cell = e.getKey();
            BlockState s = e.getValue();
            Direction blows = kinds.blows(s);
            if (blows == null) continue;
            boolean blocked = !at.apply(cell.relative(blows)).isAir();
            nozzles.computeIfAbsent(find(parent, owner.get(cell)), r -> new ArrayList<>())
                    .add(new Nozzle(cell, NozzleJob.of(toShip.rotate(blows)), kinds.capacity(s), blocked, offCentre(cell, hull)));
        }

        // A root is its set's smallest engine index and engines are in (y, x, z) order, so root order is first-engine order.
        List<Network> networks = new ArrayList<>();
        for (Map.Entry<Integer, List<BlockPos>> m : members.entrySet()) {
            List<Nozzle> list = nozzles.getOrDefault(m.getKey(), new ArrayList<>());
            list.sort(Comparator.comparing(Nozzle::cell, ORDER));
            networks.add(new Network(engines.get(m.getKey()).era(), m.getValue(), list));
        }
        return new DriveNetworks(networks);
    }

    private static boolean offCentre(BlockPos cell, AABB hull) {
        if (hull == null) return false;
        double centre = (hull.minZ + hull.maxZ) / 2, length = hull.maxZ - hull.minZ;
        return Math.abs(cell.getZ() + .5 - centre) >= length / 4;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) i = parent[i] = parent[parent[i]];
        return i;
    }

    private static void union(int[] parent, int a, int b) {
        int ra = find(parent, a), rb = find(parent, b);
        if (ra != rb) parent[Math.max(ra, rb)] = Math.min(ra, rb);
    }

    /** The index in {@link #networks()} of the network holding the engine at {@code engine}, -1 when it is on none. */
    public int networkOf(BlockPos engine) {
        for (int i = 0; i < networks.size(); i++) if (networks.get(i).engines.contains(engine)) return i;
        return -1;
    }

    /** The duct cells these networks flood, read through {@code at}: what a renderer lights while the networks are live. */
    public Set<BlockPos> ducts(Function<BlockPos, BlockState> at) { return ducts(at, Kinds.TAGS); }

    /**
     * The duct cells reached from every network engine's outlets through the same links the flood follows; jets end a branch. It reads at
     * most {@link #MAX_CELLS} cells, so it is bounded on any hull; built once per hull revision, never per tick.
     */
    public Set<BlockPos> ducts(Function<BlockPos, BlockState> at, Kinds kinds) {
        Set<BlockPos> ducts = new HashSet<>(), visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (Network n : networks) for (BlockPos e : n.engines) {
            Kinds.Engine engine = kinds.engine(e, at.apply(e));
            if (engine != null) for (BlockPos o : engine.outlets()) if (visited.add(o)) queue.add(o);
        }
        while (!queue.isEmpty() && visited.size() < MAX_CELLS) {
            BlockPos p = queue.poll();
            BlockState s = at.apply(p);
            if (s == null || kinds.nozzle(s) != null) continue;
            if (kinds.duct(s) != null) ducts.add(p);
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (visited.contains(n)) continue;
                BlockState ns = at.apply(n);
                if (ns != null && kinds.nozzle(ns) == null && joins(s, d, ns, kinds)) {
                    visited.add(n.immutable());
                    queue.add(n);
                }
            }
        }
        return ducts;
    }

    /** The summed capacity of every network's unblocked aft jets. */
    public double forwardCapacity() {
        double sum = 0;
        for (Network n : networks) sum += n.capacity(NozzleJob.MAIN);
        return sum;
    }

    /** Each network's engines' thrust capped by that network's aft jets, summed over the networks. */
    public double forwardThrust(ToDoubleFunction<BlockPos> engineThrust) {
        double sum = 0;
        for (Network n : networks) {
            double thrust = 0;
            for (BlockPos e : n.engines) thrust += engineThrust.applyAsDouble(e);
            sum += Math.min(thrust, n.capacity(NozzleJob.MAIN));
        }
        return sum;
    }
}
