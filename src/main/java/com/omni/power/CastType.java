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
 *   <li>{@link #PUNCH} - a real punch (v2.3.0, Warden Super Punch):
 *       right arm pulls BACK (windup), slams straight FORWARD
 *       (extension, hit lands ~tick 5), holds, recovers. Left arm
 *       counter-pulls. ~18 ticks.</li>
 * </ul>
 *
 * If you don't set a cast type, Omni guesses from the unlock
 * slot tier: &le; 15 = RAISE, above that = CHARGE. Set it
 * explicitly in the Ability constructor to override (see
 * docs/POWER_TEMPLATE.md).
 */
public enum CastType {
    RAISE(10),
    BUFF(12),
    CHARGE(20),
    PUNCH(18),
    // v2.8.0 per-move poses (appended: ordinals stay compatible)
    POINT(12),   // one arm shoots/points at target
    PUSH(16),    // both hands thrust forward
    SLAM(18),    // arms overhead, slam down (ground slam)
    SPREAD(22),  // ult: arms spread wide, power explodes out
    PULL(18),    // reach out, yank back (grab/rip/drag)
    SPIN(14),    // dash: arms swept back like wings
    SKY(20),     // one arm to the sky, call it down
    ROAR(20),    // arms back, chest out, head-back roar
    GROW(24),    // v3.0 Wood ult: arms low, rise like a growing tree
    THROW(16),   // v3.5 right-arm throw (owner reference): windup
                 // shoulder-height elbow bent, quick forward
                 // release, follow-through down; body subtle
    CATCH(14),   // v3.5 right-arm catch: extend palm open, grab
                 // snap, pull to chest, slight torso recoil
    GRAPPLE(32); // dev9 Wood pull: arm stays extended toward
                 // the anchor under tension for the whole
                 // haul (appended: ordinals stay compatible)

    /** Total animation length in ticks (20 ticks = 1 second). */
    public final int durationTicks;

    CastType(int durationTicks) {
        this.durationTicks = durationTicks;
    }

    /** Sensible default when a power doesn't specify a cast type. */
    public static CastType defaultForSlotTier(int slotTier) {
        return slotTier <= 15 ? RAISE : CHARGE;
    }

    /** Safe lookup from a network ordinal (never throws). */
    public static CastType byOrdinal(int ordinal) {
        CastType[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : RAISE;
    }
}
