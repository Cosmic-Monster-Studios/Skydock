package dev.skydock.client;

import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientRawInputEvent;
import net.minecraft.client.Minecraft;

/**
 * The mouse wheel at the helm. The pilot's wheel rings the engine telegraph, sprint with the wheel zooms the ship view,
 * and seated crew zoom with the plain wheel. Notches queue here and {@link HelmKeys} sends them one step at a time.
 */
public final class ScrollInput {
    /** What a wheel notch does: ring the telegraph, zoom the ship view, or fall through to vanilla. */
    public enum Route { TELEGRAPH, ZOOM, PASS }
    /** The five steps between ASTERN and FLANK. */
    static final int MAX_QUEUED = 5;
    private static double pending;
    private static int queued;
    private ScrollInput() {}

    public static void init() {
        ClientRawInputEvent.MOUSE_SCROLLED.register((mc, amountX, amountY) -> {
            if (amountY == 0 || mc.screen != null) return EventResult.pass();
            Route route = route(SkydockClient.piloted() != null, SkydockClient.seated(), ShipCamera.active(), mc.options.keySprint.isDown());
            switch (route) {
                case TELEGRAPH -> {
                    double[] a = accumulate(pending, amountY);
                    pending = a[1];
                    queueSteps((int) a[0]);
                    return EventResult.interruptFalse();
                }
                case ZOOM -> {
                    if (ShipCamera.active()) ShipCamera.zoomBy(amountY);
                    return EventResult.interruptFalse();
                }
                default -> {
                    pending = 0;
                    return EventResult.pass();
                }
            }
        });
    }
    static Route route(boolean piloting, boolean seated, boolean cameraActive, boolean sprintDown) {
        if (piloting) return sprintDown ? Route.ZOOM : Route.TELEGRAPH;
        if (seated && cameraActive) return Route.ZOOM;
        return Route.PASS;
    }
    /** Adds a scroll amount to the pending fraction: {whole notches truncated toward zero, remainder}. */
    static double[] accumulate(double pending, double amount) {
        double total = pending + amount, whole = (total < 0 ? Math.ceil(total) : Math.floor(total)) + 0.0;
        return new double[] {whole, total - whole};
    }
    static int queue(int queued, int notches) { return Math.clamp((long) queued + notches, -MAX_QUEUED, MAX_QUEUED); }
    static int nextStep(int queued) { return Integer.signum(queued); }
    static void queueSteps(int notches) { queued = queue(queued, notches); }
    /** Removes and returns the next single step (-1, 0 or +1) from the queue. */
    static int takeStep() {
        int step = nextStep(queued);
        queued -= step;
        return step;
    }
    static void clearQueue() { queued = 0; pending = 0; }
}
