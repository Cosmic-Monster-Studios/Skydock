package dev.skydock.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import dev.skydock.network.ShipNetwork;
import dev.skydock.ship.Ship;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The Up and Down arrow keys ring the engine telegraph, B glides in, G fires the cannons, and this class sends the pilot's queued wheel and key steps to the server. */
public final class HelmKeys {
    static final KeyMapping TELEGRAPH_AHEAD = new KeyMapping("key.skydock.telegraph_ahead", InputConstants.KEY_UP, "key.categories.skydock");
    static final KeyMapping TELEGRAPH_ASTERN = new KeyMapping("key.skydock.telegraph_astern", InputConstants.KEY_DOWN, "key.categories.skydock");
    static final KeyMapping SLIDE_LEFT = new KeyMapping("key.skydock.slide_left", InputConstants.KEY_Q, "key.categories.skydock");
    static final KeyMapping SLIDE_RIGHT = new KeyMapping("key.skydock.slide_right", InputConstants.KEY_E, "key.categories.skydock");
    /** B: glide in to the berth, a mooring post or the ground; again at the berth, redock. */
    public static final KeyMapping GLIDE = new KeyMapping("key.skydock.glide", InputConstants.KEY_B, "key.categories.skydock");
    /** G: at the helm, fire every loaded cannon nobody mans that bears on the view; manning a cannon, fire it. */
    public static final KeyMapping FIRE = new KeyMapping("key.skydock.fire", InputConstants.KEY_G, "key.categories.skydock");
    /** The server takes one step per 2 ticks, so one per 3 keeps a tick of jitter. */
    private static final int TICKS_PER_STEP = 3;
    private static int sinceStep = TICKS_PER_STEP;
    private static long ticks;
    private static float lastSlide;
    private HelmKeys() {}

    public static void init() {
        KeyMappingRegistry.register(TELEGRAPH_AHEAD);
        KeyMappingRegistry.register(TELEGRAPH_ASTERN);
        KeyMappingRegistry.register(SLIDE_LEFT);
        KeyMappingRegistry.register(SLIDE_RIGHT);
        KeyMappingRegistry.register(GLIDE);
        KeyMappingRegistry.register(FIRE);
    }
    /** Side nozzles on the ship the player pilots, 0 when piloting none. */
    private static int sideNozzles(Ship ship) { return ship == null ? 0 : ship.handling().sideNozzles(); }
    /** Sends the slide axis before any early return, so a screen opening or the helm being released still sends the stop. */
    private static void tickSlide(Minecraft mc, Ship piloted) {
        ticks++;
        int nozzles = sideNozzles(piloted);
        boolean active = SlideInput.active(piloted != null, nozzles, mc.screen != null);
        float axis = active ? (SLIDE_RIGHT.isDown() ? 1 : 0) - (SLIDE_LEFT.isDown() ? 1 : 0) : 0;
        if (SlideInput.send(axis, lastSlide, ticks)) { ShipNetwork.input(ShipNetwork.SLIDE, axis, 0, 0); lastSlide = axis; }
        while (SLIDE_LEFT.consumeClick()) { /* drained */ }
        while (SLIDE_RIGHT.consumeClick()) { /* drained */ }
        if (mc.screen != null) return;
        for (KeyMapping vanilla : new KeyMapping[] {mc.options.keyDrop, mc.options.keyInventory}) {
            if (SlideInput.drains(piloted != null, nozzles, vanilla.same(SLIDE_LEFT) || vanilla.same(SLIDE_RIGHT))) while (vanilla.consumeClick()) { /* drained */ }
        }
    }
    public static void tick(Minecraft mc) {
        Ship piloted = SkydockClient.piloted();
        tickSlide(mc, piloted);
        // Drained before the helm check returns, so a gunner away from the helm still fires.
        while (FIRE.consumeClick()) if (mc.screen == null) {
            if (piloted != null) ShipNetwork.input(ShipNetwork.FIRE, 0, 0, 0);
            else if (Gunnery.manning(mc)) ShipNetwork.input(ShipNetwork.FIRE, 1, 0, 0);
        }
        // Drained before the helm check below returns, so presses made away from the helm never queue up for it; Ctrl+B is the narrator.
        while (GLIDE.consumeClick()) if (mc.screen == null && piloted != null && !Screen.hasControlDown()) ShipNetwork.input(ShipNetwork.GLIDE, 0, 0, 0);
        boolean helm = mc.screen == null && piloted != null;
        if (!helm) {
            while (TELEGRAPH_AHEAD.consumeClick()) { /* drained */ }
            while (TELEGRAPH_ASTERN.consumeClick()) { /* drained */ }
            ScrollInput.clearQueue();
            sinceStep = TICKS_PER_STEP;
            return;
        }
        while (TELEGRAPH_AHEAD.consumeClick()) ScrollInput.queueSteps(1);
        while (TELEGRAPH_ASTERN.consumeClick()) ScrollInput.queueSteps(-1);
        if (sinceStep < TICKS_PER_STEP) { sinceStep++; return; }
        int step = ScrollInput.takeStep();
        if (step != 0) { ShipNetwork.input(ShipNetwork.TELEGRAPH, 0, step, 0); sinceStep = 1; }
    }
}
