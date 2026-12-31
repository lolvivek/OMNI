package com.omni.client;

/**
 * Pure HUD layout maths (dev14): the controls/buttons hint
 * lives in the TOP-RIGHT corner, stacked cleanly under the
 * look-at pill, never overlapping it at GUI scale 2
 * (640x360) or 3 (426x240). Temporary hints auto-hide;
 * warnings stay. No Minecraft types here so TestOmni can
 * pin the geometry headless. CLIENT ONLY (package).
 */
public final class HudLayout {
    private HudLayout() {}

    /** Right-edge margin shared by every top-right pill. */
    public static final int RIGHT_MARGIN = 6;
    /** Vertical gap between stacked top-right pills. */
    public static final int STACK_GAP = 3;
    /** Look-at pill height (two lines). */
    public static final int TARGET_H = 27;
    /** Temporary hint full-opacity lifetime. */
    public static final long HINT_HOLD_MS = 6000L;
    /** Temporary hint fade-out duration after the hold. */
    public static final long HINT_FADE_MS = 800L;

    /** Top of the top-right stack: vanilla effect icons own
     *  the corner when active, so the stack starts below. */
    public static int stackTop(boolean effectsActive) {
        return effectsActive ? 28 : 6;
    }

    /** Controls panel top: directly under the look-at pill
     *  when it is shown, else at the stack top. */
    public static int controlsY(int stackTop,
                                boolean targetShown) {
        return stackTop + (targetShown
                ? TARGET_H + STACK_GAP : 0);
    }

    /** Controls/look-at panel width cap by GUI width:
     *  GUI 2 (640) gets 172, GUI 3 (426) gets 122, and the
     *  panel never exceeds the screen minus margins. */
    public static int panelWidthCap(int width) {
        int cap = width >= 488 ? 172 : 122;
        return Math.max(60, Math.min(cap, width - 12));
    }

    /** Left edge of a right-anchored top-right panel. */
    public static int panelLeft(int width, int panelW) {
        return width - RIGHT_MARGIN - panelW;
    }

    /** Controls panel height for 1-2 wrapped key lines. */
    public static int controlsHeight(int lines) {
        return Math.max(1, Math.min(2, lines)) * 11 + 5;
    }

    /**
     * Temporary-hint opacity: full for HINT_HOLD_MS after
     * the hint (re)appears, then a smooth fade to gone.
     * Sticky hints (warnings: dead suit, low Power, no
     * suit) NEVER auto-hide while their condition holds.
     */
    public static float hintAlpha(long ageMs, boolean sticky) {
        if (sticky) return 1f;
        if (ageMs <= HINT_HOLD_MS) return 1f;
        if (ageMs >= HINT_HOLD_MS + HINT_FADE_MS) return 0f;
        return 1f - (ageMs - HINT_HOLD_MS)
                / (float) HINT_FADE_MS;
    }

    /**
     * Centred warning pill Y. Base rule (dev12): below the
     * two-line look-at pill at narrow widths. Dev14 adds
     * the controls panel to the negotiation: when the
     * top-right stack's left edge would reach the centred
     * warning (half-width ~140 for the longest warning),
     * the warning drops below the whole stack instead of
     * sliding under the controls panel. GUI 2 (640):
     * controls left 462 > 320+140, warning stays at 24.
     * GUI 3 (426): controls left 298 < 213+140, warning
     * drops under the stack. Warnings themselves never
     * auto-hide - this only moves them.
     */
    public static int warnY(int width, boolean sidePills,
                            boolean targetShown, int stackTop,
                            int controlsBottom,
                            int controlsLeft) {
        int y = !sidePills ? 24
                : width < 640 ? 38
                : targetShown && stackTop > 6 && width < 700
                        ? 58 : 24;
        if (controlsBottom > 0
                && controlsLeft < width / 2 + 140) {
            y = Math.max(y, controlsBottom + 4);
        }
        return y;
    }
}
