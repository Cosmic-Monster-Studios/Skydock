package dev.skydock.client;

import dev.skydock.ship.DriveTelemetry;
import dev.skydock.ship.Navigation;
import dev.skydock.ship.ShipPose;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The low-fuel alert (§9.9): with under {@link #LOW_FUEL_SECONDS} of fuel, the pilot's and seated crew's alert slot names the nearest
 * known harbour in this dimension, by distance, bearing and height. With no harbour known it shows nothing.
 */
public final class HarbourHud {
    /** Endurance, in seconds at the current output, under which the alert shows. */
    public static final int LOW_FUEL_SECONDS = 300;
    private HarbourHud() {}

    /** Whether {@code endurance} seconds of fuel is low; a ship without engines ({@link DriveTelemetry#NO_ENGINES}) never is. */
    static boolean lowFuel(int endurance) { return endurance != DriveTelemetry.NO_ENGINES && endurance < LOW_FUEL_SECONDS; }

    /** The harbour among {@code sites} in {@code dimension} whose pad is horizontally nearest the ship. */
    static Optional<ClientCargo.Site> nearestHarbour(ShipPose pose, ResourceKey<Level> dimension, List<ClientCargo.Site> sites) {
        return sites.stream().filter(s -> s.harbour() && s.pos().dimension().equals(dimension))
                .min(Comparator.comparingDouble(s -> Math.hypot(s.pad().getX() + .5 - pose.x(), s.pad().getZ() + .5 - pose.z())));
    }

    public static void init() {
        HudStatus.alert(view -> {
            if (view.role() == HudStatus.Role.ABOARD || !lowFuel(view.ship().endurance)) return Optional.empty();
            return nearestHarbour(view.ship().pose, view.ship().dimension, ClientCargo.sites()).map(site -> {
                Navigation.Berth berth = Navigation.berth(view.ship().pose, Vec3.atCenterOf(site.pad()), 0);
                String[] text = Navigation.berthText(berth);
                return new HudStatus.Alert(HudStatus.LOW_FUEL, I18n.get("hud.skydock.alert_low_fuel", text[0], text[1], Navigation.compass(berth.bearing()), text[2]), HudStatus.AMBER);
            });
        });
    }
}
