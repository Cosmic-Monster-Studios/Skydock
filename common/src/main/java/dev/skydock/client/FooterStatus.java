package dev.skydock.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Lays out the dock screen's status message in the footer beside its buttons. The footer is the same 29 px tall at every
 * window size, down to the 212 px screen floor, so it holds three lines, or two under the progress bar. A message that
 * needs more is cut on its last line with an ellipsis.
 */
final class FooterStatus {
    static final int LINE_HEIGHT = 9;
    static final String ELLIPSIS = "…";

    record Fit(List<String> lines, boolean cut) {}

    private FooterStatus() {}

    static int maxLines(boolean bar) { return bar ? 2 : 3; }

    /**
     * The first line's top, measured from the status row's top (25 px above the screen's bottom edge). A single line sits
     * where it always has; more lines centre on the buttons, or start just under the progress bar.
     */
    static int lineTop(int lines, boolean bar) {
        int centred = (25 - LINE_HEIGHT * lines) / 2;
        return bar ? Math.max(7, centred) : centred;
    }

    /** The top of a ship's three lines of text above the footer: {@code usual}, or higher where the progress bar would cover the last line. */
    static int textTop(int usual, int screenBottom) { return Math.min(usual, screenBottom - 52); }

    /** Wraps {@code text} at spaces into lines no wider than {@code width}, breaking a word only when it alone is too wide. */
    static Fit fit(String text, int width, int maxLines, ToIntFunction<String> widthOf) {
        List<String> lines = new ArrayList<>();
        String rest = text.strip();
        while (!rest.isEmpty() && lines.size() < maxLines) {
            if (lines.size() == maxLines - 1 && widthOf.applyAsInt(rest) > width) {
                lines.add(ellipsize(rest, width, widthOf));
                return new Fit(List.copyOf(lines), true);
            }
            int end = lineEnd(rest, width, widthOf);
            lines.add(rest.substring(0, end).stripTrailing());
            rest = rest.substring(end).stripLeading();
        }
        return new Fit(List.copyOf(lines), !rest.isEmpty());
    }

    private static int lineEnd(String text, int width, ToIntFunction<String> widthOf) {
        int fits = fitting(text, width, widthOf);
        if (fits == text.length()) return fits;
        int space = text.lastIndexOf(' ', fits);
        return space > 0 ? space : Math.max(1, fits);
    }

    /** The longest prefix length of {@code text} no wider than {@code width}. */
    private static int fitting(String text, int width, ToIntFunction<String> widthOf) {
        int n = 0;
        while (n < text.length() && widthOf.applyAsInt(text.substring(0, n + 1)) <= width) n++;
        return n;
    }

    private static String ellipsize(String text, int width, ToIntFunction<String> widthOf) {
        for (int n = text.length() - 1; n > 0; n--) {
            String shown = text.substring(0, n).stripTrailing() + ELLIPSIS;
            if (widthOf.applyAsInt(shown) <= width) return shown;
        }
        return ELLIPSIS;
    }
}
