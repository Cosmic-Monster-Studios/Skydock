package dev.skydock.harbour;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoService;
import dev.skydock.cargo.Offers;
import dev.skydock.cargo.TerminalSites;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The harbours a client knows of (§9.9): each cargo sync carries the {@link #SYNC_LIMIT} nearest known harbours within
 * {@link #SYNC_RADIUS} of the player, generated or predicted, and the list is resent once the player is {@link #RESYNC_DISTANCE} blocks
 * from where it was made. The chart marks them and the low-fuel alert points to the nearest.
 */
public final class Harbours {
    public static final int SYNC_RADIUS = 6000, SYNC_LIMIT = 16, LISTED = 20, RESYNC_DISTANCE = 1000, RESYNC_TICKS = 100;
    /** Where each online player's harbour list was made; transient, forgotten when they leave and when the server stops. */
    private static final Map<UUID, GlobalPos> origins = new HashMap<>();
    private Harbours() {}

    /**
     * The harbour terminals in {@code from}'s dimension within {@code radius} horizontally that are generated, or predicted and not
     * {@linkplain TerminalSites#shadowed shadowed} by a generated harbour, nearest first, at most {@code limit}.
     */
    public static List<CargoSavedData.Terminal> nearest(Collection<CargoSavedData.Terminal> terminals, GlobalPos from, double radius, int limit) {
        return terminals.stream()
                .filter(t -> t.kind() == CargoSavedData.TerminalKind.HARBOUR && t.pos().dimension().equals(from.dimension()) && Offers.distance(t.pos().pos(), from.pos()) <= radius)
                .filter(t -> t.generated() || !TerminalSites.shadowed(terminals, t.pos(), CargoSavedData.TerminalKind.HARBOUR))
                .sorted(Comparator.comparingDouble(t -> Offers.distance(t.pos().pos(), from.pos())))
                .limit(limit).toList();
    }

    /** The sync's {@code Harbours} list from {@code from}: {@code Pos}, {@code Pad} and, for an ungenerated one only, {@code Predicted}. */
    public static ListTag syncList(Collection<CargoSavedData.Terminal> terminals, GlobalPos from) {
        ListTag list = new ListTag();
        for (CargoSavedData.Terminal t : nearest(terminals, from, SYNC_RADIUS, SYNC_LIMIT)) {
            CompoundTag line = new CompoundTag();
            line.put("Pos", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, t.pos()).getOrThrow());
            line.putLong("Pad", t.pad().asLong());
            if (!t.generated()) line.putBoolean("Predicted", true);
            list.add(line);
        }
        return list;
    }

    /** Records where {@code player} stands as their list's origin and returns {@link #syncList} from there. */
    public static ListTag listFor(ServerPlayer player, Collection<CargoSavedData.Terminal> terminals) {
        GlobalPos here = here(player);
        origins.put(player.getUUID(), here);
        return syncList(terminals, here);
    }

    /** Whether a list made at {@code listedFrom} is due again at {@code now}: never listed, another dimension, or {@link #RESYNC_DISTANCE} away horizontally. */
    static boolean resyncDue(@Nullable GlobalPos listedFrom, GlobalPos now) {
        return listedFrom == null || !listedFrom.dimension().equals(now.dimension()) || Offers.distance(listedFrom.pos(), now.pos()) >= RESYNC_DISTANCE;
    }

    private static GlobalPos here(ServerPlayer player) { return GlobalPos.of(player.level().dimension(), player.blockPosition()); }

    /** Every {@link #RESYNC_TICKS} ticks, resyncs each online player whose list was made too far away. */
    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % RESYNC_TICKS != 0) return;
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers()))
            if (resyncDue(origins.get(player.getUUID()), here(player))) CargoService.sync(player);
    }

    public static void init() {
        TickEvent.SERVER_PRE.register(Harbours::tick);
        PlayerEvent.PLAYER_QUIT.register(player -> origins.remove(player.getUUID()));
        LifecycleEvent.SERVER_STOPPED.register(server -> origins.clear());
    }
}
