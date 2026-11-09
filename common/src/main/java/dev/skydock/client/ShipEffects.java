package dev.skydock.client;

import dev.skydock.block.SkydockParticles;
import dev.skydock.block.SkydockSounds;
import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/**
 * Smoke from old engines and smokestacks, and plumes from live jets ({@link NozzlePlumes}), spent from the shared {@link ParticleBudget}. Particles are made where the hull is now and
 * never take the ship's velocity, so a moving ship leaves its smoke behind. Formed engines emit from their own renderer.
 * Also the engine loops of the six nearest burning engines, aether chimes, and the wind heard aboard.
 */
public final class ShipEffects {
    private static final double EXHAUST_PUSH = .05, EXHAUST_LIFT = .02, STACK_RISE = .06;
    private static final float CHIME_VOLUME = .6f, CHIME_PITCH = .9f, CHIME_PITCH_SPREAD = .2f;
    private static final EffectMath.Parts PARTS = EffectMath.Parts.skydock();
    /** A ship's emitters for one hull revision, and the fractional particles owed by each group. */
    private static final class State {
        Ship ship; int revision;
        EffectMath.Emitters emitters;
        List<EffectMath.Puff> sootExhausts;
        EffectMath.Smoke stackSmoke;
        /** Every engine aboard, old or formed, and their cells for the loops' per-tick check. */
        List<HeardEngine> engines;
        Set<BlockPos> engineCells;
        /** Engine smoke, FLANK large smoke, stack puffs, FLANK plumes and jet plumes. */
        final ParticleBudget.Pace engine = new ParticleBudget.Pace(), large = new ParticleBudget.Pace(), stack = new ParticleBudget.Pace(), plume = new ParticleBudget.Pace(),
                jets = new ParticleBudget.Pace();
    }
    private static final Map<UUID, State> STATES = ClientShipState.map();
    /** Each ship's playing engine loops, by engine then layer; an engine stays here while its layers fade. */
    private static final Map<UUID, Map<HeardEngine, Map<String, EngineSoundInstance>>> LOOPS = ClientShipState.map();
    private static final Map<UUID, WindSoundInstance> WIND = ClientShipState.map();
    private static final Map<UUID, Long> WIND_RETRY = ClientShipState.map();
    /** One layer of one engine, the key for a play that failed. */
    private record Layer(HeardEngine engine, String layer) {}
    /** Layers whose last play found no free channel, and the client tick from which each may try again. */
    private static final Map<Layer, Long> RETRY = new HashMap<>();
    private static final int RETRY_TICKS = 20;
    /** This tick's ships and their camera distances, nearest first; reused so a tick allocates nothing for the ordering. */
    private static Ship[] order = new Ship[8];
    private static double[] distances = new double[8];
    private ShipEffects() {}

