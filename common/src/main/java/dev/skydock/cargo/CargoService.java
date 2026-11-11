package dev.skydock.cargo;

import dev.skydock.block.SkydockBlocks;
import dev.skydock.data.ShipPatterns;
import dev.skydock.network.ShipNetwork;
import dev.skydock.ship.Ship;
import dev.skydock.ship.ShipManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** What a cargo terminal does for a player: accepting offers, delivering pods, abandoning contracts, and keeping the client in sync. */
public final class CargoService {
    public static final int MAX_CONTRACTS = 3;
    public static final double DELIVERY_RANGE = 32;
    /** A predicted outpost site is replaced by the terminal that generates near it; contracts bound for the site follow it. */
    public static final double SITE_MATCH = 64;
    /** A contract still open this long (two in-game days of game time) past its deadline expires: its missing pods count as lost. */
    public static final long EXPIRY_GRACE = 2 * Offers.DAY_TICKS;
    /** How often, in server ticks, every profile is checked for expired contracts. */
    static final int EXPIRY_CHECK_TICKS = 1200;
    private CargoService() {}

    /** Empty when the offer may be accepted, else the lang key saying why not (the inventory check is the caller's). */
    public static String acceptRefusal(CargoProfile profile, Offer offer, int playerRank) {
        if (offer.rankLevel() > playerRank) return "message.skydock.cargo_rank_locked";
        if (profile.contracts.size() >= MAX_CONTRACTS) return "message.skydock.cargo_full";
        return "";
    }
    public static long deadline(long now, int days) { return now + days * Offers.DAY_TICKS; }

    /** Applies a delivery's (or a loss's) consequences to the holder: a stranger-earned completion crate is queued, a settled contract dropped and its id voided. */
    public static void applyResult(CargoSavedData data, UUID holder, Contract contract, Delivery.Result result) {
        CargoProfile p = data.profile(holder);
        if (result.holderCrate() != null) p.pendingCrates.add(result.holderCrate());
        // Leftover (duplicate) pods of a settled contract must not pay again as orphans.
        if (result.settled()) { p.contracts.remove(contract.id); data.voided.add(contract.id); }
        data.setDirty();
    }

    /**
     * The registered terminal a contract delivers to: its destination when that is still registered, else the first real (generated or
     * command-placed) terminal of the destination's {@linkplain #kindOf kind} in the same dimension within {@link #SITE_MATCH} blocks of
     * it horizontally; null when there is none.
     */
    public static GlobalPos resolveDestination(Map<GlobalPos, CargoSavedData.Terminal> terminals, GlobalPos destination) {
        if (terminals.containsKey(destination)) return destination;
        CargoSavedData.TerminalKind kind = kindOf(terminals, destination);
        for (CargoSavedData.Terminal t : terminals.values())
            if (t.generated() && t.kind() == kind && t.pos().dimension().equals(destination.dimension()) && Offers.distance(t.pos().pos(), destination.pos()) <= SITE_MATCH) return t.pos();
        return null;
    }

    /**
     * The kind of terminal a contract destination names: the registered terminal's own kind, else (a prediction since dropped) a harbour
     * exactly when it stands at a harbour deck's height, else an outpost.
     */
    static CargoSavedData.TerminalKind kindOf(Map<GlobalPos, CargoSavedData.Terminal> terminals, GlobalPos destination) {
        CargoSavedData.Terminal known = terminals.get(destination);
        if (known != null) return known.kind();
        return destination.pos().getY() == dev.skydock.harbour.HarbourStructure.STAND_Y ? CargoSavedData.TerminalKind.HARBOUR : CargoSavedData.TerminalKind.OUTPOST;
    }

    /**
     * Drops and returns the holder's contracts whose destination terminal is gone. Their ids are not voided, so the pods
     * become orphans that any terminal but their origin takes for the orphan reward.
     */
    static List<Contract> failGone(CargoSavedData data, CargoProfile p) {
        List<Contract> gone = new ArrayList<>();
        for (Iterator<Contract> it = p.contracts.values().iterator(); it.hasNext(); ) { Contract c = it.next(); if (resolveDestination(data.terminals, c.destination) == null) { it.remove(); gone.add(c); } }
        return gone;
    }

