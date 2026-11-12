package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.Glide;
import dev.skydock.ship.Moorings;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.*;

/**
 * The docking ghost: a translucent copy of the hull where the next glide would leave it, at the berth, beside a mooring post or
 * on the ground. One shows at a time, and only to the pilot and seated crew. Cyan, or green at the berth once the redock rules hold.
 * Dashed approach lines with pulsing chevrons point to the berth and to a mooring post, each on its own, and the pilot sees the
 * hull cells the collision look-ahead expects to hit outlined, with the alert and the glide key's hint on the HUD.
 */
public final class DockingGhosts {
    public static final float ALPHA = .35f;
    public static final int CYAN = 0x4FD8E8, GREEN = 0x6FE08A;
    /** Client ticks between guide refreshes. */
    public static final int REFRESH = 5;
    /** Client ticks per chevron pulse. */
    public static final int PULSE = 40;
    /** How near its ghost, in blocks and in degrees of heading, a hull is taken to stand in it already. */
    public static final double IN_PLACE = 1, IN_PLACE_YAW = 5;
    private static final int MAX_DASHES = 64, MAX_CHEVRONS = 32;
    private static final double DASH = .5, CHEVRON_SPACING = 2, CHEVRON = .4;
    private static final float LINE_ALPHA = .85f;

    /**
     * What the helm sees: the {@code ghost} to draw, the {@code glide} a press would start, the nearest post's centre and the
     * pivot-relative hull cell nearest it ({@link Vec3#ZERO} with no post), and the pivot-relative centre of the helm cell (the hull's
     * centre with no helm), where the berth's approach line starts.
     */
    record Guide(Optional<Glide.Target> ghost, Glide.Choice glide, Optional<Vec3> post, Vec3 postCell, Vec3 helmCell) {}
    /**
     * The cached guide of one ship; its skid sample points and the surface cells searched for the one nearest a post, for one hull
     * revision; and the target of the glide it is running, as {@link Glide#choose} gave it when the glide began.
     */
    private static final class Entry {
        Ship hull; int revision; List<Vec3> skidPoints, postCells; boolean skids; Vec3 helmCell;
        long refreshed; Guide guide; Optional<Glide.Target> gliding = Optional.empty();
    }
    private static final Map<UUID, Entry> ENTRIES = ClientShipState.map();
    private DockingGhosts() {}

    /**
     * The one target to show. A running glide ({@code gliding}) shows its own kind's target: the berth or the ground when that input
     * is present, and a post glide the target it began with, which the server holds fixed as the snapped heading changes. Otherwise an
     * admitted {@code glide} shows its target; otherwise the berth within {@link Glide#GHOST_RANGE} horizontally, else the post,
     * else the ground at rest {@code drop} below while slower than {@link Glide#ENTRY_SPEED} (blocks/tick).
     */
    static Optional<Glide.Target> choose(Optional<Glide.Target> gliding, Glide.Choice glide, ShipPose pose, double speedBpt,
                                         Optional<ShipPose> berth, Optional<ShipPose> post, OptionalDouble drop) {
        if (gliding.isPresent()) {
            Glide.Kind kind = gliding.get().kind();
            Optional<ShipPose> own = switch (kind) {
                case BERTH -> berth;
                case POST -> Optional.of(gliding.get().pose());
                case LANDING -> rest(pose, drop);
            };
            if (own.isPresent()) return Optional.of(new Glide.Target(kind, own.get()));
        }
        if (glide.admitted()) return Optional.of(glide.target());
        if (berth.isPresent() && Math.hypot(berth.get().x() - pose.x(), berth.get().z() - pose.z()) <= Glide.GHOST_RANGE)
            return Optional.of(new Glide.Target(Glide.Kind.BERTH, berth.get()));
        if (post.isPresent()) return Optional.of(new Glide.Target(Glide.Kind.POST, post.get()));
        if (speedBpt < Glide.ENTRY_SPEED) return rest(pose, drop).map(p -> new Glide.Target(Glide.Kind.LANDING, p));
        return Optional.empty();
    }
    private static Optional<ShipPose> rest(ShipPose pose, OptionalDouble drop) {
        return drop.isPresent() ? Optional.of(new ShipPose(pose.x(), pose.y() - drop.getAsDouble(), pose.z(), pose.yaw())) : Optional.empty();
    }

    /** The ship whose guide the local player sees: the one they pilot, else the one they sit in. */
    static Ship viewer(Minecraft mc) {
        Ship ship = SkydockClient.piloted();
        return ship != null ? ship : SkydockClient.seatedShip();
    }

