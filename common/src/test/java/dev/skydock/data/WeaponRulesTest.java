package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skydock.gun.AircraftFire;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class WeaponRulesTest {
    private static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }

    @Test void theDeckCannonBreaksThreePlanksOrAnEngineAndAPlank() {
        assertEquals(new WeaponRules(6, 1.5, 3, 1, 8), WeaponRules.DEFAULT);
    }

    @Test void aFileOverridesOnlyTheValuesItNames() {
        assertEquals(new WeaponRules(40, 1.5, 12, 1, 8), WeaponRules.parse(json("{\"damage\": 40, \"max_cells\": 12}"), WeaponRules.DEFAULT));
        assertEquals(WeaponRules.DEFAULT, WeaponRules.parse(json("{}"), WeaponRules.DEFAULT));
    }

    @Test void valuesOutOfRangeRejectTheWeapon() {
        for (String bad : new String[] {"{\"damage\": -1}", "{\"radius\": 4.5}", "{\"max_cells\": 65}", "{\"armour_dents\": 5}", "{\"creature_damage\": 1e7}", "{\"damage\": \"lots\"}"})
            assertThrows(RuntimeException.class, () -> WeaponRules.parse(json(bad), WeaponRules.DEFAULT), bad);
    }

    @Test void theShippedFileListsTheCannonAndAnUnlistedWeaponStrikesLikeIt() {
        try {
            MassTable.apply(Map.of(), MassTable::bundledDefault);
            assertEquals(WeaponRules.DEFAULT, MassTable.weapon(ResourceLocation.parse("skydock:aether_cannon")));
            assertEquals(WeaponRules.DEFAULT, MassTable.weapon(ResourceLocation.parse("pack:unlisted")));
            assertEquals(200, MassTable.collision().maxBlocks());
            assertEquals(4000, MassTable.collision().energyPerToughness());
        } finally { MassTable.apply(Map.of(), () -> null); }
    }

    @Test void aircraftGunsHaveTheirOwnRulesListedOrNotAndNeverTheDeckCannons() {
        try {
            for (boolean shipped : new boolean[] {true, false}) {
                MassTable.apply(Map.of(), () -> shipped ? MassTable.bundledDefault() : null);
                assertEquals(WeaponRules.LIGHT, AircraftFire.rules(ResourceLocation.parse("immersive_aircraft:rotary_cannon")));
                assertEquals(WeaponRules.BOLT, AircraftFire.rules(AircraftFire.CROSSBOW));
                assertEquals(WeaponRules.LIGHT, AircraftFire.rules(ResourceLocation.parse("pack:gun")));
            }
        } finally { MassTable.apply(Map.of(), () -> null); }
    }

    @Test void aPackAddsAWeaponAndRetunesTheCannonWithoutTouchingTheRest() {
        MassTable.knownBlock = id -> true;
        try {
            Map<ResourceLocation, JsonElement> files = Map.of(ResourceLocation.parse("pack:guns"),
                    json("{\"weapons\": {\"pack:laser\": {\"damage\": 2, \"radius\": 0, \"max_cells\": 1, \"armour_dents\": 0, \"creature_damage\": 3}, \"skydock:aether_cannon\": {\"damage\": 9}}}"));
            MassTable.apply(files, MassTable::bundledDefault);
            assertEquals(new WeaponRules(2, 0, 1, 0, 3), MassTable.weapon(ResourceLocation.parse("pack:laser")));
            assertEquals(new WeaponRules(9, 1.5, 3, 1, 8), MassTable.weapon(ResourceLocation.parse("skydock:aether_cannon")));
            MassTable.apply(Map.of(ResourceLocation.parse("pack:guns"), json("{\"default_mass\": 12, \"weapons\": {\"pack:laser\": {\"damage\": -5}}}")), MassTable::bundledDefault);
            assertEquals(WeaponRules.DEFAULT, MassTable.weapon(ResourceLocation.parse("pack:laser")), "a bad weapon rejects its whole file");
        } finally { MassTable.knownBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK::containsKey; MassTable.apply(Map.of(), () -> null); }
    }
}
