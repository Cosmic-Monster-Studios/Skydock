package dev.skydock.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ExplosionRulesTest {
    static { net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap(); }
    private static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }

    @Test void aFileOverridesOnlyTheValuesItNames() {
        assertEquals(new ExplosionRules(2, 10, .75, 24, 1, 500), ExplosionRules.parse(json("{\"damage_per_power\": 10, \"shove_per_power\": 500}"), ExplosionRules.DEFAULT));
        assertEquals(ExplosionRules.DEFAULT, ExplosionRules.parse(json("{}"), ExplosionRules.DEFAULT));
    }

    @Test void valuesOutOfRangeRejectTheFile() {
        for (String bad : new String[] {"{\"reach_per_power\": 9}", "{\"damage_per_power\": -1}", "{\"radius_per_power\": 5}", "{\"max_cells\": 257}", "{\"armour_dents\": 5}", "{\"shove_per_power\": \"big\"}"})
            assertThrows(RuntimeException.class, () -> ExplosionRules.parse(json(bad), ExplosionRules.DEFAULT), bad);
    }

    @Test void theShippedFileMatchesTheDefaultsAndAPackCanRetuneIt() {
        MassTable.knownBlock = id -> true;
        try {
            MassTable.apply(Map.of(), MassTable::bundledDefault);
            assertEquals(ExplosionRules.DEFAULT, MassTable.explosion());
            assertEquals(4000, MassTable.collision().entityMass());
            Map<ResourceLocation, JsonElement> files = Map.of(ResourceLocation.parse("pack:zz_boom"), json("{\"explosion\": {\"shove_per_power\": 0}}"));
            MassTable.apply(files, MassTable::bundledDefault);
            assertEquals(0, MassTable.explosion().shovePerPower());
            assertEquals(ExplosionRules.DEFAULT.damagePerPower(), MassTable.explosion().damagePerPower());
        } finally { MassTable.knownBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK::containsKey; MassTable.apply(Map.of(), () -> null); }
    }
}
