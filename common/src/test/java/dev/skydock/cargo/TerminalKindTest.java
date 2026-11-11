package dev.skydock.cargo;

import dev.skydock.cargo.CargoSavedData.TerminalKind;
import dev.skydock.harbour.HarbourStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class TerminalKindTest {
    private static GlobalPos at(int x, int y, int z) { return GlobalPos.of(Level.OVERWORLD, new BlockPos(x, y, z)); }
    static final GlobalPos OUTPOST_SITE = at(1000, 63, 1000), HARBOUR_SITE = at(1020, HarbourStructure.STAND_Y, 1000);
    static final GlobalPos OUTPOST = at(1010, 70, 1030), HARBOUR = at(1030, HarbourStructure.STAND_Y, 1020);

    /** A fresh registry holding the outpost and harbour sites as predicted (ungenerated) terminals of their kinds. */
    private static CargoSavedData predicted() {
        CargoSavedData data = new CargoSavedData();
        data.terminals.put(OUTPOST_SITE, new CargoSavedData.Terminal(OUTPOST_SITE, OUTPOST_SITE.pos(), false, TerminalKind.OUTPOST));
        data.terminals.put(HARBOUR_SITE, new CargoSavedData.Terminal(HARBOUR_SITE, HARBOUR_SITE.pos(), false, TerminalKind.HARBOUR));
        return data;
    }

    @Test void aHarbourAndAnOutpostWithin64BlocksKeepEachOthersPredictions() {
        CargoSavedData data = predicted();
        data.registerTerminal(HARBOUR, HARBOUR.pos(), TerminalKind.HARBOUR);
        assertFalse(data.terminals.containsKey(HARBOUR_SITE)); assertTrue(data.terminals.containsKey(OUTPOST_SITE), "a harbour never erases an outpost's prediction");
        data.registerTerminal(OUTPOST, OUTPOST.pos(), TerminalKind.OUTPOST);
        assertFalse(data.terminals.containsKey(OUTPOST_SITE)); assertTrue(data.terminals.containsKey(HARBOUR));
    }
    @Test void contractsFollowATerminalOfTheirOwnKind() {
        CargoSavedData data = predicted();
        data.registerTerminal(HARBOUR, HARBOUR.pos(), TerminalKind.HARBOUR); // registered first, so a kind-blind search would find it first
        data.registerTerminal(OUTPOST, OUTPOST.pos(), TerminalKind.OUTPOST);
        assertEquals(OUTPOST, CargoService.resolveDestination(data.terminals, OUTPOST_SITE));
        assertEquals(HARBOUR, CargoService.resolveDestination(data.terminals, HARBOUR_SITE));
        assertEquals(TerminalKind.HARBOUR, CargoService.kindOf(data.terminals, HARBOUR_SITE), "a dropped harbour prediction is known by its height");
    }
    @Test void onlyTheSameKindShadowsASite() {
        List<CargoSavedData.Terminal> t = List.of(new CargoSavedData.Terminal(HARBOUR, HARBOUR.pos(), true, TerminalKind.HARBOUR));
        assertTrue(TerminalSites.shadowed(t, HARBOUR_SITE, TerminalKind.HARBOUR));
        assertFalse(TerminalSites.shadowed(t, OUTPOST_SITE, TerminalKind.OUTPOST));
    }
    @Test void aDestroyedHarbourRetiresOnlyHarbourSites() {
        CargoSavedData data = predicted(); data.registerTerminal(HARBOUR, HARBOUR.pos(), TerminalKind.HARBOUR);
        data.removeTerminal(HARBOUR, true);
        assertEquals(Set.of(new CargoSavedData.RetiredSite(HARBOUR, TerminalKind.HARBOUR)), data.retired);
        assertTrue(data.terminals.containsKey(OUTPOST_SITE), "the outpost's prediction beside it stays");
        assertTrue(TerminalSites.retired(data.retired, HARBOUR_SITE, TerminalKind.HARBOUR));
        assertFalse(TerminalSites.retired(data.retired, OUTPOST_SITE, TerminalKind.OUTPOST));
        assertTrue(data.ensureTerminal(HARBOUR, HARBOUR.pos(), TerminalKind.HARBOUR)); assertTrue(data.retired.isEmpty());
    }
    @Test void onlyHarboursWriteAKind() {
        CargoSavedData data = new CargoSavedData();
        data.registerTerminal(OUTPOST, OUTPOST.pos()); data.registerTerminal(HARBOUR, HARBOUR.pos(), TerminalKind.HARBOUR); data.removeTerminal(HARBOUR, true);
        CompoundTag saved = data.save(new CompoundTag(), null);
        assertFalse(saved.getList("Terminals", Tag.TAG_COMPOUND).getCompound(0).contains("Kind"));
        assertEquals("harbour", saved.getList("Retired", Tag.TAG_COMPOUND).getCompound(0).getString("Kind"));
        CargoSavedData back = CargoSavedData.load(saved, null);
        assertEquals(data.terminals, back.terminals); assertEquals(data.retired, back.retired); assertEquals(saved, back.save(new CompoundTag(), null));
    }
    @Test void savesFrom03ReadAsOutposts() {
        CompoundTag old = new CompoundTag(), t = new CompoundTag();
        t.put("Pos", Contract.savePos(OUTPOST)); t.putLong("Pad", OUTPOST.pos().asLong()); t.putBoolean("Generated", true);
        ListTag terms = new ListTag(); terms.add(t); old.put("Terminals", terms);
        ListTag retired = new ListTag(); retired.add(Contract.savePos(HARBOUR)); old.put("Retired", retired);
        CargoSavedData back = CargoSavedData.load(old, null);
        assertEquals(TerminalKind.OUTPOST, back.terminals.get(OUTPOST).kind());
        assertEquals(Set.of(new CargoSavedData.RetiredSite(HARBOUR, TerminalKind.OUTPOST)), back.retired);
    }
    @Test void eachWalkListsOnlyTerminalsOfItsOwnKinds() {
        CargoSavedData data = predicted(); data.registerTerminal(HARBOUR, HARBOUR.pos(), TerminalKind.HARBOUR); data.registerTerminal(OUTPOST, OUTPOST.pos());
        BlockPos from = new BlockPos(0, 64, 0);
        assertEquals(Set.of(HARBOUR), TerminalSites.known(data, Level.OVERWORLD, from, 1, 6000, List.of(TerminalSites.HARBOUR_SITE)).keySet(), "the harbour list never names an outpost");
        assertEquals(Set.of(HARBOUR, OUTPOST), TerminalSites.known(data, Level.OVERWORLD, from, 1, 6000, TerminalSites.SITES).keySet());
    }
    @Test void aTerminalScreenOffersDeliveryOnlyForItsOwnKind() {
        assertTrue(CargoService.boundHere(OUTPOST, TerminalKind.OUTPOST, OUTPOST_SITE));
        assertFalse(CargoService.boundHere(OUTPOST, TerminalKind.OUTPOST, HARBOUR_SITE), "a harbour prediction 32 blocks off is not this outpost's");
        assertTrue(CargoService.boundHere(HARBOUR, TerminalKind.HARBOUR, HARBOUR_SITE)); assertFalse(CargoService.boundHere(HARBOUR, TerminalKind.HARBOUR, OUTPOST_SITE));
        GlobalPos handPlaced = at(1000, 100, 1000);
        assertTrue(CargoService.boundHere(handPlaced, TerminalKind.HARBOUR, handPlaced), "a contract bound for this very terminal, whatever its height");
    }
    @Test void anyOrdinaryBoardMaySendCargoToAHarbour() {
        List<GlobalPos> walked = List.of(OUTPOST_SITE, HARBOUR_SITE);
        assertEquals(walked, CargoService.ordinaryDestinations(walked), "an outpost's board and a Deckhand's harbour board both name harbours and outposts");
    }
    @Test void walkedSitesSplitByKind() {
        CargoSavedData data = predicted();
        GlobalPos lostHarbour = at(3000, HarbourStructure.STAND_Y, 0), lostOutpost = at(3000, 63, 0); // walked, then dropped from the registry
        List<GlobalPos> walked = List.of(OUTPOST_SITE, HARBOUR_SITE, lostHarbour, lostOutpost);
        assertEquals(List.of(OUTPOST_SITE, lostOutpost), CargoService.sitesOfKind(data.terminals, walked, TerminalKind.OUTPOST));
        assertEquals(List.of(HARBOUR_SITE, lostHarbour), CargoService.sitesOfKind(data.terminals, walked, TerminalKind.HARBOUR));
    }
}