    /**
     * Settles the holder's contracts still open {@link #EXPIRY_GRACE} past their deadline: every undelivered pod counts as lost (so a
     * holder who delivered one is owed the lowered crate), the contract is dropped and voided, and its cargo queued to be told at the
     * next terminal visit. A contract whose destination no longer resolves is left for {@link #failGone}, so its pods stay unvoided
     * orphans. Returns whether any expired.
     */
    static boolean expire(CargoSavedData data, UUID holder, long now) {
        CargoProfile p = data.profiles.get(holder); if (p == null) return false;
        List<Contract> due = p.contracts.values().stream().filter(c -> now - c.deadline >= EXPIRY_GRACE && resolveDestination(data.terminals, c.destination) != null).toList();
        for (Contract c : due) {
            for (int i = 0; i < c.pods; i++) applyResult(data, holder, c, Delivery.lose(c, i));
            p.contracts.remove(c.id); data.voided.add(c.id); p.expired.add(c.cargoKey);
        }
        if (!due.isEmpty()) data.setDirty();
        return !due.isEmpty();
    }
    /** Every {@link #EXPIRY_CHECK_TICKS} ticks, expires overdue contracts in every profile and resyncs their holders who are online. */
    public static void tickExpiry(MinecraftServer server) {
        if (server.getTickCount() % EXPIRY_CHECK_TICKS != 0) return;
        CargoSavedData data = CargoSavedData.get(server); long now = now(server);
        for (UUID holder : List.copyOf(data.profiles.keySet())) if (expire(data, holder, now)) { ServerPlayer online = server.getPlayerList().getPlayer(holder); if (online != null) sync(online); }
    }

    /**
     * Drops the offers on the board at {@code at} whose destination no longer resolves (its terminal was removed or retired), so the slots
     * refill under {@link Offers#refreshIfDue}'s rules. A board this empties forgets its search time, as an emptied board does on accept,
     * so it does not wait out the day as if no destination had been found. Returns whether any offer went.
     */
    static boolean dropUnresolved(CargoProfile p, GlobalPos at, Map<GlobalPos, CargoSavedData.Terminal> terminals) {
        List<Offer> board = p.offers.get(at);
        if (board == null || !board.removeIf(o -> resolveDestination(terminals, o.destination()) == null)) return false;
        if (board.isEmpty()) p.offersRefreshed.remove(at);
        return true;
    }

    /** Whether {@code offer} is still on the board at {@code at} once offers whose destination no longer resolves are dropped ({@link #dropUnresolved}). */
    static boolean offerStands(CargoProfile p, GlobalPos at, Offer offer, Map<GlobalPos, CargoSavedData.Terminal> terminals) {
        dropUnresolved(p, at, terminals); List<Offer> board = p.offers.get(at); return board != null && board.contains(offer);
    }

    /** An empty board means no destination was found; the site search runs again only once its day is up. */
    static boolean siteSearchWaits(CargoProfile p, GlobalPos at, long now) {
        List<Offer> board = p.offers.get(at); Long last = p.offersRefreshed.get(at);
        return board != null && board.isEmpty() && last != null && now - last < Offers.DAY_TICKS;
    }
    /** How far to look for destinations: out to the band of the rank above the player's (the open-ended top band looks twice its minimum). */
    static int searchRadius(int playerRank) {
        Rank preview = CargoRanks.ranks().getLast();
        for (Rank r : CargoRanks.ranks()) if (r.level() == Math.min(playerRank + 1, preview.level())) { preview = r; break; }
        return preview.maxDistance() == Integer.MAX_VALUE ? saturate(preview.minDistance() * 2L) : preview.maxDistance();
    }

    /** How far an empty band's fallback looks: 2,000 past the top band's minimum, or the largest finite band maximum if that is farther. */
    static int fallbackRadius() {
        int radius = saturate(CargoRanks.ranks().getLast().minDistance() + 2000L);
        for (Rank r : CargoRanks.ranks()) if (r.maxDistance() != Integer.MAX_VALUE) radius = Math.max(radius, r.maxDistance());
        return radius;
    }
    private static int saturate(long value) { return (int) Math.clamp(value, Integer.MIN_VALUE, Integer.MAX_VALUE); }

