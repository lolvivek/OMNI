package com.omni.power;

/**
 * Pure double-sneak detection (v3.0.0): sneak, release,
 * sneak again quickly = "stop my connection" for the Storm
 * redstone / Emberheart furnace passives. No MC imports so
 * it is unit-tested directly.
 */
public final class DoubleSneak {
    private DoubleSneak() {}

    /** Two sneak starts within this many ticks = double. */
    public static final long WINDOW_TICKS = 12;

    /**
     * Feed every sneak START (key pressed, not held).
     * Returns true when this start completes a double-sneak.
     * lastStart = tick of the previous sneak start, or a
     * negative value for "none / reset".
     */
    public static boolean isDouble(long lastStart, long now) {
        return isDouble(lastStart, now, WINDOW_TICKS);
    }

    public static boolean isDouble(long lastStart, long now, long window) {
        return lastStart >= 0
                && now > lastStart
                && now - lastStart <= window;
    }

    /** Soul Sword toggle window: 0.4s. */
    public static final long SWORD_WINDOW_TICKS = 8;
}
