package dev.skydock.client;

/** Which keys the dock screen's name field keeps while it has focus. */
final class NameEntry {
    static final int ESCAPE = 256, ENTER = 257, KEYPAD_ENTER = 335;

    private NameEntry() {}

    /** A focused field takes every key but Escape, so typing E or R never closes the screen or resets the preview. */
    static boolean captures(boolean focused, int keyCode) { return focused && keyCode != ESCAPE; }

    static boolean sends(int keyCode) { return keyCode == ENTER || keyCode == KEYPAD_ENTER; }
}
