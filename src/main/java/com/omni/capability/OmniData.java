package com.omni.capability;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * All per-player Omni state. Stored in a Forge capability so it
 * persists through logout and (via the clone event) through death.
 * The Main Power is gained by rare cause-based Awakening
 * (v2.8.0): near-death damage rolls with a pity chance, the
 * cause decides the power, failure is silent. Scrolls are
 * legacy/admin only. ONE Main Power, permanent, no switching.
 */
public class OmniData implements INBTSerializable<CompoundTag> {

    /** Id of the MAIN power, "" = none learned yet. ONE per
     *  player, permanent (v2.7.0) - scrolls cannot change it;
     *  only admin /omni commands can override. */
    public String powerId = "";
    /** Legacy multi-power set, kept for save compat: now holds
     *  at most the main power (migration drops the rest). */
    public final Set<String> learnedPowers = new LinkedHashSet<>();
    /** Selected ability slot, 0..2 */
    public int selectedSlot = 0;
    /** Wood Build current piece 0..9 (WoodBuild.NAMES). */
    public int buildPiece = 0;
    /** Permanent Wood Build pieces owned: "dim|x|y|z|piece|facing"
     *  (feet pos at cast; layout recomputed for dismantle/cap). */
    public final java.util.List<String> buildPieces =
            new java.util.ArrayList<>();
    /** Spectral Soul Sword display timer (v3.4.0): seconds left
     *  active / on cooldown, synced for HUD + K screen. */
    public int spectralSwordSeconds = 0;
    /** Giant Tree domain seconds left (HUD timer, 0 = none). */
    public int treeSeconds = 0;
    public int spectralSwordCooldownSeconds = 0;
    /** Game tick Soul Sword cooldown ends (survives death/logout). */
    public long spectralSwordCooldownEnd = 0;

    public float stamina = 100f;

    /** Character progression. */
    public int charLevel = 1;
    public int charXp = 0;
    public int statPoints = 0;

