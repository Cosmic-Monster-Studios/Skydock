package dev.skydock.client;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Lays out the start gate's board: the screen's width for the window, the tier tabs sized to their labels, and each row as a name column
 * (rank, player and ship, the ship cut with an ellipsis) followed by right-aligned time, lap and day columns that are always shown whole.
 */
final class BoardLayout {
    /** The start gate screen's width: wider on a roomy window so a row fits, never below the 330 it was designed at. */
    static final int MIN_WIDTH = 330, MAX_WIDTH = 460, MARGIN = 24;
    /** Space between columns, and the room a tab's button keeps around its label. */
    static final int GAP = 6, TAB_PADDING = 8;

    /** A row's text split into its columns. */
    record Row(String rank, String player, String ship, String time, String lap, String day) {}

    /** Where a row's pieces go, as x offsets from the board's left edge; the name is already cut to fit. */
    record Placed(String name, String time, int timeX, String lap, int lapX, String day, int dayX) {}

    private BoardLayout() {}

    static int screenWidth(int windowWidth) { return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, windowWidth - MARGIN)); }

    /**
     * Tab widths filling {@code total} with {@code gap} between them: each label's width plus padding, and what is left shared evenly
     * (the remainder to the last). If even that does not fit, equal shares.
     */
    static int[] tabWidths(int[] labels, int total, int gap) {
        int n = labels.length, need = gap * (n - 1);
        for (int label : labels) need += label + TAB_PADDING;
        int[] widths = new int[n];
        if (need > total) {
            int share = (total - gap * (n - 1)) / n;
            for (int i = 0; i < n; i++) widths[i] = share;
            return widths;
        }
        int extra = (total - need) / n, left = total - need - extra * n;
        for (int i = 0; i < n; i++) widths[i] = labels[i] + TAB_PADDING + extra + (i == n - 1 ? left : 0);
        return widths;
    }

    /**
     * Places every row in {@code width}: the day column ends at the right edge, lap and time columns sit before it, each as wide as its
     * widest entry and right-aligned, and the name takes what is left, with the ship's name cut first and the player's only if it must.
     */
    static List<Placed> place(List<Row> rows, int width, String separator, String ellipsis, ToIntFunction<String> widthOf) {
        int times = 0, laps = 0, days = 0;
        for (Row row : rows) {
            times = Math.max(times, widthOf.applyAsInt(row.time()));
            laps = Math.max(laps, widthOf.applyAsInt(row.lap()));
            days = Math.max(days, widthOf.applyAsInt(row.day()));
        }
        int dayEnd = width, lapEnd = dayEnd - days - GAP, timeEnd = lapEnd - laps - GAP, nameWidth = Math.max(0, timeEnd - times - GAP);
        return rows.stream().map(row -> new Placed(name(row, nameWidth, separator, ellipsis, widthOf),
                row.time(), timeEnd - widthOf.applyAsInt(row.time()), row.lap(), lapEnd - widthOf.applyAsInt(row.lap()),
                row.day(), dayEnd - widthOf.applyAsInt(row.day()))).toList();
    }

    /**
     * "rank player · ship" within {@code width}, cutting the ship's name, or the whole text when the player's name alone is too long;
     * empty when not even the ellipsis fits. A missing player name leaves no gap.
     */
    static String name(Row row, int width, String separator, String ellipsis, ToIntFunction<String> widthOf) {
        String head = row.rank() + (row.player().isEmpty() ? "" : " " + row.player()) + separator, whole = head + row.ship();
        if (widthOf.applyAsInt(whole) <= width) return whole;
        int room = width - widthOf.applyAsInt(head);
        if (room >= widthOf.applyAsInt(row.ship().isEmpty() ? ellipsis : row.ship().substring(0, 1) + ellipsis)) return head + ellipsize(row.ship(), room, ellipsis, widthOf);
        return ellipsize(whole, width, ellipsis, widthOf);
    }

    /**
     * The longest start of {@code text} that, with the ellipsis, is no wider than {@code width}; just the ellipsis if nothing more fits,
     * and empty if not even that does, so the result is never wider than {@code width}.
     */
    static String ellipsize(String text, int width, String ellipsis, ToIntFunction<String> widthOf) {
        if (widthOf.applyAsInt(text) <= width) return text;
        for (int n = text.length() - 1; n > 0; n--) {
            String shown = text.substring(0, n).stripTrailing() + ellipsis;
            if (widthOf.applyAsInt(shown) <= width) return shown;
        }
        return widthOf.applyAsInt(ellipsis) <= width ? ellipsis : "";
    }
}
