package dev.skydock.data;

import com.google.gson.JsonObject;

/**
 * How an explosion in the world strikes a ship, from the {@code explosion} object of a mass rules file. An explosion's power is its
 * vanilla radius (TNT 4, a creeper 3, a charged creeper 6, a wind charge 1.2). Everything weakens with distance: at the blast's heart
 * the full amount, nothing at {@code reachPerPower} times the power, in a straight line between.
 *
 * @param reachPerPower   how far from the blast, per point of power, a hull is still touched (vanilla hurts creatures out to twice the power)
 * @param damagePerPower  toughness points per point of power the blast spends on hull cells, nearest the blast first; a cell the points
 *                        left cannot pay for ends it, so a small blast leaves iron whole
 * @param radiusPerPower  how far from the nearest hull cell, per point of power, a blast reaches into the hull, in blocks (at most 8)
 * @param maxCells        most hull cells one blast can break
 * @param armourDents     dents a blast puts in the first armour plate it reaches; a plate breaks on the dent after its third
 * @param shovePerPower   impulse per point of power, in kilogram blocks per second: a ship's speed changes by this over its mass, so a
 *                        scout is thrown and a dreadnought barely rocks
 */
public record ExplosionRules(double reachPerPower, double damagePerPower, double radiusPerPower, int maxCells, int armourDents, double shovePerPower) {
    /** TNT against a plank hull: about eight planks gone point blank, and a five-tonne scout knocked 2.4 blocks a second. */
    public static final ExplosionRules DEFAULT = new ExplosionRules(2, 4, .75, 24, 1, 3000);

    /** Reads overrides on top of {@code base}; throws on any invalid value so a bad file changes nothing. */
    static ExplosionRules parse(JsonObject json, ExplosionRules base) {
        return new ExplosionRules(
                json.has("reach_per_power") ? bounded(json.get("reach_per_power").getAsDouble(), 8) : base.reachPerPower,
                json.has("damage_per_power") ? bounded(json.get("damage_per_power").getAsDouble(), 1e6) : base.damagePerPower,
                json.has("radius_per_power") ? bounded(json.get("radius_per_power").getAsDouble(), 4) : base.radiusPerPower,
                json.has("max_cells") ? (int) bounded(json.get("max_cells").getAsInt(), 256) : base.maxCells,
                json.has("armour_dents") ? (int) bounded(json.get("armour_dents").getAsInt(), 4) : base.armourDents,
                json.has("shove_per_power") ? bounded(json.get("shove_per_power").getAsDouble(), 1e9) : base.shovePerPower);
    }
    private static double bounded(double value, double max) {
        if (!Double.isFinite(value) || value < 0 || value > max) throw new IllegalArgumentException("Explosion values must be finite, zero or more, and at most " + max);
        return value;
    }
}
