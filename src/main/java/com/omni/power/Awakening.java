package com.omni.power;

/**
 * Rare cause-based Awakening (v2.8.0) - how a Main Power is
 * gained. Owner's design: "make awakening to gain main power
 * but not at first try it needs to be rare" + "no msg if fails"
 * + "cause decides power".
 *
 * Rules:
 *  - Player has NO Main Power and a damage event drops them to
 *    <= 4 HP (2 hearts), crossing the threshold from above.
 *  - One roll. Chance grows with every FAILED attempt (pity):
 *      attempt:  1    2    3    4    5    6    7    8+
 *      chance:   3%   6%   10%  15%  22%  30%  40%  50% (cap)
 *    Rare at first, never impossible forever.
 *  - FAIL = TOTAL SILENCE. No message, no sound, no particles,
 *    no packet. The player never learns a roll happened.
 *  - 10 minute cooldown between rolls, and the player must heal
 *    back above 6 HP before the next crossing can roll
 *    (anti-farm: no cliff-jumping loop).
 *  - The CAUSE of the near-death damage decides the power
 *    (see Cause + docs/BALANCE.md mapping table).
 *
 * This class is pure maths/mapping (no Minecraft imports) so
 * unit tests can pin every number. The event glue that reads
 * a DamageSource and turns it into a Cause lives in ModEvents;
 * the success fanfare lives in OmniLogic.awaken().
 */
public final class Awakening {
    private Awakening() {}

    /** HP at/below which a crossing rolls (2 hearts). */
    public static final float THRESHOLD_HP = 4.0f;
    /** Must heal above this before another crossing can roll. */
    public static final float REARM_HP = 6.0f;
    /** Cooldown between rolls: 10 minutes. */
    public static final long COOLDOWN_TICKS = 10L * 60L * 20L;

    /** Pity table: index = failed attempts so far. */
    private static final double[] CHANCES = {
            0.03, 0.06, 0.10, 0.15, 0.22, 0.30, 0.40, 0.50
    };

    /** Chance the NEXT roll succeeds, given past failures.
     *  Config base/cap rescale the table (defaults identical). */
    public static double chanceForAttempt(int failedAttempts) {
        int i = Math.max(0, Math.min(CHANCES.length - 1, failedAttempts));
        double base = com.omni.OmniConfig.awakeningBase();
        double cap = com.omni.OmniConfig.awakeningPityCap();
        double f = (CHANCES[i] - 0.03) / (0.50 - 0.03);
        return Math.max(0.0, Math.min(1.0, base + f * (cap - base)));
    }

    /**
     * Should this damage event roll for awakening?
     * Pure predicate so tests pin the anti-farm rules:
     * no power yet, armed (healed above REARM since last roll),
     * cooldown over, and HP CROSSES the threshold from above
     * (staying below it never re-rolls).
     */
    public static boolean shouldRoll(boolean hasPower, boolean armed,
                                     long now, long cooldownEnd,
                                     float healthBefore, float healthAfter) {
        if (hasPower || !armed) return false;
        if (now < cooldownEnd) return false;
        return healthBefore > THRESHOLD_HP && healthAfter <= THRESHOLD_HP;
    }

    /** Re-arm once healed back above REARM_HP. */
    public static boolean shouldRearm(boolean armed, float health) {
        return !armed && health > REARM_HP;
    }

    /** What nearly killed you. Mapped from the damage source. */
    public enum Cause {
        FIRE,           // fire/lava/burning/magma/blaze/ghast
        LIGHTNING,      // lightning bolt damage
        PHANTOM,        // phantom (night sky hunter)
        STORM_CONTEXT,  // generic danger high up in a thunderstorm
        FALL,           // fall damage
        VOID,           // void / out of world
        ENDER,          // enderman/endermite/shulker
        EXPLOSION,      // creeper/TNT/bed explosion
        CRUSH,          // anvil/falling block/stalactite/in-wall
        GOLEM,          // iron golem / ravager (raw earth strength)
        WARDEN,         // warden / sonic boom
        DEEP_DARK,      // near-death in the deep dark / darkness
        SHADOW,         // wither / magic
        DROWN,          // drowning (storm/water)
        FREEZE,         // freezing / powder snow / stray
        POISON,         // poison effect / witch poison
        SOUL,           // wither / soul fire / soul sand valley / darkness
        GENERIC         // anything else (zombie, skeleton, ...)
    }

