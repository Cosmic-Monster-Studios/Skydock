package dev.skydock.pirate;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.Skydock;
import dev.skydock.data.DockTier;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/** The fleet and bounty files: the shipped ones match the defaults, a bad one is refused whole, and picks follow rank and tier. */
class PirateFleetTest {
    private static final ResourceLocation MAGPIE = Skydock.id("pirate_magpie"), KESTREL = Skydock.id("pirate_black_kestrel"),
            ALBATROSS = Skydock.id("pirate_grim_albatross"), LEVIATHAN = Skydock.id("pirate_leviathan");
    private static final Function<ResourceLocation, DockTier> tiers =
            Map.of(MAGPIE, DockTier.SCOUT, KESTREL, DockTier.BRIG, ALBATROSS, DockTier.CRUISER, LEVIATHAN, DockTier.DREADNOUGHT)::get;

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    private static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }
    private static JsonObject read(String name) {
        try { return json(Files.readString(Path.of("src/main/resources/data/skydock/pirates", name))); }
        catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    @Test void theShippedFilesMatchTheDefaults() {
        assertEquals(PirateFleet.parseFleet(json(PirateFleet.DEFAULT_FLEET)), PirateFleet.parseFleet(read("fleet.json")));
        assertEquals(PirateFleet.parseRewards(json(PirateFleet.DEFAULT_REWARDS)), PirateFleet.parseRewards(read("rewards.json")));
    }
    @Test void theDefaultBountyPaysByTierAndUnlocksTheCorsair() {
        PirateFleet.Bounty b = PirateFleet.parseRewards(json(PirateFleet.DEFAULT_REWARDS));
        assertEquals(Skydock.id("corsair"), b.firstSinking());
        assertEquals(Map.of(DockTier.SCOUT, 30, DockTier.BRIG, 80, DockTier.CRUISER, 200, DockTier.DREADNOUGHT, 500), b.reputation());
    }
    @Test void aBadFleetFileIsRejectedWhole() {
        for (String bad : List.of("{\"ranks\":{\"1\":[]}}", "{\"ranks\":{\"6\":[]}}", "{\"ranks\":{\"two\":[]}}",
                "{\"ranks\":{\"2\":[{\"pattern\":\"skydock:a\",\"weight\":0}]}}", "{\"ranks\":{\"2\":[{\"pattern\":\"skydock:a\",\"weight\":1001}]}}",
                "{\"ranks\":{\"2\":[{\"pattern\":\"skydock:a\",\"weight\":1.5}]}}", "{\"ranks\":{\"2\":[{\"pattern\":\"Not An Id\",\"weight\":1}]}}", "{\"ranks\":{\"2\":{}}}"))
            assertThrows(IllegalArgumentException.class, () -> PirateFleet.parseFleet(json(bad)), bad);
    }
    @Test void rewardsNeedEveryTierAndWholeReputation() {
        String three = "\"scout\":30,\"brig\":80,\"cruiser\":200";
        for (String bad : List.of("{\"first_sinking\":\"skydock:corsair\",\"reputation\":{" + three + "}}",
                "{\"first_sinking\":\"skydock:corsair\",\"reputation\":{" + three + ",\"dreadnought\":-1}}",
                "{\"first_sinking\":\"skydock:corsair\",\"reputation\":{" + three + ",\"dreadnought\":1000001}}",
                "{\"first_sinking\":\"skydock:corsair\",\"reputation\":{" + three + ",\"dreadnought\":2.5}}",
                "{\"first_sinking\":\"Bad Id\",\"reputation\":{" + three + ",\"dreadnought\":500}}"))
            assertThrows(IllegalArgumentException.class, () -> PirateFleet.parseRewards(json(bad)), bad);
    }
    @Test void theFleetFollowsTheRankAndIsCappedAtTheTargetsTier() {
        RandomSource r = RandomSource.create(42); int leviathans = 0;
        for (int i = 0; i < 10_000; i++) if (PirateFleet.pick(5, DockTier.DREADNOUGHT, tiers, r).orElseThrow().equals(LEVIATHAN)) leviathans++;
        assertEquals(3_000, leviathans, 300, "admiral cargo meets a leviathan 30% of the time");
        assertEquals(Optional.of(ALBATROSS), PirateFleet.pick(5, DockTier.CRUISER, tiers, r), "capped at the target's tier");
        assertEquals(Optional.of(MAGPIE), PirateFleet.pick(5, DockTier.SCOUT, tiers, r), "a scout with admiral cargo meets a magpie");
        assertEquals(Optional.of(ALBATROSS), PirateFleet.pick(9, DockTier.CRUISER, tiers, r), "ranks above 5 use 5's list");
        assertEquals(Optional.of(KESTREL), PirateFleet.pick(3, DockTier.DREADNOUGHT, tiers, r));
        assertEquals(Optional.empty(), PirateFleet.pick(1, DockTier.DREADNOUGHT, tiers, r), "deckhand cargo is never hunted");
        assertEquals(Optional.of(MAGPIE), PirateFleet.pick(2, DockTier.SCOUT, id -> id.equals(MAGPIE) ? DockTier.SCOUT : null, r));
    }
    @Test void withoutFuelOilTheAlbatrossSailsAsItsSteamTwin() {
        ResourceLocation twin = Skydock.id("pirate_grim_albatross_steam");
        Function<ResourceLocation, ResourceLocation> twinOf = id -> id.equals(ALBATROSS) ? twin : null;
        assertEquals(ALBATROSS, PirateFleet.resolve(ALBATROSS, true, twinOf), "with fuel oil the turbine pirate flies");
        assertEquals(twin, PirateFleet.resolve(ALBATROSS, false, twinOf), "without it, the steam twin");
        assertEquals(MAGPIE, PirateFleet.resolve(MAGPIE, false, twinOf), "a steam pirate has no twin and needs none");
    }
    @Test void anOperatorGetsTheFirstPirateOfTheTier() {
        assertEquals(Optional.of(LEVIATHAN), PirateFleet.firstOfTier(DockTier.DREADNOUGHT, tiers));
        assertEquals(Optional.of(ALBATROSS), PirateFleet.firstOfTier(DockTier.CRUISER, tiers), "rank 4 comes before rank 5");
        assertEquals(Optional.empty(), PirateFleet.firstOfTier(DockTier.SCOUT, id -> null), "an unloaded pattern is skipped");
    }
}
