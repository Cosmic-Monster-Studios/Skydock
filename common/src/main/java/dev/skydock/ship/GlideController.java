package dev.skydock.ship;

import dev.skydock.part.MooringPostBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Flies a docking glide: into the berth (then holds there for a redock), up to a mooring post (then moors with a clamp) or straight
 * down onto the skids. It writes the ordinary pilot inputs each tick, with the telegraph at STOP, so the engines run on its throttle.
 */
final class GlideController implements Autopilot.Controller {
    public enum Event { STEER, HOLD, ARRIVED, TIMEOUT, NO_FUEL }
    public record Step(Event event, Glide.Command command) {}

    private final Glide.Target target;
    private final BlockPos post;
    private final long started;
    private long holdSince = -1;

    /** {@code post} is the mooring post's block for a POST glide, else null; {@code started} is the overworld game time. */
    GlideController(Glide.Target target, BlockPos post, long started) {
        this.target = target; this.post = post; this.started = started;
    }
    Glide.Target target() { return target; }
    /** The tick the berth hold or the post arrival began, −1 before. */
    long holdSince() { return holdSince; }
    @Override public Autopilot.Mode mode() { return Autopilot.Mode.GLIDE; }

    /** Clears whatever else drives the ship, so the glide's throttle passes through the telegraph unchanged. */
    static void prepare(Ship ship) {
        ship.cruise = false; ship.telegraph = Telegraph.STOP;
        ship.holdAltitude = ship.headingLock = Double.NaN;
    }
    /** What a post arrival says: moored with a clamp that reaches, else why the ship only holds. */
    static String arrival(boolean hasClamp, boolean canMoor) {
        if (!hasClamp) return "message.skydock.glide_no_clamp";
        return canMoor ? "message.skydock.glide_moored" : "message.skydock.glide_cannot_moor";
    }

    /** One tick's decision and command; only {@link #holdSince} changes. */
    Step step(Ship ship, Glide.Craft craft, long now) {
        Event event = Event.STEER;
        if (now - started >= Glide.TIMEOUT) event = Event.TIMEOUT;
        else if (target.kind() != Glide.Kind.LANDING && ship.engines > 0 && ship.endurance == 0) event = Event.NO_FUEL;
        else if (holdSince < 0 && target.kind() == Glide.Kind.BERTH) {
            ShipPose berth = target.pose();
            if (Navigation.redockReady(Navigation.berth(ship.pose, new Vec3(berth.x(), berth.y(), berth.z()), berth.yaw()), ship.velocity.length())) {
                holdSince = now; event = Event.HOLD;
            }
        } else if (holdSince < 0 && target.kind() == Glide.Kind.POST && Glide.arrived(target.pose(), ship.pose)) {
            holdSince = now; event = Event.ARRIVED;
        }
        return new Step(event, Glide.command(target, ship.pose, ship.velocity, ship.yawVelocity, craft, holdSince >= 0));
    }

    /**
     * Runs from {@code ShipManager.tick} just before {@code ShipPhysics.step}, after the input expiries, so the velocity read here is the
     * one the physics steps from this tick.
     */
    @Override public void tick(MinecraftServer server, ServerLevel level, Ship ship) {
        if (post != null && level.isLoaded(post) && !(level.getBlockEntity(post) instanceof MooringPostBlockEntity)) {
            Autopilot.end(server, ship, "message.skydock.glide_post_gone"); return;
        }
        Step step = step(ship, Glide.Craft.of(ship), server.overworld().getGameTime());
        switch (step.event()) {
            case TIMEOUT -> { Autopilot.end(server, ship, "message.skydock.glide_timeout"); return; }
            case NO_FUEL -> { Autopilot.end(server, ship, "message.skydock.glide_no_fuel"); return; }
            case HOLD -> tell(server, ship, Component.translatable("message.skydock.glide_hold", Component.keybind("key.skydock.glide")));
            case ARRIVED -> {
                String key = arrival(Moorings.hasClamp(ship), Moorings.canMoor(level, ship));
                if (key.equals("message.skydock.glide_moored")) { Autopilot.end(server, ship, key); Moorings.moor(server, ship); return; }
                tell(server, ship, Component.translatable(key));
            }
            case STEER -> {}
        }
        Glide.Command command = step.command();
        ship.throttle = command.throttle(); ship.steering = command.steering(); ship.climb = command.climb(); ship.slide = command.slide();
    }
    /** Tells whoever flies the ship: the pilot, or the owner once the helm is released. */
    private static void tell(MinecraftServer server, Ship ship, Component text) {
        ServerPlayer flyer = ShipPhysics.flyerOnline(server, ship);
        if (flyer != null) ShipManager.tell(flyer, text);
    }
}
