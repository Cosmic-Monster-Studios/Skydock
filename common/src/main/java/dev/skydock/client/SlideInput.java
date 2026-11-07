package dev.skydock.client;

/** When the Slide keys act and when they take over Drop and Inventory; pure, so it needs no game classes. */
final class SlideInput {
    private SlideInput() {}

    /** Slide keys steer only a pilot at a ship with side nozzles, and never while a screen is open. */
    static boolean active(boolean piloting, int sideNozzles, boolean screenOpen) { return piloting && sideNozzles > 0 && !screenOpen; }

    /** A changed axis goes at once, a held one every second tick, and a release sends one stop. */
    static boolean send(float axis, float lastSent, long tick) { return axis != lastSent || axis != 0 && tick % 2 == 0; }

    /** Drop and Inventory lose their clicks only at a side-nozzle helm, and only when a Slide key shares their key. */
    static boolean drains(boolean piloting, int sideNozzles, boolean sharesKey) { return piloting && sideNozzles > 0 && sharesKey; }
}
