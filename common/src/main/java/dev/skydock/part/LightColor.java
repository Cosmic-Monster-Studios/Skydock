package dev.skydock.part;

import net.minecraft.util.StringRepresentable;
import java.util.Locale;

/** A running light's colour: port red, starboard green, or white. A use steps it to the next. */
public enum LightColor implements StringRepresentable {
    RED, GREEN, WHITE;

    /** The colour after this one, wrapping from white back to red. */
    public LightColor next() { return values()[(ordinal() + 1) % values().length]; }
    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}