    /** Souls-like 6 stats (v3.6.0). Field names/NBT keys for
     *  the original four are kept for migration:
     *  statHealth=Vigor, statStamina=Endurance, statRegen,
     *  statPower; Strength/Dexterity are new (start 0).
     *  Stat ids: 0 Vigor, 1 Endurance, 2 Regen, 3 Power,
     *  4 Strength, 5 Dexterity (9 = respec packet). */
    public int statHealth = 0;    // Vigor: max HP
    public int statStamina = 0;   // Endurance: stamina+regen
    public int statRegen = 0;     // Regen: HP regen + heal rate
    public int statPower = 0;     // Power: ability dmg, heal/2
    public int statStrength = 0;  // melee/thrown dmg, knockback
    public int statDexterity = 0; // speed/attack/cast/projectile
    /** 110 total points: awakening +4, +2/level (Lv2-50 = 98),
     *  mastery M25/50/75/100 +2 each (8). Char level banked
     *  highest; stat level gated by mastery tranches so XP
     *  farming alone cannot max stats early. Hard cap 40/stat,
     *  tiers 1-20 full, 21-35 ~68%, 36-40 ~35%. */
    public static final int[] STAT_CAPS = {40, 40, 40, 40, 40, 40};
    public static float tiered(int points, float t1, float t2, float t3) {
        int v = Math.max(0, Math.min(40, points));
        return Math.min(v, 20) * t1
                + Math.max(0, Math.min(v, 35) - 20) * t2
                + Math.max(0, v - 35) * t3;
    }
    public static float effectiveStat(int points) {
        return tiered(points, 1f, 0.68f, 0.35f);
    }
    public float healthStatBonus() {
        return tiered(statHealth, 0.90f, 0.65f, 0.35f);
    }
    public float staminaStatBonus() {
        return tiered(statStamina, 2.5f, 1.75f, 1.0f);
    }
    /** HP/s passive regen from Regen stat. */
    public float regenHpPerSecond() {
        return tiered(statRegen, 0.050f, 0.035f, 0.020f);
    }
    public float powerStatBonusPct() {
        return Math.min(40f, tiered(statPower, 1.3f, 0.8f, 0.4f));
    }
    /** Per-point value of the NEXT point (K tooltip exact). */
    public static float tierNextValue(int points, float t1,
                                      float t2, float t3) {
        if (points >= 40) return 0f;
        return points < 20 ? t1 : points < 35 ? t2 : t3;
    }
    /** Strength: melee + thrown damage %, cap +40 (Power parity). */
    public float strengthBonusPct() {
        return Math.min(40f, tiered(statStrength, 1.3f, 0.8f, 0.4f));
    }
    public float strengthMul() { return 1f + strengthBonusPct() / 100f; }
    /** Strength knockback (ATTACK_KNOCKBACK addition, max ~0.31). */
    public float strengthKnockback() {
        return tiered(statStrength, 0.010f, 0.007f, 0.004f);
    }
    /** Endurance equip-load feel: knockback resistance, max ~0.065. */
    public float enduranceKbResist() {
        return tiered(statStamina, 0.002f, 0.0014f, 0.0008f);
    }
    /** Dexterity move speed %, hard cap +20. */
    public float dexSpeedPct() {
        return Math.min(20f, tiered(statDexterity, 0.65f, 0.4f, 0.2f));
    }
    /** Dexterity attack speed %, cap +20. */
    public float dexAttackSpeedPct() { return dexSpeedPct(); }
    /** Dexterity projectile speed %, cap +20. */
    public float dexProjectilePct() { return dexSpeedPct(); }
    public float dexProjectileMul() { return 1f + dexProjectilePct() / 100f; }
    /** Dexterity cooldown + cast-lockout reduction %, cap 15. */
    public float dexCooldownReductionPct() {
        return Math.min(15f, tiered(statDexterity, 0.5f, 0.3f, 0.15f));
    }
    /** Mastery tranche cap on stat level. */
    public static int statLevelCap(int mastery) {
        if (mastery >= 75) return 50;
        if (mastery >= 60) return 45;
        if (mastery >= 40) return 35;
        if (mastery >= 20) return 25;
        return 15;
    }
    /** Level points: +2 per level 2..50, gated by mastery. */
    public static int levelStatPoints(int charLevel, int mastery) {
        int gated = Math.min(Math.max(1, charLevel), statLevelCap(mastery));
        return Math.max(0, gated - 1) * 2;
    }
    public boolean starterPointsGranted = false;
    public int bossPointsEarned = 0;
    public int bossFirstMask = 0;
    public int respecTokens = 0;
    public long lastRespecMillis = 0;
    public boolean soulSwordEnabled = true;
    public transient int lastPvpTick = -10000;
    public static final int BOSS_POINT_CAP = 20;
    public static int bossPointAward(int bossIndex, int firstMask,
                                     int earnedSoFar) {
        if (bossIndex < 0 || bossIndex > 3
                || earnedSoFar >= BOSS_POINT_CAP) return 0;
        int award = (firstMask & (1 << bossIndex)) == 0 ? 2 : 1;
        return Math.min(award, BOSS_POINT_CAP - earnedSoFar);
    }
    public int statValue(int stat) {
        return switch (stat) {
            case 0 -> statHealth; case 1 -> statStamina;
            case 2 -> statRegen; case 3 -> statPower;
            case 4 -> statStrength; case 5 -> statDexterity;
            default -> 0;
        };
    }
    public int spentStatPoints() {
        return statHealth + statStamina + statRegen + statPower
                + statStrength + statDexterity;
    }
    public static final int[] MASTERY_POINT_MILESTONES =
            {25, 50, 75, 100}; // +2 each = 8
    public int masteryBonusMask = 0;
    public boolean statMigrationV35 = false;
    public boolean statMigrationV35b = false;
    public boolean statMigrationV35c = false;
    /** Claim milestone points for current mastery; returns granted. */
    public int claimMasteryMilestones(int mastery) {
        int granted = 0;
        for (int i = 0; i < MASTERY_POINT_MILESTONES.length; i++) {
            if (mastery >= MASTERY_POINT_MILESTONES[i]
                    && (masteryBonusMask & (1 << i)) == 0) {
                masteryBonusMask |= (1 << i);
                statPoints += 2;
                granted += 2;
            }
        }
        return granted;
    }
    /** Retro grant (v3.5.0): extra +1/char level already
     *  earned under old 1/level + milestone points. Pure. */
    /** Total points earned: 4 + level(<=98) + mastery(<=8) = 110. */
    public static int earnedStatPoints(boolean awakened, int charLevel,
                                       int mastery, int bossEarned) {
        int pts = (awakened ? 4 : 0)
                + levelStatPoints(charLevel, mastery);
        for (int mm : MASTERY_POINT_MILESTONES) {
            if (mastery >= mm) pts += 2;
        }
        return pts;
    }
    public static int retroStatPoints(boolean awakened, int charLevel,
            int mastery, int bossEarned, int spent, int unspent) {
        return Math.max(0, earnedStatPoints(awakened, charLevel,
                mastery, bossEarned) - spent - unspent);
    }
    /** Ability cooldown end ticks per slot (synced for HUD). */
    public long[] abilityCooldownEnd = new long[5];