    private static long now(MinecraftServer server) { return server.overworld().getGameTime(); }
    private static Component cargoName(String key) { return Component.translatable(CargoPodItem.nameKey(key)); }
    static void give(ServerPlayer player, ItemStack stack) { if (!player.getInventory().add(stack)) player.drop(stack, false); }
    /**
     * Pushes the main inventory to the client. The terminal's menu has no slots, and while it is open the client applies inventory-menu
     * updates only to the hotbar, so the rest is sent slot by slot; the inventory menu then broadcasts to bring its remote copy level.
     */
    public static void syncInventory(ServerPlayer player) {
        List<ItemStack> items = player.getInventory().items;
        for (int i = 0; i < items.size(); i++) player.connection.send(new ClientboundContainerSetSlotPacket(ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0, i, items.get(i).copy()));
        player.inventoryMenu.broadcastChanges();
    }
    /** The lang key for {@code count} things: {@code one} for exactly one, else {@code many}. */
    public static String byCount(int count, String one, String many) { return count == 1 ? one : many; }
    static void giveCrate(ServerPlayer player, CrateRank rank) { give(player, new ItemStack(SkydockBlocks.CRATES.get(rank).get())); }

    /** Whether a player of {@code rank} sees a premium board at a terminal of {@code kind}: at a harbour, from Mate ({@link Offers#PREMIUM_RANK}) up. */
    static boolean premiumBoard(CargoSavedData.TerminalKind kind, int rank) { return kind == CargoSavedData.TerminalKind.HARBOUR && rank >= Offers.PREMIUM_RANK; }

    /** Whether a kept board (absent or empty counts) holds only offers of the wanted kind, premium or ordinary; else it is replaced. */
    static boolean boardMatches(List<Offer> board, boolean premium) { return board == null || board.stream().allMatch(o -> o.premium() == premium); }

    /** The destinations an ordinary board, at an outpost or a harbour, draws from: every walked site, harbours and outposts alike. */
    static List<GlobalPos> ordinaryDestinations(List<GlobalPos> walked) { return walked; }

    /** The walked {@code sites} whose {@linkplain #kindOf kind} is {@code kind}, in order; a site the registry has since dropped is known by its height. */
    static List<GlobalPos> sitesOfKind(Map<GlobalPos, CargoSavedData.Terminal> terminals, List<GlobalPos> sites, CargoSavedData.TerminalKind kind) {
        return sites.stream().filter(site -> kindOf(terminals, site) == kind).toList();
    }

    /** The contract an accepted offer becomes, premium when the offer is, due its offer's days after {@code now}. */
    static Contract contractFor(long id, GlobalPos terminal, Offer offer, long now) {
        Contract contract = new Contract(id, terminal, offer.destination(), offer.rankLevel(), offer.crate(), offer.cargoKey(), offer.pods(), deadline(now, offer.deadlineDays()), offer.reputationPerPod());
        contract.premium = offer.premium();
        return contract;
    }

    /**
     * Whether a moored hull is close enough for the terminal at {@code pad} to take its pods: at a harbour its near side within
     * {@link dev.skydock.harbour.HarbourFees#DELIVERY_RANGE}, as the pump measures, so a long ship moored at an arm's post still reaches;
     * at an outpost its centre within {@link #DELIVERY_RANGE}.
     */
    static boolean inDeliveryRange(CargoSavedData.TerminalKind kind, AABB hull, BlockPos pad) {
        Vec3 centre = Vec3.atCenterOf(pad);
        if (kind == CargoSavedData.TerminalKind.HARBOUR) return hull.distanceToSqr(centre) <= dev.skydock.harbour.HarbourFees.DELIVERY_RANGE * dev.skydock.harbour.HarbourFees.DELIVERY_RANGE;
        return hull.getCenter().distanceTo(centre) <= DELIVERY_RANGE;
    }

