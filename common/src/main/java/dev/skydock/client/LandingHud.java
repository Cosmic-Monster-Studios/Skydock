package dev.skydock.client;

import dev.skydock.ship.Ramps;
import net.minecraft.client.resources.language.I18n;
import java.util.Optional;

/** The LANDED alert while the ship rests on its landing skids, and RAMP OCCUPIED for the pilot of a moored ship while someone stands on a ramp. */
public final class LandingHud {
    private LandingHud() {}
    public static void init() {
        HudStatus.alert(view -> view.ship().landed
                ? Optional.of(new HudStatus.Alert(HudStatus.LANDED, I18n.get("hud.skydock.alert_landed"), HudStatus.TEAL))
                : Optional.empty());
        // The pilot test comes first, so the entity query runs only for the pilot of a moored ship.
        HudStatus.alert(view -> view.role() == HudStatus.Role.PILOT && view.ship().moored && Ramps.standing(view.mc().level, view.ship())
                ? Optional.of(new HudStatus.Alert(HudStatus.RAMP, I18n.get("hud.skydock.alert_ramp"), HudStatus.AMBER))
                : Optional.empty());
    }
}