    /** powerId -> [masteryLevel, masteryXp]. Kept per learned power. */
    public final Map<String, int[]> mastery = new HashMap<>();

    // ---------- v2.0.0: level, healing quest ----------
    /**
     * Highest vanilla XP level ever reached. Omni level mirrors the
     * Minecraft XP level but NEVER goes down: die and lose your XP
     * levels, this stays. Drives bonus max HP, ability strength and
     * healing power.
     */
    public int peakLevel = 0;
    /** Healing quest progress: kill 3 Witches + 2 Iron Golems. */
    public int witchKills = 0;
    public int golemKills = 0;
    /** Healing unlocked forever once the quest is done. */
    public boolean healUnlocked = false;
    /** Game tick when healing is ready again (cooldown). */
    public long healCooldownEnd = 0;
    /**
     * Battle Mode (press B). false = Normal Mode (default): half
     * max HP, attacking abilities locked, healing + non-violent
     * moves allowed. true = Battle Mode: full max HP, all powers.
     * Respawn returns to Normal Mode.
     */
    public boolean battleMode = false;
    /** Game tick when mode can be toggled again (3s anti-abuse). */
    public long modeCooldownEnd = 0;

    /** Transient (not saved): tick of last ability use, for mastery-on-hit. */
    public long lastAbilityTick = -1000;
    /** Transient mastery anti-farm trackers (v3.1.0). */
    public transient long hitXpCastTick = -1000;
    public transient int hitXpThisCast = 0;
    public transient long lastSurviveXpTick = -1000;
    public transient long lastPassiveXpTick = -10000;
    // ---------- v2.7.0: Meteor Call (wings removed) ----------
    /** Game tick Meteor Call is ready again. Saved (HUD timer). */
    public long meteorCooldownEnd = 0;
    /** Transient: game tick Void Grasp can grab again after a throw. */
    public transient long grabCooldownEnd = 0;
    /** Transient heal-over-time (v3.3.0): HP left to drip in,
     *  and ticks left. Not saved: death/logout ends it. */
    public transient float healOverTimeLeft = 0f;
    public transient int healOverTimeTicks = 0;
    // Hold-to-heal channel (v3.5.0)
    public transient boolean healChanneling = false;
    /** Shadow Veil end game-tick (UMBRA slot 2, transient). */
    public transient long veilEndTick = 0;
    public transient float healChannelLeft = 0f;
    public static final int GRAB_COOLDOWN_TICKS = 100; // 5s after throw
    /** Mass-grab cap by mastery (server perf cap). */
    public static int massGrabCap(int mastery) {
        return mastery >= 100 ? 32 : 24;
    }
    /** Boulder hardness you can rip grows with mastery (obsidian 50: never). */
    public static float boulderMaxHardness(int mastery) {
        return 2f + mastery / 12f;
    }
    public static String formatCooldown(long ticks) {
        long sec = (ticks + 19) / 20;
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }
    /** Normal grab cap by mastery. */
    public static int grabCap(int mastery) {
        return mastery >= 100 ? 7 : 5;
    }

    // ---------- v2.2.0: The Warden ----------
    /** In Warden form (Battle Mode transform). Saved for client HUD,
     *  reset on login/respawn (never log in transformed). */
    public boolean wardenForm = false;
    /** Battle locked until this tick after a death-save. Saved. */
    public long wardenWeaknessEnd = 0;
    /** Exhaustion owed after logout/death in Warden form:
     *  applied on login/respawn (no bypass). Saved. */
    public int pendingWeaknessSeconds = 0;
    public int pendingWeaknessAmp = 0;
    public transient long punchCooldownEnd = 0;
    public transient long boomCooldownEnd = 0;

    // ---------- v2.8.0: rare Awakening ----------
    /** Failed awakening rolls so far (drives the pity chance).
     *  Saved. Reset on success / admin grant / reset. */
    public int awakeningAttempts = 0;
    /** Game tick the next awakening roll is allowed. Saved. */
    public long awakeningCooldownEnd = 0;
    /** Armed = healed above 6 HP since the last roll, so the
     *  next threshold crossing may roll. Saved (anti-farm). */
    public boolean awakeningArmed = true;
    /** Admin test hook (/omni awakening force): next roll
     *  always succeeds. Saved, cleared when it fires. */
    public boolean awakeningForceNext = false;