    public static void tick(Minecraft mc) {
        if (mc.level == null) return;
        // Paused, the particle engine does not tick, so anything made now would burst out on unpause; the pacing owes nothing then.
        boolean paused = mc.isPaused();
        long clientTick = SkydockClient.clientTick();
        ParticleStatus setting = mc.options.particles().get();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        int count = 0;
        for (Ship ship : SkydockClient.SHIPS.values()) {
            if (!ship.dimension.equals(mc.level.dimension())) continue;
            if (count == order.length) { order = Arrays.copyOf(order, count * 2); distances = Arrays.copyOf(distances, count * 2); }
            // Insertion by distance: ship counts are small, and this keeps the ordering free of boxing and comparators.
            double d = Math.sqrt(ship.hullWorldBounds().distanceToSqr(eye));
            int i = count++;
            while (i > 0 && distances[i - 1] > d) { order[i] = order[i - 1]; distances[i] = distances[i - 1]; i--; }
            order[i] = ship; distances[i] = d;
        }
        RandomSource random = mc.level.random;
        for (int k = 0; k < count; k++) {
            Ship ship = order[k]; double d = distances[k];
            order[k] = null;
            State state = state(ship);
            EffectMath.Emitters e = state.emitters;
            boolean fuelled = DriveTelemetry.fuelled(ship.endurance), flank = EffectMath.flank(ship.telegraph, ship.cruise, ship.powered);
            int stacks = state.stackSmoke == null ? 0 : e.stackTops().size();

            int n = state.engine.emit(clientTick, EffectMath.engineSmokeRate(fuelled, ship.powered, ship.output, flank) * e.exhausts().size(), d, setting, paused);
            for (int i = 0; i < n; i++) { EffectMath.Puff p = e.exhausts().get(random.nextInt(e.exhausts().size())); exhaust(mc, ship, p, particle(EffectMath.smoke(p.era()))); }
            n = state.large.emit(clientTick, (flank && fuelled ? EffectMath.LARGE_SMOKE_RATE : 0) * state.sootExhausts.size(), d, setting, paused);
            for (int i = 0; i < n; i++) exhaust(mc, ship, state.sootExhausts.get(random.nextInt(state.sootExhausts.size())), ParticleTypes.LARGE_SMOKE);
            n = state.stack.emit(clientTick, EffectMath.stackRate(fuelled, ship.powered, ship.output, flank) * stacks, d, setting, paused);
            for (int i = 0; i < n; i++) rise(mc, ship, e.stackTops().get(random.nextInt(e.stackTops().size())), particle(state.stackSmoke));
            n = state.plume.emit(clientTick, (flank && fuelled ? EffectMath.PLUME_RATE : 0) * stacks, d, setting, paused);
            ParticleOptions plume = state.stackSmoke == EffectMath.Smoke.SOOT ? ParticleTypes.CAMPFIRE_COSY_SMOKE : SkydockParticles.STEAM_PUFF.get();
            for (int i = 0; i < n; i++) rise(mc, ship, e.stackTops().get(random.nextInt(e.stackTops().size())), plume);
            // Jet plumes: four a tick per live jet at full output, a floor of one a tick for lift jets holding the ship up and trim jets
            // bringing it down; live is every reached jet while POWERED. Each puff comes from a jet picked by its rate.
            List<NozzlePlumes.Jet> live = ship.powered ? NozzlePlumes.jets(ship).live() : List.of();
            boolean airborne = NozzlePlumes.airborne(ship.powered, ship.landed, ship.moored), descending = NozzlePlumes.descending(ship.powered, ship.velocity.y);
            n = state.jets.emit(clientTick, NozzlePlumes.rate(live, ship.output, airborne, descending), d, setting, paused);
            for (int i = 0; i < n; i++) {
                NozzlePlumes.Jet jet = NozzlePlumes.pick(live, ship.output, airborne, descending, random.nextDouble());
                if (jet != null) NozzlePlumes.spawn(mc.particleEngine, ship, jet, ship.output, random);
            }
        }
        // Paused, the sound engine holds its channels; anything started now would play through the pause.
        if (!paused) { engineSounds(mc, eye, random); wind(mc); }
    }

