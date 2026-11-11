package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skydock.part.SearchlightAim;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import dev.skydock.ship.ShipRaycast;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.*;

/**
 * Lit searchlights' beams and the pools of light where they land, and the halos of glowing running lights. Each frame part renderers offer their beams; the
 * {@value SearchlightAim#MAX_DRAWN} nearest to the camera are drawn in the translucent pass as additive cones, each as long as its
 * last hit sample. A sample is taken {@value SearchlightAim#HZ} times a second from the lamp at its ship's newest pose, against
 * terrain and hulls; it is drawn from the interpolated pose the lamp itself was drawn with. Up to {@value #MAX_HALOS} halos, nearest
 * first, are drawn in the same batch as soft camera-facing discs.
 */
public final class SearchlightBeams {
    /** A world-space ray: where a beam leaves its lamp and its unit direction. */
    record Ray(Vec3 start, Vec3 direction) {}
    /**
     * A hit sample: game tick taken, distance along the ray, and the struck face's normal (null when nothing lies within reach): in the
     * world frame for terrain, in the struck hull's north frame when {@code hull} is not null, so it is turned as that hull is drawn.
     */
    private record Sample(long tick, double distance, Vec3 normal, Ship hull) {}
    /** A lamp: its ship's id and local cell aboard, {@link Util#NIL_UUID} and its block position in the world. */
    private record Lamp(UUID ship, BlockPos cell) {}
    private record Offer(Lamp lamp, Ship ship, Vec3 localDirection, Vec3 start, Vec3 direction, float strength) {}
    /** A running light's halo: its dome centre in world space and its colour. */
    record Halo(Vec3 at, int rgb) {}

    /** The most running-light halos drawn in a frame, nearest first. */
    public static final int MAX_HALOS = 128;

    private static final int COLOR = 0xFFF2D8, PIRATE_COLOR = 0xFF3020, SIDES = 8, POOL_SEGMENTS = 12, HALO_SEGMENTS = 8;
    private static final float BEAM_ALPHA = .35f, POOL_ALPHA = .5f, HALO_ALPHA = .6f;
    private static final double START_RADIUS = .12, POOL_LIFT = .02, POOL_MARGIN = .5, HALO_RADIUS = .3, HALO_GROWTH = .004, HALO_LIFT = 1 / 16.0;
    /** Samples older than this many ticks are forgotten. */
    private static final long FORGET = 40;

    private static Map<UUID, Map<BlockPos, Sample>> samples = new HashMap<>();
    private static final Nearest<Offer> OFFERS = new Nearest<>(SearchlightAim.MAX_DRAWN);
    private static final Nearest<Halo> HALOS = new Nearest<>(MAX_HALOS);
    private static long purgedSecond = Long.MIN_VALUE;

    private SearchlightBeams() {}

    public static void init() {
        samples = ClientShipState.map();
        TranslucentPass.register(SearchlightBeams::draw);
    }

