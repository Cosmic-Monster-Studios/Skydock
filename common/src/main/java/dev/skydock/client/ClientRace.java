package dev.skydock.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.skydock.race.GhostTrack;
import dev.skydock.race.Medals;
import dev.skydock.race.RaceGeometry;
import dev.skydock.race.RaceNetwork;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipPose;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The racer's own copy of their run, from the server's race packets: the berth line's race text, which gates are behind, and the ghost of
 * their best run on the course. Only the racer's client is sent a run, so only the racer sees any of it.
 */
public final class ClientRace {
    /** Ticks a finished result stays on the berth line. */
    static final int RESULT_TICKS = 100;
    static final float GHOST_ALPHA = .35f;
    static final int GHOST_RGB = 0xE8C35A;
    private static final String RUN = "run", END = "end";

    private static RaceNetwork.RunState held;
    private static long receivedTick;
    private static List<GhostTrack.Sample> ghost = List.of();
    private static RaceNetwork.BoardView board;
    private ClientRace() {}

    /** The {@code RaceNetwork.clientReceiver}: stamps the packet with the client's game time. */
    public static void receive(RaceNetwork.Race payload) { receive(payload, gameTime()); }

    static void receive(RaceNetwork.Race payload, long clientTick) {
        switch (payload.data().getString("Kind")) {
            case RUN -> {
                RaceNetwork.RunState next = RaceNetwork.RunState.load(payload.data());
                // Only a run's first packet carries the gates and the ghost; later ones keep what the first brought.
                if (next.gates().isEmpty() && held != null && RUN.equals(held.kind()) && java.util.Objects.equals(held.course(), next.course()))
                    next = new RaceNetwork.RunState(next.kind(), next.course(), next.name(), next.lap(), next.laps(), next.elapsed(), next.last(), next.best(),
                            next.split(), next.next(), held.gates(), held.ghost(), held.ghostTier());
                else ghost = GhostTrack.unpack(next.ghost());
                held = next; receivedTick = clientTick;
            }
            case END -> { held = RaceNetwork.RunState.load(payload.data()); receivedTick = clientTick; ghost = List.of(); }
            case "clear" -> { held = null; ghost = List.of(); }
            case "board" -> board = RaceNetwork.BoardView.load(payload.data());
            default -> {}
        }
    }

    public static Optional<RaceNetwork.RunState> run() { return run(gameTime()); }

    /** The run held, or a finished result for {@link #RESULT_TICKS} after it arrived. */
    static Optional<RaceNetwork.RunState> run(long clientTick) {
        if (held == null) return Optional.empty();
        if (END.equals(held.kind()) && clientTick - receivedTick > RESULT_TICKS) return Optional.empty();
        return Optional.of(held);
    }

    public static Optional<RaceNetwork.BoardView> board() { return Optional.ofNullable(board); }

    public static void clear() { held = null; ghost = List.of(); board = null; receivedTick = 0; }

    /** The run's clock in centiseconds: counting on from the last packet while running, the final time after the finish. */
    public static int elapsed(long clientTick, float partial) {
        if (held == null) return 0;
        if (!RUN.equals(held.kind())) return held.elapsed();
        return held.elapsed() + (int) ((clientTick - receivedTick + partial) * 5);
    }

    /** Whether lap gate {@code index} is behind the racer this lap: never the start, every ring once heading home. */
    public static boolean passed(int index, int next) { return index != 0 && (next == 0 || index < next); }

    public static boolean isNext(BlockPos gate) {
        int index = indexOf(gate);
        return index >= 0 && index == held.next();
    }

    public static boolean isPassed(BlockPos gate) {
        int index = indexOf(gate);
        return index >= 0 && passed(index, held.next());
    }

    private static int indexOf(BlockPos gate) {
        if (held == null || !RUN.equals(held.kind())) return -1;
        List<RaceNetwork.GateView> gates = held.gates();
        for (int i = 0; i < gates.size(); i++) if (gates.get(i).pos().equals(gate)) return i;
        return -1;
    }

