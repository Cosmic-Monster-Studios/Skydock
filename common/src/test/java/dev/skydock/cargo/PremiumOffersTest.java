package dev.skydock.cargo;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeEach;
import dev.skydock.cargo.CargoSavedData.TerminalKind;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import static org.junit.jupiter.api.Assertions.*;

class PremiumOffersTest {
    static GlobalPos at(int x, int y, int z) { return GlobalPos.of(Level.OVERWORLD, new BlockPos(x, y, z)); }
    static final GlobalPos HERE = at(0, 233, 0), THERE = at(1000, 64, 0);
    static LongSupplier ids() { AtomicLong next = new AtomicLong(); return next::incrementAndGet; }

    @BeforeEach void defaultRanks() { CargoRanks.setData(List.of()); }

    @Test void aPremiumOfferPaysHalfAgainARankUpOneMorePodAndADay() {
        Offer base = new Offer(7, THERE, 2, CrateRank.COPPER, "cargo.skydock.name.silk", 2, 3, 25);
        assertEquals(new Offer(7, THERE, 2, CrateRank.BRASS, "cargo.skydock.name.silk", 3, 4, 38, true), Offers.premium(base));
    }
    @Test void aPremiumOfferIsNotMadePremiumTwice() {
        Offer once = Offers.premium(new Offer(7, THERE, 2, CrateRank.COPPER, "cargo.skydock.name.silk", 2, 3, 25));
        assertSame(once, Offers.premium(once));
    }
    @Test void premiumStopsAtAetherAndFourPodsAndNeverOverflows() {
        Offer p = Offers.premium(new Offer(1, THERE, 5, CrateRank.AETHER, "x", 4, 5, Integer.MAX_VALUE));
        assertEquals(CrateRank.AETHER, p.crate()); assertEquals(4, p.pods()); assertEquals(Integer.MAX_VALUE, p.reputationPerPod());
    }
    @Test void premiumBoardsPreferAnotherHarbourThenOutpostsInTheBand() {
        GlobalPos here = at(0, 233, 0), harbour = at(1000, 233, 0), mate = at(1100, 64, 0), deckhand = at(700, 64, 0), captain = at(2000, 64, 0);
        List<Offer> board = Offers.generatePremium(here, 2, List.of(harbour), List.of(mate, deckhand, captain), List::of, RandomSource.create(42), ids(), List.of("cargo.skydock.name.silk"));
        assertEquals(3, board.size()); assertTrue(board.stream().allMatch(Offer::premium));
        for (Offer o : board) assertEquals(switch (o.rankLevel()) { case 1 -> deckhand; case 2 -> harbour; default -> captain; }, o.destination(), "rank " + o.rankLevel());
    }
    @Test void onlyMatesAndAboveSeePremiumBoardsAndOnlyAtHarbours() {
        assertTrue(CargoService.premiumBoard(TerminalKind.HARBOUR, 2)); assertTrue(CargoService.premiumBoard(TerminalKind.HARBOUR, 5));
        assertFalse(CargoService.premiumBoard(TerminalKind.HARBOUR, 1), "Deckhands see an ordinary board"); assertFalse(CargoService.premiumBoard(TerminalKind.OUTPOST, 5));
    }
    @Test void aBoardOfTheWrongKindIsReplaced() {
        Offer plain = new Offer(1, THERE, 1, CrateRank.TIN, "x", 1, 2, 10), premium = Offers.premium(plain);
        assertFalse(CargoService.boardMatches(List.of(plain), true), "a Deckhand's board left at a harbour after ranking up to Mate");
        assertTrue(CargoService.boardMatches(List.of(premium), true)); assertTrue(CargoService.boardMatches(List.of(), true)); assertTrue(CargoService.boardMatches(null, false));
    }
    @Test void aPremiumOfferMakesAPremiumContract() {
        Offer o = Offers.premium(new Offer(9, THERE, 2, CrateRank.COPPER, "x", 2, 3, 25));
        Contract c = CargoService.contractFor(44, HERE, o, 1000);
        assertTrue(c.premium); assertEquals(38, c.reputationPerPod); assertEquals(CrateRank.BRASS, c.crate); assertEquals(3, c.pods);
        assertEquals(1000 + 4 * Offers.DAY_TICKS, c.deadline);
    }
    @Test void anOrdinaryOfferMakesAnOrdinaryContract() {
        Contract c = CargoService.contractFor(45, HERE, new Offer(9, THERE, 2, CrateRank.COPPER, "x", 2, 3, 25), 1000);
        assertFalse(c.premium); assertEquals(25, c.reputationPerPod); assertEquals(CrateRank.COPPER, c.crate); assertEquals(2, c.pods); assertEquals(THERE, c.destination); assertEquals(HERE, c.origin);
    }
}