    /**
     * Offers a lit lamp's beam for this frame. {@code ship} is null in the world; {@code cell} is the local cell aboard, else the block
     * position; {@code localDirection} is the aim in the cell's frame; {@code start} and {@code direction} the world-space ray as drawn.
     * A lamp offered again in the same frame (a shader's shadow pass draws world block entities twice) keeps only its last offer.
     */
    public static void offerBeam(Ship ship, BlockPos cell, Vec3 localDirection, Vec3 start, Vec3 direction, int skyLight, float night) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Lamp lamp = new Lamp(ship == null ? Util.NIL_UUID : ship.id, cell.immutable());
        OFFERS.offer(lamp, new Offer(lamp, ship, localDirection, start, direction, strength(skyLight, night)), start.distanceToSqr(eye));
    }

    /**
     * Offers a glowing running light's halo for this frame, {@code at} its dome centre in world space, {@code rgb} its colour.
     * {@code ship} is null in the world; {@code cell} is the local cell aboard, else the block position. A lamp offered again in the
     * same frame keeps only its last offer.
     */
    public static void offerHalo(Ship ship, BlockPos cell, Vec3 at, int rgb) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        HALOS.offer(new Lamp(ship == null ? Util.NIL_UUID : ship.id, cell.immutable()), new Halo(at, rgb), at.distanceToSqr(eye));
    }

    /** A beam's and its pool's colour: red on an NPC ship, the warm white of a player's lamp otherwise (and in the world, {@code ship} null). */
    static int beamColour(Ship ship) { return ship != null && ship.kind != dev.skydock.ship.ShipKind.PLAYER ? PIRATE_COLOR : COLOR; }

    /** A halo's centre: one pixel from its dome centre toward the camera, so the lit dome never hides it up close. */
    static Vec3 haloCentre(Vec3 dome, Vec3 eye) {
        Vec3 toEye = eye.subtract(dome);
        double length = toEye.length();
        return length < 1e-9 ? dome : dome.add(toEye.scale(HALO_LIFT / length));
    }
    /** A halo's radius at {@code distance} blocks from the camera: it grows with distance so a far light still shows. */
    static double haloRadius(double distance) { return HALO_RADIUS + HALO_GROWTH * distance; }

    /** Where a world lamp's beam starts: just outside its block along {@code direction}, whatever pose the lamp was drawn with. */
    public static Vec3 worldStart(BlockPos pos, Vec3 direction) {
        return Vec3.atCenterOf(pos).add(direction.scale(SearchlightAim.exit(direction)));
    }

    /** The drawn beam's world direction: the cell-frame aim turned by the ship's interpolated yaw alone, never its tilt. */
    public static Vec3 beamDirection(Ship ship, Vec3 localDirection, float partialTick) {
        if (ship == null) return localDirection;
        double yaw = ship.previousPose.yaw() + Mth.wrapDegrees(ship.pose.yaw() - ship.previousPose.yaw()) * partialTick;
        return ShipPose.rotate(localDirection, yaw);
    }

    /** The ray a hit sample is taken along: aboard, from just outside the lamp's cell at the ship's newest pose; in the world, the drawn ray. */
    static Ray sampleRay(Ship ship, BlockPos cell, Vec3 localDirection, Vec3 start, Vec3 direction) {
        if (ship == null) return new Ray(start, direction);
        Vec3 exit = Vec3.atCenterOf(cell).add(localDirection.scale(SearchlightAim.exit(localDirection)));
        return new Ray(ship.blockToWorld(exit), ShipPose.rotate(localDirection, ship.pose.yaw()));
    }

    /** Full where the sky light is 7 or less, else a quarter by day rising to full at night. */
    static float strength(int skyLight, float night) {
        return skyLight <= 7 ? 1 : .25f + .75f * Mth.clamp(night, 0, 1);
    }

    /** Whether a sample taken at tick {@code sampledAt} is due again at {@code now}; a clock that went back always is. */
    static boolean stale(long sampledAt, long now) {
        return now - sampledAt >= 20 / SearchlightAim.HZ || now < sampledAt;
    }

    static void draw(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.level == null) return;
            long now = mc.level.getGameTime();
            purge(now);
            List<Offer> beams = OFFERS.items();
            List<Halo> halos = HALOS.items();
            if (beams.isEmpty() && halos.isEmpty()) return;
            Vec3 eye = camera.getPosition();
            poses.pushPose();
            poses.translate(eye.x, eye.y, eye.z);
            Matrix4f pose = poses.last().pose();
            VertexConsumer out = buffers.getBuffer(RenderType.dragonRays());
            for (Offer beam : beams) {
                Sample sample = sample(mc.level, beam, now);
                double farRadius = START_RADIUS + sample.distance() * Math.tan(Math.toRadians(SearchlightAim.BEAM / 2.0));
                Vec3 end = beam.start().add(beam.direction().scale(sample.distance()));
                Vec3 normal = sample.normal() == null || sample.hull() == null ? sample.normal() : beamDirection(sample.hull(), sample.normal(), partialTick);
                int rgb = beamColour(beam.ship());
                cone(out, pose, eye, beam.start(), farRim(end, beam.direction(), farRadius, normal), beam.direction(), BEAM_ALPHA * beam.strength(), rgb);
                if (normal != null) pool(out, pose, eye, end.add(normal.scale(POOL_LIFT)), normal, farRadius + POOL_MARGIN, POOL_ALPHA * beam.strength(), rgb);
            }
            if (!halos.isEmpty()) {
                Quaternionf facing = camera.rotation();
                Vector3f x = facing.transform(new Vector3f(1, 0, 0)), y = facing.transform(new Vector3f(0, 1, 0));
                Vec3 right = new Vec3(x.x(), x.y(), x.z()), up = new Vec3(y.x(), y.y(), y.z());
                for (Halo halo : halos) {
                    Vec3 centre = haloCentre(halo.at(), eye);
                    halo(out, pose, eye, centre, right, up, haloRadius(centre.distanceTo(eye)), halo.rgb());
                }
            }
            poses.popPose();
            buffers.endBatch(RenderType.dragonRays());
        } finally {
            OFFERS.clear();
            HALOS.clear();
        }
    }

    /** Forgets samples more than {@link #FORGET} ticks old, once a second. */
    private static void purge(long now) {
        if (now / 20 == purgedSecond) return;
        purgedSecond = now / 20;
        for (Iterator<Map<BlockPos, Sample>> ships = samples.values().iterator(); ships.hasNext(); ) {
            Map<BlockPos, Sample> cells = ships.next();
            cells.values().removeIf(s -> now - s.tick() > FORGET || s.tick() > now);
            if (cells.isEmpty()) ships.remove();
        }
    }

    private static Sample sample(ClientLevel level, Offer beam, long now) {
        Map<BlockPos, Sample> cells = samples.computeIfAbsent(beam.lamp().ship(), id -> new HashMap<>());
        Sample sample = cells.get(beam.lamp().cell());
        if (sample != null && !stale(sample.tick(), now)) return sample;
        Ray ray = sampleRay(beam.ship(), beam.lamp().cell(), beam.localDirection(), beam.start(), beam.direction());
        Vec3 start = ray.start(), end = start.add(ray.direction().scale(SearchlightAim.RANGE));
        double distance = SearchlightAim.RANGE;
        Vec3 normal = null;
        Ship struck = null;
        BlockHitResult terrain = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, CollisionContext.empty()));
        if (terrain.getType() == HitResult.Type.BLOCK) {
            distance = terrain.getLocation().distanceTo(start);
            normal = Vec3.atLowerCornerOf(terrain.getDirection().getNormal());
        }
        Optional<ShipRaycast.Hit> hull = ShipRaycast.clip(level, start, end, s -> true);
        if (hull.isPresent() && hull.get().distance() < distance) {
            distance = hull.get().distance();
            normal = Vec3.atLowerCornerOf(hull.get().face().getNormal());
            struck = hull.get().ship();
        }
        sample = new Sample(now, distance, normal, struck);
        cells.put(beam.lamp().cell(), sample);
        return sample;
    }

    /** Two unit vectors perpendicular to {@code axis} and to each other. */
    private static Vec3[] basis(Vec3 axis) {
        Vec3 a = (Math.abs(axis.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).cross(axis).normalize();
        return new Vec3[] {a, axis.cross(a).normalize()};
    }

    /**
     * The cone's far rim, {@link #SIDES} + 1 points with the first repeated: a circle of {@code radius} round {@code end} square to the
     * beam, or, where the beam lands on a face ({@code normal} not null), that circle laid flat on the face. Square to a beam that meets
     * the ground at a slant, the rim's upper half would stand above the pool as a dim wedge, seen alone once the lower half is underground.
     */
    static Vec3[] farRim(Vec3 end, Vec3 axis, double radius, Vec3 normal) {
        Vec3[] b = basis(axis), rim = new Vec3[SIDES + 1];
        for (int i = 0; i <= SIDES; i++) {
            double t = Math.PI * 2 * i / SIDES;
            Vec3 point = end.add(b[0].scale(Math.cos(t) * radius)).add(b[1].scale(Math.sin(t) * radius));
            rim[i] = normal == null ? point : point.subtract(normal.scale(point.subtract(end).dot(normal)));
        }
        return rim;
    }

    /** An open cone to the far rim, every side two triangles in both windings so it shows from inside too; alpha fades from the lamp to the far end. */
    private static void cone(VertexConsumer out, Matrix4f pose, Vec3 eye, Vec3 start, Vec3[] far, Vec3 axis, float alpha, int rgb) {
        Vec3[] b = basis(axis);
        Vec3[] near = new Vec3[SIDES + 1];
        for (int i = 0; i <= SIDES; i++) {
            double t = Math.PI * 2 * i / SIDES;
            near[i] = start.add(b[0].scale(Math.cos(t) * START_RADIUS)).add(b[1].scale(Math.sin(t) * START_RADIUS));
        }
        for (int i = 0; i < SIDES; i++) {
            triangle(out, pose, eye, rgb, near[i], alpha, near[i + 1], alpha, far[i + 1], 0);
            triangle(out, pose, eye, rgb, near[i], alpha, far[i + 1], 0, far[i], 0);
        }
    }

    /** A disc fan facing {@code normal}, both windings, bright at the centre and fading to the rim. */
    private static void pool(VertexConsumer out, Matrix4f pose, Vec3 eye, Vec3 center, Vec3 normal, double radius, float alpha, int rgb) {
        Vec3[] b = basis(normal);
        Vec3 previous = center.add(b[0].scale(radius));
        for (int i = 1; i <= POOL_SEGMENTS; i++) {
            double t = Math.PI * 2 * i / POOL_SEGMENTS;
            Vec3 rim = center.add(b[0].scale(Math.cos(t) * radius)).add(b[1].scale(Math.sin(t) * radius));
            triangle(out, pose, eye, rgb, center, alpha, previous, 0, rim, 0);
            previous = rim;
        }
    }

    /** A disc fan in the camera's plane ({@code right} and {@code up}), both windings, {@link #HALO_ALPHA} at the centre fading to the rim. */
    private static void halo(VertexConsumer out, Matrix4f pose, Vec3 eye, Vec3 center, Vec3 right, Vec3 up, double radius, int rgb) {
        Vec3 previous = center.add(right.scale(radius));
        for (int i = 1; i <= HALO_SEGMENTS; i++) {
            double t = Math.PI * 2 * i / HALO_SEGMENTS;
            Vec3 rim = center.add(right.scale(Math.cos(t) * radius)).add(up.scale(Math.sin(t) * radius));
            triangle(out, pose, eye, rgb, center, HALO_ALPHA, previous, 0, rim, 0);
            previous = rim;
        }
    }

    /** One triangle emitted in both windings, since the render type culls back faces. */
    private static void triangle(VertexConsumer out, Matrix4f pose, Vec3 eye, int rgb, Vec3 a, float alphaA, Vec3 b, float alphaB, Vec3 c, float alphaC) {
        vertex(out, pose, eye, rgb, a, alphaA); vertex(out, pose, eye, rgb, b, alphaB); vertex(out, pose, eye, rgb, c, alphaC);
        vertex(out, pose, eye, rgb, a, alphaA); vertex(out, pose, eye, rgb, c, alphaC); vertex(out, pose, eye, rgb, b, alphaB);
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 eye, int rgb, Vec3 p, float alpha) {
        out.addVertex(pose, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z))
                .setColor(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, Math.round(Mth.clamp(alpha, 0, 1) * 255));
    }

    /** The {@code capacity} items offered with the smallest distances this frame, nearest first, one per key with the last offer winning. */
    static final class Nearest<T> {
        private final Object[] keys, items;
        private final double[] distances;
        private int size;

        Nearest(int capacity) { keys = new Object[capacity]; items = new Object[capacity]; distances = new double[capacity]; }

        /** Offers {@code item} as its own key. */
        void offer(T item, double distanceSq) { offer(item, item, distanceSq); }
        void offer(Object key, T item, double distanceSq) {
            for (int j = 0; j < size; j++) {
                if (!keys[j].equals(key)) continue;
                size--;
                System.arraycopy(keys, j + 1, keys, j, size - j); System.arraycopy(items, j + 1, items, j, size - j); System.arraycopy(distances, j + 1, distances, j, size - j);
                keys[size] = null; items[size] = null;
                break;
            }
            if (size == items.length && distanceSq >= distances[size - 1]) return;
            int i = size < items.length ? size++ : size - 1;
            while (i > 0 && distances[i - 1] > distanceSq) { keys[i] = keys[i - 1]; items[i] = items[i - 1]; distances[i] = distances[i - 1]; i--; }
            keys[i] = key; items[i] = item; distances[i] = distanceSq;
        }
        @SuppressWarnings("unchecked") List<T> items() {
            List<T> list = new ArrayList<>(size);
            for (int i = 0; i < size; i++) list.add((T) items[i]);
            return list;
        }
        void clear() { Arrays.fill(keys, 0, size, null); Arrays.fill(items, 0, size, null); size = 0; }
    }
}
