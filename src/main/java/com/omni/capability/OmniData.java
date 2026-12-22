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
    public static int xpForMasteryLevel(int level) { return 50 + level * 40; }
    public static int xpForCharLevel(int level) { return 80 + level * 60; }

    /** @return true if a mastery level-up happened. */
    public boolean addMasteryXp(String id, int amount) {
        int[] m = mastery.computeIfAbsent(id, k -> new int[]{0, 0});
        m[1] += amount;
        boolean leveled = false;
        while (m[0] < 20 && m[1] >= xpForMasteryLevel(m[0])) {
            m[1] -= xpForMasteryLevel(m[0]);
            m[0]++;
            leveled = true;
        }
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
        mastery.clear();
        CompoundTag m = tag.getCompound("mastery");
        for (String id : m.getAllKeys()) {
            CompoundTag e = m.getCompound(id);
            mastery.put(id, new int[]{e.getInt("level"), e.getInt("xp")});
        }
    }
}
