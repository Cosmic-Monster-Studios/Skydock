package dev.skydock.client;

import net.minecraft.client.resources.language.I18n;
import java.util.Optional;

/** The LANDED alert while the ship rests on its landing skids. */
public final class LandingHud {
    private LandingHud() {}
    public static void init() {
        HudStatus.alert(view -> view.ship().landed
                ? Optional.of(new HudStatus.Alert(HudStatus.LANDED, I18n.get("hud.skydock.alert_landed"), HudStatus.TEAL))
                : Optional.empty());
    }
}