    /** Transient packet rate limits (server anti-spam, not saved). */
    public transient long lastCastTick = -1000;
    /** Transient: cast lockout until this tick (animation /
     *  active-ability window). Blocked recasts cost nothing. */
    public transient long castLockoutEnd = 0;
    /** Lockout length: full cast animation, except Wood
     *  Build repeat-build whitelist (0.35s). Pure/tested. */
    public static int castLockoutTicks(boolean woodBuild,
                                       int animDurationTicks) {
        return woodBuild ? 7 : Math.max(5, animDurationTicks);
    }
    public transient long lastCycleTick = -1000;

    // ---------- derived values ----------
    /** Has an active power (learned from a scroll). */
    public boolean isAwakened() { return powerId != null && !powerId.isEmpty(); }
    public boolean hasLearned(String id) { return learnedPowers.contains(id); }

    /**
     * Learn a MAIN power (legacy scroll / awakening). Only works if the player
     * has no main power yet - a main power can never be changed
     * by a scroll (v2.7.0).
     * @return true if this became the main power.
     */
    public boolean learnPower(String id) {
        if (isAwakened()) return false;
        powerId = id;
        learnedPowers.clear();
        learnedPowers.add(id);
        mastery.computeIfAbsent(id, k -> new int[]{0, 0});
        return true;
    }

    /** Admin override (/omni power give|set): replace main power. */
    public boolean adminSetPower(String id) {
        boolean isNew = !id.equals(powerId);
        powerId = id;
        learnedPowers.clear();
        learnedPowers.add(id);
        mastery.computeIfAbsent(id, k -> new int[]{0, 0});
        return isNew;
    }


    public float maxStamina() { return 100f + staminaStatBonus(); }

    /** One regen tick: rises toward max, lands EXACTLY on
     *  max (never 99.9), never above. Pure for tests. */
    public static float regenTick(float stamina, float max,
                                  float perSecond) {
        if (stamina >= max) return max;
        return Math.min(max, stamina + perSecond / 20f);
    }

    /** Boulder cancel: half the pickup cost back. */
    public static float cancelRefund(float paidCost) {
        return Math.max(0f, paidCost) * 0.5f;
    }

    /** Stamina after a full refund of a failed cast. */
    public static float refundedStamina(float stamina, float max,
                                        float paid) {
        return Math.min(max, stamina + Math.max(0f, paid));
    }
    /** Endurance owns stamina regen: 4/s base, max ~6.9/s. */
    public float staminaRegenPerSecond() {
        return 4f + tiered(statStamina, 0.09f, 0.06f, 0.03f);
    }
    /** Heal channel rate: Regen full + Power at half rate. */
    public float healMul() {
        return 1f + tiered(statRegen, 0.01f, 0.007f, 0.004f)
                + powerStatBonusPct() / 200f;
    }
    /** Multiplier applied to ability damage. */
    public float powerScale() { return 1f + powerStatBonusPct() / 100f; }

    public int masteryLevel(String id) {
        int[] m = mastery.get(id);
        return m == null ? 0 : m[0];
    }
    public int masteryXp(String id) {
        int[] m = mastery.get(id);
        return m == null ? 0 : m[1];
    }
    /** Mastery cap per power. Abilities unlock at 0 / 25 / 50. */
    public static final int MAX_MASTERY = 100;

    /**
     * XP to go from {@code level} to level+1 (v3.1.0 softer
     * late curve, MasteryXp): M85 total 16,985 (~15-20h active
     * play), M100 total 24,525 prestige.
     */
    public static int xpForMasteryLevel(int level) {
        return com.omni.power.MasteryXp.xpForLevel(level);
    }

    /**
     * Damage multiplier from mastery (balance v2.1.0, PvP):
     * 0.70x at M0 -> 1.60x at M100. With capped passives the
     * total is ~0.70x at M0 and ~2.03x at M100 (was 1.0x/4.17x,
     * which made basics OP early and ults absurd late).
     * See docs/BALANCE.md.
     */
    public static float masteryScale(int mastery) {
        return 0.50f + Math.min(MAX_MASTERY, Math.max(0, mastery)) * 0.010f; // low mastery 50%
    }