    /**
     * Cause -> Main Power id. GENERIC is weighted random among
     * the 7 starter powers (never Warden - that one must be
     * earned in the dark); {@code roll} is 0..1 for that pick.
     * Spectral IS a starter (v3.4.0) and also has its own
     * SOUL cause (wither/soul fire/soul sand valley/darkness).
     */
    public static String powerForCause(Cause cause, double roll) {
        return switch (cause) {
            case FIRE -> "emberheart";
            case LIGHTNING, PHANTOM, STORM_CONTEXT, DROWN -> "stormborn";
            case FALL, VOID, ENDER, SHADOW -> "voidwalker"; // magic/evoker; wither is SOUL
            case EXPLOSION, CRUSH, GOLEM -> "stonefist";
            case WARDEN, DEEP_DARK -> "warden";
            case FREEZE -> "frost";
            case POISON -> "wood";
            case SOUL -> "spectral";
            case GENERIC -> pickStarter(roll, java.util.Set.of());
        };
    }

    // ---------- ARCHEART: Broken Armor awakening ----------
    // Unique trigger (user 2026-12-25), NOT a Cause: a worn
    // METAL armor piece breaks from a real hostile hit that
    // leaves the player at half health or below. Same pity
    // curve + 10-min cooldown, failure total silence, never
    // in the generic pool (not in STARTERS, no Cause maps to
    // it - like Warden it must be earned its own way).
    // Anti-farm is in the predicate: hostile damage only
    // (mob/player/explosion - never cactus/fall/fire/self/
    // durability grind), the piece must actually break on
    // that hit, and health must end at/below half.

    /** Metal armor materials that count (chain/iron/gold/
     *  diamond/netherite). Leather/turtle never count. */
    public static boolean isMetalArmorMaterial(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT);
        return n.contains("chain") || n.contains("iron")
                || n.contains("gold") || n.contains("diamond")
                || n.contains("netherite");
    }

    /**
     * Should this armor-break roll for ARCHEART? Pure
     * predicate; the event glue (ModEvents) snapshots worn
     * armor before the hit and reports what broke.
     * Admin-disabled ARCHEART blocks new awakenings only.
     */
    public static boolean brokenArmorShouldRoll(
            boolean hasPower, boolean archeartDisabled,
            boolean hostileHit, boolean metalPieceBroke,
            float healthAfter, float maxHealth,
            long now, long cooldownEnd) {
        if (hasPower || archeartDisabled) return false;
        if (!hostileHit || !metalPieceBroke) return false;
        if (now < cooldownEnd) return false;
        return maxHealth > 0 && healthAfter <= maxHealth / 2f;
    }

    /** The 7 generic-awakening starters (never Warden,
     *  never ARCHEART - Broken Armor only). */
    public static final String[] STARTERS = {"emberheart",
            "stormborn", "voidwalker", "stonefist", "frost",
            "wood", "spectral"};

    private static String pickStarter(double roll,
                                      java.util.Set<String> disabled) {
        java.util.List<String> pool = new java.util.ArrayList<>();
        for (String id : STARTERS) {
            if (!disabled.contains(id)) pool.add(id);
        }
        if (pool.isEmpty()) return null;
        int i = (int) (Math.max(0.0, Math.min(0.999999, roll))
                * pool.size());
        return pool.get(i);
    }

    /**
     * Cause -> power honouring admin-disabled powers
     * (v3.6.5 /omni admin toggles). A disabled cause power
     * rerolls into the enabled starters; the generic pool
     * excludes disabled; Warden is never in the fallback
     * pool. Returns null when nothing can be awakened
     * (all starters disabled) - caller treats it as a
     * silent failed roll. Existing holders are untouched:
     * this only gates NEW awakenings.
     */
    public static String powerForCauseEnabled(Cause cause, double roll,
                                              java.util.Set<String> disabled) {
        if (disabled == null || disabled.isEmpty()) {
            return powerForCause(cause, roll);
        }
        if (cause == Cause.GENERIC) return pickStarter(roll, disabled);
        String causePower = powerForCause(cause, roll);
        if (!disabled.contains(causePower)) return causePower;
        return pickStarter(roll, disabled);
    }
}
