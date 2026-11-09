package dev.skydock.part;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.Optional;

/** The eight enamels of riveted plating: bare brass, and six dyes with cyan as teal. */
public enum PlatingColor implements StringRepresentable {
    BRASS, WHITE, BLACK, RED, BLUE, GREEN, YELLOW, TEAL;

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

    /** The enamel a dye paints; the dyes with no enamel give empty. */
    public static Optional<PlatingColor> fromDye(DyeColor dye) {
        return switch (dye) {
            case WHITE -> Optional.of(WHITE);
            case BLACK -> Optional.of(BLACK);
            case RED -> Optional.of(RED);
            case BLUE -> Optional.of(BLUE);
            case GREEN -> Optional.of(GREEN);
            case YELLOW -> Optional.of(YELLOW);
            case CYAN -> Optional.of(TEAL);
            default -> Optional.empty();
        };
    }

    /** What a click with {@code held} turns a plate of colour {@code current} into; empty when it would change nothing. */
    public static Optional<PlatingColor> paint(ItemStack held, PlatingColor current) {
        if (held.getItem() instanceof DyeItem dye) return fromDye(dye.getDyeColor()).filter(c -> c != current);
        if ((held.is(Items.SPONGE) || held.is(Items.WET_SPONGE)) && current != BRASS) return Optional.of(BRASS);
        return Optional.empty();
    }

    /** A dye is used up by a survival player's click; a sponge is a tool. */
    public static boolean spends(ItemStack held, boolean creative) { return held.getItem() instanceof DyeItem && !creative; }
}
