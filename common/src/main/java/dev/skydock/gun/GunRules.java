package dev.skydock.gun;

import dev.skydock.Skydock;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.GameRules;

/**
 * Who a deck cannon's shot may hurt and what it may break. Pure decisions over already-gathered facts; the shell
 * that gathers them lives with the cannon. A pirate's shot passes its NPC arguments from the ship it hunts.
 */
public final class GunRules {
    /** Player cannons break another player's ship only with this on (and server PvP on); off by default. */
    public static final GameRules.Key<GameRules.BooleanValue> PVP_RULE =
            GameRules.register("skydockShipPvp", GameRules.Category.MISC, GameRules.BooleanValue.create(false));
    public static final ResourceKey<DamageType> SHOT = ResourceKey.create(Registries.DAMAGE_TYPE, Skydock.id("aether_shot"));
    /** What the deck cannon's shot does to a creature unless a mass file says otherwise. */
    public static final float DAMAGE = (float) dev.skydock.data.WeaponRules.DEFAULT.creatureDamage();

    private GunRules() {}

    /** Forces the class (and so the gamerule) to load at mod start. */
    public static void init() {}

    /**
     * Whether a shot may break a hull block of the ship it hit. A wreck is never broken, by anyone's cannon, so nobody can shoot its
     * loot chest away from the crews it is held for.
     */
    public static boolean mayBreak(boolean collisionDamage, boolean serverPvp, boolean shipPvp, boolean targetNpc,
                                   boolean ownOrTeam, boolean shooterNpc, boolean targetHunted, boolean targetWrecked) {
        if (targetWrecked) return false;
        if (shooterNpc) return targetHunted && !targetNpc && collisionDamage;
        return targetNpc || !ownOrTeam && collisionDamage && serverPvp && shipPvp;
    }

    /** Whether a shot may hurt a creature it hit. */
    public static boolean mayHurt(boolean collisionDamage, boolean aboardFiringShip, boolean shooterNpc, boolean onHuntedShip) {
        return collisionDamage && !aboardFiringShip && (!shooterNpc || onHuntedShip);
    }

    /**
     * Whether every cannon of a ship counts as loaded, so its barrels glow: a live NPC ship's guns fire without charges, so they always
     * glow until it is wrecked. A player's cannon glows only with a charge in it.
     */
    public static boolean primed(dev.skydock.ship.ShipKind kind, boolean wrecked) { return kind != dev.skydock.ship.ShipKind.PLAYER && !wrecked; }

    /** A player's shot whose shooter has left the server harms nothing. */
    public static boolean orphaned(boolean playerShot, boolean shooterOnline) {
        return playerShot && !shooterOnline;
    }
}