    /**
     * Whether a contract bound for {@code destination} delivers at the terminal {@code here} of kind {@code hereKind}, as the client can
     * tell without the registry: it is this very terminal, or a site of the same kind in this dimension within {@link #SITE_MATCH}
     * horizontally (mirroring {@link #resolveDestination}).
     */
    public static boolean boundHere(GlobalPos here, CargoSavedData.TerminalKind hereKind, GlobalPos destination) {
        if (destination.equals(here)) return true;
        return destination.dimension().equals(here.dimension()) && Offers.distance(destination.pos(), here.pos()) <= SITE_MATCH && kindOf(Map.of(), destination) == hereKind;
    }

    /** Whether the terminal is registered (generated, or placed by hand and registered by command), so it may show a board and take pods. */
    static boolean onNetwork(CargoSavedData data, GlobalPos terminal) { CargoSavedData.Terminal site = data.terminals.get(terminal); return site != null && site.generated(); }

    /**
     * Called whenever a terminal screen opens. An unregistered terminal only says so and offers nothing; a registered one fails contracts
     * whose terminal is gone, expires overdue ones, hands out queued crates, drops offers bound for one, and refreshes the board. A harbour
     * shows Mates and above a {@linkplain #premiumBoard premium} board, preferring other harbours; any other board is
     * {@linkplain #ordinaryDestinations ordinary} and may send cargo to a harbour or an outpost. A kept board of the wrong kind (premium or not) is replaced.
     */
    public static void opened(ServerPlayer player, GlobalPos terminal) {
        MinecraftServer server = player.getServer(); CargoSavedData data = CargoSavedData.get(server);
        if (!onNetwork(data, terminal)) { ShipManager.tell(player, "message.skydock.cargo_terminal_unregistered"); sync(player); return; }
        CargoProfile p = data.profile(player.getUUID()); long now = now(server); boolean changed = false;
        if (!p.pendingCrates.isEmpty()) { p.pendingCrates.forEach(rank -> giveCrate(player, rank)); p.pendingCrates.clear(); changed = true; syncInventory(player); }
        CargoSavedData.TerminalKind kind = data.terminals.get(terminal).kind(); int rank = p.peakRank(); boolean premium = premiumBoard(kind, rank);
        if (!boardMatches(p.offers.get(terminal), premium)) { p.offers.remove(terminal); p.offersRefreshed.remove(terminal); changed = true; }
        changed |= dropUnresolved(p, terminal, data.terminals);
        ServerLevel level = server.getLevel(terminal.dimension());
        if (level != null && !siteSearchWaits(p, terminal, now)) {
            changed |= Offers.refreshIfDue(p, terminal, now, () -> {
                // A cached walk can name a prediction since dropped from the registry, which kindOf then knows by its height.
                List<GlobalPos> near = TerminalSites.near(level, terminal.pos(), 1, searchRadius(rank));
                java.util.function.Supplier<List<GlobalPos>> wider = () ->
                        ordinaryDestinations(TerminalSites.near(level, terminal.pos(), CargoRanks.ranks().getFirst().minDistance(), fallbackRadius()));
                if (premium) return Offers.generatePremium(terminal, rank, sitesOfKind(data.terminals, near, CargoSavedData.TerminalKind.HARBOUR),
                        sitesOfKind(data.terminals, near, CargoSavedData.TerminalKind.OUTPOST), wider,
                        level.getRandom(), () -> data.newId(level.getRandom()::nextLong), CargoNames.names());
                return Offers.generate(terminal, rank, ordinaryDestinations(near), wider,
                        level.getRandom(), () -> data.newId(level.getRandom()::nextLong), CargoNames.names());
            });
        }
        // The board refresh above can purge recorded sites, so failing waits for it; failing before expiring keeps a contract whose terminal is gone from voiding its pods' orphan reward.
        for (Contract c : failGone(data, p)) { changed = true; ShipManager.tell(player, "message.skydock.cargo_destination_gone", cargoName(c.cargoKey)); }
        changed |= expire(data, player.getUUID(), now);
        for (String cargo : p.expired) ShipManager.tell(player, "message.skydock.cargo_expired", cargoName(cargo));
        if (!p.expired.isEmpty()) { p.expired.clear(); changed = true; }
        for (String cargo : p.pirated) ShipManager.tell(player, "message.skydock.pirate_cargo_lost", cargoName(cargo));
        if (!p.pirated.isEmpty()) { p.pirated.clear(); changed = true; }
        if (changed) data.setDirty();
        sync(player);
    }

