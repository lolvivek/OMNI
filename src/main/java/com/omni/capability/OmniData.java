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

    public float stamina = 100f;

    /** Character progression. */
    public int charLevel = 1;
    public int charXp = 0;
    public int statPoints = 0;

    /** Stats you spend points on. */
    public int statHealth = 0;   // +2 max health each
    public int statStamina = 0;  // +15 max stamina each
    public int statRegen = 0;    // +0.6 stamina/sec each
    public int statPower = 0;    // +6% ability damage each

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
    // ---------- v2.7.0: Meteor Call (wings removed) ----------
    /** Game tick Meteor Call is ready again. Saved (HUD timer). */
    public long meteorCooldownEnd = 0;
    /** Transient: game tick Void Grasp can grab again after a throw. */
    public transient long grabCooldownEnd = 0;
    public static final int GRAB_COOLDOWN_TICKS = 100; // 5s after throw
    /** Mass-grab cap by mastery (server perf cap). */
    public static int massGrabCap(int mastery) {
        return mastery >= 100 ? 20 : 16;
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
        return mastery >= 100 ? 4 : 3;
    }

    // ---------- v2.2.0: The Warden ----------
    /** In Warden form (Battle Mode transform). Saved for client HUD,
     *  reset on login/respawn (never log in transformed). */
    public boolean wardenForm = false;
    /** Battle locked until this tick after a death-save. Saved. */
    public long wardenWeaknessEnd = 0;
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


    public float maxStamina() { return 100f + statStamina * 15f; }
    public float staminaRegenPerSecond() { return 4f + statRegen * 0.6f; }
    /** Multiplier applied to ability damage. */
    public float powerScale() { return 1f + statPower * 0.03f; } // balance v2.1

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
     * XP to go from {@code level} to level+1. Early levels are fast
     * (25 XP to M1), M100 is a long grind: ~43,000 XP total
     * (ability hit +3, kill +8, surviving a hit +2).
     */
    public static int xpForMasteryLevel(int level) {
        return 20 + level * 5 + level * level / 20;
    }

    /**
     * Damage multiplier from mastery (balance v2.1.0, PvP):
     * 0.70x at M0 -> 1.60x at M100. With capped passives the
     * total is ~0.70x at M0 and ~2.03x at M100 (was 1.0x/4.17x,
     * which made basics OP early and ults absurd late).
     * See docs/BALANCE.md.
     */
    public static float masteryScale(int mastery) {
        return 0.70f + Math.min(MAX_MASTERY, Math.max(0, mastery)) * 0.009f;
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
        return Math.min(24f, 4f + Math.max(0, peakLevel) * 0.4f);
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
    public float maxHealth(boolean battle) {
        float bonus = statHealth * 2f + levelHealthBonus(peakLevel);
        return 20f + (battle ? bonus : bonus / 2f);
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

    /** @return true if a character level-up happened (grants 1 stat point). */
    public boolean addCharXp(int amount) {
        charXp += amount;
        boolean leveled = false;
        while (charXp >= xpForCharLevel(charLevel)) {
            charXp -= xpForCharLevel(charLevel);
            charLevel++;
            statPoints++;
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
        tag.putFloat("stamina", stamina);
        tag.putInt("charLevel", charLevel);
        tag.putInt("charXp", charXp);
        tag.putInt("statPoints", statPoints);
        tag.putInt("statHealth", statHealth);
        tag.putInt("statStamina", statStamina);
        tag.putInt("statRegen", statRegen);
        tag.putInt("statPower", statPower);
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
        tag.putBoolean("battleMode", battleMode);
        tag.putLong("modeCooldownEnd", modeCooldownEnd);
        tag.putLong("meteorCooldownEnd", meteorCooldownEnd);
        tag.putBoolean("wardenForm", wardenForm);
        tag.putLong("wardenWeaknessEnd", wardenWeaknessEnd);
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
        stamina = tag.getFloat("stamina");
        charLevel = Math.max(1, tag.getInt("charLevel"));
        charXp = tag.getInt("charXp");
        statPoints = tag.getInt("statPoints");
        statHealth = tag.getInt("statHealth");
        statStamina = tag.getInt("statStamina");
        statRegen = tag.getInt("statRegen");
        statPower = tag.getInt("statPower");
        peakLevel = Math.max(0, tag.getInt("peakLevel"));
        witchKills = Math.max(0, tag.getInt("witchKills"));
        golemKills = Math.max(0, tag.getInt("golemKills"));
        healUnlocked = tag.getBoolean("healUnlocked");
        healCooldownEnd = tag.getLong("healCooldownEnd");
        // v2.1.0: old "branchChoices" NBT (branching tree, removed)
        // is ignored on load - old saves keep mastery/heal/level.
        battleMode = tag.getBoolean("battleMode");
        modeCooldownEnd = tag.getLong("modeCooldownEnd");
        // v2.7.0: old wingsHp/wingsCooldownEnd NBT ignored on load.
        meteorCooldownEnd = tag.getLong("meteorCooldownEnd");
        wardenForm = tag.getBoolean("wardenForm");
        wardenWeaknessEnd = tag.getLong("wardenWeaknessEnd");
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