    /**
     * {@code ship}'s guide, refreshed every {@link #REFRESH} ticks; empty while it is moored or in another dimension, and always for an
     * NPC ship, which has no berth to return to, so it never shows a ghost, an approach line or a glide hint.
     */
    static Optional<Guide> guide(Minecraft mc, Ship ship) {
        if (ship == null || ship.kind != dev.skydock.ship.ShipKind.PLAYER || mc.level == null || !ship.dimension.equals(mc.level.dimension())) return Optional.empty();
        // A moored ship forgets its guide, so a glide that casts off latches what it sees then, not a guide from before it moored.
        if (ship.moored) { ENTRIES.remove(ship.id); return Optional.empty(); }
        Entry entry = ENTRIES.computeIfAbsent(ship.id, id -> new Entry());
        long now = SkydockClient.clientTick();
        boolean stale = entry.guide == null || now - entry.refreshed >= REFRESH || now < entry.refreshed;
        // The glide the last guide would have started is the one now running; it keeps its ghost until the autopilot lets go.
        if (ship.autopilotMode != 1) entry.gliding = Optional.empty();
        else if (entry.gliding.isEmpty() && !stale && entry.guide.glide().admitted())
            entry.gliding = Optional.of(entry.guide.glide().target());
        if (stale) { refresh(mc, ship, entry); entry.refreshed = now; }
        return Optional.of(entry.guide);
    }
    /** The inputs a glide press gathers on the server, from what the client holds, and the ghost they choose. */
    private static void refresh(Minecraft mc, Ship ship, Entry entry) {
        if (entry.hull != ship || entry.revision != ship.revision) {
            entry.hull = ship; entry.revision = ship.revision;
            entry.skidPoints = Glide.skidPoints(ship, s -> s.is(SkydockBlocks.SKIDS));
            entry.skids = ship.blocks.values().stream().anyMatch(s -> s.is(SkydockBlocks.SKIDS));
            entry.helmCell = helmCell(ship);
            entry.postCells = Glide.sampleCells(Glide.surfaceCells(ship), Glide.CELL_SAMPLES);
        }
        Optional<ShipPose> berth = ship.dock == null ? Optional.empty() : Optional.of(ship.homePose());
        Optional<Vec3> centre = Moorings.nearestPost(mc.level, ship.hullWorldBounds(), Glide.POST_RANGE).map(Vec3::atCenterOf);
        // A capped search, so a large hull costs no more each refresh; the server's glide searches every surface cell.
        Vec3 cell = centre.map(c -> Glide.nearestOf(entry.postCells, ship.pose, c)).orElse(Vec3.ZERO);
        Optional<ShipPose> post = centre.map(c -> Glide.postTarget(ship.pose, cell, c));
        double rise = centre.map(c -> c.y - ship.pose.toWorld(cell).y).orElse(0.0);
        OptionalDouble drop = ship.landed ? OptionalDouble.empty() : Glide.skidDrop(entry.skidPoints, ship.pose, mc.level, Glide.LANDING_RANGE);
        Glide.Choice glide = Glide.choose(ship.pose, ship.velocity, berth, post, rise, entry.skids, ship.landed, drop, ship.handling().sideNozzles() > 0);
        // A glide running with nothing latched (no fresh guide when it began) takes the glide a press would start now: the best guess.
        if (ship.autopilotMode == 1 && entry.gliding.isEmpty() && glide.admitted()) entry.gliding = Optional.of(glide.target());
        entry.guide = new Guide(choose(entry.gliding, glide, ship.pose, ship.velocity.length(), berth, post, drop), glide, centre, cell, entry.helmCell);
    }
    private static Vec3 helmCell(Ship ship) {
        Vec3 center = ship.center();
        for (Map.Entry<BlockPos, BlockState> block : ship.blocks.entrySet())
            if (block.getValue().is(SkydockBlocks.HELM.get())) {
                BlockPos cell = block.getKey();
                return new Vec3(cell.getX() + .5 - center.x, cell.getY() + .5, cell.getZ() + .5 - center.z);
            }
        return ship.hullBounds().getCenter();
    }
    /** Whether {@code ship} could redock now at a berth {@code berth}: the green ghost and the glide's redock press. */
    private static boolean berthReady(Ship ship, ShipPose berth) {
        return Navigation.redockReady(Navigation.berth(ship.pose, new Vec3(berth.x(), berth.y(), berth.z()), berth.yaw()), ship.velocity.length());
    }

    /** Whether a hull at {@code pose} already stands in a ghost at {@code ghost}, where the ghost would only double the hull. */
    static boolean inPlace(ShipPose pose, ShipPose ghost) {
        double dx = ghost.x() - pose.x(), dy = ghost.y() - pose.y(), dz = ghost.z() - pose.z();
        return dx * dx + dy * dy + dz * dz <= IN_PLACE * IN_PLACE && Math.abs(net.minecraft.util.Mth.wrapDegrees(ghost.yaw() - pose.yaw())) <= IN_PLACE_YAW;
    }

