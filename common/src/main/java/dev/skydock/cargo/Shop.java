package dev.skydock.cargo;

import com.google.gson.JsonParser;
import dev.skydock.block.SkydockBlocks;
import dev.skydock.data.ShipPattern;
import dev.skydock.data.ShipPatterns;
import dev.skydock.engine.FuelOils;
import dev.skydock.ship.ShipManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Predicate;

/**
 * The reputation shop: rank-locked items and ship patterns bought with spent reputation (rank is kept), and the crate pattern
 * prize. Stock is data-driven via {@link ShopLoader}; the defaults below match the shipped {@code shop.json}.
 */
public final class Shop {
    /** Reputation granted instead of a crate pattern prize when the opener already owns every shop pattern. */
    public static final int PRIZE_REFUND = 200;
    static final String DEFAULTS = """
            {"entries": [
              {"rank": 1, "price": 60, "item": "skydock:warp_anchor"},
              {"rank": 1, "price": 40, "item": "skydock:shipwright_hammer"},
              {"rank": 2, "price": 120, "item": "skydock:lift_cell", "count": 16},
              {"rank": 2, "price": 150, "item": "skydock:steam_engine_controls"},
              {"rank": 2, "price": 200, "item": "skydock:aether_cannon"},
              {"rank": 2, "price": 40, "item": "skydock:aether_charge", "count": 16},
              {"rank": 2, "price": 100, "item": "skydock:armour_plate", "count": 16},
              {"rank": 3, "price": 400, "item": "skydock:turbine_engine_controls"},
              {"rank": 3, "price": 500, "pattern": "skydock:brig_freighter"},
              {"rank": 4, "price": 1200, "item": "skydock:aether_engine_breech"},
              {"rank": 4, "price": 1500, "pattern": "skydock:cruiser_freighter"},
              {"rank": 4, "price": 1800, "pattern": "skydock:ironclad_monitor"},
              {"rank": 5, "price": 4000, "pattern": "skydock:dreadnought_freighter"},
              {"rank": 5, "price": 5000, "pattern": "skydock:bastion"},
              {"rank": 5, "price": 200, "item": "skydock:brass_lantern", "count": 64},
              {"rank": 5, "price": 200, "item": "skydock:canvas_awning", "count": 64},
              {"rank": 5, "price": 200, "item": "skydock:timber_railing", "count": 64},
              {"rank": 5, "price": 200, "item": "skydock:signal_flag", "count": 64}
            ]}""";
    /** Turbine engine controls, the cell that makes a pattern a turbine design. */
    private static final Predicate<BlockState> TURBINE = s -> s.is(SkydockBlocks.TURBINE_ENGINE_CONTROLS.get());
    /** The running server, so a reload can resync open terminals; null while none runs. */
    private static volatile MinecraftServer server;
    /** Null until a reload sets data; the defaults resolve lazily because their items must be registered first. */
    private static volatile List<ShopEntry> loaded, defaults;
    private Shop() {}

    public static List<ShopEntry> defaults() {
        List<ShopEntry> d = defaults;
        if (d == null) defaults = d = ShopLoader.parse(JsonParser.parseString(DEFAULTS).getAsJsonObject());
        return d;
    }
    public static List<ShopEntry> entries() { List<ShopEntry> l = loaded; return l == null ? defaults() : l; }
    /** Null keeps the defaults. */
    public static void setData(List<ShopEntry> entries) { loaded = entries == null ? null : List.copyOf(entries); }
    /** Every loaded pattern the shop sells, once each, in shop order. */
    public static List<ResourceLocation> patterns() {
        return entries().stream().map(ShopEntry::pattern).filter(Objects::nonNull).distinct().filter(id -> ShipPatterns.get(id).isPresent()).toList();
    }

    public static void started(MinecraftServer started) { server = started; }
    public static void stopped(MinecraftServer stopped) { server = null; }
    /** After a reload changes the stock, every player looking at a terminal gets the new list. */
    static void resyncTerminals() {
        MinecraftServer s = server; if (s == null) return;
        s.execute(() -> { for (ServerPlayer player : s.getPlayerList().getPlayers()) if (player.containerMenu instanceof TerminalMenu) CargoService.sync(player); });
    }