    // ---------- mastery passives (unlock automatically, no tree) ----------
    // M10 +10% damage, M25 -10% stamina cost, M40 power passive,
    // M55 +15% damage, M70 +50% stamina regen, M90 +10% damage
    // (Master's Focus - v2.0.0 removed the constant aura particles,
    // they were laggy), M100 capstone +20% damage + title, no aura.
    public static float passiveDamageMul(int mastery) {
        float mul = 1f;
        if (mastery >= 10) mul *= 1.05f;
        if (mastery >= 55) mul *= 1.07f;
        if (mastery >= 90) mul *= 1.05f;
        if (mastery >= 100) mul *= 1.08f; // capstone (total cap ~1.27x)
        return mul;
    }

    // ---------- v2.0.0 level / HP / healing maths ----------
    /** Bonus max HP from level: +1 heart per 5 levels, cap +10 hearts. */
    public static float levelHealthBonus(int peakLevel) {
        return Math.min(10, Math.max(0, peakLevel) / 5) * 2f;
    }
    /** Ability strength from level: +0.2% per level, cap +10%. */
    public static float levelDamageMul(int peakLevel) {
        return 1f + Math.min(50, Math.max(0, peakLevel)) * 0.002f;
    }
    /**
     * HP restored by one heal: 4 (2 hearts) at level 0, +0.4 per
     * level, cap 24 at level 50. Strong, never a full refill at
     * high HP pools, and gated by stamina + cooldown.
     */
    public static float healAmount(int peakLevel) {
        return Math.min(12f, 2f + Math.max(0, peakLevel) * 0.2f); // heal halved v3.5
    }
    public static final int HEAL_WITCHES_NEEDED = 3;
    public static final int HEAL_GOLEMS_NEEDED = 2;
    public static final float HEAL_STAMINA_COST = 30f;
    public static final int HEAL_COOLDOWN_TICKS = 160; // 8 seconds
    public static final int MODE_COOLDOWN_TICKS = 60; // 3 seconds

    /**
     * Max HP in a mode (v2.1.0 fix): Normal = vanilla 20 HP
     * (10 hearts) + HALF the stat/level bonus - never below
     * vanilla. Battle = 20 + the FULL bonus. At level 0 both
     * modes are exactly 10 hearts; Battle grows with level.
     */
    /** Battle level HP: +0.64/level, cap +32 (Lv50). */
    public static float battleLevelHealthBonus(int peakLevel) {
        return Math.min(32f, Math.max(0, peakLevel) * 0.64f);
    }
    /** Battle mastery HP: +0.2/mastery, cap +20 (M100). */
    public static float battleMasteryHealthBonus(int mastery) {
        return Math.min(20f, Math.max(0, mastery) * 0.2f);
    }
    /** Hard cap on Battle max HP (50 hearts). */
    public static final float BATTLE_HP_CAP = 100f;
    /** Heal-over-time duration: 4 seconds, drip every 4 ticks. */
    public static final int HEAL_HOT_TICKS = 80;
    /** Hold H channel: full healAmount over 5s of holding,
     *  stamina drains proportionally (30 total). Release
     *  stops instantly + 0.5s lockout; using the full budget
     *  (or hitting full HP / empty stamina) = 3s cooldown.
     *  Taking damage halves the rate, never cancels. */
    public static final int HEAL_CHANNEL_TICKS = 100;
    public static final int HEAL_LOCKOUT_TICKS = 10;
    public static final int HEAL_FULL_COOLDOWN_TICKS = 60;
    /**
     * Hold-H heal rate HP/s: scales mastery + level + Regen
     * stat (healMul = Regen full + Power half). M0/Lv0 ~1.2,
     * M50/Lv25 ~2.5, M100/Lv50 ~3.8 base, up to ~5.5 with
     * Regen/Power invested. Pure, unit-tested.
     */
    public static float healRatePerSecond(int mastery, int peakLevel,
                                          float healMul) {
        float base = 1.2f
                + Math.max(0, Math.min(100, mastery)) * 0.018f
                + Math.max(0, Math.min(50, peakLevel)) * 0.016f;
        return Math.min(5.5f, base * Math.max(1f, healMul));
    }
    /** Full channel budget: 6 seconds at current rate. */
    public static float healBudget(int mastery, int peakLevel,
                                   float healMul) {
        return healRatePerSecond(mastery, peakLevel, healMul) * 6f;
    }
    /** Stamina per HP healed (constant, fair at every rate). */
    public static final float HEAL_STAMINA_PER_HP = 1.6f;
    public float healRatePerSecond() {
        return healRatePerSecond(masteryLevel(powerId), peakLevel,
                healMul());
    }
    public static float healPerTick(int peakLevel, boolean hurt) {
        float rate = healAmount(peakLevel) / HEAL_CHANNEL_TICKS;
        return hurt ? rate * 0.5f : rate;
    }
    public static float healStaminaPerTick(boolean hurt) {
        float rate = HEAL_STAMINA_COST / HEAL_CHANNEL_TICKS;
        return hurt ? rate * 0.5f : rate;
    }

