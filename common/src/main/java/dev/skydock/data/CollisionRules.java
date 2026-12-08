package dev.skydock.data;

import com.google.gson.JsonObject;

/**
 * Collision damage tuning from the {@code collision} object of a mass rules file. Speeds are in blocks per second.
 *
 * @param minSpeed               impacts at or below this speed never cause damage (docking is under 1.6)
 * @param speedPerHardness       excess speed needed per point of block hardness before a terrain block is ploughed; hull blocks
 *                               answer to the impact's energy alone
 * @param energyPerToughness     impact energy (half the mass in kilograms times the excess speed squared) that breaks one point of
 *                               block toughness; the old {@code blocks_per_speed} key is ignored
 * @param maxBlocks              most hull blocks one impact can break
 * @param entityDamagePerSpeed   health a struck creature loses per block/second of excess speed, for a hull of {@code entityMass}
 * @param entityMass             the hull mass in kilograms that strikes creatures at exactly {@code entityDamagePerSpeed}; a hull
 *                               scales that by the square root of its mass over this, from half for a skiff to four times for a dreadnought
 * @param damageOtherShips       whether a ship that is struck is damaged as well as the one that struck it
 * @param terrainHardness        the hardest terrain block a crash breaks while the {@code skydockTerrainDamage} gamerule is on
 * @param terrainBlocks          most terrain blocks one impact can break
 */
public record CollisionRules(double minSpeed, double speedPerHardness, double energyPerToughness, int maxBlocks,
                             double entityDamagePerSpeed, double entityMass, boolean damageOtherShips, double terrainHardness, int terrainBlocks) {
    public static final CollisionRules DEFAULT = new CollisionRules(3, 1.5, 4000, 200, 1, 4000, true, 2, 64);

    /** Reads overrides on top of {@code base}; throws on any invalid value so a bad file changes nothing. */
    static CollisionRules parse(JsonObject json, CollisionRules base) {
        return new CollisionRules(
                json.has("min_speed") ? positive(json.get("min_speed").getAsDouble()) : base.minSpeed,
                json.has("speed_per_hardness") ? positive(json.get("speed_per_hardness").getAsDouble()) : base.speedPerHardness,
                json.has("energy_per_toughness") ? positive(json.get("energy_per_toughness").getAsDouble()) : base.energyPerToughness,
                json.has("max_blocks") ? (int) Math.min(4096, nonNegative(json.get("max_blocks").getAsInt())) : base.maxBlocks,
                json.has("entity_damage_per_speed") ? nonNegative(json.get("entity_damage_per_speed").getAsDouble()) : base.entityDamagePerSpeed,
                json.has("entity_mass") ? positive(json.get("entity_mass").getAsDouble()) : base.entityMass,
                json.has("damage_other_ships") ? json.get("damage_other_ships").getAsBoolean() : base.damageOtherShips,
                json.has("terrain_hardness") ? nonNegative(json.get("terrain_hardness").getAsDouble()) : base.terrainHardness,
                json.has("terrain_blocks") ? (int) Math.min(1024, nonNegative(json.get("terrain_blocks").getAsInt())) : base.terrainBlocks);
    }
    private static double positive(double value) {
        if (!Double.isFinite(value) || value <= 0 || value > 1e6) throw new IllegalArgumentException("Collision values must be finite, positive, and at most 1,000,000");
        return value;
    }
    private static double nonNegative(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 1e6) throw new IllegalArgumentException("Collision values must be finite, zero or more, and at most 1,000,000");
        return value;
    }
}
