package dev.skydock.client;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import dev.skydock.data.MassTable;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipBlockView;
import dev.skydock.ship.ShipCollision;
import dev.skydock.ship.ShipDamage;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.Touchdown;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The pilot's collision look-ahead: where the hull would first touch terrain or another ship within the next second and a
 * half if it held its velocity and turn, and how hard. Computed on the client from the hulls it already holds; a damaging
 * forecast rings a two-beep chime once.
 */
public final class CollisionForecast {
    /** Samples of {@link #STEP_TICKS} ticks each; recomputed every {@link #PERIOD} ticks; at most {@link #BUDGET} box tests per sample. */
    public static final int SAMPLES = 6, STEP_TICKS = 5, PERIOD = 4, BUDGET = 2000;
    /** Quiet forecasts in a row (a second at {@link #PERIOD}) before the chime may ring again; the most contacts outlined. */
    public static final int REARM = 5, MAX_OUTLINES = 256;
    /** Blocks per second below which nothing is forecast or warned. */
    public static final double QUIET_BELOW = 1.0;
    private static final double DEFLATE = 1e-5, LEADING = 1e-6;
    private static final int SECOND_BEEP = 3;
    /** Halvings of the struck sample's quarter second that find when the hull first touches: 5 ticks / 2^5, under a hundredth of a second. */
    static final int REFINE = 5;

    public record Contact(BlockPos cell, double impactSpeed, boolean skidTouchdown) {}
    public record Forecast(List<Contact> contacts, double seconds, boolean againstShip) {}
    public record Warning(String key, String seconds, boolean red) {}
    /** The world as the forecast sees it: a cheap test for any solid ground near an area, then exact box tests. */
    interface Probe { boolean solidNear(AABB area); boolean collides(AABB box); }
    /** A surface collision box (pivot-relative) with its cell and the cell's exposed faces, bit {@code 1 << Direction.ordinal()}. */
    record Face(BlockPos cell, AABB box, int exposedFaces) {}
    private record Faces(Ship ship, int revision, List<Face> faces) {}

    private static final Map<UUID, Forecast> LATEST = ClientShipState.map();
    /** The client tick each latest forecast was made, so its seconds count down between forecasts. */
    private static final Map<UUID, Long> MADE = ClientShipState.map();
    private static final Map<UUID, Faces> FACES = ClientShipState.map();
    private static final ChimeGate GATE = new ChimeGate();
    private static double syncedMinSpeed = Double.NaN;
    private static int secondBeepIn;
    private CollisionForecast() {}

    /**
     * The pilot's latest forecast, empty when nothing is ahead or the ship is not the one piloted. Its seconds are counted from now:
     * the ticks since it was made come off.
     */
    public static Optional<Forecast> latest(UUID ship) {
        Forecast f = LATEST.get(ship);
        if (f == null) return Optional.empty();
        return Optional.of(aged(f, SkydockClient.clientTick() - MADE.getOrDefault(ship, SkydockClient.clientTick())));
    }
    /** {@code forecast} {@code ticks} later: the same contacts, that much sooner, never below zero. */
    static Forecast aged(Forecast forecast, long ticks) {
        return new Forecast(forecast.contacts(), Math.max(0, forecast.seconds() - Math.max(0, ticks) / 20.0), forecast.againstShip());
    }

