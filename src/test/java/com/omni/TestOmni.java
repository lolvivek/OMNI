package com.omni;

import com.omni.capability.OmniData;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.nbt.CompoundTag;

/** Standalone checks: NBT round-trip + power registry sanity. */
public class TestOmni {
    static void check(boolean cond, String name) {
        System.out.println((cond ? "PASS " : "FAIL ") + name);
        if (!cond) System.exit(1);
    }

    public static void main(String[] args) {
        // Registry: 4 powers, unique ids, 3 abilities each, unlocks 0/5/10
        check(Powers.all().size() == 4, "4 powers registered");
        check(Powers.all().stream().map(Power::id).distinct().count() == 4, "unique power ids");
        for (Power p : Powers.all()) {
            check(p.abilities().size() == 3, p.id() + " has 3 abilities");
            check(p.abilities().get(0).unlockMastery() == 0
                    && p.abilities().get(1).unlockMastery() == 5
                    && p.abilities().get(2).unlockMastery() == 10,
                    p.id() + " unlocks 0/5/10");
            check(p.abilities().stream().allMatch(a -> a.staminaCost() > 0),
                    p.id() + " abilities cost stamina");
        }
        check(Powers.byId("emberheart") != null, "byId lookup");
        check(Powers.byId("nope") == null, "byId unknown = null");
        check(!Powers.randomOther("emberheart").id().equals("emberheart"), "reroll differs");

        // NBT round-trip
        OmniData d = new OmniData();
        d.powerId = "stormborn";
        d.selectedSlot = 2;
        d.stamina = 42.5f;
        d.charLevel = 7; d.charXp = 30; d.statPoints = 3;
        d.statHealth = 2; d.statStamina = 1; d.statRegen = 4; d.statPower = 5;
        d.addMasteryXp("stormborn", 500);
        d.addMasteryXp("emberheart", 120);
        CompoundTag tag = d.serializeNBT();
        OmniData e = new OmniData();
        e.deserializeNBT(tag);
        check(e.powerId.equals("stormborn"), "NBT powerId");
        check(e.selectedSlot == 2 && e.stamina == 42.5f, "NBT slot/stamina");
        check(e.charLevel == 7 && e.statPoints == 3, "NBT char level/points");
        check(e.statHealth == 2 && e.statPower == 5, "NBT stats");
        check(e.masteryLevel("stormborn") == d.masteryLevel("stormborn")
                && e.masteryLevel("stormborn") > 0, "NBT mastery kept");
        check(e.masteryLevel("emberheart") > 0, "NBT second power mastery kept");
        check(e.maxStamina() == 115f, "maxStamina derived");
        check(Math.abs(e.powerScale() - 1.30f) < 0.001f, "powerScale derived");

        // Levelling grants points / unlocks
        OmniData f = new OmniData();
        boolean leveled = f.addCharXp(10000);
        check(leveled && f.statPoints > 0 && f.charLevel > 1, "char XP levels + points");
        System.out.println("ALL TESTS PASSED");
    }
}
