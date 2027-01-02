package com.thiruvallur.milkassistant;

/** Pure bubble start decisions (unit-testable, no Android deps). */
public class BubbleLogic {
    public static final int OPEN_OVERLAY_SETTINGS = 1;
    public static final int START_SERVICE = 2;

    /** Overlay permission is the hard gate; notification permission is not
     *  (foreground service still runs, notification just may be hidden). */
    public static int decide(boolean canDrawOverlays) {
        return canDrawOverlays ? START_SERVICE : OPEN_OVERLAY_SETTINGS;
    }

    /** Keep bubble fully on screen while dragging. */
    public static int clamp(int pos, int screenSize, int bubbleSize) {
        int max = Math.max(0, screenSize - bubbleSize);
        return pos < 0 ? 0 : (pos > max ? max : pos);
    }
}