    public static void tick(Minecraft mc) {
        Ship ship = SkydockClient.piloted();
        if (ship == null || mc.level == null || !ship.dimension.equals(mc.level.dimension())) {
            LATEST.clear(); MADE.clear(); GATE.reset(); secondBeepIn = 0; return;
        }
        if (secondBeepIn > 0 && --secondBeepIn == 0) chime(mc);
        if (SkydockClient.clientTick() % PERIOD != 0) return;
        LATEST.keySet().removeIf(id -> !id.equals(ship.id)); MADE.keySet().retainAll(LATEST.keySet());
        double speed = impactSpeed(ship.velocity, ship.yawVelocity, hullRadius(ship));
        Optional<Forecast> forecast = Optional.empty();
        if (speed >= QUIET_BELOW) {
            List<Ship> others = SkydockClient.SHIPS.values().stream().filter(s -> s != ship && s.dimension.equals(ship.dimension)).toList();
            // From the newest server poses: the drawn poses trail them by up to twelve ticks, which would make every warning that much late.
            forecast = forecast(ship, SkydockClient.latestPose(ship), ship.velocity, ship.yawVelocity, probe(mc), others, SkydockClient::latestPose,
                    s -> s.is(SkydockBlocks.SKIDS), BUDGET);
        }
        // A slow or clear ship drops its last forecast, so no stale outline or alert lingers.
        forecast.ifPresentOrElse(f -> { LATEST.put(ship.id, f); MADE.put(ship.id, SkydockClient.clientTick()); }, () -> { LATEST.remove(ship.id); MADE.remove(ship.id); });
        boolean red = forecast.map(f -> warns(f, speed) && red(f, minSpeed())).orElse(false);
        if (GATE.update(red)) { chime(mc); secondBeepIn = SECOND_BEEP; }
    }
    private static void chime(Minecraft mc) { mc.getSoundManager().play(SimpleSoundInstance.forUI(SkydockSounds.COLLISION_CHIME.get(), 1f, 1f)); }
    /** Chunk sections are checked for any non-air block first, as ship physics does; unloaded chunks count as air. */
    private static Probe probe(Minecraft mc) {
        var level = mc.level;
        return new Probe() {
            @Override public boolean solidNear(AABB area) {
                int minSection = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(area.minY)));
                int maxSection = Math.min(level.getMaxSection() - 1, SectionPos.blockToSectionCoord(Mth.floor(area.maxY)));
                for (int x = SectionPos.blockToSectionCoord(Mth.floor(area.minX)); x <= SectionPos.blockToSectionCoord(Mth.floor(area.maxX)); x++)
                    for (int z = SectionPos.blockToSectionCoord(Mth.floor(area.minZ)); z <= SectionPos.blockToSectionCoord(Mth.floor(area.maxZ)); z++) {
                        LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                        if (chunk == null) continue;
                        for (int y = minSection; y <= maxSection; y++)
                            if (!chunk.getSection(chunk.getSectionIndexFromSectionY(y)).hasOnlyAir()) return true;
                    }
                return false;
            }
            @Override public boolean collides(AABB box) { return level.getBlockCollisions(null, box).iterator().hasNext(); }
        };
    }

    /** The poses {@code stepTicks} apart for {@code samples} steps, holding the velocity (blocks/tick) and turn (degrees/tick). */
    static List<ShipPose> poses(ShipPose pose, Vec3 velocity, double yawRate, int samples, int stepTicks) {
        List<ShipPose> result = new ArrayList<>(samples);
        for (int k = 1; k <= samples; k++) result.add(at(pose, velocity, yawRate, (double) k * stepTicks));
        return result;
    }
    /** {@code pose} after {@code ticks}, holding the velocity (blocks/tick) and turn (degrees/tick). */
    static ShipPose at(ShipPose pose, Vec3 velocity, double yawRate, double ticks) {
        return new ShipPose(pose.x() + velocity.x * ticks, pose.y() + velocity.y * ticks, pose.z() + velocity.z * ticks, pose.yaw() + yawRate * ticks);
    }

    /** {@link #forecast(Ship, ShipPose, Vec3, double, Probe, List, Function, Predicate, int)} from the ships' own poses. */
    static Optional<Forecast> forecast(Ship ship, Vec3 velocity, double yawRate, Probe probe, List<Ship> others, Predicate<BlockState> skid, int budget) {
        return forecast(ship, ship.pose, velocity, yawRate, probe, others, s -> s.pose, skid, budget);
    }
    /**
     * The first sample at which a leading surface box, swept from the previous sample, meets terrain or another ship's hull, with
     * the time of first touch found within that sample. {@code ship} starts at {@code start}; {@code others} may include
     * {@code ship}, which is skipped by id; each other ship starts at {@code poseOf} and is extrapolated by its own motion.
     */
    static Optional<Forecast> forecast(Ship ship, ShipPose start, Vec3 velocity, double yawRate, Probe probe, List<Ship> others,
                                       Function<Ship, ShipPose> poseOf, Predicate<BlockState> skid, int budget) {
        List<Face> faces = faces(ship);
        List<ShipPose> poses = poses(start, velocity, yawRate, SAMPLES, STEP_TICKS);
        List<Ship> obstacles = others.stream().filter(o -> !o.id.equals(ship.id)).toList();
        List<ShipPose> otherStarts = obstacles.stream().map(poseOf).toList();
        List<List<ShipPose>> otherPoses = new ArrayList<>(obstacles.size());
        for (int i = 0; i < obstacles.size(); i++) { Ship o = obstacles.get(i); otherPoses.add(poses(otherStarts.get(i), o.velocity, o.yawVelocity, SAMPLES, STEP_TICKS)); }
        double omega = Math.toRadians(yawRate), speed = impactSpeed(velocity, yawRate, hullRadius(ship));
        AABB hull = ship.hullBounds();
        for (int k = 1; k <= SAMPLES; k++) {
            ShipPose previous = k == 1 ? start : poses.get(k - 2), pose = poses.get(k - 1);
            ShipPose.Transform from = previous.transform(), to = pose.transform();
            AABB swept = to.toWorld(hull).minmax(from.toWorld(hull));
            boolean terrain = probe.solidNear(swept);
            List<Integer> near = new ArrayList<>();
            for (int i = 0; i < obstacles.size(); i++) {
                Ship other = obstacles.get(i); ShipPose at = otherPoses.get(i).get(k - 1);
                if (at.transform().toWorld(other.hullBounds()).inflate(.05).intersects(swept)) near.add(i);
            }
            if (!terrain && near.isEmpty()) continue;
            Vec3 motion = ShipPose.rotate(velocity, -pose.yaw());
            List<Face> leading = new ArrayList<>();
            for (Face face : faces) {
                Vec3 c = face.box().getCenter();
                if (leading(face.exposedFaces(), motion.add(-omega * c.z, 0, omega * c.x))) leading.add(face);
            }
            if (leading.isEmpty()) continue;
            if (leading.size() > budget) {
                // The turn adds nothing to a centre's projection on its own motion, so the translation alone orders them.
                leading.sort(Comparator.comparingDouble((Face face) -> face.box().getCenter().dot(motion)).reversed());
                leading = leading.subList(0, budget);
            }
            Map<BlockPos, Boolean> struck = new LinkedHashMap<>();
            List<Face> tested = new ArrayList<>();
            int used = 0;
            for (Face face : leading) {
                if (used >= budget) break;
                tested.add(face);
                AABB box = to.toWorld(face.box()).minmax(from.toWorld(face.box())).deflate(DEFLATE);
                if (terrain) { used++; if (probe.collides(box)) struck.putIfAbsent(face.cell(), false); }
                for (int i : near) {
                    if (used >= budget) break;
                    used++;
                    if (!ShipCollision.hullShapes(obstacles.get(i), otherPoses.get(i).get(k - 1), box).isEmpty()) struck.put(face.cell(), true);
                }
            }
            if (struck.isEmpty()) continue;
            boolean againstShip = struck.containsValue(true);
            // The turn counts toward a skid landing's horizontal speed as the server counts it, by the arc the hull's corners sweep.
            double down = Math.abs(velocity.y) * 20, across = (velocity.horizontalDistance() + ShipDamage.turnArc(yawRate, hullRadius(ship))) * 20;
            List<Contact> contacts = new ArrayList<>(struck.size());
            for (BlockPos cell : struck.keySet())
                contacts.add(new Contact(cell, speed, Touchdown.touchdown(List.of(ship.state(cell)), skid, down, across, againstShip)));
            // The struck faces alone, swept from the sample's start for ever less time: the earliest touch, not the sample's end.
            List<Face> striking = tested.stream().filter(face -> struck.containsKey(face.cell())).toList();
            double lo = (k - 1) * STEP_TICKS, hi = k * STEP_TICKS;
            for (int step = 0; step < REFINE; step++) {
                double mid = (lo + hi) / 2;
                ShipPose.Transform end = at(start, velocity, yawRate, mid).transform();
                boolean touches = false;
                for (Face face : striking) {
                    AABB box = end.toWorld(face.box()).minmax(from.toWorld(face.box())).deflate(DEFLATE);
                    if (terrain && probe.collides(box)) { touches = true; break; }
                    for (int i : near) {
                        Ship other = obstacles.get(i);
                        if (!ShipCollision.hullShapes(other, at(otherStarts.get(i), other.velocity, other.yawVelocity, mid), box).isEmpty()) { touches = true; break; }
                    }
                    if (touches) break;
                }
                if (touches) hi = mid; else lo = mid;
            }
            return Optional.of(new Forecast(List.copyOf(contacts), hi / 20.0, againstShip));
        }
        return Optional.empty();
    }

    /** Every surface collision box with its cell's exposed faces, cached on the hull's revision. */
    static List<Face> faces(Ship ship) {
        Faces cached = FACES.get(ship.id);
        if (cached != null && cached.ship() == ship && cached.revision() == ship.revision) return cached.faces();
        Map<BlockPos, Integer> exposed = new HashMap<>();
        List<Face> faces = new ArrayList<>();
        for (Ship.Surface surface : ship.surfaceCollisionBoxes())
            faces.add(new Face(surface.cell(), surface.box(), exposed.computeIfAbsent(surface.cell(), cell -> exposedFaces(ship, cell))));
        List<Face> result = List.copyOf(faces);
        FACES.put(ship.id, new Faces(ship, ship.revision, result));
        return result;
    }
    /** Bit {@code 1 << Direction.ordinal()} for each side whose neighbour is not a full collision block, the rule of {@link Ship#surfaceCollisionBoxes()}. */
    static int exposedFaces(Ship ship, BlockPos cell) {
        ShipBlockView view = new ShipBlockView(ship);
        int bits = 0;
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = cell.relative(direction);
            if (!ship.state(neighbor).isCollisionShapeFullBlock(view, neighbor)) bits |= 1 << direction.ordinal();
        }
        return bits;
    }
    /** Whether some exposed face points along the cell's local motion. */
    static boolean leading(int exposedFaces, Vec3 localMotion) {
        for (Direction direction : Direction.values())
            if ((exposedFaces & 1 << direction.ordinal()) != 0
                    && direction.getStepX() * localMotion.x + direction.getStepY() * localMotion.y + direction.getStepZ() * localMotion.z > LEADING) return true;
        return false;
    }
    /** Blocks per second, as crash damage judges an impact: the speed plus the turn at the hull radius. */
    static double impactSpeed(Vec3 velocity, double yawRate, double radius) { return ShipDamage.impactSpeed(velocity, yawRate, radius); }
    /** The horizontal reach of the hull's corners from the pivot, as crash damage and physics take it. */
    static double hullRadius(Ship ship) { return ShipDamage.hullRadius(ship); }
    /** A forecast warns at {@link #QUIET_BELOW} or faster, unless every contact is a skid touchdown. */
    static boolean warns(Forecast forecast, double speedBps) {
        return speedBps >= QUIET_BELOW && !forecast.contacts().isEmpty() && !forecast.contacts().stream().allMatch(Contact::skidTouchdown);
    }
    /** Red when some contact is faster than the collision speed, so blocks would break. */
    static boolean red(Forecast forecast, double minSpeed) {
        return forecast.contacts().stream().anyMatch(c -> c.impactSpeed() > minSpeed);
    }
    static Optional<Warning> warning(Optional<Forecast> forecast, double speedBps, double minSpeed) {
        if (forecast.isEmpty() || !warns(forecast.get(), speedBps)) return Optional.empty();
        Forecast f = forecast.get();
        return Optional.of(new Warning(f.againstShip() ? "hud.skydock.alert_ship" : "hud.skydock.alert_terrain",
                String.format(Locale.ROOT, "%.1f", f.seconds()), red(f, minSpeed)));
    }
    /** The server's collision speed once a manifest brought it, else this side's rules. */
    static double minSpeed() {
        return Double.isFinite(syncedMinSpeed) && syncedMinSpeed > 0 ? syncedMinSpeed : MassTable.collision().minSpeed();
    }
    /** NaN forgets the server's speed. */
    static void syncMinSpeed(double minSpeed) { syncedMinSpeed = minSpeed; }

    /** Rings on the first red forecast, then only after {@link #REARM} quiet forecasts in a row. */
    static final class ChimeGate {
        private boolean armed = true;
        private int quiet;
        boolean update(boolean red) {
            if (!red) { if (++quiet >= REARM) armed = true; return false; }
            quiet = 0;
            if (!armed) return false;
            armed = false;
            return true;
        }
        void reset() { armed = true; quiet = 0; }
    }
}