    public float maxHealth(boolean battle) {
        if (!isAwakened()) return 20f;
        if (!battle) {
            // Normal vanilla-ish: 20 + small stat/level bonus.
            return 20f + Math.min(10f, healthStatBonus() * 0.5f
                    + Math.min(50, Math.max(0, peakLevel)) * 0.04f);
        }
        // Battle compressed growth: base 62 awakened, +level
        // (cap +4) +mastery (cap +4) +health stat (max +29.5)
        // = max 99.5. No health stat endgame = 70.
        float total = 62f
                + Math.min(4f, Math.max(0, peakLevel) * 0.08f)
                + Math.min(4f, masteryLevel(powerId) * 0.04f)
                + healthStatBonus();
        return Math.min(99.5f, total);
    }

    /** Record a quest kill. @return true if this kill unlocked healing. */
    public boolean addQuestKill(boolean witch) {
        if (healUnlocked) return false;
        if (witch) witchKills = Math.min(HEAL_WITCHES_NEEDED, witchKills + 1);
        else golemKills = Math.min(HEAL_GOLEMS_NEEDED, golemKills + 1);
        if (witchKills >= HEAL_WITCHES_NEEDED
                && golemKills >= HEAL_GOLEMS_NEEDED) {
            healUnlocked = true;
            return true;
        }
        return false;
    }

    /** Update peak level from vanilla XP level. @return true if it rose. */
    public boolean observeVanillaLevel(int vanillaLevel) {
        if (vanillaLevel > peakLevel) {
            peakLevel = vanillaLevel;
            return true;
        }
        return false;
    }

    public static float effectiveCost(float baseCost, int mastery) {
        return mastery >= 25 ? baseCost * 0.9f : baseCost;
    }
    public float effectiveRegenPerSecond(int mastery) {
        return staminaRegenPerSecond() * (mastery >= 70 ? 1.5f : 1f);
    }

    /** Visual tier 0..10: effects get denser/bigger every 10 mastery. */
    public static int fxTier(int mastery) {
        return Math.min(10, Math.max(0, mastery) / 10);
    }
    public static int xpForCharLevel(int level) { return 80 + level * 60; }

    /** @return true if a mastery level-up happened. */
    public boolean addMasteryXp(String id, int amount) {
        int[] m = mastery.computeIfAbsent(id, k -> new int[]{0, 0});
        m[1] += amount;
        boolean leveled = false;
        while (m[0] < MAX_MASTERY && m[1] >= xpForMasteryLevel(m[0])) {
            m[1] -= xpForMasteryLevel(m[0]);
            m[0]++;
            leveled = true;
        }
        if (m[0] >= MAX_MASTERY) m[1] = 0; // capped: no banked XP
        return leveled;
    }

    /** @return true if a character level-up happened (+1 pt, +1 extra every 3 levels). */
    public boolean addCharXp(int amount) {
        charXp += amount;
        boolean leveled = false;
        while (charXp >= xpForCharLevel(charLevel)) {
            charXp -= xpForCharLevel(charLevel);
            charLevel++; // points reconciled gated by mastery tranche
            leveled = true;
        }
        return leveled;
    }

    public void copyFrom(OmniData other) {
        CompoundTag tag = other.serializeNBT();
        deserializeNBT(tag);
    }

