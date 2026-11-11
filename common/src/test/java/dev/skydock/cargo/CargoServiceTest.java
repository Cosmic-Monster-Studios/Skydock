package dev.skydock.cargo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import dev.skydock.cargo.CargoSavedData.TerminalKind;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CargoServiceTest {
    static final GlobalPos HERE = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 70, 0));
    static final GlobalPos THERE = GlobalPos.of(Level.OVERWORLD, new BlockPos(700, 70, 0));

    static Offer offer(int rank) { return new Offer(5, THERE, rank, CrateRank.COPPER, "cargo.skydock.name.silk", 2, 2, 25); }
    static Contract contract(long id, int pods) { return new Contract(id, HERE, THERE, 2, CrateRank.COPPER, "cargo.skydock.name.silk", pods, 48000); }

    @Test void acceptRefusesAboveRank() {
        CargoProfile p = new CargoProfile();
        assertEquals("message.skydock.cargo_rank_locked", CargoService.acceptRefusal(p, offer(2), 1));
        assertEquals("", CargoService.acceptRefusal(p, offer(2), 2));
        assertEquals("", CargoService.acceptRefusal(p, offer(1), 3));
    }

    @Test void acceptRefusesAtThreeContracts() {
        CargoProfile p = new CargoProfile();
        for (long id = 1; id <= 2; id++) p.contracts.put(id, contract(id, 1));
        assertEquals("", CargoService.acceptRefusal(p, offer(1), 1));
        p.contracts.put(3L, contract(3, 1));
        assertEquals("message.skydock.cargo_full", CargoService.acceptRefusal(p, offer(1), 1));
    }

    @Test void deadlineIsDaysOfGameTime() {
        assertEquals(1_000 + 3 * 24_000L, CargoService.deadline(1_000, 3));
        assertEquals(24_000L, CargoService.deadline(0, 1));
    }

    @Test void settledContractIsRemovedAndHolderCrateQueued() {
        CargoSavedData data = new CargoSavedData(); UUID holder = UUID.randomUUID(), stranger = UUID.randomUUID();
        Contract c = contract(9, 2); data.profile(holder).contracts.put(c.id, c);
        Delivery.Result first = Delivery.deliver(data.profile(holder), c, new PodTag(9, 0, false), true, false, THERE);
        CargoService.applyResult(data, holder, c, first);
        assertTrue(data.profile(holder).contracts.containsKey(9L));
        assertTrue(data.profile(holder).pendingCrates.isEmpty());
        Delivery.Result last = Delivery.deliver(data.profile(stranger), c, new PodTag(9, 1, false), false, false, THERE);
        assertTrue(last.settled()); assertEquals(CrateRank.TIN, last.holderCrate());
        CargoService.applyResult(data, holder, c, last);
        assertFalse(data.profile(holder).contracts.containsKey(9L));
        assertEquals(java.util.List.of(CrateRank.TIN), data.profile(holder).pendingCrates);
        assertNull(data.findContract(9));
        assertTrue(data.voided.contains(9L));
        // a leftover duplicate pod of the settled contract pays nothing as an orphan
        assertFalse(Delivery.acceptsOrphan(9, null, THERE, data.voided));
        assertEquals(0, Delivery.orphan(data.profile(stranger), 9, null, THERE, data.voided).reputation());
    }

    @Test void goneDestinationLeavesOrphanPodsDeliverable() {
        CargoSavedData data = new CargoSavedData(); UUID holder = UUID.randomUUID();
        data.terminals.put(HERE, new CargoSavedData.Terminal(HERE, HERE.pos(), true));
        CargoProfile p = data.profile(holder); Contract c = contract(11, 2); p.contracts.put(c.id, c);
        assertEquals(java.util.List.of(c), CargoService.failGone(data, p));
        assertFalse(p.contracts.containsKey(11L));
        assertFalse(data.voided.contains(11L));
        CargoProfile carrier = new CargoProfile();
        assertTrue(Delivery.acceptsOrphan(11, null, HERE, data.voided));
        assertEquals(CargoRanks.ranks().getFirst().basePerPod() / 2, Delivery.orphan(carrier, 11, null, HERE, data.voided).reputation());
    }

    @Test void predictedDestinationFollowsTheGeneratedTerminal() {
        GlobalPos site = GlobalPos.of(Level.OVERWORLD, new BlockPos(696, 63, 8)), real = THERE;
        var terminals = new java.util.LinkedHashMap<GlobalPos, CargoSavedData.Terminal>();
        assertNull(CargoService.resolveDestination(terminals, site));
        terminals.put(real, new CargoSavedData.Terminal(real, real.pos().north(5), true));
        assertEquals(real, CargoService.resolveDestination(terminals, site));
        assertEquals(real, CargoService.resolveDestination(terminals, real));
        assertNull(CargoService.resolveDestination(terminals, GlobalPos.of(Level.OVERWORLD, new BlockPos(900, 63, 0))));
    }

    @Test void offersBoundForARemovedTerminalLeaveTheBoard() {
        GlobalPos gone = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 70, 900));
        var terminals = new java.util.LinkedHashMap<GlobalPos, CargoSavedData.Terminal>(); terminals.put(THERE, new CargoSavedData.Terminal(THERE, THERE.pos(), true));
        CargoProfile p = new CargoProfile(); Offer live = offer(1), dead = new Offer(6, gone, 2, CrateRank.TIN, "cargo.skydock.name.silk", 1, 2, 10);
        p.offers.put(HERE, new java.util.ArrayList<>(java.util.List.of(live, dead))); p.offersRefreshed.put(HERE, 100L);
        assertTrue(CargoService.dropUnresolved(p, HERE, terminals));
        assertEquals(java.util.List.of(live), p.offers.get(HERE));
        assertEquals(100L, p.offersRefreshed.get(HERE), "a short board keeps its day and refills its empty slot");
        assertFalse(CargoService.dropUnresolved(p, HERE, terminals), "nothing more to drop");
        assertFalse(CargoService.dropUnresolved(p, THERE, terminals), "no board there");
        terminals.clear();
        assertTrue(CargoService.dropUnresolved(p, HERE, terminals));
        assertTrue(p.offers.get(HERE).isEmpty());
        assertNull(p.offersRefreshed.get(HERE), "an emptied board searches again rather than waiting the day");
        assertFalse(CargoService.siteSearchWaits(p, HERE, 200));
    }

    @Test void acceptingAnOfferWhoseTerminalWentWithdrawsIt() {
        GlobalPos gone = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 70, 900));
        var terminals = new java.util.LinkedHashMap<GlobalPos, CargoSavedData.Terminal>(); terminals.put(THERE, new CargoSavedData.Terminal(THERE, THERE.pos(), true));
        CargoProfile p = new CargoProfile(); Offer live = offer(1), dead = new Offer(6, gone, 2, CrateRank.TIN, "cargo.skydock.name.silk", 1, 2, 10);
        p.offers.put(HERE, new java.util.ArrayList<>(java.util.List.of(live, dead))); p.offersRefreshed.put(HERE, 100L);
        assertFalse(CargoService.offerStands(p, HERE, dead, terminals));
        assertEquals(java.util.List.of(live), p.offers.get(HERE), "the dead offer is dropped");
        assertTrue(CargoService.offerStands(p, HERE, live, terminals));
        assertFalse(CargoService.offerStands(p, THERE, live, terminals), "no board there");
    }

    @Test void emptyBoardWaitsADayBeforeSearchingAgain() {
        CargoProfile p = new CargoProfile();
        assertFalse(CargoService.siteSearchWaits(p, HERE, 100));
        Offers.refreshIfDue(p, HERE, 100, java.util.List::of);
        assertTrue(CargoService.siteSearchWaits(p, HERE, 100 + Offers.DAY_TICKS - 1));
        assertFalse(CargoService.siteSearchWaits(p, HERE, 100 + Offers.DAY_TICKS));
    }
    @Test void fallbackSearchReachesPastTheTopBandsMinimum() {
        assertEquals(7000, CargoService.fallbackRadius()); // Admiral's 5,000 + 2,000 beats Commodore's 6,000
        try {
            CargoRanks.setData(java.util.List.of(new Rank(1, "a", 0, 300, 800, 2, CrateRank.TIN, 10), new Rank(2, "b", 100, 1000, 9000, 2, CrateRank.COPPER, 25), new Rank(3, "c", 400, 2000, Integer.MAX_VALUE, 3, CrateRank.BRASS, 60)));
            assertEquals(9000, CargoService.fallbackRadius());
        } finally { CargoRanks.setData(java.util.List.of()); }
    }
    @Test void podCountsPickTheSingularForOne() {
        assertEquals("one", CargoService.byCount(1, "one", "many"));
        assertEquals("many", CargoService.byCount(0, "one", "many"));
        assertEquals("many", CargoService.byCount(3, "one", "many"));
    }
    @Test void voidLossOfTheLastPodDropsTheContractAndQueuesTheHolderCrate() {
        CargoSavedData data = new CargoSavedData(); UUID holder = UUID.randomUUID();
        Contract c = contract(13, 2); data.profile(holder).contracts.put(c.id, c);
        CargoService.applyResult(data, holder, c, Delivery.deliver(data.profile(holder), c, new PodTag(13, 0, false), true, false, THERE));
        data.setDirty(false);
        CargoService.applyResult(data, holder, c, Delivery.lose(c, 1));
        assertNull(data.findContract(13)); assertTrue(data.voided.contains(13L)); assertTrue(data.isDirty());
        assertEquals(java.util.List.of(CrateRank.TIN), data.profile(holder).pendingCrates);
    }
    @Test void anOverdueContractExpiresTwoDaysPastItsDeadline() {
        CargoSavedData data = new CargoSavedData(); UUID holder = UUID.randomUUID(); data.registerTerminal(THERE, THERE.pos());
        Contract c = contract(21, 3); data.profile(holder).contracts.put(c.id, c);
        CargoService.applyResult(data, holder, c, Delivery.deliver(data.profile(holder), c, new PodTag(21, 0, false), true, false, THERE));
        assertFalse(CargoService.expire(data, holder, c.deadline + CargoService.EXPIRY_GRACE - 1));
        assertTrue(data.profile(holder).contracts.containsKey(21L));
        data.setDirty(false);
        assertTrue(CargoService.expire(data, holder, c.deadline + CargoService.EXPIRY_GRACE));
        CargoProfile p = data.profile(holder);
        assertFalse(p.contracts.containsKey(21L)); assertTrue(data.voided.contains(21L)); assertTrue(data.isDirty());
        assertEquals(java.util.Set.of(1, 2), c.lost, "every undelivered pod counts as lost");
        assertEquals(java.util.List.of(CrateRank.TIN), p.pendingCrates, "the holder delivered a pod, so the lowered crate waits for them");
        assertEquals(java.util.List.of(c.cargoKey), p.expired);
        assertEquals(java.util.List.of(c.cargoKey), CargoProfile.load(p.save()).expired, "the notice survives a restart");
        assertFalse(CargoService.expire(data, holder, Long.MAX_VALUE / 2));
    }
    @Test void anExpiredContractWithNothingDeliveredPaysNoCrate() {
        CargoSavedData data = new CargoSavedData(); UUID holder = UUID.randomUUID(); data.registerTerminal(THERE, THERE.pos());
        Contract c = contract(22, 2); data.profile(holder).contracts.put(c.id, c);
        assertTrue(CargoService.expire(data, holder, c.deadline + CargoService.EXPIRY_GRACE));
        assertTrue(data.profile(holder).pendingCrates.isEmpty()); assertNull(data.findContract(22)); assertTrue(data.voided.contains(22L));
        assertFalse(CargoService.expire(data, UUID.randomUUID(), Long.MAX_VALUE / 2), "no profile, nothing to expire");
    }
    @Test void onlyARegisteredTerminalIsOnTheNetwork() {
        CargoSavedData data = new CargoSavedData();
        assertFalse(CargoService.onNetwork(data, HERE), "a hand-placed terminal nobody registered");
        data.terminals.put(HERE, new CargoSavedData.Terminal(HERE, HERE.pos(), false));
        assertFalse(CargoService.onNetwork(data, HERE), "a predicted site is not a terminal yet");
        data.registerTerminal(HERE, HERE.pos().north(5));
        assertTrue(CargoService.onNetwork(data, HERE));
    }
    @Test void aContractBoundForAGoneTerminalDoesNotExpireButFailsUnvoided() {
        CargoSavedData data = new CargoSavedData(); UUID holder = UUID.randomUUID();
        Contract c = contract(23, 2); data.profile(holder).contracts.put(c.id, c);
        assertFalse(CargoService.expire(data, holder, c.deadline + CargoService.EXPIRY_GRACE), "its destination is gone, so it is left for failGone");
        assertTrue(data.profile(holder).contracts.containsKey(23L)); assertFalse(data.voided.contains(23L)); assertTrue(data.profile(holder).expired.isEmpty());
        assertEquals(java.util.List.of(c), CargoService.failGone(data, data.profile(holder)));
        assertFalse(data.voided.contains(23L), "its pods stay orphans");
        assertTrue(Delivery.acceptsOrphan(23, null, HERE, data.voided));
    }
    @Test void anUnregisteredTerminalSellsNothing() {
        CargoSavedData data = new CargoSavedData();
        assertEquals("message.skydock.cargo_terminal_unregistered", CargoService.shopRefusal(data, HERE));
        data.terminals.put(HERE, new CargoSavedData.Terminal(HERE, HERE.pos(), false));
        assertEquals("message.skydock.cargo_terminal_unregistered", CargoService.shopRefusal(data, HERE), "nor does a predicted site");
        data.registerTerminal(HERE, HERE.pos().north(5));
        assertEquals("", CargoService.shopRefusal(data, HERE));
    }

    @Test void theChartKnowsTheNearestRegisteredTerminalsWithin6000Blocks() {
        var near = new CargoSavedData.Terminal(THERE, THERE.pos(), true);
        var far = new CargoSavedData.Terminal(GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 70, 5_900)), BlockPos.ZERO, true);
        var beyond = new CargoSavedData.Terminal(GlobalPos.of(Level.OVERWORLD, new BlockPos(6_100, 70, 0)), BlockPos.ZERO, true);
        var predicted = new CargoSavedData.Terminal(GlobalPos.of(Level.OVERWORLD, new BlockPos(50, 63, 0)), BlockPos.ZERO, false);
        var nether = new CargoSavedData.Terminal(GlobalPos.of(Level.NETHER, new BlockPos(10, 70, 0)), BlockPos.ZERO, true);
        assertEquals(java.util.List.of(near, far), CargoService.knownSites(java.util.List.of(far, beyond, predicted, nether, near), HERE));
        var many = java.util.stream.IntStream.range(0, 40).mapToObj(i -> new CargoSavedData.Terminal(GlobalPos.of(Level.OVERWORLD, new BlockPos(100 * i, 70, 0)), BlockPos.ZERO, true)).toList();
        assertEquals(CargoService.KNOWN_SITES, CargoService.knownSites(many, HERE).size());
    }

    @Test void aShipMooredAlongsideAHarbourIsInDeliveryRange() {
        BlockPos pad = new BlockPos(0, 233, 0); Vec3 centre = Vec3.atCenterOf(pad);
        AABB alongside = new AABB(-15, 226, 19, 16, 250, 82); // a Dreadnought beside an arm, its centre about 50 blocks from the pad
        AABB endOn = new AABB(-15, 226, 40, 16, 250, 136);    // one moored by its bow at the far post, its centre about 88 blocks out
        assertTrue(endOn.getCenter().distanceTo(centre) > 64 && Math.sqrt(endOn.distanceToSqr(centre)) < 64, "the end-on fixture");
        assertTrue(CargoService.inDeliveryRange(TerminalKind.HARBOUR, alongside, pad)); assertTrue(CargoService.inDeliveryRange(TerminalKind.HARBOUR, endOn, pad));
        assertFalse(CargoService.inDeliveryRange(TerminalKind.OUTPOST, alongside, pad)); assertFalse(CargoService.inDeliveryRange(TerminalKind.OUTPOST, endOn, pad));
        assertTrue(CargoService.inDeliveryRange(TerminalKind.OUTPOST, new AABB(-5, 233, -5, 6, 240, 6), pad), "a skiff on an outpost pad, as today");
    }
    @Test void theTerminalsListLeavesHarboursToTheirOwnList() {
        var outpost = new CargoSavedData.Terminal(THERE, THERE.pos(), true);
        var harbour = new CargoSavedData.Terminal(GlobalPos.of(Level.OVERWORLD, new BlockPos(900, 233, 0)), new BlockPos(900, 233, -9), true, CargoSavedData.TerminalKind.HARBOUR);
        assertEquals(java.util.List.of(outpost), CargoService.knownSites(java.util.List.of(harbour, outpost), HERE), "a harbour in both lists would show twice on the chart");
    }
}
