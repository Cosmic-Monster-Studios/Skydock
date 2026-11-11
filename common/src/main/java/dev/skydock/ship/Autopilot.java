package dev.skydock.ship;

import dev.skydock.network.ShipNetwork;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Whatever flies a ship in place of its pilot: a docking glide, a route or an NPC captain. This class holds the rules that end one:
 * pilot input, a collision, a touchdown, a summon, a mooring and the lapses that stop an unattended drive.
 */
public final class Autopilot {
    /** The order is the drive byte's autopilot field: OFF 0, GLIDE 1, ROUTE 2, NPC 3. */
    public enum Mode { OFF, GLIDE, ROUTE, NPC }
    public enum Input { STEER, THRUST, CLIMB, TELEGRAPH, SLIDE, GLIDE_KEY, TOGGLE }
    public enum Response { END, MOVE_ALTITUDE, SET_SPEED, IGNORE }
    public interface Controller {
        Mode mode();
        void tick(MinecraftServer server, ServerLevel level, Ship ship);
        /** Called on the first tick after a collision pause. */
        default void resumed(Ship ship) {}
    }
    /** Ticks an NPC autopilot holds still after a collision or a touchdown. */
    public static final int NPC_PAUSE = 20;
    /** The smallest input component that counts as the pilot touching the controls. */
    private static final float DEAD_ZONE = .001f;

    private Autopilot() {}

    /** How an autopilot in {@code mode} answers a pilot input. OFF answers nothing and is never asked. */
    public static Response respond(Mode mode, Input input) {
        return switch (mode) {
            case GLIDE -> Response.END;
            case ROUTE -> switch (input) {
                case CLIMB -> Response.MOVE_ALTITUDE;
                case TELEGRAPH -> Response.SET_SPEED;
                case SLIDE -> Response.IGNORE;
                default -> Response.END;
            };
            case NPC, OFF -> Response.IGNORE;
        };
    }
    /** The control components the pilot is actually moving, in STEER, THRUST, CLIMB order; the client sends zeros all the time. */
    static List<Input> inputs(float throttle, float steering, float climb) {
        List<Input> out = new ArrayList<>(3);
        if (Math.abs(steering) > DEAD_ZONE) out.add(Input.STEER);
        if (Math.abs(throttle) > DEAD_ZONE) out.add(Input.THRUST);
        if (Math.abs(climb) > DEAD_ZONE) out.add(Input.CLIMB);
        return out;
    }
    /** Hands the ship to {@code controller}: cruise goes off, any pause is dropped and a replaced route forgets its table. Nothing is sent. */
    static void attach(Ship ship, Controller controller) {
        drop(ship);
        ship.autopilot = controller; ship.autopilotMode = controller.mode().ordinal();
        ship.cruise = false; ship.autopilotPausedUntil = 0;
    }
    public static void engage(MinecraftServer server, Ship ship, Controller controller) {
        attach(ship, controller);
        ShipNetwork.syncPose(server, ship);
    }
    /**
     * Ends the ship's autopilot and tells whoever flies the ship {@code messageKey} (null: silently). A glide leaves no input of its own
     * behind. A no-op when no autopilot is engaged.
     */
    public static void end(MinecraftServer server, Ship ship, String messageKey) {
        if (ship.autopilot == null) return;
        Mode mode = ship.autopilot.mode();
        drop(ship); ship.autopilotPausedUntil = 0;
        if (mode == Mode.GLIDE) ship.throttle = ship.steering = ship.climb = ship.slide = 0;
        if (server == null) return;
        if (messageKey != null) {
            ServerPlayer flyer = ShipPhysics.flyerOnline(server, ship);
            if (flyer != null) ShipManager.tell(flyer, messageKey);
        }
        ShipNetwork.syncPose(server, ship);
    }
    /** Lets go of the ship's controller; a route also forgets its table and leg, so it does not resume after a restart. */
    public static void drop(Ship ship) {
        if (ship.autopilot != null && ship.autopilot.mode() == Mode.ROUTE) { ship.routeTable = null; ship.routeLeg = 0; }
        ship.autopilot = null; ship.autopilotMode = 0;
    }
    /** Whether the end rules (pilot gone, crew gone, unattended) apply: a glide and a route, never an NPC. */
    static boolean lapses(Mode mode) { return mode == Mode.GLIDE || mode == Mode.ROUTE; }
    /** Ends a glide or route silently; an NPC autopilot flies on. */
    static void lapse(MinecraftServer server, Ship ship) {
        if (ship.autopilot != null && lapses(ship.autopilot.mode())) end(server, ship, null);
    }
    /** Whether a pause set to end at {@code pausedUntil} (0 for none) is over at {@code now}, so the controller resumes this tick. */
    static boolean resumeDue(long now, long pausedUntil) { return pausedUntil != 0 && now >= pausedUntil; }
    /** Runs the autopilot for one tick, unless it is paused; the first tick after a pause tells it that it resumed. */
    public static void tick(MinecraftServer server, ServerLevel level, Ship ship) {
        Controller controller = ship.autopilot;
        if (controller == null) return;
        if (ship.autopilotPausedUntil != 0) {
            if (!resumeDue(server.overworld().getGameTime(), ship.autopilotPausedUntil)) return;
            ship.autopilotPausedUntil = 0;
            controller.resumed(ship);
        }
        controller.tick(server, level, ship);
    }
    /** Applies the autopilot's answer to a pilot input. True when the input is dropped. */
    public static boolean onInput(MinecraftServer server, Ship ship, Input input) {
        if (ship.autopilot == null) return false;
        Mode mode = ship.autopilot.mode();
        return switch (respond(mode, input)) {
            case END -> { end(server, ship, mode == Mode.GLIDE ? "message.skydock.glide_input" : null); yield false; }
            case IGNORE -> true;
            case MOVE_ALTITUDE, SET_SPEED -> false;
        };
    }
    /** The ship struck something: a glide ends and says so, a route ends silently, an NPC holds still for {@link #NPC_PAUSE}. */
    public static void collided(MinecraftServer server, Ship ship) { stopped(server, ship, "message.skydock.glide_collision"); }
    /** The ship touched down on its skids: a landing glide ends there and moors with a clamp aboard; any other glide just ends. */
    static void touchedDown(MinecraftServer server, Ship ship) {
        if (ship.autopilot instanceof GlideController glide && glide.target().kind() == Glide.Kind.LANDING) {
            if (Moorings.hasClamp(ship)) { end(server, ship, "message.skydock.glide_landed"); Moorings.moor(server, ship); }
            else end(server, ship, "message.skydock.glide_no_clamp");
            return;
        }
        stopped(server, ship, "message.skydock.glide_touchdown");
    }
    private static void stopped(MinecraftServer server, Ship ship, String glideKey) {
        if (ship.autopilot == null) return;
        switch (ship.autopilot.mode()) {
            case GLIDE -> end(server, ship, glideKey);
            case NPC -> ship.autopilotPausedUntil = server.overworld().getGameTime() + NPC_PAUSE;
            default -> end(server, ship, null);
        }
    }
}
