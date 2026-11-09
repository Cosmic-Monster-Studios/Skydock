package dev.skydock.client.part;

import java.util.List;
import java.util.function.ToIntFunction;

/** How a nameplate lays out its ship's name: one line when it fits, otherwise two. */
public final class NameplateText {
    private NameplateText() {}

    /**
     * The lines of {@code name}: none for an empty name, one when its {@code width} is at most {@code maxWidth}, otherwise two, broken
     * at the space nearest the middle (the space itself dropped) or, with no space inside the name, at its middle code point.
     */
    public static List<String> lines(String name, ToIntFunction<String> width, int maxWidth) {
        if (name.isEmpty()) return List.of();
        if (width.applyAsInt(name) <= maxWidth) return List.of(name);
        double middle = name.length() / 2.0;
        int best = -1;
        for (int i = 1; i < name.length() - 1; i++)
            if (name.charAt(i) == ' ' && (best < 0 || Math.abs(i - middle) < Math.abs(best - middle))) best = i;
        if (best > 0) return List.of(name.substring(0, best), name.substring(best + 1));
        int half = name.offsetByCodePoints(0, name.codePointCount(0, name.length()) / 2);
        return List.of(name.substring(0, half), name.substring(half));
    }
}
