package dev.skydock.part;

/** When running lights glow: together on every ship and for every player, in the dark only. */
public final class RunningLights {
    private RunningLights() {}

    /** On for a second, off for half a second, from game time alone, so every light and every player keeps the same beat. */
    public static boolean lit(long gameTime) { return Math.floorMod(gameTime, 30) < 20; }
    /** Dark enough to glow: night ({@code skyDarken} at least one half, 0 by day and 1 at night) or sky light of 7 or less at the light. */
    public static boolean dark(int skyLight, float skyDarken) { return skyLight <= 7 || skyDarken >= .5f; }
}
