package com.omni.power;

/**
 * How the character's body animates while casting an ability
 * (v1.6.0). Purely visual - gameplay timing does not change.
 *
 * <ul>
 *   <li>{@link #RAISE} - small/instant attacks: the character just
 *       raises one hand, casts, lowers it. ~10 ticks.</li>
 *   <li>{@link #BUFF} - self-buffs: both hands raised briefly.
 *       ~12 ticks.</li>
 *   <li>{@link #CHARGE} - big attacks / ults: both arms raised and
 *       held while the charge-up particles gather (with a shaking
 *       intensity ramp), then a forward thrust release. ~20 ticks,
 *       release starts at tick 9 to line up with the 7-8 tick
 *       gather FX the big abilities use.</li>
 * </ul>
 *
 * If you don't set a cast type, Omni guesses from the unlock
 * mastery: unlock &le; 15 = RAISE, above that = CHARGE. Set it
 * explicitly in the Ability constructor to override (see
 * docs/POWER_TEMPLATE.md).
 */
public enum CastType {
    RAISE(10),
    BUFF(12),
    CHARGE(20);

    /** Total animation length in ticks (20 ticks = 1 second). */
    public final int durationTicks;

    CastType(int durationTicks) {
        this.durationTicks = durationTicks;
    }

    /** Sensible default when a power doesn't specify a cast type. */
    public static CastType defaultForUnlock(int unlockMastery) {
        return unlockMastery <= 15 ? RAISE : CHARGE;
    }

    /** Safe lookup from a network ordinal (never throws). */
    public static CastType byOrdinal(int ordinal) {
        CastType[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : RAISE;
    }
}
