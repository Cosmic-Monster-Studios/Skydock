package dev.skydock.client;

import dev.skydock.ship.Navigation;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipKind;
import dev.skydock.ship.ShipManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** The pirate on the helm panel: the alert names the nearest live pirate, and a crew's first encounter shows how to fight it. */
public final class PirateHud {
    /** A live pirate this close to the player raises the alert. */
    public static final double RANGE = 256;
    private PirateHud() {}

    /** The nearest live (not wrecked) NPC ship whose hull lies within {@code range} of {@code from}. */
    static Optional<Ship> nearestHostile(Vec3 from, Collection<Ship> ships, double range) {
        Ship best = null; double bestSq = range * range;
        for (Ship ship : ships) {
            if (ship.kind == ShipKind.PLAYER || ship.wrecked) continue;
            double d = ship.hullWorldBounds().distanceToSqr(from);
            if (d <= bestSq) { bestSq = d; best = ship; }
        }
        return Optional.ofNullable(best);
    }
    /** The Fire hint shows only during a player's first encounter, while a pirate is near. */
    static boolean hints(int encounters, boolean hostileNear) { return encounters == 1 && hostileNear; }

    private static Optional<Ship> hostile(Minecraft mc) {
        if (mc.level == null || mc.player == null) return Optional.empty();
        return nearestHostile(mc.player.position(), ShipManager.ships(mc.level), RANGE);
    }

    public static void init() {
        HudStatus.alert(view -> hostile(view.mc()).map(pirate -> {
            Vec3 at = view.mc().player.position(), centre = pirate.hullWorldBounds().getCenter();
            long metres = Math.round(Math.sqrt(pirate.hullWorldBounds().distanceToSqr(at)));
            double bearing = Math.toDegrees(Math.atan2(centre.x - at.x, -(centre.z - at.z)));
            return new HudStatus.Alert(HudStatus.PIRATE, I18n.get("hud.skydock.alert_pirate", I18n.get(pirate.name), metres, Navigation.compass(bearing)), HudStatus.RED);
        }));
        HudStatus.register(HudStatus.Slot.HINTS, 0, false, view -> {
            var profile = ClientCargo.profile();
            int encounters = profile == null ? 0 : profile.pirateEncounters;
            if (!hints(encounters, hostile(view.mc()).isPresent())) return List.of();
            return List.of(I18n.get("hud.skydock.hint_pirate", SkydockClient.keyLabel(HelmKeys.FIRE)));
        });
    }
}
