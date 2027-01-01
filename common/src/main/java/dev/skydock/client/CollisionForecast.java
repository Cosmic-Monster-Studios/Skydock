package dev.skydock.client;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.block.SkydockSounds;
import dev.skydock.data.MassTable;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipBlockView;
import dev.skydock.ship.ShipCollision;
import dev.skydock.ship.ShipDamage;
import dev.skydock.ship.ShipPhysics;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.TerrainScan;
import dev.skydock.ship.Touchdown;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The pilot's collision look-ahead: where the hull would first touch terrain or another ship within the next second and a
 * half if it held its velocity and turn, and how hard. Computed on the client from the hulls it already holds; a damaging
 * forecast rings a two-beep chime once.
 */
public final class CollisionForecast {
    /**
     * Samples of {@link #STEP_TICKS} ticks each; recomputed every {@link #PERIOD} ticks; about {@link #BUDGET} exact box tests per sample at most,
     * spent only on faces that could touch something.
     */
    public static final int SAMPLES = 6, STEP_TICKS = 5, PERIOD = 4, BUDGET = 3200;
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
    /** The world as the forecast sees it: three looks, each dearer than the last, that rule out a hull or most of it, then exact box tests. */
    interface Probe {
        /** Whether any chunk section that the area, or the block below it, reaches holds more than air. */
        boolean solidNear(AABB area);
        /** One above the highest block in the column that is not air. */
        int top(int x, int z);
        /** The blocks of an area, read once: whether one lies in a box within it or can reach into that from beside it. */
        Predicate<AABB> blocks(AABB area);
        boolean collides(AABB box);
    }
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
            forecast = forecast(ship, SkydockClient.latestPose(ship), ship.velocity, ship.yawVelocity, probe(mc.level), others, SkydockClient::latestPose,
                    s -> s.is(SkydockBlocks.LANDING_CONTACTS), s -> s.is(SkydockBlocks.SKIDS), BUDGET);
        }
        // A slow or clear ship drops its last forecast, so no stale outline or alert lingers.
        forecast.ifPresentOrElse(f -> { LATEST.put(ship.id, f); MADE.put(ship.id, SkydockClient.clientTick()); }, () -> { LATEST.remove(ship.id); MADE.remove(ship.id); });
        boolean red = forecast.map(f -> warns(f, speed) && red(f, minSpeed())).orElse(false);
        if (GATE.update(red)) { chime(mc); secondBeepIn = SECOND_BEEP; }
    }
    private static void chime(Minecraft mc) { mc.getSoundManager().play(SimpleSoundInstance.forUI(SkydockSounds.COLLISION_CHIME.get(), 1f, 1f)); }
    /** Chunk sections are checked for any non-air block first, as ship physics does, down to the block below; unloaded chunks count as air. */
    static Probe probe(Level level) {
        return new Probe() {
            @Override public boolean solidNear(AABB area) {
                int minSection = Math.max(level.getMinSection(), SectionPos.blockToSectionCoord(Mth.floor(area.minY) - 1));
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
            @Override public int top(int x, int z) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
                return chunk == null ? level.getMinBuildHeight() : chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
            }
            @Override public Predicate<AABB> blocks(AABB area) { return TerrainScan.of(level, area, false, false)::meets; }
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

    /** {@link #forecast(Ship, ShipPose, Vec3, double, Probe, List, Function, Predicate, Predicate, int)} from the ships' own poses, with nothing but skids to land on. */
    static Optional<Forecast> forecast(Ship ship, Vec3 velocity, double yawRate, Probe probe, List<Ship> others, Predicate<BlockState> skid, int budget) {
        return forecast(ship, ship.pose, velocity, yawRate, probe, others, s -> s.pose, skid, skid, budget);
    }
    /**
     * The first sample at which a leading surface box, swept from the previous sample, meets terrain or another ship's hull, with
     * the time of first touch found within that sample and the cells that touch then. {@code ship} starts at {@code start}; {@code others} may include
     * {@code ship}, which is skipped by id; each other ship starts at {@code poseOf} and is extrapolated by its own motion. {@code gear}
     * may touch the ground in a landing, {@code skid} must.
     */
    static Optional<Forecast> forecast(Ship ship, ShipPose start, Vec3 velocity, double yawRate, Probe probe, List<Ship> others,
                                       Function<Ship, ShipPose> poseOf, Predicate<BlockState> gear, Predicate<BlockState> skid, int budget) {
        List<Face> faces = faces(ship);
        List<ShipPose> poses = poses(start, velocity, yawRate, SAMPLES, STEP_TICKS);
        List<Ship> obstacles = others.stream().filter(o -> !o.id.equals(ship.id)).toList();
        List<ShipPose> otherStarts = obstacles.stream().map(poseOf).toList();
        List<List<ShipPose>> otherPoses = new ArrayList<>(obstacles.size());
        for (int i = 0; i < obstacles.size(); i++) { Ship o = obstacles.get(i); otherPoses.add(poses(otherStarts.get(i), o.velocity, o.yawVelocity, SAMPLES, STEP_TICKS)); }
        double omega = Math.toRadians(yawRate), speed = impactSpeed(velocity, yawRate, hullRadius(ship));
        AABB hull = ship.reach(), path = start.transform().toWorld(hull);
        for (ShipPose pose : poses) path = path.minmax(pose.transform().toWorld(hull));
        Tops tops = null;
        Predicate<AABB> blocks = null;
        for (int k = 1; k <= SAMPLES; k++) {
            ShipPose previous = k == 1 ? start : poses.get(k - 2), pose = poses.get(k - 1);
            ShipPose.Transform from = previous.transform(), to = pose.transform();
            AABB swept = to.toWorld(hull).minmax(from.toWorld(hull));
            boolean terrain = probe.solidNear(swept);
            if (terrain && tops == null) tops = Tops.along(path, probe);
            terrain = terrain && tops.reach(swept);
            if (terrain && blocks == null) blocks = probe.blocks(path);
            terrain = terrain && blocks.test(swept);
            List<Neighbour> near = new ArrayList<>();
            for (int i = 0; i < obstacles.size(); i++) {
                Neighbour other = Neighbour.at(i, obstacles.get(i), otherPoses.get(i).get(k - 1));
                if (other.bounds().intersects(swept)) near.add(other);
            }
            if (!terrain && near.isEmpty()) continue;
            Vec3 motion = ShipPose.rotate(velocity, -pose.yaw());
            List<Swept> reaching = new ArrayList<>();
            int tests = 0;
            for (Face face : faces) {
                Vec3 c = face.box().getCenter();
                if (!leading(face.exposedFaces(), motion.add(-omega * c.z, 0, omega * c.x))) continue;
                AABB box = to.toWorld(face.box()).minmax(from.toWorld(face.box())).deflate(DEFLATE);
                boolean ground = terrain && blocks.test(box);
                List<Neighbour> ships = near.isEmpty() ? near : near.stream().filter(other -> other.near(box)).toList();
                if (!ground && ships.isEmpty()) continue;
                Swept candidate = new Swept(face, box, ground, ships);
                reaching.add(candidate); tests += candidate.tests();
            }
            if (tests > budget) reaching = foremost(reaching, motion, omega);
            List<Face> striking = new ArrayList<>();
            int used = 0;
            for (Swept candidate : reaching) {
                if (used >= budget) break;
                used += candidate.tests();
                if (touch(candidate.box(), candidate.ground(), candidate.ships(), probe) != Touch.NOTHING) striking.add(candidate.face());
            }
            if (striking.isEmpty()) continue;
            // The struck faces alone, swept from the sample's start for ever less time: the earliest touch, not the sample's end.
            boolean solid = terrain;
            DoubleFunction<Function<Face, Touch>> until = ticks -> {
                ShipPose.Transform end = at(start, velocity, yawRate, ticks).transform();
                List<Neighbour> then = near.stream().map(n -> Neighbour.at(n.index(), n.ship(), at(otherStarts.get(n.index()), n.ship().velocity, n.ship().yawVelocity, ticks))).toList();
                return face -> touch(end.toWorld(face.box()).minmax(from.toWorld(face.box())).deflate(DEFLATE), solid, then, probe);
            };
            double lo = (k - 1) * STEP_TICKS, hi = k * STEP_TICKS;
            for (int step = 0; step < REFINE; step++) {
                double mid = (lo + hi) / 2;
                Function<Face, Touch> touch = until.apply(mid);
                if (striking.stream().anyMatch(face -> touch.apply(face) != Touch.NOTHING)) hi = mid; else lo = mid;
            }
            // The server judges what touches where it stops the ship, within one of its steps of the first touch: what she would have reached only later is no part of it.
            double arc = ShipDamage.turnArc(yawRate, hullRadius(ship)), stop = Math.min(k * STEP_TICKS, hi + ShipPhysics.STEP / (velocity.length() + arc));
            Map<BlockPos, Boolean> struck = new LinkedHashMap<>();
            for (double ticks : new double[] {hi, stop}) {
                Function<Face, Touch> touch = until.apply(ticks);
                for (Face face : striking) {
                    Touch touched = touch.apply(face);
                    if (touched != Touch.NOTHING) struck.merge(face.cell(), touched == Touch.SHIP, Boolean::logicalOr);
                }
            }
            boolean againstShip = struck.containsValue(true);
            // The turn counts toward a skid landing's horizontal speed as the server counts it, by the arc the hull's corners sweep.
            double down = Math.abs(velocity.y) * 20, across = (velocity.horizontalDistance() + arc) * 20;
            // Rope may touch with the skids, but a landing needs a skid on the ground.
            boolean onSkids = struck.keySet().stream().anyMatch(cell -> skid.test(ship.state(cell)));
            List<Contact> contacts = new ArrayList<>(struck.size());
            for (BlockPos cell : struck.keySet())
                contacts.add(new Contact(cell, speed, onSkids && Touchdown.touchdown(List.of(ship.state(cell)), gear, down, across, againstShip)));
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
    /** How high the world stands in each column a hull passes over: what is above all of it cannot touch it. */
    private record Tops(int x, int z, int width, int length, int[] heights) {
        static Tops along(AABB path, Probe probe) {
            int x = Mth.floor(path.minX) - 1, z = Mth.floor(path.minZ) - 1, width = Mth.floor(path.maxX) + 2 - x, length = Mth.floor(path.maxZ) + 2 - z;
            int[] heights = new int[width * length];
            for (int i = 0; i < heights.length; i++) heights[i] = probe.top(x + i % width, z + i / width);
            return new Tops(x, z, width, length, heights);
        }
        /** Whether anything in the box's columns or beside them reaches its underside; a block may stand as much as a whole block out of its own cell, as fences do by half. */
        boolean reach(AABB box) {
            int x0 = Math.max(0, Mth.floor(box.minX) - 1 - x), x1 = Math.min(width - 1, Mth.floor(box.maxX) + 1 - x);
            int z0 = Math.max(0, Mth.floor(box.minZ) - 1 - z), z1 = Math.min(length - 1, Mth.floor(box.maxZ) + 1 - z);
            for (int dz = z0; dz <= z1; dz++) for (int dx = x0; dx <= x1; dx++) if (heights[dz * width + dx] + 1 > box.minY) return true;
            return false;
        }
    }
    /** Another ship, where one sample finds it. */
    private record Neighbour(int index, Ship ship, ShipPose pose, ShipPose.Transform transform, AABB bounds) {
        static Neighbour at(int index, Ship ship, ShipPose pose) {
            ShipPose.Transform transform = pose.transform();
            return new Neighbour(index, ship, pose, transform, transform.toWorld(ship.hullBounds()).inflate(.05));
        }
        /** Whether {@code box} comes near enough to the hull, as it lies and is turned, to meet a cell of it. */
        boolean near(AABB box) { return bounds.intersects(box) && transform.toLocal(box).inflate(1).intersects(ship.hullBounds()); }
    }
    private enum Touch { NOTHING, TERRAIN, SHIP }
    /** What a box meets: another ship, or else the ground if {@code ground} may reach it. */
    private static Touch touch(AABB box, boolean ground, List<Neighbour> ships, Probe probe) {
        for (Neighbour other : ships) if (!ShipCollision.hullShapes(other.ship(), other.pose(), box).isEmpty()) return Touch.SHIP;
        return ground && probe.collides(box) ? Touch.TERRAIN : Touch.NOTHING;
    }
    /** A leading face with the box it sweeps in one sample, and what that box may touch. */
    private record Swept(Face face, AABB box, boolean ground, List<Neighbour> ships) { int tests() { return (ground ? 1 : 0) + ships.size(); } }
    /** A line of cells along the way one of them moves. */
    private record Row(Direction way, BlockPos line) {}
    /**
     * {@code reaching} in the order its faces are likely to strike: the furthest ahead along {@code motion}, or out along the turn of {@code omega}
     * radians a tick, goes first, and the first face of every row of cells along its own way before the second of any. What stands behind another
     * part of the hull strikes after it, while a wing tip far behind the bow strikes what the bow passes by.
     */
    private static List<Swept> foremost(List<Swept> reaching, Vec3 motion, double omega) {
        Map<Swept, Double> reach = new IdentityHashMap<>();
        for (Swept swept : reaching) { Vec3 c = swept.face().box().getCenter(); reach.put(swept, c.dot(motion) + Math.abs(omega) * (c.x * c.x + c.z * c.z)); }
        List<Swept> first = new ArrayList<>(reaching.size()), behind = new ArrayList<>();
        Set<Row> rows = new HashSet<>();
        for (Swept swept : reaching.stream().sorted(Comparator.comparingDouble((Swept s) -> reach.get(s)).reversed()).toList()) {
            Vec3 c = swept.face().box().getCenter(); BlockPos cell = swept.face().cell();
            Direction way = Direction.getNearest(motion.x - omega * c.z, motion.y, motion.z + omega * c.x);
            (rows.add(new Row(way, cell.relative(way.getAxis(), -cell.get(way.getAxis())))) ? first : behind).add(swept);
        }
        first.addAll(behind);
        return first;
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