    /** Where the ghost is {@code seconds} into the run: the start gate's corner plus the track's pose, until the track ends. */
    static Optional<ShipPose> ghostPose(double seconds) {
        // GhostTrack.at cannot play an empty track.
        if (held == null || !RUN.equals(held.kind()) || held.gates().isEmpty() || ghost.isEmpty() || seconds > GhostTrack.duration(ghost)) return Optional.empty();
        BlockPos corner = held.gates().get(0).pos();
        GhostTrack.Sample s = GhostTrack.at(ghost, Math.max(0, seconds));
        return Optional.of(new ShipPose(corner.getX() + s.x(), corner.getY() + s.y(), corner.getZ() + s.z(), s.yaw()));
    }

    /** The berth slot's race lines, for the pilot only: course, lap and clock; last and best lap and the split; the way to the next gate. */
    static List<String> lines(HudStatus.View view) {
        if (view.role() != HudStatus.Role.PILOT) return List.of();
        long tick = view.mc() == null || view.mc().level == null ? 0 : view.mc().level.getGameTime();
        Optional<RaceNetwork.RunState> found = run(tick);
        if (found.isEmpty()) return List.of();
        RaceNetwork.RunState state = found.get();
        if (END.equals(state.kind())) return List.of(I18n.get("hud.skydock.race_finished", Medals.time(state.elapsed())));
        float partial = view.mc() == null ? 0 : view.mc().getTimer().getGameTimeDeltaPartialTick(false);
        String name = state.name().isEmpty() ? I18n.get("message.skydock.race_unnamed") : state.name();
        List<String> lines = new ArrayList<>();
        lines.add(I18n.get("hud.skydock.race_lap", name, state.lap(), state.laps(), Medals.time(elapsed(tick, partial))));
        String split = "--";
        if (state.split().isPresent()) {
            int s = state.split().getAsInt();
            split = (s < 0 ? ChatFormatting.GREEN : ChatFormatting.RED) + Medals.split(s) + ChatFormatting.RESET;
        }
        lines.add(I18n.get("hud.skydock.race_laps", state.last() < 0 ? "--" : Medals.time(state.last()), state.best() < 0 ? "--" : Medals.time(state.best()), split));
        List<RaceNetwork.GateView> gates = state.gates();
        if (!gates.isEmpty()) {
            int next = state.next() >= 0 && state.next() < gates.size() ? state.next() : 0;
            RaceNetwork.GateView gate = gates.get(next);
            Navigation.Berth way = Navigation.berth(view.ship().pose, RaceGeometry.centre(gate.pos(), gate.radius()), 0);
            String distance = String.valueOf(Math.round(way.distance())), bearing = Navigation.compass(way.bearing());
            lines.add(next == 0 ? I18n.get("hud.skydock.race_home", distance, bearing) : I18n.get("hud.skydock.race_next", gate.number(), distance, bearing));
        }
        return lines;
    }

    public static void init() {
        HudStatus.register(HudStatus.Slot.BERTH, 100, true, ClientRace::lines);
        TranslucentPass.register(ClientRace::drawGhost);
    }

    /**
     * Draws the piloted ship's ghost. {@code poses} is only moved by minus the eye, and {@code drawGhost} subtracts the eye itself, so it
     * is ignored and the view matrix is built from the camera's rotation.
     */
    private static void drawGhost(PoseStack poses, MultiBufferSource.BufferSource buffers, Camera camera, float partialTick) {
        Ship ship = SkydockClient.piloted();
        if (ship == null || ghost.isEmpty()) return;
        Optional<ShipPose> pose = ghostPose(elapsed(gameTime(), partialTick) / 100.0);
        if (pose.isEmpty()) return;
        Matrix4f view = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()));
        Vec3 eye = camera.getPosition();
        ShipRenderer.drawGhost(ship, pose.get(), GHOST_ALPHA, GHOST_RGB, view, RenderSystem.getProjectionMatrix(), eye);
    }

    private static long gameTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc == null || mc.level == null ? 0 : mc.level.getGameTime();
    }
}
