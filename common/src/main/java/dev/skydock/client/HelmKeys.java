package dev.skydock.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import dev.skydock.network.ShipNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** The Up and Down arrow keys ring the engine telegraph, and this class sends the pilot's queued wheel and key steps to the server. */
public final class HelmKeys {
    static final KeyMapping TELEGRAPH_AHEAD = new KeyMapping("key.skydock.telegraph_ahead", InputConstants.KEY_UP, "key.categories.skydock");
    static final KeyMapping TELEGRAPH_ASTERN = new KeyMapping("key.skydock.telegraph_astern", InputConstants.KEY_DOWN, "key.categories.skydock");
    /** The server takes one step per 2 ticks, so one per 3 keeps a tick of jitter. */
    private static final int TICKS_PER_STEP = 3;
    private static int sinceStep = TICKS_PER_STEP;
    private HelmKeys() {}

    public static void init() {
        KeyMappingRegistry.register(TELEGRAPH_AHEAD);
        KeyMappingRegistry.register(TELEGRAPH_ASTERN);
    }
    public static void tick(Minecraft mc) {
        boolean helm = mc.screen == null && SkydockClient.piloted() != null;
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
