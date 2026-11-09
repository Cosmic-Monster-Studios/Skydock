package dev.skydock.client;

import dev.skydock.block.Era;
import dev.skydock.block.SkydockParticles;
import dev.skydock.engine.DriveNetworks;
import dev.skydock.engine.DuctBlock;
import dev.skydock.engine.NozzleBlock;
import dev.skydock.ship.Ship;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The jets a client sees blowing, and their plumes. The server's live jets are not sent, so a client takes every unblocked jet on its own
 * build of the hull's duct networks ({@link Ship#driveNetworks()}, cached per hull revision) as live while the ship is POWERED: the same
 * ship-wide rule the engines' glow follows aboard. {@link ShipEffects} paces the plumes through its own {@link ParticleBudget.Pace}.
 */
public final class NozzlePlumes {
    /** Particles a second per live jet at full output: four a tick. */
    static final double PER_JET = 80;
    private static final double SPEED = .15, SPEED_PER_OUTPUT = .25;

    /** One unblocked jet on a network: its cell in the ship frame, the way it blows and its era. */
    public record Jet(BlockPos cell, Direction blows, Era era) {}

    /** A hull's jets for one revision: the unblocked jets on a network, their cells, and the aether conduit cells a network floods. */
    public record Jets(List<Jet> live, Set<BlockPos> cells, Set<BlockPos> conduits) {
        static final Jets NONE = new Jets(List.of(), Set.of(), Set.of());
    }

    private static final class Cached { Ship ship; int revision; Jets jets; }
    private static final Map<UUID, Cached> CACHE = ClientShipState.map();

    private NozzlePlumes() {}

    /** The ship's jets, rebuilt only when the hull changes (a new revision or a newly installed copy). */
    public static Jets jets(Ship ship) {
        Cached cached = CACHE.computeIfAbsent(ship.id, id -> new Cached());
        if (cached.jets == null || cached.ship != ship || cached.revision != ship.revision) {
            cached.ship = ship; cached.revision = ship.revision;
            cached.jets = build(ship);
        }
        return cached.jets;
    }

    private static Jets build(Ship ship) {
        DriveNetworks nets = ship.driveNetworks();
        if (nets.networks().isEmpty()) return Jets.NONE;
        List<Jet> live = new ArrayList<>();
        Set<BlockPos> cells = new HashSet<>();
        for (DriveNetworks.Network n : nets.networks()) for (DriveNetworks.Nozzle z : n.nozzles()) {
            BlockState s = ship.state(z.cell());
            if (z.blocked() || !(s.getBlock() instanceof NozzleBlock)) continue;
            live.add(new Jet(z.cell(), s.getValue(NozzleBlock.FACING), n.era()));
            cells.add(z.cell());
        }
        Set<BlockPos> conduits = new HashSet<>();
        for (BlockPos p : nets.ducts(ship::state)) if (ship.state(p).getBlock() instanceof DuctBlock duct && duct.era == Era.AETHER) conduits.add(p);
        return new Jets(List.copyOf(live), Set.copyOf(cells), Set.copyOf(conduits));
    }

    /** Particles a second for {@code jets} live jets at {@code output}. */
    static double rate(double output, int jets) { return PER_JET * Math.min(1, Math.abs(output)) * jets; }
    /** The centre of the face a jet at {@code cell} blows out of. */
    static Vec3 mouth(BlockPos cell, Direction blows) {
        return Vec3.atCenterOf(cell).add(blows.getStepX() * .5, blows.getStepY() * .5, blows.getStepZ() * .5);
    }
    /** How fast a puff leaves the mouth, blocks a tick. */
    static double speed(double output) { return SPEED + SPEED_PER_OUTPUT * Math.min(1, Math.abs(output)); }
    /** One puff in this many is soot: steam jets one in four, exhaust jets one in two, aether jets never (0). */
    static int sootOdds(Era era) {
        return switch (era) {
            case STEAM -> 4;
            case TURBINE -> 2;
            case AETHER -> 0;
        };
    }

    /** One puff from {@code jet} where the hull is now, drifting along the way it blows; it never takes the ship's velocity. */
    static void spawn(ParticleEngine particles, Ship ship, Jet jet, double output, RandomSource random) {
        Vec3 local = mouth(jet.cell(), jet.blows());
        Vec3 at = ship.blockToWorld(local);
        Vec3 out = ship.blockToWorld(local.add(jet.blows().getStepX(), jet.blows().getStepY(), jet.blows().getStepZ())).subtract(at).scale(speed(output));
        int odds = sootOdds(jet.era());
        ParticleOptions type = jet.era() == Era.AETHER ? SkydockParticles.AETHER_SPARK.get()
                : odds > 0 && random.nextInt(odds) == 0 ? SkydockParticles.SOOT_PUFF.get() : SkydockParticles.STEAM_PUFF.get();
        particles.createParticle(type, at.x, at.y, at.z, out.x, out.y, out.z);
    }
}
