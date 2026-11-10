package dev.skydock.client;

import dev.skydock.network.ShipNetwork;
import dev.skydock.ship.CrewStation;
import dev.skydock.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import java.util.List;

/** A gunner fires the cannon they man with the attack button or the Fire key, and the panel tells pilots and gunners how. */
public final class Gunnery {
    /** Client ticks between fire inputs a held attack button sends; the server hears one per {@link dev.skydock.gun.CannonAim#INPUT_GAP}. */
    private static final int ATTACK_GAP = 2;
    private static long lastAttack = Long.MIN_VALUE / 2;
    private Gunnery() {}

    public static void init() {
        HudStatus.register(HudStatus.Slot.HINTS, 50, false, v -> switch (v.role()) {
            case PILOT -> v.ship().cannonPositions().isEmpty() ? List.of() : List.of(I18n.get("hud.skydock.ctl_fire", SkydockClient.keyLabel(HelmKeys.FIRE)));
            case SEATED -> manning(v.mc())
                    ? List.of(I18n.get("hud.skydock.ctl_fire", SkydockClient.keyLabel(v.mc().options.keyAttack) + "/" + SkydockClient.keyLabel(HelmKeys.FIRE)))
                    : List.of();
            case ABOARD -> List.of();
        });
    }

    /** Whether the local player mans a cannon aboard the ship they are seated on. */
    public static boolean manning(Minecraft mc) {
        if (mc.player == null) return false;
        Ship ship = SkydockClient.seatedShip();
        return ship != null && CrewStation.manned(ship, mc.player.getUUID()) != null;
    }

    /** While manning, the attack button fires the cannon (at most one input every {@link #ATTACK_GAP} ticks) instead of hitting; true while manning. */
    public static boolean attack(Minecraft mc) {
        if (!manning(mc)) return false;
        long now = SkydockClient.clientTick();
        if (now - lastAttack >= ATTACK_GAP) { lastAttack = now; ShipNetwork.input(ShipNetwork.FIRE, 1, 0, 0); }
        return true;
    }
}
