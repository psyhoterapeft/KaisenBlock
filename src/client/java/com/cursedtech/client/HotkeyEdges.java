package com.cursedtech.client;

/** Input edge detector; screen/focus/mode transitions discard queued presses. */
public final class HotkeyEdges {
    private int previousDown;
    private boolean wasEnabled;
    public int poll(boolean enabled, int down, int pressed) {
        int result = enabled && wasEnabled ? pressed & ~previousDown : 0;
        previousDown = down;
        wasEnabled = enabled;
        return result;
    }
    public void reset() { previousDown = 0; wasEnabled = false; }
}
