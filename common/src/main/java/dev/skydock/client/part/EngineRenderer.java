package dev.skydock.client.part;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.block.EngineKind;
import dev.skydock.block.Era;
import dev.skydock.block.SkydockParticles;
import dev.skydock.block.SkydockSounds;
import dev.skydock.client.ClientShipState;
import dev.skydock.client.EffectMath;
import dev.skydock.client.ParticleBudget;
import dev.skydock.client.PartContext;
import dev.skydock.client.ShipPartRenderer;
import dev.skydock.client.SkydockClient;
import dev.skydock.engine.EngineControllerBlock;
import dev.skydock.engine.EngineDesign;
import dev.skydock.engine.EnginePieces;
import dev.skydock.engine.EngineShape;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Telegraph;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A formed engine's moving and glowing pieces, its sound cues and its smoke, drawn from its controller cell aboard and in the world.
 * The crank turns with the drive ({@link EngineMotion}); each rig piece is drawn in engine pixels after the controller's facing turn;
 * glow pieces draw full-bright, tinted per era each frame. Cues and particles go at most once per client tick per controller, the
 * particles through {@link ParticleBudget}; of the one-shots offered in a tick by engines within {@link EffectMath#ENGINE_RANGE}
 * blocks, the {@value #MAX_CUES} nearest play at the start of the next tick.
 * <p>
 * Lit and running: in the world, the controller's {@code LIT}; aboard, the ship's fuel endurance and POWERED from the pose packet,
 * which every client receives live (the hull's block state and the block entity's own flag are only as fresh as the last hull send).
 */
public final class EngineRenderer implements ShipPartRenderer {
    static final int FULL_BRIGHT = 0xF000F0, MAX_CUES = 4;
    /** Safety valve gap at FLANK, ticks; a discharge's chance per tick at FLANK (a mean of four seconds). */
    static final int VALVE_MIN = 120, VALVE_SPREAD = 80, DISCHARGE_ODDS = 80;
    private static final double PUSH = .05, LIFT = .02, JITTER = .05;
    private static final Quaternionf[] TURNS = new Quaternionf[4];
    private static final Map<EngineDesign, Integer> REACH = new IdentityHashMap<>();
    static {
        for (Direction d : Direction.Plane.HORIZONTAL) TURNS[d.get2DDataValue()] = EngineMotion.facingTurn(d);
        for (EngineDesign d : EngineDesign.ALL) REACH.put(d, EngineMotion.reach(EngineShape.of(d)));
    }
    private static final Map<UUID, Aboard> ABOARD = ClientShipState.map();
    /** World controllers, keyed by their block entity's own position, so an entry goes with its block entity. */
    private static final Map<BlockPos, Engine> WORLD = new WeakHashMap<>();
    /** A one-shot to play, in the world. */
    private record Cue(double x, double y, double z, SoundEvent sound, float volume, float pitch) {}
    private static final NearestCues<Cue> CUES = new NearestCues<>(MAX_CUES);
    private static final java.util.function.Consumer<Cue> PLAY = cue -> {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused()) mc.level.playLocalSound(cue.x, cue.y, cue.z, cue.sound, SoundSource.NEUTRAL, cue.volume, cue.pitch, false);
    };
    /** One ship's engine states, pruned of cells that no longer hold a formed controller whenever its hull changes. */
    private static final class Aboard {
        final Map<BlockPos, Engine> engines = new HashMap<>();
        Ship ship;
        int revision;
    }

    /** Whether a formed engine shows lit: fuelled or running. In the world {@code fuelled} is its controller's {@code LIT}. */
    static boolean lit(boolean fuelled, boolean powered) { return fuelled || powered; }

    /** Whether the formed engines aboard {@code ship} show lit, from its drive data; aboard, a controller's {@code LIT} stays as it was launched. */
    public static boolean litAboard(dev.skydock.ship.Ship ship) {
        return lit(dev.skydock.ship.DriveTelemetry.fuelled(ship.endurance), ship.powered);
    }

    @Override public double reach(BlockState state) {
        EngineDesign design = EngineControllerBlock.design(state);
        return design == null ? 0 : REACH.get(design);
    }

    @Override public void render(PartContext context, PoseStack poses, MultiBufferSource buffers) {
        EngineDesign design = EngineControllerBlock.design(context.state());
        if (design == null) return;
        Direction facing = context.state().getValue(EngineControllerBlock.FACING);
        Engine e = engine(context);
        e.ensure(design, facing);
        boolean lit = lit(context.fuelled(), context.powered());
        boolean flank = context.powered() && context.telegraph() == Telegraph.FLANK && (context.ship() == null || !context.ship().cruise);
        advance(e, context, lit, flank);
        long tick = SkydockClient.clientTick();
        if (tick != e.tick) {
            e.tick = tick;
            CUES.roll(tick, PLAY);
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                ShipPose pose = context.ship() == null ? null : context.ship().previousPose.interpolate(context.ship().pose, context.partialTick());
                cues(mc, e, context, pose, lit, flank, tick);
                if (lit) particles(mc, e, context, pose, flank, tick);
            }
        }
        draw(e, context, poses, buffers, EngineMotion.brightness(lit, context.powered(), context.output()));
    }

    /** Moves the crank on by the frame's time, counting the chuff and clank marks it passed. */
    private static void advance(Engine e, PartContext context, boolean lit, boolean flank) {
        double now = context.time();
        if (!Double.isNaN(e.time)) {
            double dt = Math.clamp((now - e.time) / 20, 0, .25);
            e.revs = EngineMotion.approach(e.revs, EngineMotion.targetRevs(lit, context.powered(), context.output(), flank), dt);
            double before = e.turns;
            e.turns += e.revs * dt;
            e.chuffs += EngineMotion.crossings(before, e.turns, e.rig.chuffs());
            e.clanks += EngineMotion.crossings(before, e.turns, 1);
            if (e.turns >= EngineMotion.WRAP || e.turns < 0) e.turns -= Math.floor(e.turns / EngineMotion.WRAP) * EngineMotion.WRAP;
            double pulseRate = context.powered() ? Math.max(.25, Math.min(1, Math.abs(context.output()))) : .25;
            e.pulse += dt * pulseRate;
            e.pulse -= Math.floor(e.pulse);
        }
        e.time = now;
    }

    private static void draw(Engine e, PartContext context, PoseStack poses, MultiBufferSource buffers, double brightness) {
        double seconds = context.time() / 20;
        e.shade.base = (float) (brightness * switch (e.design.era()) {
            case STEAM -> .85 + .15 * EngineMotion.noise(seconds * 3, context.cell().hashCode());
            case TURBINE -> .95 + .05 * Math.sin(seconds * 2.1);
            case AETHER -> 1;
        });
        e.shade.pulse = (float) e.pulse;
        poses.pushPose();
        poses.translate(.5, 0, .5); poses.mulPose(TURNS[e.facing.get2DDataValue()]); poses.translate(-.5, 0, -.5);
        poses.scale(1 / 16f, 1 / 16f, 1 / 16f);
        List<EngineMotion.Piece> pieces = e.rig.pieces();
        for (int i = 0; i < pieces.size(); i++) {
            EngineMotion.Piece piece = pieces.get(i);
            poses.pushPose();
            EngineMotion.move(poses, piece, e.rig, e.turns);
            poses.translate(piece.origin().x, piece.origin().y, piece.origin().z);
            poses.scale(16 * piece.scale(), 16 * piece.scale(), 16 * piece.scale());
            if (e.bodies[i] != null) PieceBuffers.draw(context, e.bodies[i], poses, buffers);
            if (e.glows[i] != null) glow(e, context, e.glows[i], piece.origin(), piece.scale(), poses, buffers);
            poses.popPose();
        }
        EngineMotion.Glow glow = e.rig.glow();
        if (glow != null && e.glow != null) {
            poses.pushPose();
            poses.translate(glow.origin().x, glow.origin().y, glow.origin().z);
            poses.scale(16 * glow.scale(), 16 * glow.scale(), 16 * glow.scale());
            glow(e, context, e.glow, glow.origin(), glow.scale(), poses, buffers);
            poses.popPose();
        }
        poses.popPose();
    }
    /** A glow piece: full-bright and tinted while lit; dark, it takes the cell's light like any other piece. */
    private static void glow(Engine e, PartContext context, BlockState piece, Vector3f origin, float scale, PoseStack poses, MultiBufferSource buffers) {
        if (e.shade.base <= 0) { PieceBuffers.draw(context, piece, poses, buffers); return; }
        e.shade.originX = origin.x; e.shade.scale16 = 16 * scale;
        PieceQuads.draw(piece, poses, buffers, FULL_BRIGHT, e.shade);
    }

    /** The era's one-shots for this tick: chuffs and the rod clank, the safety valve at FLANK, spool and charge on POWERED, discharges at FLANK. */
    private static void cues(Minecraft mc, Engine e, PartContext context, ShipPose pose, boolean lit, boolean flank, long tick) {
        boolean powered = context.powered(), rose = e.known && powered && !e.powered, fell = e.known && !powered && e.powered;
        e.powered = powered; e.known = true;
        int chuffs = e.chuffs, clanks = e.clanks;
        e.chuffs = 0; e.clanks = 0;
        if (!flank) e.nextValve = -1;
        if (mc.isPaused() || context.distance() > EffectMath.ENGINE_RANGE) return;
        RandomSource random = mc.level.random;
        Vec3 at = world(context, pose, .5, .5, .5);
        float strength = (float) Math.min(1, Math.abs(e.revs) / EngineMotion.FLANK);
        switch (e.design.era()) {
            case STEAM -> {
                if (lit && chuffs > 0) cue(mc, at, SkydockSounds.ENGINE_STEAM_CHUFF.get(), .5f + .5f * strength, .9f + .2f * random.nextFloat(), tick, context.distance());
                if (lit && clanks > 0 && e.design.kind() == EngineKind.STEAM_MEDIUM) cue(mc, at, SkydockSounds.ENGINE_STEAM_ROD_CLANK.get(), .6f, .95f + .1f * random.nextFloat(), tick, context.distance());
                if (flank) {
                    if (e.nextValve < 0) e.nextValve = tick + VALVE_MIN + random.nextInt(VALVE_SPREAD + 1);
                    else if (tick >= e.nextValve) {
                        cue(mc, at, SkydockSounds.ENGINE_STEAM_SAFETY_VALVE.get(), .8f, 1, tick, context.distance());
                        e.nextValve = tick + VALVE_MIN + random.nextInt(VALVE_SPREAD + 1);
                    }
                }
            }
            case TURBINE -> {
                if (rose) cue(mc, at, SkydockSounds.ENGINE_TURBINE_SPOOL_UP.get(), 1, 1, tick, context.distance());
                if (fell) cue(mc, at, SkydockSounds.ENGINE_TURBINE_SPOOL_DOWN.get(), 1, 1, tick, context.distance());
            }
            case AETHER -> {
                if (rose) cue(mc, at, SkydockSounds.ENGINE_AETHER_CHARGE_UP.get(), 1, 1, tick, context.distance());
                if (flank && random.nextInt(DISCHARGE_ODDS) == 0) cue(mc, at, SkydockSounds.ENGINE_AETHER_DISCHARGE.get(), .8f, .9f + .2f * random.nextFloat(), tick, context.distance());
            }
        }
    }
    /** Offers a one-shot at {@code distance} blocks from the camera; only the tick's nearest {@value #MAX_CUES} play. */
    private static void cue(Minecraft mc, Vec3 at, SoundEvent sound, float volume, float pitch, long tick, double distance) {
        CUES.offer(tick, new Cue(at.x, at.y, at.z, sound, volume, pitch), distance, PLAY);
    }

    /** Each emitter's particles for this tick, at {@code 20 × rate × (0.2 + 0.8 × |output|)} a second, and large smoke from the stacks at FLANK. */
    private static void particles(Minecraft mc, Engine e, PartContext context, ShipPose pose, boolean flank, long tick) {
        ParticleStatus setting = mc.options.particles().get();
        boolean paused = mc.isPaused();
        RandomSource random = mc.level.random;
        double scale = .2 + .8 * Math.min(1, Math.abs(context.output()));
        List<EngineMotion.Emitter> emitters = e.rig.emitters();
        for (int i = 0; i < emitters.size(); i++) {
            int n = e.paces[i].emit(tick, 20 * emitters.get(i).rate() * scale, context.distance(), setting, paused);
            for (int k = 0; k < n; k++) spawn(mc, random, context, pose, e, i, e.particles[i], emitters.get(i).kind());
        }
        if (flank && e.smokes.length > 0) {
            int n = e.large.emit(tick, EffectMath.LARGE_SMOKE_RATE * e.smokes.length, context.distance(), setting, paused);
            for (int k = 0; k < n; k++) spawn(mc, random, context, pose, e, e.smokes[random.nextInt(e.smokes.length)], ParticleTypes.LARGE_SMOKE, "smoke");
        }
    }
    private static void spawn(Minecraft mc, RandomSource random, PartContext context, ShipPose pose, Engine e, int i, ParticleOptions type, String kind) {
        Vector3f p = e.at[i], d = e.dir[i];
        double rise = kind.equals("smoke") ? e.rise(i, context) : 0;
        Vec3 at = world(context, pose, p.x + (random.nextDouble() - .5) * JITTER, p.y + rise + (random.nextDouble() - .5) * JITTER, p.z + (random.nextDouble() - .5) * JITTER);
        Vec3 dir = new Vec3(d.x, d.y, d.z);
        if (pose != null) dir = ShipPose.rotate(dir, pose.yaw());
        Vec3 v = switch (kind) {
            case "smoke", "steam" -> dir.scale(PUSH).add(0, LIFT, 0);
            case "spark" -> dir.scale(.03);
            case "mote" -> dir.scale(.02);
            // A portal particle starts at its position plus its speed and flies in to its position: drawn into the breech.
            case "draw" -> new Vec3(random.nextDouble() - .5, random.nextDouble() - .5, random.nextDouble() - .5);
            default -> Vec3.ZERO;
        };
        mc.particleEngine.createParticle(type, at.x, at.y, at.z, v.x, v.y, v.z);
    }
    /** A point given in blocks from the controller cell's lower north-west corner, in the world: through the ship's drawn pose aboard. */
    private static Vec3 world(PartContext context, ShipPose pose, double x, double y, double z) {
        BlockPos cell = context.cell();
        Vec3 local = new Vec3(cell.getX() + x, cell.getY() + y, cell.getZ() + z);
        if (pose == null) return local;
        Ship ship = context.ship();
        return pose.toWorld(local.subtract(ship.center()));
    }

    private static Engine engine(PartContext context) {
        if (context.ship() == null) return WORLD.computeIfAbsent(context.cell(), k -> new Engine());
        Ship ship = context.ship();
        Aboard aboard = ABOARD.computeIfAbsent(ship.id, k -> new Aboard());
        if (aboard.ship != ship || aboard.revision != ship.revision) {
            aboard.ship = ship; aboard.revision = ship.revision;
            // An engine unformed, broken or gone from the hull leaves no state behind.
            aboard.engines.keySet().removeIf(cell -> EngineControllerBlock.design(ship.state(cell)) == null);
        }
        return aboard.engines.computeIfAbsent(context.cell(), k -> new Engine());
    }

    /** One controller's motion and effects state; its piece states, emitter points and paces are rebuilt when its design or facing changes. */
    private static final class Engine {
        EngineDesign design;
        Direction facing;
        EngineMotion.Rig rig;
        BlockState[] bodies, glows;
        BlockState glow;
        /** Emitter points (blocks from the controller cell's corner) and directions, turned to the facing; the smoke emitters' indices. */
        Vector3f[] at, dir;
        ParticleOptions[] particles;
        int[] smokes;
        ParticleBudget.Pace[] paces;
        final ParticleBudget.Pace large = new ParticleBudget.Pace();
        final Shade shade = new Shade();
        double revs, turns, pulse, time = Double.NaN;
        long tick = Long.MIN_VALUE, nextValve = -1;
        int chuffs, clanks;
        boolean powered, known;
        /** Aboard, each emitter's lift up its uptake to the funnel mouth (EffectMath.uptakeRise), for the hull revision it was read at. */
        int[] rises;
        Ship riseShip;
        int riseRevision;

        /** Blocks emitter {@code i}'s smoke rises up its uptake before it shows: aboard, to the funnel mouth; in the world, none. */
        int rise(int i, PartContext context) {
            Ship ship = context.ship();
            if (ship == null) return 0;
            if (rises == null || riseShip != ship || riseRevision != ship.revision) {
                rises = new int[at.length]; riseShip = ship; riseRevision = ship.revision;
                java.util.Arrays.fill(rises, -1);
            }
            if (rises[i] < 0) {
                BlockPos cell = context.cell().offset((int) Math.floor(at[i].x), (int) Math.floor(at[i].y), (int) Math.floor(at[i].z));
                rises[i] = EffectMath.uptakeRise(q -> !ship.state(q).isAir(), cell);
            }
            return rises[i];
        }

        void ensure(EngineDesign design, Direction facing) {
            if (design == this.design && facing == this.facing) return;
            this.design = design; this.facing = facing; rises = null;
            rig = EngineMotion.rig(design.id());
            List<EngineMotion.Piece> pieces = rig.pieces();
            bodies = new BlockState[pieces.size()]; glows = new BlockState[pieces.size()];
            for (int i = 0; i < pieces.size(); i++) {
                EngineMotion.Piece piece = pieces.get(i);
                if (piece.body()) bodies[i] = EnginePieces.get(design.id(), piece.id()).defaultBlockState();
                if (piece.glow()) glows[i] = EnginePieces.get(design.id(), piece.id() + "_glow").defaultBlockState();
            }
            glow = rig.glow() == null ? null : EnginePieces.get(design.id(), "glow").defaultBlockState();
            List<EngineMotion.Emitter> emitters = rig.emitters();
            Quaternionf turn = TURNS[facing.get2DDataValue()];
            at = new Vector3f[emitters.size()]; dir = new Vector3f[emitters.size()];
            particles = new ParticleOptions[emitters.size()]; paces = new ParticleBudget.Pace[emitters.size()];
            int smokeCount = 0;
            shade.barrel = false;
            float muzzle = Float.NaN, breech = Float.NaN;
            for (int i = 0; i < emitters.size(); i++) {
                EngineMotion.Emitter m = emitters.get(i);
                at[i] = turn.transform(new Vector3f(m.at()).div(16).sub(.5f, 0, .5f)).add(.5f, 0, .5f);
                dir[i] = turn.transform(new Vector3f(m.dir()));
                particles[i] = particle(m.kind());
                paces[i] = new ParticleBudget.Pace();
                if (m.kind().equals("smoke")) smokeCount++;
                if (m.name().equals("muzzle")) muzzle = m.at().x;
                if (m.name().equals("breech")) breech = m.at().x;
            }
            smokes = new int[smokeCount];
            for (int i = 0, k = 0; i < emitters.size(); i++) if (emitters.get(i).kind().equals("smoke")) smokes[k++] = i;
            if (design.era() == Era.AETHER && !Float.isNaN(muzzle) && !Float.isNaN(breech) && muzzle != breech) {
                shade.barrel = true; shade.muzzle = muzzle; shade.breech = breech;
            }
        }
    }
    /** The kind's particle: smoke soot, steam puffs, aether sparks, lava drips, end-rod motes, portal draw. */
    static ParticleOptions particle(String kind) {
        return switch (kind) {
            case "smoke" -> SkydockParticles.SOOT_PUFF.get();
            case "steam" -> SkydockParticles.STEAM_PUFF.get();
            case "spark" -> SkydockParticles.AETHER_SPARK.get();
            case "drip" -> ParticleTypes.DRIPPING_DRIPSTONE_LAVA;
            case "mote" -> ParticleTypes.END_ROD;
            default -> ParticleTypes.PORTAL;
        };
    }

    /**
     * A glow's brightness at a vertex: the frame's era tint, and for the aether a pulse running down the barrel from the muzzle to the
     * breech. Model x maps to engine pixels as {@code originX + scale16 × x}.
     */
    private static final class Shade implements PieceQuads.Shade {
        float base, pulse, originX, scale16, muzzle, breech;
        boolean barrel;
        @Override public float at(float x, float y, float z) {
            if (!barrel) return base;
            float u = (muzzle - (originX + scale16 * x)) / (muzzle - breech), d = (u - pulse) / .12f;
            return base * (.7f + .3f * (float) Math.exp(-d * d));
        }
    }
}
