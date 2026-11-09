package dev.skydock.client;

import dev.skydock.engine.NozzleState;
import dev.skydock.ship.Ship;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The helm's nozzle diagram: a 14 by 20 glyph in the dial's top-left corner, a hull outline (bow up) with a mark for each job its jets
 * do, dim while fitted and lit while live. MAIN is a bar under the stern, REVERSE a bar over the bow, SIDE bars at both flanks, LIFT a
 * down-chevron at the bottom right and TRIM an up-chevron at the top right. A ship whose engines reach no jet shows nothing.
 */
public final class NozzleDiagram {
    static final int W = 14, H = 20;
    static final int NONE = 0, FITTED = 1, LIVE = 2;
    private static final int BRASS = 0xFFC69852, DIM = 0xFF4A5A5E;
    private NozzleDiagram() {}

    /** Per job in {@link dev.skydock.ship.NozzleJob} order: {@link #NONE}, {@link #FITTED} (dim) or {@link #LIVE} (lit). */
    static int[] marks(NozzleState fitted, NozzleState live) {
        boolean[] has = has(fitted), lit = has(live);
        int[] marks = new int[has.length];
        for (int i = 0; i < has.length; i++) marks[i] = !has[i] ? NONE : lit[i] ? LIVE : FITTED;
        return marks;
    }
    private static boolean[] has(NozzleState s) {
        return new boolean[] {s.mainCapacity() > 0, s.reverseCapacity() > 0, s.slideSide() > 0, s.lift() > 0, s.trim() > 0};
    }

    /** What a client shows live: every fitted jet while the ship is POWERED (the server's live jets are not sent), else none. */
    static NozzleState live(NozzleState fitted, boolean powered) { return powered ? fitted : NozzleState.NONE; }

    /** Draws the glyph with its top-left corner at ({@code x}, {@code y}); nothing when no job is fitted. */
    public static void render(GuiGraphics g, int x, int y, Ship ship) {
        NozzleState fitted = ship.fittedNozzles();
        int[] marks = marks(fitted, live(fitted, ship.powered));
        boolean any = false;
        for (int m : marks) any |= m != NONE;
        if (!any) return;
        // Hull: 6 by 12, one pixel outline.
        int hx = x + 4, hy = y + 4;
        g.fill(hx, hy, hx + 6, hy + 1, BRASS);
        g.fill(hx, hy + 11, hx + 6, hy + 12, BRASS);
        g.fill(hx, hy, hx + 1, hy + 12, BRASS);
        g.fill(hx + 5, hy, hx + 6, hy + 12, BRASS);
        // MAIN under the stern, REVERSE over the bow: 4 by 2.
        if (marks[0] != NONE) g.fill(x + 5, y + 17, x + 9, y + 19, colour(marks[0]));
        if (marks[1] != NONE) g.fill(x + 5, y + 1, x + 9, y + 3, colour(marks[1]));
        // SIDE at both flanks: 2 by 4.
        if (marks[2] != NONE) {
            g.fill(x + 1, y + 8, x + 3, y + 12, colour(marks[2]));
            g.fill(x + 11, y + 8, x + 13, y + 12, colour(marks[2]));
        }
        // LIFT: a 3-pixel down-chevron at the bottom right; TRIM: an up-chevron at the top right.
        if (marks[3] != NONE) chevron(g, x + 11, y + 14, true, colour(marks[3]));
        if (marks[4] != NONE) chevron(g, x + 11, y + 4, false, colour(marks[4]));
    }

    private static int colour(int mark) { return mark == LIVE ? HudStatus.TEAL : DIM; }

    /** A chevron 3 pixels wide and 2 tall with its top-left at ({@code x}, {@code y}), pointing down or up. */
    private static void chevron(GuiGraphics g, int x, int y, boolean down, int colour) {
        int wide = down ? y : y + 1, tip = down ? y + 1 : y;
        g.fill(x, wide, x + 1, wide + 1, colour);
        g.fill(x + 2, wide, x + 3, wide + 1, colour);
        g.fill(x + 1, tip, x + 2, tip + 1, colour);
    }
}
