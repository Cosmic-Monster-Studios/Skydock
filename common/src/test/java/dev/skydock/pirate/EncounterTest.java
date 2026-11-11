package dev.skydock.pirate;

import dev.skydock.cargo.Contract;
import dev.skydock.cargo.CrateRank;
import dev.skydock.cargo.PodTag;
import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongFunction;

import static dev.skydock.pirate.PirateEncounter.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

/** Who pirates hunt, where they appear, how a spawn is tried and given up, and the warning the crew hear. */
class EncounterTest {
    private static final UUID T1 = new UUID(0, 1), T2 = new UUID(0, 2), T3 = new UUID(0, 3), T4 = new UUID(0, 4);
    private static GlobalPos ORIGIN, DEST;

    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        ORIGIN = GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO); DEST = GlobalPos.of(Level.OVERWORLD, new BlockPos(1_500, 0, 0));
    }
    @AfterEach void forget() { PirateDirector.stop(null); }

    private static Contract contract(long id, int rank) { return new Contract(id, ORIGIN, DEST, rank, CrateRank.COPPER, "cargo.skydock.name.silk", 2, 100_000L, 25); }
    private static PirateEncounter encounter(UUID target, PirateEncounter.Phase phase, ResourceKey<Level> dimension) {
        PirateEncounter e = new PirateEncounter(UUID.randomUUID(), target, dimension, 2, null); e.phase = phase; return e;
    }

    @Test void aStepThatThrowsDropsOnlyASpawnNotAPirateInTheSky() {
        assertTrue(PirateDirector.failsAsSpawn(encounter(T1, PENDING, Level.OVERWORLD)), "nothing in the sky yet: the spawn is given up");
        assertFalse(PirateDirector.failsAsSpawn(encounter(T1, LIVE, Level.OVERWORLD)), "a pirate already flying ends through the guarded removal");
        assertFalse(PirateDirector.failsAsSpawn(encounter(T1, WRECK, Level.OVERWORLD)));
        PirateEncounter spawned = encounter(T1, PENDING, Level.OVERWORLD); spawned.pirate = T2;
        assertFalse(PirateDirector.failsAsSpawn(spawned), "a ship already spawned goes with the encounter, before it turns live too");
    }

    @Test void onlyPodsCarriedByTheShipsOwnCrewCount() {
        assertEquals(List.of("owner", "mate"), PirateDirector.podCarriers(List.of("owner", "passenger", "mate"), p -> !p.equals("passenger")),
                "a passenger's pocketed pod never makes another player's ship huntable");
    }

    // ok() passes every rule, each at its boundary; each case below changes one field of it
    static PirateDirector.Check ok() { return new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 12_000, 3, false, false, true, true); }
    @Test void aShipIsHuntedOnlyWhenEveryRuleHolds() {
        assertTrue(PirateDirector.eligible(ok()));
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(false, true, true, 1_000, false, 2, true, 12_000, 3, false, false, true, true)), "not active");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, false, true, 1_000, false, 2, true, 12_000, 3, false, false, true, true)), "moored or landed");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, false, 1_000, false, 2, true, 12_000, 3, false, false, true, true)), "not the overworld");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 999, false, 2, true, 12_000, 3, false, false, true, true)), "999 blocks from spawn");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, true, 2, true, 12_000, 3, false, false, true, true)), "within 512 of a harbour");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 1, true, 12_000, 3, false, false, true, true)), "deckhand cargo is never hunted");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, false, 12_000, 3, false, false, true, true)), "nobody aboard");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 11_999, 3, false, false, true, true)), "11,999 ticks since the last encounter");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 12_000, 4, false, false, true, true)), "4 pirates in the level");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 12_000, 3, true, false, true, true)), "already hunted");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 12_000, 3, false, true, true, true)), "Peaceful");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 12_000, 3, false, false, false, true)), "crash damage off");
        assertFalse(PirateDirector.eligible(new PirateDirector.Check(true, true, true, 1_000, false, 2, true, 12_000, 3, false, false, true, false)), "skydockPirates off");
    }
    @Test void aSpawnWhoseTargetMooredIsDropped() {
        assertTrue(PirateDirector.abandonsSpawn(false, true, true), "redocked or gone"); assertTrue(PirateDirector.abandonsSpawn(true, false, true), "moored or landed");
        assertTrue(PirateDirector.abandonsSpawn(true, true, false), "left the overworld"); assertFalse(PirateDirector.abandonsSpawn(true, true, true));
    }
    @Test void chancesClimbWithTheCargoRank() {
        assertEquals(0, PirateDirector.chance(1)); assertEquals(.02, PirateDirector.chance(2), 1e-12); assertEquals(.03, PirateDirector.chance(3), 1e-12);
        assertEquals(.04, PirateDirector.chance(4), 1e-12); assertEquals(.05, PirateDirector.chance(5), 1e-12); assertEquals(.05, PirateDirector.chance(9), 1e-12);
        assertEquals(16.7, PirateDirector.CHECK_TICKS / 20.0 / PirateDirector.chance(2) / 60, .05, "mean wait at Mate, minutes");
        assertEquals(6.7, PirateDirector.CHECK_TICKS / 20.0 / PirateDirector.chance(5) / 60, .05, "mean wait at Admiral");
    }
    @Test void theCargoRankIsTheBestUnsettledPodAboard() {
        Contract mate = contract(1, 2), commodore = contract(2, 4), captain = contract(3, 3); commodore.delivered.add(0);
        LongFunction<Contract> book = Map.of(1L, mate, 2L, commodore, 3L, captain)::get;
        assertEquals(3, PirateDirector.cargoRank(List.of(new PodTag(1, 0, false), new PodTag(2, 0, false), new PodTag(3, 1, true)), book), "the commodore pod is delivered; an ejected one still counts");
        assertEquals(0, PirateDirector.cargoRank(List.of(new PodTag(99, 0, false)), book)); assertEquals(0, PirateDirector.cargoRank(List.of(), book));
    }
    @Test void piratesAppearOutsideTheForwardConeAtRange() {
        RandomSource r = RandomSource.create(7); Vec3 target = new Vec3(5_000, 120, -3_000);
        for (int i = 0; i < 2_000; i++) {
            Vec3 p = PirateDirector.spawnPoint(target, 37, r); double dx = p.x - target.x, dz = p.z - target.z, d = Math.hypot(dx, dz);
            assertTrue(d >= 180 && d <= 220, "distance " + d);
            assertTrue(Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(dx, -dz)) - 37)) >= 30, "outside the forward 60° cone");
            assertTrue(Math.abs(p.y - target.y) <= 8);
        }
    }
    @Test void aSpawnTriesEachPositionForFiveSecondsAndEightPositionsInAll() {
        PirateEncounter.Pending p = new PirateEncounter.Pending(); int moves = 0, second = 0;
        for (PirateEncounter.Pending.Step s; (s = p.step(false)) != PirateEncounter.Pending.Step.DROP; second++) if (s == PirateEncounter.Pending.Step.MOVE) moves++;
        assertEquals(39, second, "40 seconds in all"); assertEquals(7, moves);
        assertEquals(PirateEncounter.Pending.Step.SPAWNED, new PirateEncounter.Pending().step(true));
    }
    @Test void aDroppedSpawnReleasesEveryTicketItAdded() {
        PirateEncounter.Pending p = new PirateEncounter.Pending(); p.ticket(new ChunkPos(10, 10)); p.ticket(new ChunkPos(10, 11)); p.at = new Vec3(160, 120, 1);
        for (int i = 0; i < 4; i++) assertEquals(PirateEncounter.Pending.Step.RETRY, p.step(false));
        assertEquals(PirateEncounter.Pending.Step.MOVE, p.step(false));
        assertNull(p.at, "the next try picks a new position"); assertEquals(1, p.position); assertEquals(0, p.attempts);
        assertEquals(Set.of(new ChunkPos(10, 10), new ChunkPos(10, 11)), p.release()); assertTrue(p.tickets().isEmpty());
        p.ticket(new ChunkPos(30, 2)); PirateEncounter.Pending.Step s; do s = p.step(false); while (s != PirateEncounter.Pending.Step.DROP);
        assertEquals(Set.of(new ChunkPos(30, 2)), p.release());
    }
    @Test void pendingSpawnsCountTowardTheLevelCapAndTheTarget() {
        List<PirateEncounter> list = List.of(encounter(T1, LIVE, Level.OVERWORLD), encounter(T2, PENDING, Level.OVERWORLD), encounter(T3, WRECK, Level.OVERWORLD), encounter(T4, PENDING, Level.NETHER));
        assertEquals(3, PirateDirector.pirates(list, Level.OVERWORLD), "a pending spawn and a wreck count");
        assertTrue(PirateDirector.hunted(list, T2), "a pending spawn already hunts its target"); assertFalse(PirateDirector.hunted(list, T3), "a wreck hunts no one");
    }
    @Test void stoppingTheServerForgetsEveryEncounter() {
        PirateDirector.ENCOUNTERS.put(T1, encounter(T1, LIVE, Level.OVERWORLD)); PirateDirector.LAST.put(T1, 100L); Wrecks.record(T2, 50, Set.of(T3));
        PirateDirector.stop(null);
        assertTrue(PirateDirector.ENCOUNTERS.isEmpty()); assertTrue(PirateDirector.LAST.isEmpty()); assertFalse(Wrecks.mayLoot(T3, T2, 60));
    }
    @Test void theWarningNamesTheQuarterThePirateClosesFrom() {
        assertEquals("message.skydock.pirate_dir_ne", PirateDirector.directionKey(Vec3.ZERO, new Vec3(100, 0, -100)));
        assertEquals("message.skydock.pirate_dir_s", PirateDirector.directionKey(Vec3.ZERO, new Vec3(0, 0, 200)));
    }
    @Test void operatorSpawnsUseTheRankOfTheirTier() { assertEquals(2, PirateDirector.operatorRank(DockTier.SCOUT)); assertEquals(5, PirateDirector.operatorRank(DockTier.DREADNOUGHT)); }
    @Test void anOperatorSpawnStillKeepsTheCaps() {
        List<PirateEncounter> three = List.of(encounter(T1, LIVE, Level.OVERWORLD), encounter(T2, PENDING, Level.OVERWORLD), encounter(T3, WRECK, Level.OVERWORLD));
        assertFalse(PirateDirector.busy(three, Level.OVERWORLD, T4));
        assertTrue(PirateDirector.busy(three, Level.OVERWORLD, T2), "one pirate per target");
        List<PirateEncounter> four = new ArrayList<>(three); four.add(encounter(UUID.randomUUID(), WRECK, Level.OVERWORLD));
        assertTrue(PirateDirector.busy(four, Level.OVERWORLD, T4), "four per level");
    }
    @Test void aPodKnockedFromCrewIsNotCaughtStraightBackByTheHuntedShip() {
        dev.skydock.ship.Ship hunted = new dev.skydock.ship.Ship(); hunted.velocity = new Vec3(.3, 0, -.2);
        PirateDirector.Knock knock = PirateDirector.knock(hunted, new Vec3(10, 90, 20));
        assertEquals(new Vec3(10, 90, 20), knock.position(), "it leaves from where the crew member stands");
        assertEquals(new Vec3(.3, .4, -.2), knock.velocity(), "with the ship's motion and a lift");
        assertEquals(hunted.id, knock.ejectedFrom(), "it counts as ejected by the hunted ship");
        assertFalse(dev.skydock.cargo.PodEntity.mayCatch(hunted.id, knock.ejectedFrom(), 0), "the hunted ship's own nets leave it alone at first");
        assertTrue(dev.skydock.cargo.PodEntity.mayCatch(UUID.randomUUID(), knock.ejectedFrom(), 0), "any other ship's net may catch it at once");
    }
}
