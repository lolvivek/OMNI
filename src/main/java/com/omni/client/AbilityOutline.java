package com.omni.client;

/**
 * Universal ability-outline language (owner, dev32).
 *
 * The yellow/gold outline is reserved for the ultimate
 * (slot 5, index 4) on every suit and every power. It is
 * never a generic "selected" or "important move" marker:
 * slots 1-4 use the power/suit accent (cyan on the visor)
 * for selection instead. Pure colour maths, no Minecraft
 * imports, so TestOmni can pin the rule for all slots.
 */
public final class AbilityOutline {
    /** 0-based index of slot 5, the ultimate. */
    public static final int ULTIMATE_SLOT = 4;

    /** The one reserved ultimate yellow/gold. */
    public static final int ULTIMATE_GOLD = 0xFFFFC94D;

    private AbilityOutline() {
    }

    public static boolean isUltimate(int slot) {
        return slot == ULTIMATE_SLOT;
    }

    /**
     * Permanent slot border: gold only on the ultimate,
     * whether it is selected or not. Other slots keep the
     * caller's normal/selected border colours.
     */
    public static int borderColor(int slot, boolean selected,
                                  int normalColor,
                                  int selectedColor) {
        if (isUltimate(slot)) return ULTIMATE_GOLD;
        return selected ? selectedColor : normalColor;
    }

    /**
     * Outer selection frame: gold only when the selected
     * slot is the ultimate; slots 1-4 use the accent.
     */
    public static int selectionFrameColor(int selectedSlot,
                                          int accentColor) {
        return isUltimate(selectedSlot)
                ? ULTIMATE_GOLD : accentColor;
    }

    /**
     * Ability-name colour beside a slot: gold only for the
     * ultimate; a selected non-ultimate uses the accent,
     * an unselected non-ultimate uses the normal colour.
     */
    public static int nameColor(int slot, boolean selected,
                                int normalColor,
                                int selectedColor) {
        if (isUltimate(slot)) return ULTIMATE_GOLD;
        return selected ? selectedColor : normalColor;
    }
}
