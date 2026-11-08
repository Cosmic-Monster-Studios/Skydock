package dev.skydock.client;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.ship.Glide;
import dev.skydock.ship.Moorings;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.*;

/**
 * The docking ghost: a translucent copy of the hull where the next glide would leave it, at the berth, beside a mooring post or
 * on the ground. One shows at a time, and only to the pilot and seated crew. Cyan, or green at the berth once the redock rules hold.
 */
public final class DockingGhosts {
    public static final float ALPHA = .35f;
    public static final int CYAN = 0x4FD8E8, GREEN = 0x6FE08A;
    /** Client ticks between guide refreshes. */
    public static final int REFRESH = 5;

    /**
     * What the helm sees: the {@code ghost} to draw, the {@code glide} a press would start, the nearest post's centre and the
     * pivot-relative hull cell nearest it ({@link Vec3#ZERO} with no post).
     */
    record Guide(Optional<Glide.Target> ghost, Glide.Choice glide, Optional<Vec3> post, Vec3 postCell) {}
    /** The cached guide of one ship, its skid sample points for one hull revision, and the kind of glide it is running. */
    private static final class Entry {
        Ship hull; int revision; List<Vec3> skidPoints; boolean skids;
        long refreshed; Guide guide; Optional<Glide.Kind> gliding = Optional.empty();
    }
    private static final Map<UUID, Entry> ENTRIES = ClientShipState.map();
    private DockingGhosts() {}

    /**
     * The one target to show. A running glide ({@code gliding}) shows its own kind's target, when that input is present; otherwise an
     * admitted {@code glide} shows its target; otherwise the berth within {@link Glide#GHOST_RANGE} horizontally, else the post,
     * else the ground at rest {@code drop} below while slower than {@link Glide#ENTRY_SPEED} (blocks/tick).
     */
    static Optional<Glide.Target> choose(Optional<Glide.Kind> gliding, Glide.Choice glide, ShipPose pose, double speedBpt,
                                         Optional<ShipPose> berth, Optional<ShipPose> post, OptionalDouble drop) {
        if (gliding.isPresent()) {
            Optional<ShipPose> own = switch (gliding.get()) {
                case BERTH -> berth;
                case POST -> post;
                case LANDING -> rest(pose, drop);
            };
            if (own.isPresent()) return Optional.of(new Glide.Target(gliding.get(), own.get()));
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

    /** {@code ship}'s guide, refreshed every {@link #REFRESH} ticks; empty while it is moored or in another dimension. */
    static Optional<Guide> guide(Minecraft mc, Ship ship) {
        if (ship == null || mc.level == null || !ship.dimension.equals(mc.level.dimension())) return Optional.empty();
        // A moored ship forgets its guide, so a glide that casts off latches what it sees then, not a guide from before it moored.
        if (ship.moored) { ENTRIES.remove(ship.id); return Optional.empty(); }
        Entry entry = ENTRIES.computeIfAbsent(ship.id, id -> new Entry());
        long now = SkydockClient.clientTick();
        boolean stale = entry.guide == null || now - entry.refreshed >= REFRESH || now < entry.refreshed;
        // The glide the last guide would have started is the one now running; it keeps its ghost until the autopilot lets go.
        if (ship.autopilotMode == 0) entry.gliding = Optional.empty();
        else if (ship.autopilotMode == 1 && entry.gliding.isEmpty() && !stale && entry.guide.glide().admitted())
            entry.gliding = Optional.of(entry.guide.glide().target().kind());
        if (stale) { refresh(mc, ship, entry); entry.refreshed = now; }
        return Optional.of(entry.guide);
    }
    /** The inputs a glide press gathers on the server, from what the client holds, and the ghost they choose. */
    private static void refresh(Minecraft mc, Ship ship, Entry entry) {
        if (entry.hull != ship || entry.revision != ship.revision) {
            entry.hull = ship; entry.revision = ship.revision;
            entry.skidPoints = Glide.skidPoints(ship, s -> s.is(SkydockBlocks.SKIDS));
            entry.skids = ship.blocks.values().stream().anyMatch(s -> s.is(SkydockBlocks.SKIDS));
        }
        Optional<ShipPose> berth = ship.dock == null ? Optional.empty() : Optional.of(ship.homePose());
        Optional<Vec3> centre = Moorings.nearestPost(mc.level, ship.hullWorldBounds(), Glide.POST_RANGE).map(Vec3::atCenterOf);
        Vec3 cell = centre.map(c -> Glide.nearestCell(ship, c)).orElse(Vec3.ZERO);
        Optional<ShipPose> post = centre.map(c -> Glide.postTarget(ship.pose, cell, c));
        double rise = centre.map(c -> c.y - ship.pose.toWorld(cell).y).orElse(0.0);
        OptionalDouble drop = ship.landed ? OptionalDouble.empty() : Glide.skidDrop(entry.skidPoints, ship.pose, mc.level, Glide.LANDING_RANGE);
        Glide.Choice glide = Glide.choose(ship.pose, ship.velocity, berth, post, rise, entry.skids, ship.landed, drop, ship.handling().sideNozzles() > 0);
        // A glide running with nothing latched (no fresh guide when it began) takes the glide a press would start now: the best guess.
        if (ship.autopilotMode == 1 && entry.gliding.isEmpty() && glide.admitted()) entry.gliding = Optional.of(glide.target().kind());
        entry.guide = new Guide(choose(entry.gliding, glide, ship.pose, ship.velocity.length(), berth, post, drop), glide, centre, cell);
    }

    /** Draws the viewer ship's ghost, when it has one in view, as one translucent mesh draw. */
    static void drawHullGhost(Matrix4f view, Matrix4f projection, Vec3 eye, Frustum frustum, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Ship ship = viewer(mc);
        Optional<Glide.Target> ghost = guide(mc, ship).flatMap(Guide::ghost);
        if (ghost.isEmpty()) return;
        ShipPose pose = ghost.get().pose();
        if (frustum != null && !frustum.isVisible(pose.toWorld(ship.hullBounds()).inflate(2 + TiltMath.cullSweep(ship.hullBounds())))) return;
        int rgb = CYAN;
        if (ghost.get().kind() == Glide.Kind.BERTH
                && Navigation.redockReady(Navigation.berth(ship.pose, new Vec3(pose.x(), pose.y(), pose.z()), pose.yaw()), ship.velocity.length())) rgb = GREEN;
        ShipRenderer.drawGhost(ship, pose, ALPHA, rgb, view, projection, eye);
    }
}
