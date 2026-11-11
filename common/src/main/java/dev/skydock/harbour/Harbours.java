package dev.skydock.harbour;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.skydock.cargo.CargoSavedData;
import dev.skydock.cargo.CargoService;
import dev.skydock.cargo.Offers;
import dev.skydock.cargo.TerminalSites;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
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

    /**
     * Whether any harbour terminal, generated or predicted, lies in {@code at}'s dimension within {@code range} of it horizontally:
     * pirates start no encounter in such safe water and break off there.
     */
    static boolean within(Collection<CargoSavedData.Terminal> terminals, GlobalPos at, double range) {
        for (CargoSavedData.Terminal t : terminals)
            if (t.kind() == CargoSavedData.TerminalKind.HARBOUR && t.pos().dimension().equals(at.dimension()) && Offers.distance(t.pos().pos(), at.pos()) <= range) return true;
        return false;
    }

    /** {@link #within(Collection, GlobalPos, double)} over the server's known terminals; the pirates' harbour query. */
    public static boolean within(ServerLevel level, Vec3 at, double range) {
        return within(CargoSavedData.get(level.getServer()).terminals.values(), GlobalPos.of(level.dimension(), BlockPos.containing(at)), range);
    }

    /**
     * {@code /skydock harbour list}: the known harbours within {@link #SYNC_RADIUS} of the caller, nearest first, the first {@link #LISTED}
     * printed. Around a player it first walks the harbour regions, which records their predictions; the console lists from 0, 0 in the
     * overworld without walking. Returns how many are known.
     */
    public static int list(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        ServerPlayer caller = source.getPlayer();
        GlobalPos from;
        if (caller != null) {
            ServerLevel level = caller.serverLevel();
            TerminalSites.near(level, caller.blockPosition(), 1, SYNC_RADIUS, TerminalSites.HARBOUR_SITE);
            from = here(caller);
        } else from = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        List<CargoSavedData.Terminal> known = nearest(CargoSavedData.get(server).terminals.values(), from, SYNC_RADIUS, Integer.MAX_VALUE);
        source.sendSuccess(() -> Component.translatable("message.skydock.harbour_cmd_list", known.size(), Math.min(LISTED, known.size())), false);
        for (CargoSavedData.Terminal t : known.subList(0, Math.min(LISTED, known.size()))) {
            String dimension = t.pos().dimension().location().toString(), pos = t.pos().pos().toShortString();
            long blocks = Math.round(Offers.distance(t.pos().pos(), from.pos()));
            source.sendSuccess(() -> t.generated()
                    ? Component.translatable("message.skydock.harbour_cmd_generated", dimension, pos, t.pad().toShortString(), blocks)
                    : Component.translatable("message.skydock.harbour_cmd_predicted", dimension, pos, blocks), false);
        }
        return known.size();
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
        // Runs after PirateDirector.init(): pirates start no encounter within SAFE_HARBOUR of a known harbour and break off within BREAK_OFF_HARBOUR.
        dev.skydock.pirate.PirateDirector.harbourWithin = Harbours::within;
    }
}