    /** Draws the viewer ship's ghost, when it has one in view and does not already stand in it, as one translucent mesh draw. */
    static void drawHullGhost(Matrix4f view, Matrix4f projection, Vec3 eye, Frustum frustum, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Ship ship = viewer(mc);
        Optional<Glide.Target> ghost = guide(mc, ship).flatMap(Guide::ghost);
        if (ghost.isEmpty()) return;
        ShipPose pose = ghost.get().pose();
        if (inPlace(ship.pose, pose)) return;
        if (frustum != null && !frustum.isVisible(pose.toWorld(ship.hullBounds()).inflate(2 + TiltMath.cullSweep(ship.hullBounds())))) return;
        int rgb = ghost.get().kind() == Glide.Kind.BERTH && berthReady(ship, pose) ? GREEN : CYAN;
        ShipRenderer.drawGhost(ship, pose, ALPHA, rgb, view, projection, eye);
    }

    /** Registers the approach lines and warning outlines in the translucent stage, the collision alert and the glide hint. */
    public static void init() {
        TranslucentPass.register(DockingGhosts::drawGuides);
        HudStatus.alert(DockingGhosts::collisionAlert);
        HudStatus.register(HudStatus.Slot.HINTS, 50, false, DockingGhosts::glideHint);
    }

    /** {@link #DASH}-block dashes from {@code from} toward {@code to}, one starting every block, at most {@link #MAX_DASHES}. */
    static List<Vec3[]> dashes(Vec3 from, Vec3 to) {
        double length = from.distanceTo(to);
        List<Vec3[]> dashes = new ArrayList<>();
        if (length < 1e-6) return dashes;
        Vec3 unit = to.subtract(from).scale(1 / length);
        for (int i = 0; i < length && dashes.size() < MAX_DASHES; i++)
            dashes.add(new Vec3[] { from.add(unit.scale(i)), from.add(unit.scale(Math.min(i + DASH, length))) });
        return dashes;
    }
    /** Chevron centres every {@link #CHEVRON_SPACING} blocks from {@code from}, short of {@code to}, at most {@link #MAX_CHEVRONS}. */
    static List<Vec3> chevrons(Vec3 from, Vec3 to) {
        double length = from.distanceTo(to);
        List<Vec3> chevrons = new ArrayList<>();
        if (length < 1e-6) return chevrons;
        Vec3 unit = to.subtract(from).scale(1 / length);
        for (double d = CHEVRON_SPACING; d < length - 1e-9 && chevrons.size() < MAX_CHEVRONS; d += CHEVRON_SPACING) chevrons.add(from.add(unit.scale(d)));
        return chevrons;
    }

