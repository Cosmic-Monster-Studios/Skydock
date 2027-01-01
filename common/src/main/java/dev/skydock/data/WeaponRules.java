package dev.skydock.data;

import com.google.gson.JsonObject;

/**
 * How hard one weapon's shot strikes, from the {@code weapons} object of a mass rules file, keyed by the weapon's id (a cannon's is
 * its block id).
 *
 * @param damage          toughness points a shot spends on hull cells: each cell costs its hardness (at least 0.25), nearest first, and
 *                        a cell the points left cannot pay for ends the shot
 * @param radius          how far from the hit cell a shot reaches, in blocks
 * @param maxCells        most hull cells one shot can break
 * @param armourDents     dents one shot puts in an armour plate; a plate breaks on the dent after its third
 * @param creatureDamage  health a creature the shot hits loses
 */
public record WeaponRules(double damage, double radius, int maxCells, int armourDents, double creatureDamage) {
    /** The deck cannon: three planks, or an engine and a plank. */
    public static final WeaponRules DEFAULT = new WeaponRules(6, 1.5, 3, 1, 8);
    /** An aircraft's light round: a tenth of a point, so a plank lasts about twenty and a lift cell ten. Any aircraft gun no file lists strikes like this. */
    public static final WeaponRules LIGHT = new WeaponRules(.1, 0, 1, 0, 8);
    /** An aircraft's heavy crossbow bolt: a plank each. */
    public static final WeaponRules BOLT = new WeaponRules(2, 0, 1, 0, 8);

    /** Reads overrides on top of {@code base}; throws on any invalid value so a bad file changes nothing. */
    static WeaponRules parse(JsonObject json, WeaponRules base) {
        return new WeaponRules(
                json.has("damage") ? bounded(json.get("damage").getAsDouble(), 1e6) : base.damage,
                json.has("radius") ? bounded(json.get("radius").getAsDouble(), 4) : base.radius,
                json.has("max_cells") ? (int) bounded(json.get("max_cells").getAsInt(), 64) : base.maxCells,
                json.has("armour_dents") ? (int) bounded(json.get("armour_dents").getAsInt(), 4) : base.armourDents,
                json.has("creature_damage") ? bounded(json.get("creature_damage").getAsDouble(), 1e6) : base.creatureDamage);
    }
    private static double bounded(double value, double max) {
        if (!Double.isFinite(value) || value < 0 || value > max) throw new IllegalArgumentException("Weapon values must be finite, zero or more, and at most " + max);
        return value;
    }
}