    /**
     * Keeps the loops on the six nearest burning engines. An engine no longer heard fades and keeps its slot until its last layer stops,
     * so at most six engines ever play; one heard again resumes its fading layers, and a newly heard one waits for a free slot.
     */
    private static void engineSounds(Minecraft mc, Vec3 eye, RandomSource random) {
        SoundManager sounds = mc.getSoundManager();
        long now = SkydockClient.clientTick();
        RETRY.values().removeIf(at -> at <= now);
        Set<HeardEngine> playing = new HashSet<>();
        for (Iterator<Map<HeardEngine, Map<String, EngineSoundInstance>>> ships = LOOPS.values().iterator(); ships.hasNext(); ) {
            Map<HeardEngine, Map<String, EngineSoundInstance>> engines = ships.next();
            for (Iterator<Map.Entry<HeardEngine, Map<String, EngineSoundInstance>>> it = engines.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<HeardEngine, Map<String, EngineSoundInstance>> entry = it.next();
                entry.getValue().values().removeIf(instance -> !sounds.isActive(instance));
                if (entry.getValue().isEmpty()) it.remove(); else playing.add(entry.getKey());
            }
            if (engines.isEmpty()) ships.remove();
        }
        List<HeardEngine> all = new ArrayList<>();
        for (Ship ship : SkydockClient.SHIPS.values())
            // A ship whose hull lies beyond the loops' range cannot have a heard engine, so its engines are never walked.
            if (ship.dimension.equals(mc.level.dimension()) && Math.sqrt(ship.hullWorldBounds().distanceToSqr(eye)) <= EffectMath.ENGINE_RANGE) all.addAll(state(ship).engines);
        List<HeardEngine> heard = EffectMath.loudest(all,
                engine -> eye.distanceTo(SkydockClient.SHIPS.get(engine.ship()).blockToWorld(Vec3.atCenterOf(engine.cell()))),
                engine -> SkydockClient.SHIPS.get(engine.ship()).powered);
        for (HeardEngine engine : heard) {
            Ship ship = SkydockClient.SHIPS.get(engine.ship());
            if (EffectMath.chimes(engine.kind(), ship.powered, random.nextDouble())) {
                Vec3 at = ship.blockToWorld(Vec3.atCenterOf(engine.cell()));
                mc.level.playLocalSound(at.x, at.y, at.z, SkydockSounds.ENGINE_AETHER_CHIME.get(), SoundSource.NEUTRAL,
                        CHIME_VOLUME, CHIME_PITCH + CHIME_PITCH_SPREAD * random.nextFloat(), false);
            }
        }
        EffectMath.LoopPlan<HeardEngine> plan = EffectMath.loopPlan(heard, playing);
        for (HeardEngine engine : plan.fade()) LOOPS.get(engine.ship()).get(engine).values().forEach(EngineSoundInstance::end);
        for (HeardEngine engine : plan.play()) {
            Map<String, EngineSoundInstance> layers = LOOPS.computeIfAbsent(engine.ship(), id -> new HashMap<>()).computeIfAbsent(engine, e -> new HashMap<>());
            for (String layer : EffectMath.layers(engine.kind(), engine.formed())) {
                EngineSoundInstance instance = layers.get(layer);
                // A layer that faded to silence has stopped for good, though the sound engine has not yet let it go; it is replaced at once.
                if (instance != null && !instance.isStopped()) { instance.resume(); continue; }
                Layer key = new Layer(engine, layer);
                if (RETRY.containsKey(key)) continue;
                Optional<SoundEvent> event = SkydockSounds.byId(layer);
                if (event.isEmpty()) continue;
                instance = new EngineSoundInstance(engine, layer, event.get());
                sounds.play(instance);
                // The sound engine opens a channel during play; with none free it logs a warning, so the layer waits before trying again.
                if (sounds.isActive(instance)) layers.put(layer, instance);
                else RETRY.put(key, now + RETRY_TICKS);
            }
            if (layers.isEmpty()) {
                LOOPS.get(engine.ship()).remove(engine);
                if (LOOPS.get(engine.ship()).isEmpty()) LOOPS.remove(engine.ship());
            }
        }
    }
    /** Starts the wind once the player is aboard a ship (piloting, seated or attached) and none is playing for it. */
    private static void wind(Minecraft mc) {
        if (mc.player == null) return;
        for (Ship ship : SkydockClient.SHIPS.values()) {
            if (!ship.dimension.equals(mc.level.dimension()) || !ShipTilt.aboard(mc.player, ship)) continue;
            WindSoundInstance wind = WIND.get(ship.id);
            if (wind != null && mc.getSoundManager().isActive(wind)) return;
            long now = SkydockClient.clientTick();
            Long retryAt = WIND_RETRY.get(ship.id);
            if (retryAt != null && retryAt > now) return;
            wind = new WindSoundInstance(ship.id);
            mc.getSoundManager().play(wind);
            // With no channel free the sound engine logs a warning per attempt, so the wind waits before trying again.
            if (mc.getSoundManager().isActive(wind)) { WIND.put(ship.id, wind); WIND_RETRY.remove(ship.id); }
            else WIND_RETRY.put(ship.id, now + RETRY_TICKS);
            return;
        }
    }
    /** Whether the ship's current hull still has an engine at {@code cell}; a loop whose engine is gone stops. */
    static boolean hasEngine(Ship ship, BlockPos cell) { return state(ship).engineCells.contains(cell); }

    /** The ship's effect state, its emitters rebuilt only when the hull changes (a new revision or a newly installed copy). */
    private static State state(Ship ship) {
        State state = STATES.computeIfAbsent(ship.id, id -> new State());
        if (state.emitters == null || state.ship != ship || state.revision != ship.revision) {
            state.ship = ship; state.revision = ship.revision;
            state.emitters = EffectMath.emitters(ship.blocks, PARTS);
            state.sootExhausts = state.emitters.exhausts().stream().filter(p -> EffectMath.smoke(p.era()) == EffectMath.Smoke.SOOT).toList();
            state.stackSmoke = EffectMath.stackSmoke(state.emitters.eras());
            List<BlockPos> cells = ship.enginePositions();
            List<HeardEngine> engines = new ArrayList<>(cells.size());
            for (BlockPos cell : cells) {
                BlockState block = ship.state(cell);
                engines.add(new HeardEngine(ship.id, cell, PARTS.kind().apply(block), PARTS.formed().applyAsInt(block)));
            }
            state.engines = List.copyOf(engines);
            state.engineCells = Set.copyOf(cells);
        }
        return state;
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
}