    public static void accept(ServerPlayer player, GlobalPos terminal, long offerId) {
        // No profile means no board, so a stale accept creates nothing.
        MinecraftServer server = player.getServer(); CargoSavedData data = CargoSavedData.get(server); CargoProfile p = data.peek(player.getUUID());
        List<Offer> board = p.offers.get(terminal); if (board == null) return;
        Offer offer = board.stream().filter(o -> o.id() == offerId).findFirst().orElse(null); if (offer == null) return;
        // A screen left open can still show an offer whose terminal has since gone.
        if (!offerStands(p, terminal, offer, data.terminals)) { data.setDirty(); ShipManager.tell(player, "message.skydock.cargo_offer_gone"); return; }
        String refusal = acceptRefusal(p, offer, p.peakRank());
        if (!refusal.isEmpty()) { ShipManager.tell(player, refusal); return; }
        int free = 0; for (ItemStack s : player.getInventory().items) if (s.isEmpty()) free++;
        if (free < offer.pods()) { ShipManager.tell(player, byCount(offer.pods(), "message.skydock.cargo_no_room_one", "message.skydock.cargo_no_room"), offer.pods()); return; }
        Contract contract = contractFor(data.newId(player.getRandom()::nextLong), terminal, offer, now(server));
        p.contracts.put(contract.id, contract); board.remove(offer);
        // An emptied board was not short of destinations, so it should not wait a day for the next search.
        if (board.isEmpty()) p.offersRefreshed.remove(terminal);
        for (int i = 0; i < offer.pods(); i++) give(player, CargoPodItem.create(new PodTag(contract.id, i, false), offer.cargoKey(), offer.destination()));
        data.setDirty(); syncInventory(player);
        ShipManager.tell(player, byCount(offer.pods(), "message.skydock.cargo_accepted_one", "message.skydock.cargo_accepted"), cargoName(offer.cargoKey()), offer.pods());
    }

    public static void abandon(ServerPlayer player, long contractId) {
        CargoSavedData data = CargoSavedData.get(player.getServer());
        Contract c = data.peek(player.getUUID()).contracts.remove(contractId); if (c == null) return;
        data.voided.add(contractId); data.setDirty();
        ShipManager.tell(player, "message.skydock.cargo_abandoned", cargoName(c.cargoKey));
    }

    /** Empty when the shop at {@code terminal} may sell, else the lang key saying why not: only a registered terminal keeps a shop. */
    static String shopRefusal(CargoSavedData data, GlobalPos terminal) { return onNetwork(data, terminal) ? "" : "message.skydock.cargo_terminal_unregistered"; }

