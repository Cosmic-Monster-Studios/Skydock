package dev.skydock.part;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipCues;
import dev.skydock.ship.ShipDamage;
import dev.skydock.ship.ShipEdits;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A broken or burning aether envelope pops the envelopes within two blocks of it, and those pop the ones within two blocks of them, a ring
 * a tick. Pops happen only in {@link #tick}; {@link #trigger} and {@link #fireCheck} only schedule chains.
 */
public final class EnvelopePops {
    private EnvelopePops() {}

    public static final int RADIUS = 2, CAP = 64, MAX_RINGS = 20;
    private static final int FIRE_CHECK_TICKS = 20;

    private static final Map<UUID, List<Deque<Set<BlockPos>>>> PENDING = new HashMap<>();
    private static final Map<UUID, Integer> POPPED = new HashMap<>();
    private static final Map<UUID, Long> LAST_FIRE_CHECK = new HashMap<>();

    public static void clear() { PENDING.clear(); POPPED.clear(); LAST_FIRE_CHECK.clear(); }

    /**
     * The envelopes a chain from {@code broken} pops, ring by ring: each ring is the unvisited envelopes within Chebyshev {@code radius} of
     * the previous ring. The cell budget {@code cap} is spent nearest the broken cell first; {@code broken} itself never appears.
     */
    static List<Set<BlockPos>> rings(Set<BlockPos> envelopes, BlockPos broken, int radius, int cap, int maxRings) {
        List<Set<BlockPos>> rings = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>(); visited.add(broken);
        Set<BlockPos> frontier = Set.of(broken);
        int remaining = cap;
        while (rings.size() < maxRings && remaining > 0) {
            Set<BlockPos> next = new HashSet<>();
            for (BlockPos cell : frontier)
                for (int dx = -radius; dx <= radius; dx++) for (int dy = -radius; dy <= radius; dy++) for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos near = cell.offset(dx, dy, dz);
                    if (envelopes.contains(near) && !visited.contains(near)) next.add(near);
                }
            if (next.isEmpty()) break;
            if (next.size() > remaining) {
                List<BlockPos> nearest = new ArrayList<>(next);
                nearest.sort(Comparator.<BlockPos>comparingDouble(p -> p.distSqr(broken)).thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
                next = new LinkedHashSet<>(nearest.subList(0, remaining));
            }
            visited.addAll(next); remaining -= next.size();
            rings.add(next); frontier = next;
        }
        return rings;
    }

    /** A crash chain is its rings alone; a fire chain counts its burning cell as its first ring. */
    static List<Set<BlockPos>> chain(Set<BlockPos> envelopes, BlockPos origin, boolean popOrigin) {
        if (!popOrigin) return rings(envelopes, origin, RADIUS, CAP, MAX_RINGS);
        List<Set<BlockPos>> out = new ArrayList<>(); out.add(Set.of(origin));
        out.addAll(rings(envelopes, origin, RADIUS, CAP - 1, MAX_RINGS - 1));
        return out;
    }

    /** Takes the head ring off every chain into one union and drops the chains left empty. */
    static Set<BlockPos> advance(List<Deque<Set<BlockPos>>> chains) {
        Set<BlockPos> union = new HashSet<>();
        for (Deque<Set<BlockPos>> chain : chains) { Set<BlockPos> ring = chain.poll(); if (ring != null) union.addAll(ring); }
        chains.removeIf(Deque::isEmpty);
        return union;
    }

    /** Adds {@code changed} cells to the ship's running total and returns it; 0, with nothing recorded, when no cell changed. */
    static int tally(Map<UUID, Integer> totals, UUID id, int changed) { return changed == 0 ? 0 : totals.merge(id, changed, Integer::sum); }

    static boolean keeps(Ship ship) { return ship != null && ShipEdits.editable(ship); }
    static boolean fireCheckDue(long now, long last) { return now - last >= FIRE_CHECK_TICKS; }
    static boolean fireRuleApplies(boolean collisionDamage, boolean moored, boolean landed) { return collisionDamage && !moored && !landed; }

    private static boolean lava(BlockState state) { return Fluids.LAVA.isSame(state.getFluidState().getType()); }
    /** Whether a block beside an envelope sets it alight. */
    static boolean hot(BlockState neighbour) {
        if (neighbour.getBlock() instanceof BaseFireBlock || lava(neighbour)) return true;
        return neighbour.getBlock() instanceof CampfireBlock && neighbour.hasProperty(CampfireBlock.LIT) && neighbour.getValue(CampfireBlock.LIT);
    }
    /** Whether the world block at an envelope's own position burns it. */
    static boolean burnsHere(BlockState atCell) { return atCell.getBlock() instanceof BaseFireBlock || lava(atCell); }

    /** A crash broke the envelope at {@code cell}: the envelopes it sets off pop. */
    public static void trigger(MinecraftServer server, ServerLevel world, Ship ship, BlockPos cell) {
        schedule(ship, cell, false);
    }

    private static void schedule(Ship ship, BlockPos origin, boolean popOrigin) {
        List<Set<BlockPos>> chain = chain(new HashSet<>(ship.envelopePositions()), origin, popOrigin);
        if (chain.isEmpty()) return;
        PENDING.computeIfAbsent(ship.id, k -> new ArrayList<>()).add(new ArrayDeque<>(chain));
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 200 == 0) LAST_FIRE_CHECK.keySet().removeIf(id -> ShipManager.get(server, id) == null);
        for (UUID id : new ArrayList<>(PENDING.keySet())) {
            List<Deque<Set<BlockPos>>> chains = PENDING.get(id);
            Ship ship = ShipManager.get(server, id);
            if (chains == null) continue;
            if (!keeps(ship)) { PENDING.remove(id); POPPED.remove(id); continue; }
            Set<BlockPos> popped = new LinkedHashSet<>();
            for (BlockPos cell : advance(chains)) if (ship.state(cell).is(SkydockBlocks.ENVELOPES)) popped.add(cell);
            if (!popped.isEmpty()) {
                Map<BlockPos, BlockState> air = new LinkedHashMap<>();
                for (BlockPos cell : popped) air.put(cell, Blocks.AIR.defaultBlockState());
                Set<BlockPos> changed = ShipEdits.changeStates(server, ship, air);
                int count = tally(POPPED, id, changed.size());
                if (count > 0) announce(server, ship, changed, count);
            }
            // A chain the edit's refresh scheduled joined the live list and is first advanced next tick.
            List<Deque<Set<BlockPos>>> live = PENDING.get(id);
            if (live != null && live.isEmpty()) { PENDING.remove(id); POPPED.remove(id); }
        }
    }

    private static void announce(MinecraftServer server, Ship ship, Set<BlockPos> popped, int count) {
        ServerLevel world = server.getLevel(ship.dimension);
        if (world != null) {
            Vec3 sum = Vec3.ZERO;
            for (BlockPos cell : popped) {
                Vec3 at = ship.blockToWorld(Vec3.atCenterOf(cell));
                sum = sum.add(at);
                world.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 4, .3, .3, .3, .02);
            }
            ShipCues.envelopePop(world, sum.scale(1.0 / popped.size()));
        }
        ServerPlayer pilot = ShipManager.pilotOnline(server, ship);
        if (pilot != null)
            pilot.displayClientMessage(count == 1 ? Component.translatable("message.skydock.envelope_popped_one") : Component.translatable("message.skydock.envelope_popped", count), true);
    }

    /** Once per second per ship, schedules a chain from every envelope of a flying ship that sits in or beside fire or lava. */
    public static void fireCheck(MinecraftServer server, ServerLevel world, Ship ship) {
        Long last = LAST_FIRE_CHECK.get(ship.id);
        long now = world.getGameTime();
        if (last != null && !fireCheckDue(now, last)) return;
        LAST_FIRE_CHECK.put(ship.id, now);
        if (!fireRuleApplies(world.getGameRules().getBoolean(ShipDamage.RULE), ship.moored, ship.landed)) return;
        ServerLevel yard = server.getLevel(ShipManager.SHIPYARD);
        Set<BlockPos> queued = new HashSet<>();
        for (Deque<Set<BlockPos>> chain : PENDING.getOrDefault(ship.id, List.of())) for (Set<BlockPos> ring : chain) queued.addAll(ring);
        boolean found = false;
        for (BlockPos cell : new ArrayList<>(ship.envelopePositions())) {
            if (!ship.state(cell).is(SkydockBlocks.ENVELOPES) || queued.contains(cell)) continue;
            if (!burning(world, yard, ship, cell)) continue;
            schedule(ship, cell, true); found = true;
            List<Deque<Set<BlockPos>>> live = PENDING.get(ship.id);
            for (Set<BlockPos> ring : live.get(live.size() - 1)) queued.addAll(ring);
        }
        if (!found) return;
        ServerPlayer pilot = ShipManager.pilotOnline(server, ship);
        if (pilot != null) pilot.displayClientMessage(Component.translatable("message.skydock.envelope_fire"), true);
    }

    private static boolean burning(ServerLevel world, ServerLevel yard, Ship ship, BlockPos cell) {
        if (yard != null) for (Direction d : Direction.values()) {
            BlockPos beside = ship.yard.offset(cell.relative(d));
            if (yard.isLoaded(beside) && hot(yard.getBlockState(beside))) return true;
        }
        BlockPos at = BlockPos.containing(ship.blockToWorld(Vec3.atCenterOf(cell)));
        return world.isLoaded(at) && burnsHere(world.getBlockState(at));
    }
}
