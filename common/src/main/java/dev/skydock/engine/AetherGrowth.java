package dev.skydock.engine;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;

/**
 * How aether crystals grow. On a random tick a budding aether block picks one of its six faces at a 1 in {@link #RULE} chance; the
 * cell beyond grows only at Y {@value #MIN_Y} or above, under open sky, when it is air (a small cluster starts) or that block's own
 * cluster (it rises one stage, up to large). The world-free rules live here so they are tested without a level.
 */
public final class AetherGrowth {
    /** The lowest Y a cluster grows at. */
    public static final int MIN_Y = 192;
    /** The largest stage, a large cluster. */
    static final int LARGE = 2;
    /** Random ticks a block gets per game tick on average at the default random tick speed: 3 picks among a section's 4,096 blocks. */
    private static final double TICKS_BETWEEN_RANDOM_TICKS = 4096.0 / 3;
    /** {@code skydockAetherGrowth}: a budding block picks a face on 1 in N of its random ticks (default 4; below 1 counts as 1). */
    public static final GameRules.Key<GameRules.IntegerValue> RULE =
            GameRules.register("skydockAetherGrowth", GameRules.Category.UPDATES, GameRules.IntegerValue.create(4));

    private AetherGrowth() {}

    /** Loads the class during mod setup so the gamerule exists before any world does. */
    public static void init() {}

    /** Whether a cell at {@code y} grows: high enough, under open sky, and holding air or the budding block's own cluster. */
    static boolean grows(int y, boolean seesSky, boolean airOrCluster) {
        return y >= MIN_Y && seesSky && airOrCluster;
    }

    /** The stage after {@code stage}: −1 (nothing there) starts a small cluster at 0; a large cluster stays large. */
    static int nextStage(int stage) {
        return Math.min(LARGE, Math.max(-1, stage) + 1);
    }

    /** The chance's denominator for {@code rule}, never below 1. */
    static int chance(int rule) { return Math.max(1, rule); }

    /** Whether a {@code roll} in [0, {@link #chance chance(rule)}) picks a face: only a roll of 0 does, whatever the rule. */
    static boolean picks(int rule, int roll) {
        return roll == 0;
    }

    /** Rolls once at the rule's chance; a rule below 1 rolls 1 in 1 rather than asking for {@code nextInt(0)}. */
    static boolean picks(int rule, RandomSource random) {
        return picks(rule, random.nextInt(chance(rule)));
    }

    /** Expected game ticks for one sky-facing face to grow {@code stages} stages at the default random tick speed. */
    static double expectedTicks(int rule, int stages) {
        return TICKS_BETWEEN_RANDOM_TICKS * 6 * chance(rule) * stages;
    }
}
