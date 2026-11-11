package dev.skydock.client;

import dev.skydock.cargo.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import java.util.ArrayList;
import java.util.List;

/** The local player's cargo profile, rank ladder, shop stock and contract destinations as last synced by the server. */
public final class ClientCargo {
    /** A shop entry in server order (its index is what {@link CargoNetwork#BUY} sends) and, for a pattern, the pattern's name key or text. */
    public record Listing(int index, ShopEntry entry, String patternName) {}
    private static CargoProfile profile = new CargoProfile();
    private static List<Listing> shop = List.of();
    private static List<CargoNetwork.Destination> destinations = List.of();
    private static List<Rank> ranks = CargoRanks.defaults();
    private static List<Site> sites = List.of();
    private ClientCargo() {}

    /** A terminal the chart shows: a registered outpost from the sync's {@code Terminals}, or a known harbour (generated or {@code predicted}) from its {@code Harbours}. */
    public record Site(net.minecraft.core.GlobalPos pos, net.minecraft.core.BlockPos pad, boolean harbour, boolean predicted) {}
    public static List<Site> sites() { return sites; }

    public static CargoProfile profile() { return profile; }
    public static List<CargoNetwork.Destination> destinations() { return destinations; }
    public static List<Rank> ranks() { return ranks; }
    public static List<Listing> shop() { return shop; }

    /** The pad the server resolved for a contract's destination, or null when the sync named none. */
    public static net.minecraft.core.BlockPos pad(long contract) { for (CargoNetwork.Destination d : destinations) if (d.contract() == contract) return d.pad(); return null; }
    /** The highest synced rank the reputation reaches. */
    public static Rank rank(int reputation) { Rank best = ranks.getFirst(); for (Rank r : ranks) if (r.threshold() <= reputation) best = r; return best; }
    public static Rank byLevel(int level) { for (Rank r : ranks) if (r.level() == level) return r; return ranks.getFirst(); }

    /** Back to the state before any sync, for leaving a world: the next server's cargo never shows this one's. */
    public static void clear() { profile = new CargoProfile(); shop = List.of(); destinations = List.of(); ranks = CargoRanks.defaults(); sites = List.of(); }

    public static void receive(CargoNetwork.Sync sync) {
        CompoundTag tag = sync.profile();
        List<Rank> ladder = new ArrayList<>(); for (Tag t : tag.getList("Ranks", Tag.TAG_COMPOUND)) ladder.add(Rank.load((CompoundTag) t));
        List<Listing> stock = new ArrayList<>(); ListTag lines = tag.getList("Shop", Tag.TAG_COMPOUND);
        for (int i = 0; i < lines.size(); i++) { CompoundTag line = lines.getCompound(i); ShopEntry e = ShopEntry.load(line); stock.add(new Listing(i, e, line.contains("Name") ? line.getString("Name") : e.pattern() == null ? "" : e.pattern().toString())); }
        shop = List.copyOf(stock);
        List<Site> known = new ArrayList<>(); ListTag terminals = tag.getList("Terminals", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(terminals.size(), CargoService.KNOWN_SITES); i++) {
            CompoundTag entry = terminals.getCompound(i);
            net.minecraft.core.GlobalPos at = net.minecraft.core.GlobalPos.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, entry.get("Pos")).result().orElse(null);
            if (at != null && entry.contains("Pad", Tag.TAG_LONG)) known.add(new Site(at, net.minecraft.core.BlockPos.of(entry.getLong("Pad")), false, false));
        }
        ListTag harbours = tag.getList("Harbours", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(harbours.size(), dev.skydock.harbour.Harbours.SYNC_LIMIT); i++) {
            CompoundTag entry = harbours.getCompound(i);
            net.minecraft.core.GlobalPos at = net.minecraft.core.GlobalPos.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, entry.get("Pos")).result().orElse(null);
            if (at != null && entry.contains("Pad", Tag.TAG_LONG)) known.add(new Site(at, net.minecraft.core.BlockPos.of(entry.getLong("Pad")), true, entry.getBoolean("Predicted")));
        }
        sites = List.copyOf(known);
        profile = CargoProfile.load(tag); destinations = List.copyOf(sync.destinations()); ranks = ladder.isEmpty() ? CargoRanks.defaults() : List.copyOf(ladder);
    }
}
