package dev.skydock.ship;

import java.util.Locale;

/** Who a ship belongs to: a player's hull, or one the server flies. */
public enum ShipKind {
    PLAYER, PIRATE;

    /** The lower-case name, as saved. */
    public String key() { return name().toLowerCase(Locale.ROOT); }

    /** A missing, empty or unknown key reads as a player's ship, the kind every save from before pirates holds. */
    public static ShipKind parse(String key) {
        if (key != null) for (ShipKind kind : values()) if (kind.key().equals(key)) return kind;
        return PLAYER;
    }
}