    /**
     * What the client sends to buy an entry: its index in the low 16 bits and, above, the first 32 bits of a SHA-256 of what it
     * sells (rank, price, item id and count, pattern id), so a screen left open across a reload cannot buy whatever now sits at that
     * index. A cryptographic digest, not a linear hash, so nearby edits (a rank up and a price down) never share a fingerprint in practice.
     */
    public static long fingerprint(int index, ShopEntry entry) {
        return (identityHash(entry) & 0xFFFFFFFFL) << 16 | (index & 0xFFFF);
    }
    /** The first four bytes of SHA-256 over the entry's canonical identity string. */
    static int identityHash(ShopEntry entry) {
        String item = entry.item().isEmpty() ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entry.item().getItem()) + "*" + entry.item().getCount();
        String identity = entry.rank() + "\n" + entry.price() + "\n" + item + "\n" + (entry.pattern() == null ? "" : entry.pattern().toString());
        try { return ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8))).getInt(); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is required of every Java runtime", e); }
    }
    /** The entry a fingerprint names, or null when the index is out of range or the entry there has changed. */
    public static ShopEntry resolve(List<ShopEntry> entries, long fingerprint) {
        int index = (int) (fingerprint & 0xFFFF);
        if (fingerprint < 0 || index >= entries.size()) return null;
        ShopEntry entry = entries.get(index);
        return fingerprint(index, entry) == fingerprint ? entry : null;
    }

    /**
     * Empty on success, else the lang key saying why not. Success adds the price to {@code spent} and unlocks a pattern entry;
     * for an item entry the caller gives a copy of {@link ShopEntry#item()}.
     */
    public static String buy(CargoProfile profile, ShopEntry entry) {
        if (entry.rank() > profile.peakRank()) return "message.skydock.shop_rank";
        if (entry.isPattern() && profile.unlocked.contains(entry.pattern())) return "message.skydock.shop_owned";
        if (profile.balance() < entry.price()) return "message.skydock.shop_funds";
        profile.spent += entry.price();
        if (entry.isPattern()) profile.unlocked.add(entry.pattern());
        return "";
    }

    /**
     * Whether the fuel-oil gate shows a pattern: a steam twin only in a pack without fuel oil, a design with turbine controls only in
     * a pack with it, and any other always.
     */
    public static boolean fuelVisible(boolean hasTurbine, boolean isTwin, boolean oilAvailable) {
        return isTwin ? !oilAvailable : !hasTurbine || oilAvailable;
    }
    /** Whether a pattern is the steam twin of another: its marker alone decides, never its id. */
    public static boolean isTwin(ShipPattern pattern) { return pattern.steamTwinOf() != null; }
    /** Whether any cell of the pattern holds turbine engine controls. */
    public static boolean hasTurbine(ShipPattern pattern) { return hasTurbine(pattern, TURBINE); }
    public static boolean hasTurbine(ShipPattern pattern, Predicate<BlockState> turbine) {
        return pattern.blocks().stream().anyMatch(cell -> turbine.test(cell.state()));
    }

    /**
     * The fuel-oil gate ({@link #fuelVisible}) comes first: a design with turbine controls is hidden while the pack has no fuel oil, and a steam twin
     * while it has. Then the unlock kind decides: {@code NONE} is visible to everyone, {@code SHOP} and {@code PRIZE} to players who unlocked the
     * pattern (a twin unlocks with its original), and {@code NPC} to nobody.
     */
    public static boolean visible(Set<ResourceLocation> unlocked, ShipPattern pattern) {
        return visible(unlocked, pattern, TURBINE, FuelOils.available());
    }
    /** {@link #visible(Set, ShipPattern)} with the turbine test and the fuel-oil answer given: the seam tests use with stand-in blocks. */
    public static boolean visible(Set<ResourceLocation> unlocked, ShipPattern pattern, Predicate<BlockState> turbine, boolean oilAvailable) {
        if (!fuelVisible(hasTurbine(pattern, turbine), isTwin(pattern), oilAvailable)) return false;
        return switch (pattern.unlock()) {
            case NONE -> true;
            case SHOP, PRIZE -> unlocked.contains(pattern.unlockId());
            case NPC -> false;
        };
    }
    public static boolean visible(ServerPlayer player, ShipPattern pattern) {
        switch (pattern.unlock()) {
            case NONE: return visible(Set.of(), pattern);
            case NPC: return false;
            default: break;
        }
        // Read without creating a profile, so looking at a dock never dirties the saved data.
        CargoProfile profile = CargoSavedData.get(player.getServer()).profiles.get(player.getUUID());
        return profile != null && visible(profile.unlocked, pattern);
    }

    /** What a crate gave: an unlocked pattern, or the refund when every shop pattern was already owned, or neither. */
    public record Prize(ResourceLocation pattern, boolean refunded) {}

    /**
     * Rolls the crate's pattern prize ({@link CrateShow#patternPrize}) and applies nothing. When the opener owns every shop pattern, or the
     * shop has none loaded, the roll still decides whether a prize was won, and a won prize is a {@link #PRIZE_REFUND} refund.
     */
    static Prize roll(CargoProfile profile, CrateRank rank, List<ResourceLocation> shopPatterns, RandomSource random) {
        if (profile.unlocked.containsAll(shopPatterns)) {
            return CrateShow.triesPrize(rank, random) ? new Prize(null, true) : new Prize(null, false);
        }
        Optional<ResourceLocation> won = CrateShow.patternPrize(rank, profile.unlocked, shopPatterns, random);
        return won.isEmpty() ? new Prize(null, false) : new Prize(won.get(), false);
    }

    /** {@link #roll} applied to the profile: the pattern is unlocked, or the refund gained. */
    public static Prize cratePrize(CargoProfile profile, CrateRank rank, List<ResourceLocation> shopPatterns, RandomSource random) {
        Prize prize = roll(profile, rank, shopPatterns, random);
        if (prize.refunded()) profile.gain(PRIZE_REFUND);
        else if (prize.pattern() != null) profile.unlocked.add(prize.pattern());
        return prize;
    }

    /** Applies a crate's pattern prize to its opener's saved profile whether or not they are online, through {@link Rewards#grant}. */
    public static void awardCratePrize(MinecraftServer server, UUID opener, CrateRank rank, RandomSource random) {
        Prize prize = roll(CargoSavedData.get(server).peek(opener), rank, patterns(), random);
        if (prize.refunded()) Rewards.grant(server, opener, new Rewards.Grant(PRIZE_REFUND, null, List.of(), null), "message.skydock.crate_pattern_refund", PRIZE_REFUND);
        else if (prize.pattern() != null) Rewards.grant(server, opener, new Rewards.Grant(0, prize.pattern(), List.of(), null), "message.skydock.crate_pattern", patternName(prize.pattern()));
    }

    public static Component patternName(ResourceLocation id) {
        return shown(id).map(p -> (Component) Component.translatable(p.name())).orElseGet(() -> Component.translatable(id.toString()));
    }

    /** The pattern a shop entry for {@code id} shows the player: {@link #shown(ShipPattern, Optional, Predicate, boolean)} over the loaded patterns. */
    public static Optional<ShipPattern> shown(ResourceLocation id) {
        return ShipPatterns.get(id).map(p -> shown(p, ShipPatterns.steamTwin(p.id()), TURBINE, FuelOils.available()));
    }
    /**
     * The pattern whose name a shop entry shows: a turbine design hidden by the fuel-oil gate ({@link #fuelVisible}) shows its steam
     * {@code twin} when it has one, since that is what the player gets to build. What the entry buys and stores stays the original's id.
     */
    public static ShipPattern shown(ShipPattern pattern, Optional<ShipPattern> twin, Predicate<BlockState> turbine, boolean oilAvailable) {
        if (isTwin(pattern) || fuelVisible(hasTurbine(pattern, turbine), false, oilAvailable)) return pattern;
        return twin.orElse(pattern);
    }
}
