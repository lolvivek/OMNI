package com.omni.capability;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

import java.util.HashMap;
import java.util.Map;

/**
 * All per-player Awakened state. Stored in a Forge capability so it
 * persists through logout and (via the clone event) through death.
 */
public class OmniData implements INBTSerializable<CompoundTag> {

    /** Id of the current power, "" = not awakened yet. */
    public String powerId = "";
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

    /** powerId -> [masteryLevel, masteryXp]. Kept when you reroll powers. */
    public final Map<String, int[]> mastery = new HashMap<>();

    // ---------- v2.0.0: level, healing quest, branches ----------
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
    /** powerId -> "A" or "B": the branch chosen at mastery 35, forever. */
    public final Map<String, String> branchChoices = new HashMap<>();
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

    // ---------- derived values ----------
    public boolean isAwakened() { return powerId != null && !powerId.isEmpty(); }

    public float maxStamina() { return 100f + statStamina * 15f; }
    public float staminaRegenPerSecond() { return 4f + statRegen * 0.6f; }
    /** Multiplier applied to ability damage. */
    public float powerScale() { return 1f + statPower * 0.06f; }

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

    /** Damage/effect multiplier from mastery alone: 1.0x at M0, 2.5x at M100. */
    public static float masteryScale(int mastery) {
        return 1f + Math.min(MAX_MASTERY, Math.max(0, mastery)) * 0.015f;
    }

    // ---------- skill-tree passives (unlock by mastery) ----------
    // M10 +10% damage, M25 -10% stamina cost, M40 power passive,
    // M55 +15% damage, M70 +50% stamina regen, M90 +10% damage
    // (Master's Focus - v2.0.0 removed the constant aura particles,
    // they were laggy), M100 capstone +20% damage + title, no aura.
    public static float passiveDamageMul(int mastery) {
        float mul = 1f;
        if (mastery >= 10) mul *= 1.10f;
        if (mastery >= 55) mul *= 1.15f;
        if (mastery >= 90) mul *= 1.10f;
        if (mastery >= 100) mul *= 1.20f; // capstone
        return mul;
    }

    // ---------- v2.0.0 level / HP / healing maths ----------
    /** Bonus max HP from level: +1 heart per 5 levels, cap +10 hearts. */
    public static float levelHealthBonus(int peakLevel) {
        return Math.min(10, Math.max(0, peakLevel) / 5) * 2f;
    }
    /** Ability strength from level: +0.5% per level, cap +25%. */
    public static float levelDamageMul(int peakLevel) {
        return 1f + Math.min(50, Math.max(0, peakLevel)) * 0.005f;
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
     * Max HP in a mode: Battle = 20 + stat/level bonuses;
     * Normal = exactly half of that ("basic HP").
     */
    public float maxHealth(boolean battle) {
        float full = 20f + statHealth * 2f + levelHealthBonus(peakLevel);
        return battle ? full : full / 2f;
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

    /**
     * Choose a branch for a power. Valid only at mastery 35+ and
     * only once - the other branch is then locked forever.
     * @return true if the choice was recorded.
     */
    public boolean chooseBranch(String powerId, String branch, int mastery) {
        if (mastery < 35) return false;
        if (!"A".equals(branch) && !"B".equals(branch)) return false;
        if (branchChoices.containsKey(powerId)) return false;
        branchChoices.put(powerId, branch);
        return true;
    }

    /** Chosen branch for a power: "A", "B", or null if unchosen. */
    public String branchFor(String powerId) {
        return branchChoices.get(powerId);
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
        CompoundTag branches = new CompoundTag();
        branchChoices.forEach(branches::putString);
        tag.put("branchChoices", branches);
        tag.putBoolean("battleMode", battleMode);
        tag.putLong("modeCooldownEnd", modeCooldownEnd);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        powerId = tag.getString("powerId");
        selectedSlot = tag.getInt("selectedSlot");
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
        branchChoices.clear();
        CompoundTag branches = tag.getCompound("branchChoices");
        for (String id : branches.getAllKeys()) {
            String b = branches.getString(id);
            if ("A".equals(b) || "B".equals(b)) branchChoices.put(id, b);
        }
        battleMode = tag.getBoolean("battleMode");
        modeCooldownEnd = tag.getLong("modeCooldownEnd");
        mastery.clear();
        CompoundTag m = tag.getCompound("mastery");
        for (String id : m.getAllKeys()) {
            CompoundTag e = m.getCompound(id);
            mastery.put(id, new int[]{Math.min(MAX_MASTERY, Math.max(0, e.getInt("level"))),
                    Math.max(0, e.getInt("xp"))});
        }
    }
}
