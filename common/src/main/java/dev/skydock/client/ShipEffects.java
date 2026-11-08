package dev.skydock.client;

import dev.skydock.block.SkydockParticles;
import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/**
 * Smoke from old engines and smokestacks, spent from the shared {@link ParticleBudget}. Particles are made where the hull is now and
 * never take the ship's velocity, so a moving ship leaves its smoke behind. Formed engines emit from their own renderer.
 */
public final class ShipEffects {
    private static final double EXHAUST_PUSH = .05, EXHAUST_LIFT = .02, STACK_RISE = .06;
    /** A ship's emitters for one hull revision, and the fractional particles owed by each group. */
    private static final class State {
        Ship ship; int revision;
        EffectMath.Emitters emitters;
        List<EffectMath.Puff> sootExhausts;
        EffectMath.Smoke stackSmoke;
        /** Fractional particles owed: engine smoke, FLANK large smoke, stack puffs, FLANK plumes. */
        final double[] owed = new double[4];
    }
    private static final int ENGINE = 0, LARGE = 1, STACK = 2, PLUME = 3;
    private static final Map<UUID, State> STATES = ClientShipState.map();
    private ShipEffects() {}

    public static void tick(Minecraft mc) {
        // Paused, the particle engine does not tick, so anything made now would burst out on unpause.
        if (mc.isPaused() || mc.level == null) return;
        double setting = ParticleBudget.settingScale(mc.options.particles().get());
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        List<Ship> ships = new ArrayList<>(); Map<Ship, Double> distances = new HashMap<>();
        for (Ship ship : SkydockClient.SHIPS.values()) {
            if (!ship.dimension.equals(mc.level.dimension())) continue;
            ships.add(ship); distances.put(ship, distance(ship.hullWorldBounds(), eye));
        }
        ships.sort(Comparator.comparingDouble(distances::get));
        int used = 0;
        RandomSource random = mc.level.random;
        for (Ship ship : ships) {
            double d = distances.get(ship), scale = ParticleBudget.rateScale(d) * setting / 20;
            State state = state(ship);
            EffectMath.Emitters e = state.emitters;
            boolean fuelled = DriveTelemetry.fuelled(ship.endurance), flank = EffectMath.flank(ship.telegraph, ship.cruise, ship.powered);
            int stacks = state.stackSmoke == null ? 0 : e.stackTops().size();
            state.owed[ENGINE] += EffectMath.engineSmokeRate(fuelled, ship.powered, ship.output, flank) * e.exhausts().size() * scale;
            state.owed[LARGE] += (flank && fuelled ? EffectMath.LARGE_SMOKE_RATE : 0) * state.sootExhausts.size() * scale;
            state.owed[STACK] += EffectMath.stackRate(fuelled, ship.powered, ship.output, flank) * stacks * scale;
            state.owed[PLUME] += (flank && fuelled ? EffectMath.PLUME_RATE : 0) * stacks * scale;

            int n = take(state, ENGINE, d, used); used += n;
            for (int i = 0; i < n; i++) { EffectMath.Puff p = e.exhausts().get(random.nextInt(e.exhausts().size())); exhaust(mc, ship, p, particle(EffectMath.smoke(p.era()))); }
            n = take(state, LARGE, d, used); used += n;
            for (int i = 0; i < n; i++) exhaust(mc, ship, state.sootExhausts.get(random.nextInt(state.sootExhausts.size())), ParticleTypes.LARGE_SMOKE);
            n = take(state, STACK, d, used); used += n;
            for (int i = 0; i < n; i++) rise(mc, ship, e.stackTops().get(random.nextInt(e.stackTops().size())), particle(state.stackSmoke));
            n = take(state, PLUME, d, used); used += n;
            ParticleOptions plume = state.stackSmoke == EffectMath.Smoke.SOOT ? ParticleTypes.CAMPFIRE_COSY_SMOKE : SkydockParticles.STEAM_PUFF.get();
            for (int i = 0; i < n; i++) rise(mc, ship, e.stackTops().get(random.nextInt(e.stackTops().size())), plume);
        }
    }

    /** The ship's effect state, its emitters rebuilt only when the hull changes (a new revision or a newly installed copy). */
    private static State state(Ship ship) {
        State state = STATES.computeIfAbsent(ship.id, id -> new State());
        if (state.emitters == null || state.ship != ship || state.revision != ship.revision) {
            state.ship = ship; state.revision = ship.revision;
            state.emitters = EffectMath.emitters(ship.blocks, EffectMath.Parts.skydock());
            state.sootExhausts = state.emitters.exhausts().stream().filter(p -> EffectMath.smoke(p.era()) == EffectMath.Smoke.SOOT).toList();
            state.stackSmoke = EffectMath.stackSmoke(state.emitters.eras());
        }
        return state;
    }
    /** Whole particles owed by a group, granted by the budget; the fraction stays owed, and whatever the budget denies is dropped. */
    private static int take(State state, int group, double distance, int used) {
        int n = (int) Math.floor(state.owed[group]);
        state.owed[group] -= n;
        return ParticleBudget.allowed(n, distance, used);
    }
    private static ParticleOptions particle(EffectMath.Smoke smoke) {
        return switch (smoke) {
            case SOOT -> SkydockParticles.SOOT_PUFF.get();
            case STEAM -> SkydockParticles.STEAM_PUFF.get();
            case SPARK -> SkydockParticles.AETHER_SPARK.get();
        };
    }
    private static void exhaust(Minecraft mc, Ship ship, EffectMath.Puff puff, ParticleOptions type) {
        Vec3 at = ship.blockToWorld(puff.point());
        Vec3 out = ship.blockToWorld(puff.point().add(puff.direction().getStepX(), puff.direction().getStepY(), puff.direction().getStepZ())).subtract(at);
        mc.particleEngine.createParticle(type, at.x, at.y, at.z, out.x * EXHAUST_PUSH, out.y * EXHAUST_PUSH + EXHAUST_LIFT, out.z * EXHAUST_PUSH);
    }
    private static void rise(Minecraft mc, Ship ship, Vec3 top, ParticleOptions type) {
        Vec3 at = ship.blockToWorld(top);
        mc.particleEngine.createParticle(type, at.x, at.y, at.z, 0, STACK_RISE, 0);
    }
    private static double distance(AABB box, Vec3 p) {
        double dx = Math.max(0, Math.max(box.minX - p.x, p.x - box.maxX));
        double dy = Math.max(0, Math.max(box.minY - p.y, p.y - box.maxY));
        double dz = Math.max(0, Math.max(box.minZ - p.z, p.z - box.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
