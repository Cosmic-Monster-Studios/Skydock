package dev.skydock.engine;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

/**
 * The loot condition {@code skydock:fuel_oil_available}: true while the pack has a usable fuel oil, read when the loot rolls. Loot can
 * then give a turbine part only where turbines can burn, with another entry under {@code minecraft:inverted} as the fallback.
 */
public final class FuelOilCondition implements LootItemCondition {
    public static final FuelOilCondition INSTANCE = new FuelOilCondition();
    public static final MapCodec<FuelOilCondition> CODEC = MapCodec.unit(INSTANCE);
    public static final LootItemConditionType TYPE = new LootItemConditionType(CODEC);

    private FuelOilCondition() {}

    @Override public LootItemConditionType getType() { return TYPE; }

    @Override public boolean test(LootContext context) { return FuelOils.available(); }
}
