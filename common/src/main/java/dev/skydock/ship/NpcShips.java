package dev.skydock.ship;

import dev.skydock.cargo.CargoPodItem;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoService;
import dev.skydock.cargo.Contract;
import dev.skydock.cargo.Delivery;
import dev.skydock.cargo.PodCargo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** Ships no player owns: pirates. Settles the pods they escape with. */
public final class NpcShips {
    private NpcShips() {}

    /**
     * Loses each stolen pod to its contract, as a pod that fell out of the world is lost. Returns the holders whose contract changed:
     * a pod already delivered or lost, or one whose contract is gone, changes nothing.
     */
    public static Set<UUID> settle(CargoSavedData data, Collection<PodCargo> stolen) { return lost(data, stolen).keySet(); }

    /** The cargo names lost, by holder, in the order their pods were settled. */
    private static Map<UUID, Set<String>> lost(CargoSavedData data, Collection<PodCargo> stolen) {
        Map<UUID, Set<String>> changed = new LinkedHashMap<>();
        for (PodCargo pod : List.copyOf(stolen)) {
            Map.Entry<UUID, Contract> holder = data.findContract(pod.tag().contract());
            if (holder == null) continue;
            Contract contract = holder.getValue(); int index = pod.tag().index();
            // read the change from the contract: lose answers a real loss that does not settle exactly as it answers a repeat
            boolean before = contract.lost.contains(index);
            Delivery.Result result = Delivery.lose(contract, index);
            if (before || !contract.lost.contains(index)) continue;
            CargoService.applyResult(data, holder.getKey(), contract, result);
            changed.computeIfAbsent(holder.getKey(), k -> new LinkedHashSet<>()).add(contract.cargoKey);
        }
        return changed;
    }

    /** Settles the stolen pods and tells each holder: at once when online, else at their next terminal visit. */
    public static void settleAndTell(MinecraftServer server, Collection<PodCargo> stolen) {
        if (stolen.isEmpty()) return;
        CargoSavedData data = CargoSavedData.get(server);
        lost(data, stolen).forEach((holder, cargo) -> {
            ServerPlayer online = server.getPlayerList().getPlayer(holder);
            if (online != null) {
                for (String key : cargo) ShipManager.tell(online, "message.skydock.pirate_cargo_lost", Component.translatable(CargoPodItem.nameKey(key)));
                CargoService.sync(online);
            } else {
                data.profile(holder).pirated.addAll(cargo);
                data.setDirty();
            }
        });
    }

    /** The pods {@code ship} holds, which it gives up: its list is emptied. Empty, and nothing changed, for a ship with no entry. */
    public static List<PodCargo> takeStolen(ShipSavedData data, UUID ship) {
        ShipSavedData.NpcRegion entry = data.npcLive.get(ship);
        if (entry == null) return List.of();
        List<PodCargo> taken = List.copyOf(entry.stolen());
        entry.stolen().clear();
        data.setDirty();
        return taken;
    }
}
