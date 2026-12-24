package com.omni.power;

/**
 * Mastery XP rebalance v3.1.0. Old: hit+3 per TARGET (AoE
 * farm), take-damage+2 per hit (cactus/fire farm), kill+8 flat
 * (chicken = warden), curve total M85 29,578 / M100 43,135.
 * New: kill XP scales with mob strength, ability-hit XP is
 * capped per CAST, survive XP is hostile-only with cooldown,
 * connection-passive use gives small XP with cooldown, and
 * the late curve is softer (ult ~15-20h active play, M100
 * prestige). Pure maths, unit-tested. See docs/BALANCE.md.
 */
public final class MasteryXp {
    private MasteryXp() {}

    /** XP to go from mastery level -> level+1. */
    public static int xpForLevel(int level) {
        return 15 + level * 3 + level * level / 40;
    }

    /** Total XP from M0 to target. M15 560, M35 2,640,
     *  M60 7,945, M85 16,985, M100 24,525. */
    public static int totalTo(int target) {
        int sum = 0;
        for (int l = 0; l < target; l++) sum += xpForLevel(l);
        return sum;
    }

    /**
     * Kill XP by mob max HP: weak (<=10, chicken/bat) 6,
     * normal (<=20, zombie/skeleton) 12, strong (<=40,
     * witch/blaze) 25, elite (<=100, iron golem/ravager) 60,
     * huge (>100) 150, boss (Warden/Dragon/Wither) 500,
     * player kill 40.
     */
    public static int killXp(float maxHp, boolean boss,
                             boolean player) {
        if (boss) return 500;
        if (player) return 40;
        if (maxHp <= 10) return 6;
        if (maxHp <= 20) return 12;
        if (maxHp <= 40) return 25;
        if (maxHp <= 100) return 60;
        return 150;
    }

    /**
     * Ability-hit XP per cast: 1st target 4, 2nd 2, 3rd 1,
     * then 0. Max 7 XP per cast no matter how big the AoE -
     * no farming a zombie pile with one ult.
     */
    public static int hitXp(int hitIndexThisCast) {
        return switch (hitIndexThisCast) {
            case 0 -> 4;
            case 1 -> 2;
            case 2 -> 1;
            default -> 0;
        };
    }
    public static final int MAX_HIT_XP_PER_CAST = 7;

    /** Survive XP: +2, hostile source only, 5s cooldown. */
    public static final int SURVIVE_XP = 2;
    public static final int SURVIVE_COOLDOWN_TICKS = 100;
    public static boolean canSurviveXp(long now, long last) {
        return now - last >= SURVIVE_COOLDOWN_TICKS;
    }

    /** Connection-passive use XP: +5, 60s cooldown (shared). */
    public static final int PASSIVE_XP = 5;
    public static final int PASSIVE_COOLDOWN_TICKS = 1200;
    public static boolean canPassiveXp(long now, long last) {
        return now - last >= PASSIVE_COOLDOWN_TICKS;
    }
}