    /**
     * Buys the shop entry a {@link Shop#fingerprint} names for the player at {@code terminal}, re-checking that the terminal is registered,
     * then rank, balance and ownership; items go to the inventory or drop at their feet.
     */
    public static void buy(ServerPlayer player, GlobalPos terminal, long fingerprint) {
        CargoSavedData data = CargoSavedData.get(player.getServer());
        String closed = shopRefusal(data, terminal);
        if (!closed.isEmpty()) { ShipManager.tell(player, closed); return; }
        ShopEntry entry = Shop.resolve(Shop.entries(), fingerprint);
        // The caller resyncs after every action, so the stale screen gets the current stock.
        if (entry == null) { ShipManager.tell(player, "message.skydock.shop_changed"); return; }
        if (entry.isPattern() && ShipPatterns.get(entry.pattern()).isEmpty()) { ShipManager.tell(player, "message.skydock.shop_unavailable"); return; }
        CargoProfile p = data.peek(player.getUUID()); String refusal = Shop.buy(p, entry);
        if (!refusal.isEmpty()) { ShipManager.tell(player, refusal); return; }
        data.keep(player.getUUID(), p); data.setDirty();
        if (entry.isPattern()) ShipManager.tell(player, "message.skydock.shop_bought_pattern", Shop.patternName(entry.pattern()), entry.price());
        else { ItemStack stack = entry.item().copy(); ShipManager.tell(player, "message.skydock.shop_bought", stack.getCount(), stack.getHoverName(), entry.price()); give(player, stack); syncInventory(player); }
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1, 1);
    }

    /** A pod the terminal can reach and how to take it away. */
    private record Reachable(PodCargo cargo, Ship ship, BlockPos cell, int slot) {}

    /**
     * Pods in the inventory, and hull pods the player could take off by hand ({@link PodLoading#takeable}) on moored ships they may operate
     * that are {@linkplain #inDeliveryRange in delivery range} of a terminal of {@code kind}.
     */
    private static List<Reachable> reachable(CargoSavedData data, ServerPlayer player, ServerLevel level, CargoSavedData.TerminalKind kind, BlockPos pad) {
        List<Reachable> out = new ArrayList<>(); Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) { int slot = i; CargoPodItem.cargo(inventory.getItem(i)).ifPresent(c -> out.add(new Reachable(c, null, null, slot))); }
        ServerLevel yard = player.getServer().getLevel(ShipManager.SHIPYARD); if (yard == null) return out;
        for (Ship ship : ShipManager.ships(level)) {
            if (!ship.moored || !ShipManager.permitted(player, ship) || !inDeliveryRange(kind, ship.hullWorldBounds(), pad)) continue;
            for (Map.Entry<BlockPos, BlockState> cell : ship.blocks.entrySet())
                if (cell.getValue().is(SkydockBlocks.CARGO_POD.get()) && yard.getBlockEntity(ship.yard.offset(cell.getKey())) instanceof CargoPodBlockEntity pod && pod.cargo() != null
                        && PodLoading.takeable(holderOf(data, pod.cargo().tag().contract()), player.getUUID(), pod.cargo().tag()))
                    out.add(new Reachable(pod.cargo(), ship, cell.getKey(), -1));
        }
        return out;
    }

    private static UUID holderOf(CargoSavedData data, long contract) { Map.Entry<UUID, Contract> held = data.findContract(contract); return held == null ? null : held.getKey(); }

    /** Takes every pod bound here (and every orphan pod) from the player's inventory and moored ships in range, and pays for each. */
    public static void deliver(ServerPlayer player, GlobalPos terminal) {
        MinecraftServer server = player.getServer(); CargoSavedData data = CargoSavedData.get(server);
        CargoSavedData.Terminal site = data.terminals.get(terminal); ServerLevel level = server.getLevel(terminal.dimension());
        if (site == null || level == null) { ShipManager.tell(player, "message.skydock.cargo_terminal_unregistered"); return; }
        CargoProfile me = data.peek(player.getUUID()); int rankBefore = me.peakRank(); long now = now(server);
        Set<Long> settled = new HashSet<>(); Set<UUID> holders = new LinkedHashSet<>(); Set<Ship> touched = new LinkedHashSet<>();
        int count = 0, gained = 0;
        for (Reachable pod : reachable(data, player, level, site.kind(), site.pad())) {
            PodTag tag = pod.cargo().tag(); if (settled.contains(tag.contract())) continue;
            Map.Entry<UUID, Contract> held = data.findContract(tag.contract());
            Delivery.Result result;
            if (held != null) {
                Contract c = held.getValue();
                if (!terminal.equals(resolveDestination(data.terminals, c.destination))) continue;
                boolean byHolder = held.getKey().equals(player.getUUID());
                if (!Delivery.accepts(c, tag, terminal)) continue;
                result = Delivery.deliver(me, c, tag, byHolder, now > c.deadline, terminal);
                applyResult(data, held.getKey(), c, result);
                if (result.settled()) settled.add(c.id);
                if (!byHolder) holders.add(held.getKey());
            } else {
                // The contract is gone with its origin, so only an abandoned or settled (voided) id is refused.
                if (!Delivery.acceptsOrphan(tag.contract(), null, terminal, data.voided)) continue;
                result = Delivery.orphan(me, tag.contract(), null, terminal, data.voided);
            }
            if (pod.ship() == null) player.getInventory().removeItem(pod.slot(), 1);
            else { server.getLevel(ShipManager.SHIPYARD).setBlock(pod.ship().yard.offset(pod.cell()), Blocks.AIR.defaultBlockState(), PodLoading.FLAGS); PodLoading.forget(pod.ship(), pod.cell()); touched.add(pod.ship()); }
            count++; gained += result.reputation();
            if (result.crate() != null) giveCrate(player, result.crate());
        }
        for (Ship ship : touched) { ship.revision++; ShipManager.refresh(server, ship); }
        if (!touched.isEmpty()) ShipNetwork.syncPlayers(server);
        if (count == 0) { ShipManager.tell(player, "message.skydock.cargo_nothing"); return; }
        data.keep(player.getUUID(), me); data.setDirty(); syncInventory(player);
        ShipManager.tell(player, byCount(count, "message.skydock.cargo_delivered_one", "message.skydock.cargo_delivered"), count, gained);
        announceRankUp(player, me, rankBefore);
        for (UUID holder : holders) { ServerPlayer online = server.getPlayerList().getPlayer(holder); if (online != null) sync(online); }
    }

    /** Tells the player of a promotion, with the toast sound, when their rank rose above {@code rankBefore}. */
    public static void announceRankUp(ServerPlayer player, CargoProfile profile, int rankBefore) {
        if (profile.peakRank() <= rankBefore) return;
        ShipManager.tell(player, "message.skydock.cargo_rank_up", Component.translatable(CargoRanks.forReputation(profile.reputation).key()));
        player.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
    }

    /** The most terminals the chart is told of, and how far from the player (blocks, horizontally) it hears of them. */
    public static final int KNOWN_SITES = 32, KNOWN_RANGE = 6000;

    /**
     * The registered (generated) outposts in {@code from}'s dimension within {@link #KNOWN_RANGE}, nearest first, at most
     * {@link #KNOWN_SITES}; harbours travel in their own list ({@link dev.skydock.harbour.Harbours#syncList}).
     */
    static List<CargoSavedData.Terminal> knownSites(java.util.Collection<CargoSavedData.Terminal> terminals, GlobalPos from) {
        return terminals.stream()
            .filter(t -> t.generated() && t.kind() == CargoSavedData.TerminalKind.OUTPOST && t.pos().dimension().equals(from.dimension()) && Offers.distance(t.pos().pos(), from.pos()) <= KNOWN_RANGE)
            .sorted(java.util.Comparator.comparingDouble(t -> Offers.distance(t.pos().pos(), from.pos())))
            .limit(KNOWN_SITES).toList();
    }

    /**
     * Sends the player's profile (an empty one, not stored, for a player who has none), the rank ladder, the shop stock (pattern entries
     * carry the pattern's name), the known outposts and harbours near the player, and each active contract's destination pad.
     */
    public static void sync(ServerPlayer player) {
        CargoSavedData data = CargoSavedData.get(player.getServer()); CargoProfile p = data.peek(player.getUUID());
        CompoundTag tag = p.save(); ListTag ranks = new ListTag(); CargoRanks.ranks().forEach(r -> ranks.add(r.save())); tag.put("Ranks", ranks);
        ListTag shop = new ListTag();
        for (ShopEntry entry : Shop.entries()) {
            CompoundTag line = entry.save();
            if (entry.isPattern()) Shop.shown(entry.pattern()).ifPresent(pattern -> line.putString("Name", pattern.name()));
            shop.add(line);
        }
        tag.put("Shop", shop);
        ListTag known = new ListTag();
        for (CargoSavedData.Terminal t : knownSites(data.terminals.values(), GlobalPos.of(player.level().dimension(), player.blockPosition()))) {
            CompoundTag site = new CompoundTag(); site.put("Pos", Contract.savePos(t.pos())); site.putLong("Pad", t.pad().asLong()); known.add(site);
        }
        tag.put("Terminals", known);
        tag.put("Harbours", dev.skydock.harbour.Harbours.listFor(player, data.terminals.values()));
        List<CargoNetwork.Destination> destinations = new ArrayList<>();
        for (Contract c : p.contracts.values()) {
            GlobalPos at = resolveDestination(data.terminals, c.destination);
            destinations.add(new CargoNetwork.Destination(c.id, c.destination.dimension(), at == null ? c.destination.pos() : data.terminals.get(at).pad()));
        }
        CargoNetwork.sync(player, tag, destinations);
    }
}
