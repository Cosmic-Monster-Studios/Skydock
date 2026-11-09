package dev.skydock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skydock.cargo.PodEntity;
import dev.skydock.ship.FlightDynamics;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipAttachmentAccess;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.UUID;

/**
 * The drawn lean of each ship on this client, and the hull-frame and rider transforms that show it. Hull, parts, outline
 * and riders share one angle per frame. Collision, picking and carry never see it.
 */
public final class ShipTilt {
    /** The eased angles and the frame clock, in ticks, they were advanced to. */
    private record Lean(double bank, double pitch, double time) {}
    private static final Map<UUID, Lean> LEANS = ClientShipState.map();
    private static final TiltMath.RiderStack RIDERS = new TiltMath.RiderStack();
    private ShipTilt() {}

    /** Turns a hull-frame pose stack, already moved to the ship and turned by its yaw, by the ship's lean about its pivot. */
    public static void apply(PoseStack poses, Ship ship, float partialTick) {
        double[] angles = angles(ship);
        if (angles[0] == 0 && angles[1] == 0) return;
        Vec3 p = pivot(ship);
        poses.translate(p.x, p.y, p.z);
        poses.mulPose(TiltMath.rotation(angles[0], angles[1]));
        poses.translate(-p.x, -p.y, -p.z);
    }
    /** The same for a hull-frame model matrix; returns {@code model}. */
    public static Matrix4f apply(Matrix4f model, Ship ship, float partialTick) {
        double[] angles = angles(ship);
        if (angles[0] == 0 && angles[1] == 0) return model;
        Vec3 p = pivot(ship);
        return model.translate((float) p.x, (float) p.y, (float) p.z).rotate(TiltMath.rotation(angles[0], angles[1])).translate((float) -p.x, (float) -p.y, (float) -p.z);
    }
    /** Hull-frame pivot of the lean: the local player's feet when aboard, otherwise the centre of the hull bounds. */
    public static Vec3 pivot(Ship ship) {
        var player = Minecraft.getInstance().player;
        boolean aboard = player != null && aboard(player, ship);
        return TiltMath.pivot(aboard, aboard ? ship.pose.toLocal(player.position()) : Vec3.ZERO, ship.hullBounds());
    }
    /**
     * Starts an entity render: an entity riding a leaning ship, drawn where the level renderer draws it, is turned with the deck.
     * Every call is matched by {@link #endRider}, which pops only what this pushed.
     */
    public static void beginRider(Entity entity, double x, double y, double z, float partialTick, PoseStack poses) {
        Minecraft mc = Minecraft.getInstance();
        Ship ship = SkydockClient.SHIPS.isEmpty() || mc.level == null || mc.player == null ? null : shipOf(entity);
        double[] angles = ship == null ? null : angles(ship);
        if (angles == null || angles[0] == 0 && angles[1] == 0 || !TiltMath.worldCall(x, y, z,
                new Vec3(Mth.lerp(partialTick, entity.xOld, entity.getX()), Mth.lerp(partialTick, entity.yOld, entity.getY()), Mth.lerp(partialTick, entity.zOld, entity.getZ())),
                mc.gameRenderer.getMainCamera().getPosition())) {
            RIDERS.begin(false);
            return;
        }
        ShipPose pose = ship.previousPose.interpolate(ship.pose, partialTick);
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 pivot = pose.toWorld(pivot(ship)).subtract(camera);
        float yaw = (float) pose.yaw();
        Quaternionf turn = Axis.YP.rotationDegrees(-yaw).mul(TiltMath.rotation(angles[0], angles[1])).mul(Axis.YP.rotationDegrees(yaw));
        poses.pushPose();
        poses.translate(pivot.x, pivot.y, pivot.z);
        poses.mulPose(turn);
        poses.translate(-pivot.x, -pivot.y, -pivot.z);
        RIDERS.begin(true);
    }
    public static void endRider(PoseStack poses) {
        if (RIDERS.end()) poses.popPose();
    }
    /** Moored and landed ships do not lean. */
    static boolean resting(Ship ship) { return ship.moored || ship.landed; }

    /** The drawn angles this frame: the eased lean, advanced at most once per frame clock, scaled by the motion settings and the viewer. */
    private static double[] angles(Ship ship) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return new double[]{0, 0};
        // Scale is applied after easing, so the cap holds on every frame.
        double now = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        Lean lean = LEANS.get(ship.id);
        if (lean == null || lean.time() != now) {
            // Seconds; a clock that went back (a world change) gives 0.
            double dt = lean == null ? 0 : Math.clamp((now - lean.time()) / 20, 0, 1);
            ShipPose a = ship.previousPose, b = ship.pose; AABB hull = ship.hullBounds();
            double scale = TiltMath.leanScale(FlightDynamics.turnRate(ship.mass, Math.max(hull.getXsize(), hull.getZsize())), ship.handling().authority());
            double[] t = TiltMath.target(Mth.wrapDegrees(b.yaw() - a.yaw()), Math.hypot(b.x() - a.x(), b.z() - a.z()), b.y() - a.y(), scale, resting(ship));
            lean = new Lean(lean == null ? 0 : TiltMath.settle(TiltMath.ease(lean.bank(), t[0], dt)), lean == null ? 0 : TiltMath.settle(TiltMath.ease(lean.pitch(), t[1], dt)), now);
            LEANS.put(ship.id, lean);
        }
        if (lean.bank() == 0 && lean.pitch() == 0) return new double[]{0, 0};
        double k = TiltMath.accessibility(mc.options.bobView().get(), mc.options.screenEffectScale().get())
                * TiltMath.viewerScale(aboard(mc.player, ship), Math.sqrt(ship.hullWorldBounds().distanceToSqr(mc.player.getEyePosition())));
        return new double[]{lean.bank() * k, lean.pitch() * k};
    }
    static boolean aboard(Entity entity, Ship ship) {
        UUID id = entity.getUUID();
        return id.equals(ship.pilot) || ship.seated.containsKey(id) || ((ShipAttachmentAccess) entity).skydock$attachment().is(ship.id);
    }
    /** The ship an entity rides: the one it is attached to, the one whose net holds it (a pod), else one it pilots or sits in. */
    private static Ship shipOf(Entity entity) {
        return shipOf(entity.getUUID(), ((ShipAttachmentAccess) entity).skydock$attachment().ship(), entity instanceof PodEntity pod ? pod.netShip() : null, SkydockClient.SHIPS);
    }
    static Ship shipOf(UUID id, UUID attached, UUID netted, Map<UUID, Ship> ships) {
        Ship ship = attached == null ? null : ships.get(attached);
        if (ship != null) return ship;
        if (netted != null) return ships.get(netted);
        for (Ship candidate : ships.values()) if (id.equals(candidate.pilot) || candidate.seated.containsKey(id)) return candidate;
        return null;
    }
}