    /** The berth line within {@link Glide#GHOST_RANGE} or while the berth is the ghost, the post line whenever a post is near, and the pilot's warning outlines. */
    private static void drawGuides(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Ship ship = viewer(mc);
        Optional<Guide> found = guide(mc, ship);
        if (found.isEmpty()) return;
        Guide guide = found.get();
        Vec3 eye = camera.getPosition();
        ShipPose now = ship.previousPose.interpolate(ship.pose, partialTick);
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        // Vertices go in relative to the eye, worked out in doubles, so lines far from the origin stay steady.
        PoseStack.Pose identity = new PoseStack().last();
        float pulse = (float) (.55 + .35 * Math.sin(2 * Math.PI * (SkydockClient.clientTick() + partialTick) / PULSE));
        boolean berthGhost = guide.ghost().filter(g -> g.kind() == Glide.Kind.BERTH).isPresent();
        if (ship.dock != null) {
            ShipPose berth = ship.homePose();
            if (berthGhost || Math.hypot(berth.x() - ship.pose.x(), berth.z() - ship.pose.z()) <= Glide.GHOST_RANGE)
                approach(identity, lines, eye, now.toWorld(guide.helmCell()), berth.toWorld(guide.helmCell()), berthReady(ship, berth) ? GREEN : CYAN, pulse);
        }
        guide.post().ifPresent(centre -> approach(identity, lines, eye, now.toWorld(guide.postCell()), centre, CYAN, pulse));
        if (ship == SkydockClient.piloted()) outlines(lines, ship, now, eye, partialTick);
    }
    /** A dashed line from {@code from} to {@code to} with ">" chevrons in the horizontal plane pointing at {@code to}. */
    private static void approach(PoseStack.Pose pose, VertexConsumer lines, Vec3 eye, Vec3 from, Vec3 to, int rgb, float pulse) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        for (Vec3[] dash : dashes(from, to)) segment(pose, lines, eye, dash[0], dash[1], r, g, b, LINE_ALPHA);
        Vec3 flat = new Vec3(to.x - from.x, 0, to.z - from.z);
        // A line straight up or down has no horizontal heading to point a chevron along.
        if (flat.lengthSqr() < 1e-6) return;
        Vec3 ahead = flat.normalize().scale(CHEVRON / 2), side = new Vec3(-ahead.z, 0, ahead.x);
        for (Vec3 centre : chevrons(from, to)) {
            Vec3 tip = centre.add(ahead), back = centre.subtract(ahead);
            segment(pose, lines, eye, back.add(side), tip, r, g, b, pulse);
            segment(pose, lines, eye, back.subtract(side), tip, r, g, b, pulse);
        }
    }
    private static void segment(PoseStack.Pose pose, VertexConsumer lines, Vec3 eye, Vec3 a, Vec3 b, float r, float g, float bl, float alpha) {
        Vec3 n = b.subtract(a).normalize();
        lines.addVertex(pose, (float) (a.x - eye.x), (float) (a.y - eye.y), (float) (a.z - eye.z)).setColor(r, g, bl, alpha).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
        lines.addVertex(pose, (float) (b.x - eye.x), (float) (b.y - eye.y), (float) (b.z - eye.z)).setColor(r, g, bl, alpha).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }
    /** Outlines up to {@link CollisionForecast#MAX_OUTLINES} forecast contacts on the moving hull: red when blocks would break, else orange. */
    private static void outlines(VertexConsumer lines, Ship ship, ShipPose now, Vec3 eye, float partialTick) {
        Optional<CollisionForecast.Forecast> latest = CollisionForecast.latest(ship.id);
        if (latest.isEmpty() || !CollisionForecast.warns(latest.get(), impactSpeed(ship))) return;
        boolean red = CollisionForecast.red(latest.get(), CollisionForecast.minSpeed());
        PoseStack hull = new PoseStack();
        hull.translate(now.x() - eye.x, now.y() - eye.y, now.z() - eye.z); hull.mulPose(Axis.YP.rotationDegrees((float) -now.yaw()));
        ShipTilt.apply(hull, ship, partialTick);
        hull.translate(-ship.center().x, 0, -ship.center().z);
        int drawn = 0;
        for (CollisionForecast.Contact contact : latest.get().contacts()) {
            if (drawn++ >= CollisionForecast.MAX_OUTLINES) break;
            AABB box = new AABB(contact.cell()).inflate(.02);
            if (red) LevelRenderer.renderLineBox(hull, lines, box, 1, .2f, .15f, .95f);
            else LevelRenderer.renderLineBox(hull, lines, box, 1, .55f, .1f, .9f);
        }
    }
    /** Blocks per second as crash damage judges it; the outlines and the alert both pass this to {@link CollisionForecast#warns}. */
    private static double impactSpeed(Ship ship) {
        return CollisionForecast.impactSpeed(ship.velocity, ship.yawVelocity, CollisionForecast.hullRadius(ship));
    }
    /** TERRAIN or SHIP with the time to contact, for the pilot: red when blocks would break, else amber. */
    private static Optional<HudStatus.Alert> collisionAlert(HudStatus.View view) {
        if (view.role() != HudStatus.Role.PILOT) return Optional.empty();
        Ship ship = view.ship();
        return CollisionForecast.warning(CollisionForecast.latest(ship.id), impactSpeed(ship), CollisionForecast.minSpeed())
                .map(w -> new HudStatus.Alert(HudStatus.COLLISION, I18n.get(w.key(), w.seconds()), w.red() ? HudStatus.RED : HudStatus.AMBER));
    }
    /** The glide key's hint for the pilot: redock or cancel while gliding, else "glide in" while a press would start a glide. */
    private static List<String> glideHint(HudStatus.View view) {
        if (view.role() != HudStatus.Role.PILOT) return List.of();
        Ship ship = view.ship();
        String key = SkydockClient.keyLabel(HelmKeys.GLIDE);
        Optional<Guide> guide = guide(view.mc(), ship);
        if (ship.autopilotMode == 1) {
            // While gliding, the ghost is the running glide's own target.
            boolean redock = guide.flatMap(Guide::ghost).filter(g -> g.kind() == Glide.Kind.BERTH && berthReady(ship, g.pose())).isPresent();
            return List.of(I18n.get(redock ? "hud.skydock.glide_redock" : "hud.skydock.glide_cancel", key));
        }
        return guide.filter(g -> g.glide().admitted()).map(g -> List.of(I18n.get("hud.skydock.ctl_glide", key))).orElse(List.of());
    }
}
