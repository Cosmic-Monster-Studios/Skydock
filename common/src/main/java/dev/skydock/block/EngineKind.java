package dev.skydock.block;

/** Every engine a ship can burn; the four old tiers come first, so their ordinals and drive bytes are plan 1's. */
public enum EngineKind {
    BRASS(Era.STEAM, 0),
    COMPOUND(Era.STEAM, 1),
    TURBINE(Era.TURBINE, 3),
    AETHER(Era.AETHER, 5),
    STEAM_SMALL(Era.STEAM, 1),
    STEAM_MEDIUM(Era.STEAM, 2),
    OIL_TURBINE(Era.TURBINE, 4),
    AETHER_DRIVE(Era.AETHER, 6);

    private final Era era;
    private final int rank;

    EngineKind(Era era, int rank) {
        this.era = era;
        this.rank = rank;
    }

    public Era era() { return era; }
    public int rank() { return rank; }
    public static EngineKind of(EngineTier tier) { return values()[tier.ordinal()]; }
    public static EngineKind byId(int ordinal) { return values()[Math.clamp(ordinal, 0, 7)]; }
}
