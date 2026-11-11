package dev.skydock.gun;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.GameRules;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GunRulesTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void aShotDealsEightDamageOnNormal() { assertEquals(8f, GunRules.DAMAGE); }
    @Test void playerShotsBreakAnotherPlayersShipOnlyWhenTheServerOptsIn() {
        assertTrue(GunRules.mayBreak(true, true, true, false, false, false, false, false));
        assertFalse(GunRules.mayBreak(true, false, true, false, false, false, false, false), "server PvP off");
        assertFalse(GunRules.mayBreak(true, true, false, false, false, false, false, false), "skydockShipPvp off, the default");
        assertFalse(GunRules.mayBreak(true, true, true, false, true, false, false, false), "never your own or a teammate's ship");
        assertFalse(GunRules.mayBreak(false, true, true, false, false, false, false, false), "collision damage off");
        assertTrue(GunRules.mayBreak(false, false, false, true, false, false, false, false), "pirate hulls always break");
    }
    @Test void pirateShotsBreakOnlyTheirHuntedShip() {
        assertTrue(GunRules.mayBreak(true, false, false, false, false, true, true, false));
        assertFalse(GunRules.mayBreak(true, false, false, false, false, true, false, false));
        assertFalse(GunRules.mayBreak(false, false, false, false, false, true, true, false));
    }
    @Test void shotsHurtNobodyAboardTheFiringShipOrWithCollisionDamageOff() {
        assertTrue(GunRules.mayHurt(true, false, false, false));
        assertFalse(GunRules.mayHurt(false, false, false, false));
        assertFalse(GunRules.mayHurt(true, true, false, false));
        assertTrue(GunRules.mayHurt(true, false, true, true)); assertFalse(GunRules.mayHurt(true, false, true, false));
    }
    @Test void noCannonBreaksAWreck() {
        for (boolean ownOrTeam : new boolean[] {false, true}) for (boolean pvp : new boolean[] {false, true})
            assertFalse(GunRules.mayBreak(true, pvp, pvp, true, ownOrTeam, false, false, true), "a player's shot never breaks a wreck, so its loot chest stays");
        assertFalse(GunRules.mayBreak(true, true, true, true, false, true, true, true), "nor a pirate's");
    }
    @Test void aPirateShotNeverBreaksAnotherPirate() {
        assertFalse(GunRules.mayBreak(true, false, false, true, false, true, false, false), "a pirate shot never breaks another pirate");
    }
    @Test void aLivePiratesCannonsAlwaysGlowAndAWrecksGoDark() {
        assertTrue(GunRules.primed(dev.skydock.ship.ShipKind.PIRATE, false));
        assertFalse(GunRules.primed(dev.skydock.ship.ShipKind.PIRATE, true), "a wreck's guns go dark with its lights");
        assertFalse(GunRules.primed(dev.skydock.ship.ShipKind.PLAYER, false), "a player's cannon glows only with a charge in it");
    }
    @Test void orphanedPlayerShotsHarmNothing() {
        assertTrue(GunRules.orphaned(true, false)); assertFalse(GunRules.orphaned(true, true));
        assertFalse(GunRules.orphaned(false, false), "a pirate shot has no shooter to lose");
    }
    @Test void shipPvpIsOffByDefault() {
        GameRules.Key<GameRules.BooleanValue> rule = GunRules.PVP_RULE; // registers the rule before the rule set is built
        assertFalse(new GameRules().getBoolean(rule));
    }
    @Test void theDamageTypeScalesAlwaysIsAProjectileAndNeverKnocksBack() throws IOException {
        JsonObject type = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/skydock/damage_type/aether_shot.json"))).getAsJsonObject();
        assertEquals("always", type.get("scaling").getAsString()); assertEquals("skydock.aether_shot", type.get("message_id").getAsString());
        for (String tag : List.of("is_projectile", "no_knockback"))
            assertTrue(Files.readString(Path.of("src/main/resources/data/minecraft/tags/damage_type/" + tag + ".json")).contains("\"skydock:aether_shot\""), tag);
        String lang = Files.readString(Path.of("src/main/resources/assets/skydock/lang/en_us.json"));
        for (String key : List.of("death.attack.skydock.aether_shot", "death.attack.skydock.aether_shot.item", "death.attack.skydock.aether_shot.player", "gamerule.skydockShipPvp", "gamerule.skydockShipPvp.description"))
            assertTrue(lang.contains("\"" + key + "\""), key);
    }
}
