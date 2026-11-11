package dev.skydock.race;

import dev.skydock.cargo.CrateRank;
import dev.skydock.cargo.Offers;
import dev.skydock.cargo.Rewards;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Pure race rules: par time, medals, the once-a-day crate, what a medal pays, and time text. */
public final class Medals {
    public static final double PAR_SPEED = .65, SILVER_PAR = .85, GOLD_PAR = .72;
    public static final int MIN_GATES = 6;
    public static final double MIN_LENGTH = 1000, MIN_TURN = 360;
    public static final String BRONZE = "bronze", SILVER = "silver", GOLD = "gold";
    private Medals() {}

    /** Par in seconds: the length at 65% of the ship's top speed (blocks per tick) at the start of the run. */
    public static double par(double length, double topSpeedBpt) { return length / (PAR_SPEED * topSpeedBpt * 20); }

    /** Gold strictly under 72% of par, silver under 85%, bronze under par; times and par in seconds. */
    public static Optional<String> medal(double time, double par) {
        if (time < par * GOLD_PAR) return Optional.of(GOLD);
        if (time < par * SILVER_PAR) return Optional.of(SILVER);
        if (time < par) return Optional.of(BRONZE);
        return Optional.empty();
    }

    /** Whether a course can earn medals: at least 6 ring gates, 1,000 blocks and 360 degrees of turning. */
    public static boolean eligible(int ringGates, double length, double headingChange) {
        return ringGates >= MIN_GATES && length >= MIN_LENGTH && headingChange >= MIN_TURN;
    }

    /** 0 for none or unknown, 1 bronze, 2 silver, 3 gold. */
    public static int rank(String medal) {
        if (medal == null) return 0;
        return switch (medal) { case BRONZE -> 1; case SILVER -> 2; case GOLD -> 3; default -> 0; };
    }

    /** Silver and gold pay a crate. */
    public static boolean paysCrate(String medal) { return rank(medal) >= 2; }

    /** Whether game time has reached a day whose crate is unpaid; {@code Long.MIN_VALUE} means never paid. */
    public static boolean crateDue(long lastCrateDay, long gameTime) { return gameTime / Offers.DAY_TICKS != lastCrateDay; }

    /**
     * The earned medal if it ranks above the held one and, for a crate medal, a crate is due. A crate medal on a day whose crate is paid still
     * takes bronze when no medal is held, so a faster run never wins less than a slower one; the crate medal can outrank it on a later day.
     */
    public static Optional<String> award(Optional<String> held, Optional<String> earned, boolean crateDue) {
        if (earned.isEmpty() || rank(earned.get()) <= rank(held.orElse(null))) return Optional.empty();
        if (paysCrate(earned.get()) && !crateDue) return rank(held.orElse(null)) < rank(BRONZE) ? Optional.of(BRONZE) : Optional.empty();
        return earned;
    }

    /** Bronze pays the pennants, silver a copper crate, gold a brass crate and, on a first gold, the pattern; never reputation. */
    public static Rewards.Grant grant(String medal, ResourceLocation firstGoldPattern, ItemStack pennants) {
        return switch (medal) {
            case SILVER -> new Rewards.Grant(0, null, List.of(), CrateRank.COPPER);
            case GOLD -> new Rewards.Grant(0, firstGoldPattern, List.of(), CrateRank.BRASS);
            default -> new Rewards.Grant(0, null, List.of(pennants), null);
        };
    }

    /** {@code m:ss.cc} from centiseconds. */
    public static String time(int centiseconds) {
        int c = Math.max(0, centiseconds);
        return String.format(Locale.ROOT, "%d:%02d.%02d", c / 6000, c / 100 % 60, c % 100);
    }

    /** A signed difference, {@code +s.cc} or {@code -s.cc}, from centiseconds. */
    public static String split(int centiseconds) {
        int a = Math.abs(centiseconds);
        return String.format(Locale.ROOT, "%s%d.%02d", centiseconds < 0 ? "-" : "+", a / 100, a % 100);
    }
}
