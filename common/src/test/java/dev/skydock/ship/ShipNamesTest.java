package dev.skydock.ship;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.TextFilter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class ShipNamesTest {
    static net.minecraft.core.HolderLookup.Provider registries;

    @BeforeAll static void boot() { ShipPersistenceFuzzTest.boot(); registries = ShipPersistenceFuzzTest.registries; }

    static TextFilter hiding() {
        return new TextFilter() {
            @Override public void join() {}
            @Override public void leave() {}
            @Override public CompletableFuture<FilteredText> processStreamMessage(String s) { return CompletableFuture.completedFuture(FilteredText.fullyFiltered(s)); }
            @Override public CompletableFuture<List<FilteredText>> processMessageBundle(List<String> l) { return CompletableFuture.completedFuture(l.stream().map(FilteredText::fullyFiltered).toList()); }
        };
    }

    static TextFilter failing() {
        return new TextFilter() {
            @Override public void join() {}
            @Override public void leave() {}
            @Override public CompletableFuture<FilteredText> processStreamMessage(String s) { return CompletableFuture.failedFuture(new IllegalStateException("filter service down")); }
            @Override public CompletableFuture<List<FilteredText>> processMessageBundle(List<String> l) { return CompletableFuture.failedFuture(new IllegalStateException("filter service down")); }
        };
    }

    @Test void cleanTrimsStripsCodesAndCutsToThirtyTwo() {
        assertEquals("Red Baron", ShipNames.clean("  §cRed §lBaron\u0007  "));
        assertEquals("x".repeat(32), ShipNames.clean("x".repeat(40)));
        assertEquals("", ShipNames.clean("   §r  "), "codes and spaces alone name nothing");
        assertEquals("Ünïcødé \"q\"", ShipNames.clean("Ünïcødé \"q\""));
    }
    @Test void cuttingNeverSplitsACharacter() {
        assertEquals("🚀".repeat(16), ShipNames.clean("🚀".repeat(20)));
        String odd = ShipNames.clean("a" + "🚀".repeat(20));
        assertFalse(Character.isHighSurrogate(odd.charAt(odd.length() - 1)));
    }
    @Test void sanitizeKeepsLongKeysButDropsCodes() {
        String key = "pattern.skydock.pirate_black_kestrel.name";
        assertEquals(key, ShipNames.sanitize(key));
        assertEquals(128, ShipNames.sanitize("y".repeat(300)).length());
        assertEquals("Evil", ShipNames.sanitize("§cEvil\u0000"));
    }
    @Test void theFilterDecidesTheNameOnTheServerThread() {
        List<String> got = new ArrayList<>(); List<Runnable> queued = new ArrayList<>();
        ShipNames.filter(TextFilter.DUMMY, queued::add, " §aKestrel ", got::add);
        assertTrue(got.isEmpty(), "nothing is applied off the server thread");
        queued.forEach(Runnable::run);
        assertEquals(List.of("Kestrel"), got);
        ShipNames.filter(hiding(), Runnable::run, "rude", got::add);
        assertEquals(List.of("Kestrel", ""), got);
    }
    @Test void namesRoundTripUnderTheirKeyAndEmptyWritesNothing() {
        CompoundTag tag = new CompoundTag(); ShipNames.write(tag, "ShipName", "Kestrel");
        assertEquals("Kestrel", ShipNames.read(tag, "ShipName"));
        CompoundTag empty = new CompoundTag(); ShipNames.write(empty, "ShipName", "");
        assertFalse(empty.contains("ShipName")); assertEquals("", ShipNames.read(empty, "ShipName"));
    }
    @Test void aShipKeepsItsNameInTheHullHeader() {
        Ship s = ShipPersistenceFuzzTest.ship(new Random(8), true); s.name = "Kestrel";
        assertEquals("Kestrel", Ship.load(s.save(registries, false), registries).name);
    }
    @Test void aSaveFromBeforeNamesLoadsUnnamedAndAHandEditedNameIsCleaned() {
        Ship s = ShipPersistenceFuzzTest.ship(new Random(9), true); CompoundTag tag = s.save(registries, true);
        tag.remove("Name"); assertEquals("", Ship.load(tag, registries).name);
        tag.putString("Name", "§kX\u0001"); assertEquals("X", Ship.load(tag, registries).name);
        tag.putInt("Name", 7); assertEquals("", Ship.load(tag, registries).name, "a wrong type never throws");
    }
    @Test void aNameTheFilterHidesIsRefusedNotCleared() {
        assertEquals(ShipNames.Outcome.REFUSED, ShipNames.outcome("Rude", ""), "the old name stays");
        assertEquals(ShipNames.Outcome.CLEARED, ShipNames.outcome("", ""), "an empty field clears the name");
        assertEquals(ShipNames.Outcome.SET, ShipNames.outcome("Kestrel", "Kestrel"));
    }
    @Test void aFailedFilterRefusesTheNameRatherThanDroppingIt() {
        List<String> got = new ArrayList<>();
        ShipNames.filter(failing(), Runnable::run, "Kestrel", got::add);
        assertEquals(1, got.size(), "the answer still reaches the server thread");
        assertEquals(ShipNames.Outcome.REFUSED, ShipNames.outcome(ShipNames.clean("Kestrel"), got.get(0)), "an unchecked name is never stored");
    }
    @Test void anEmptyNameSkipsTheFilter() {
        List<String> got = new ArrayList<>();
        ShipNames.filter(failing(), Runnable::run, "  §r ", got::add);
        assertEquals(List.of(""), got, "clearing a name needs no filter, so a broken filter cannot block it");
    }
    @Test void renamesArePacedPerPlayer() {
        assertFalse(ShipNames.accepts(100, 90)); assertTrue(ShipNames.accepts(110, 90));
        assertTrue(ShipNames.accepts(5, 9_000), "a world with an earlier clock never locks renames out");
    }
    @Test void aPlateInsideTwoBerthsTakesNoDocksName() {
        assertEquals(Optional.empty(), ShipNames.only(List.of()), "outside every berth");
        assertEquals(Optional.of("a"), ShipNames.only(List.of("a")));
        assertEquals(Optional.empty(), ShipNames.only(List.of("a", "b")), "overlapping berths");
    }
    @Test void aRenameAfterLaunchReachesClientsAsAHeaderOnlyDelta() {
        Ship base = ShipPersistenceFuzzTest.ship(new Random(10), true); base.name = ""; base.revision = 6;
        Ship renamed = Ship.load(base.save(registries, true), registries); renamed.name = "Kestrel"; renamed.revision = 7;
        assertEquals(dev.skydock.network.HullDiff.Send.DELTA, dev.skydock.network.HullDiff.plan(6, 6, 7, 0, base.blocks.size()),
                "a revision with no changed cell still goes out");
        assertEquals(1, dev.skydock.network.HullDiff.parts(0), "an empty delta is one part, which carries the header");
        Ship header = Ship.load(renamed.save(registries, false), registries);
        Ship installed = dev.skydock.network.HullDiff.onto(header, base);
        assertEquals("Kestrel", installed.name, "the client takes the name from the delta's header");
        assertEquals(7, installed.revision);
        assertEquals(base.blocks, installed.blocks, "and keeps every cell it had");
        assertEquals(base.blockEntities.keySet(), installed.blockEntities.keySet());
    }
    @Test void aRedockedHullBringsItsNameToTheReceivingDock() {
        assertEquals("Kestrel", ShipNames.afterRedock("Osprey", "Kestrel"));
        assertEquals("Osprey", ShipNames.afterRedock("Osprey", ""), "an unnamed hull leaves the dock's name");
    }
}