    // ---------- NBT ----------
    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putString("powerId", powerId == null ? "" : powerId);
        net.minecraft.nbt.ListTag learned = new net.minecraft.nbt.ListTag();
        learnedPowers.forEach(id -> learned.add(
                net.minecraft.nbt.StringTag.valueOf(id)));
        tag.put("learnedPowers", learned);
        tag.putInt("selectedSlot", selectedSlot);
        tag.putInt("buildPiece", buildPiece);
        tag.putBoolean("buildV36", true);
        net.minecraft.nbt.ListTag bp = new net.minecraft.nbt.ListTag();
        buildPieces.forEach(e -> bp.add(
                net.minecraft.nbt.StringTag.valueOf(e)));
        tag.put("buildPieces", bp);
        tag.putInt("spectralSwordSeconds", spectralSwordSeconds);
        tag.putInt("treeSeconds", treeSeconds);
        tag.putInt("spectralSwordCooldownSeconds",
                spectralSwordCooldownSeconds);
        tag.putLong("spectralSwordCooldownEnd",
                spectralSwordCooldownEnd);
        tag.putFloat("stamina", stamina);
        tag.putInt("charLevel", charLevel);
        tag.putInt("charXp", charXp);
        tag.putInt("statPoints", statPoints);
        tag.putInt("statHealth", statHealth);
        tag.putInt("statStamina", statStamina);
        tag.putInt("statRegen", statRegen);
        tag.putInt("statPower", statPower);
        tag.putInt("statStrength", statStrength);
        tag.putInt("statDexterity", statDexterity);
        CompoundTag m = new CompoundTag();
        mastery.forEach((id, v) -> {
            CompoundTag e = new CompoundTag();
            e.putInt("level", v[0]);
            e.putInt("xp", v[1]);
            m.put(id, e);
        });
        tag.put("mastery", m);
        tag.putInt("peakLevel", peakLevel);
        tag.putInt("witchKills", witchKills);
        tag.putInt("golemKills", golemKills);
        tag.putBoolean("healUnlocked", healUnlocked);
        tag.putLong("healCooldownEnd", healCooldownEnd);
        tag.putLongArray("abilityCooldownEnd", abilityCooldownEnd);
        tag.putInt("masteryBonusMask", masteryBonusMask);
        tag.putBoolean("statMigrationV35", statMigrationV35);
        tag.putBoolean("statMigrationV35b", statMigrationV35b);
        tag.putBoolean("starterPointsGranted", starterPointsGranted);
        tag.putInt("bossPointsEarned", bossPointsEarned);
        tag.putInt("bossFirstMask", bossFirstMask);
        tag.putBoolean("statMigrationV35c", statMigrationV35c);
        tag.putInt("respecTokens", respecTokens);
        tag.putLong("lastRespecMillis", lastRespecMillis);
        tag.putBoolean("soulSwordEnabled", soulSwordEnabled);
        tag.putBoolean("battleMode", battleMode);
        tag.putLong("modeCooldownEnd", modeCooldownEnd);
        tag.putLong("meteorCooldownEnd", meteorCooldownEnd);
        tag.putBoolean("wardenForm", wardenForm);
        tag.putLong("wardenWeaknessEnd", wardenWeaknessEnd);
        tag.putInt("pendingWeaknessSeconds", pendingWeaknessSeconds);
        tag.putInt("pendingWeaknessAmp", pendingWeaknessAmp);
        tag.putInt("awakeningAttempts", awakeningAttempts);
        tag.putLong("awakeningCooldownEnd", awakeningCooldownEnd);
        tag.putBoolean("awakeningArmed", awakeningArmed);
        tag.putBoolean("awakeningForceNext", awakeningForceNext);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        powerId = tag.getString("powerId");
        learnedPowers.clear();
        net.minecraft.nbt.ListTag learned = tag.getList("learnedPowers", 8);
        for (int i = 0; i < learned.size(); i++) {
            learnedPowers.add(learned.getString(i));
        }
        // Migration (v2.7.0 Main Power): players with several
        // learned powers keep their currently ACTIVE one as main,
        // the others are dropped. No active power: first learned
        // becomes main. Pre-scroll saves: current power is main.
        if (powerId == null || powerId.isEmpty()) {
            powerId = learnedPowers.isEmpty() ? ""
                    : learnedPowers.iterator().next();
        }
        learnedPowers.clear();
        if (!powerId.isEmpty()) learnedPowers.add(powerId);
        selectedSlot = Math.max(0, Math.min(4, tag.getInt("selectedSlot")));
        buildPiece = Math.max(0, Math.min(9, tag.getInt("buildPiece")));
        buildPieces.clear();
        net.minecraft.nbt.ListTag bp = tag.getList("buildPieces", 8);
        for (int i = 0; i < bp.size(); i++) buildPieces.add(bp.getString(i));
        if (!tag.getBoolean("buildV36")) {
            // Pre-Single-Block saves: piece indices shift +1.
            if (tag.contains("buildPiece")) {
                buildPiece = Math.min(9, buildPiece + 1);
            }
            for (int i = 0; i < buildPieces.size(); i++) {
                String[] parts = buildPieces.get(i).split("\\|");
                if (parts.length == 6) {
                    try {
                        parts[4] = String.valueOf(Math.min(9,
                                Integer.parseInt(parts[4]) + 1));
                        buildPieces.set(i, String.join("|", parts));
                    } catch (NumberFormatException ignored) { }
                }
            }
        }
        spectralSwordSeconds = Math.max(0,
                tag.getInt("spectralSwordSeconds"));
        treeSeconds = Math.max(0, tag.getInt("treeSeconds"));
        spectralSwordCooldownSeconds = Math.max(0,
                tag.getInt("spectralSwordCooldownSeconds"));
        spectralSwordCooldownEnd = tag.getLong(
                "spectralSwordCooldownEnd");
        stamina = tag.getFloat("stamina");
        charLevel = Math.max(1, tag.getInt("charLevel"));
        charXp = tag.getInt("charXp");
        statPoints = tag.getInt("statPoints");
        statHealth = tag.getInt("statHealth");
        statStamina = tag.getInt("statStamina");
        statRegen = tag.getInt("statRegen");
        statPower = tag.getInt("statPower");
        // Migration: old saves have no Strength/Dexterity -> 0;
        // Health/Stamina/Power/Regen keep their points as
        // Vigor/Endurance/Power/Regen. Respec refunds all.
        statStrength = tag.getInt("statStrength");
        statDexterity = tag.getInt("statDexterity");
        peakLevel = Math.max(0, tag.getInt("peakLevel"));
        witchKills = Math.max(0, tag.getInt("witchKills"));
        golemKills = Math.max(0, tag.getInt("golemKills"));
        healUnlocked = tag.getBoolean("healUnlocked");
        healCooldownEnd = tag.getLong("healCooldownEnd");
        long[] cds = tag.getLongArray("abilityCooldownEnd");
        abilityCooldownEnd = new long[5];
        System.arraycopy(cds, 0, abilityCooldownEnd, 0,
                Math.min(5, cds.length));
        masteryBonusMask = tag.getInt("masteryBonusMask");
        statMigrationV35 = tag.getBoolean("statMigrationV35");
        statMigrationV35b = tag.getBoolean("statMigrationV35b");
        starterPointsGranted = tag.getBoolean("starterPointsGranted");
        bossPointsEarned = tag.getInt("bossPointsEarned");
        bossFirstMask = tag.getInt("bossFirstMask");
        statMigrationV35c = tag.getBoolean("statMigrationV35c");
        respecTokens = tag.getInt("respecTokens");
        lastRespecMillis = tag.getLong("lastRespecMillis");
        soulSwordEnabled = !tag.contains("soulSwordEnabled")
                || tag.getBoolean("soulSwordEnabled");
        // v2.1.0: old "branchChoices" NBT (branching tree, removed)
        // is ignored on load - old saves keep mastery/heal/level.
        battleMode = tag.getBoolean("battleMode");
        modeCooldownEnd = tag.getLong("modeCooldownEnd");
        // v2.7.0: old wingsHp/wingsCooldownEnd NBT ignored on load.
        meteorCooldownEnd = tag.getLong("meteorCooldownEnd");
        wardenForm = tag.getBoolean("wardenForm");
        wardenWeaknessEnd = tag.getLong("wardenWeaknessEnd");
        pendingWeaknessSeconds = Math.max(0,
                tag.getInt("pendingWeaknessSeconds"));
        pendingWeaknessAmp = Math.max(0, tag.getInt("pendingWeaknessAmp"));
        awakeningAttempts = Math.max(0, tag.getInt("awakeningAttempts"));
        awakeningCooldownEnd = tag.getLong("awakeningCooldownEnd");
        // Old saves have no key: getBoolean defaults false, but a
        // fresh/legacy player must start armed.
        awakeningArmed = !tag.contains("awakeningArmed")
                || tag.getBoolean("awakeningArmed");
        awakeningForceNext = tag.getBoolean("awakeningForceNext");
        mastery.clear();
        CompoundTag m = tag.getCompound("mastery");
        for (String id : m.getAllKeys()) {
            CompoundTag e = m.getCompound(id);
            mastery.put(id, new int[]{Math.min(MAX_MASTERY, Math.max(0, e.getInt("level"))),
                    Math.max(0, e.getInt("xp"))});
        }
    }
}
