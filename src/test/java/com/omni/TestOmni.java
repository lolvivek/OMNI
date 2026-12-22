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
        // Registry: 4 powers, unique ids, 5 abilities each, unlocks 0/15/35/60/85
        check(Powers.all().size() == 4, "4 powers registered");
        check(Powers.all().stream().map(Power::id).distinct().count() == 4, "unique power ids");
        for (Power p : Powers.all()) {
            check(p.abilities().size() == 5, p.id() + " has 5 abilities");
            int[] unlocks = {0, 15, 35, 60, 85};
            boolean ok = true;
            for (int i = 0; i < 5; i++)
                ok &= p.abilities().get(i).unlockMastery() == unlocks[i];
            check(ok, p.id() + " unlocks 0/15/35/60/85");
            check(p.abilities().stream().allMatch(a -> !a.description().isEmpty()),
                    p.id() + " abilities have descriptions");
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

        // Mastery cap 100: huge XP stops at 100, no banked XP
        OmniData g = new OmniData();
        g.addMasteryXp("emberheart", 10_000_000);
        check(g.masteryLevel("emberheart") == 100, "mastery caps at 100");
        check(g.masteryXp("emberheart") == 0, "no banked XP at cap");
        check(OmniData.MAX_MASTERY == 100, "MAX_MASTERY = 100");
        // XP curve: early fast, late slow
        check(OmniData.xpForMasteryLevel(0) == 20, "M0->1 costs 20 XP");
        check(OmniData.xpForMasteryLevel(99) > OmniData.xpForMasteryLevel(50)
                && OmniData.xpForMasteryLevel(50) > OmniData.xpForMasteryLevel(25)
                && OmniData.xpForMasteryLevel(25) > OmniData.xpForMasteryLevel(0),
                "mastery XP curve rises");
        int total = 0;
        for (int i = 0; i < 100; i++) total += OmniData.xpForMasteryLevel(i);
        check(total > 30_000 && total < 60_000, "M100 total XP grind ~43k: " + total);
        // One ability-hit worth of XP nearly levels M0; unlocks reachable
        OmniData h = new OmniData();
        h.addMasteryXp("stormborn", 20);
        check(h.masteryLevel("stormborn") == 1, "20 XP = mastery 1");
        // Damage scale + visual tiers
        check(Math.abs(OmniData.masteryScale(0) - 1.0f) < 0.001f, "scale M0 = 1.0x");
        check(Math.abs(OmniData.masteryScale(100) - 2.5f) < 0.001f, "scale M100 = 2.5x");
        check(Math.abs(OmniData.masteryScale(50) - 1.75f) < 0.001f, "scale M50 = 1.75x");
        check(OmniData.fxTier(0) == 0 && OmniData.fxTier(9) == 0
                && OmniData.fxTier(10) == 1 && OmniData.fxTier(99) == 9
                && OmniData.fxTier(100) == 10, "fx tiers every 10 mastery");
        // Old save migration: mastery 10 carries over
        OmniData old = new OmniData();
        old.mastery.put("emberheart", new int[]{10, 5});
        OmniData migrated = new OmniData();
        migrated.deserializeNBT(old.serializeNBT());
        check(migrated.masteryLevel("emberheart") == 10, "old mastery carries over");

        // Skill tree: 5 abilities + 6 passives + capstone = 12 nodes, sorted
        for (Power p : Powers.all()) {
            var nodes = com.omni.power.SkillTree.nodesFor(p);
            check(nodes.size() == 12, p.id() + " skill tree has 12 nodes");
            boolean sorted = true;
            for (int i = 1; i < nodes.size(); i++)
                sorted &= nodes.get(i).mastery() > nodes.get(i - 1).mastery();
            check(sorted, p.id() + " tree nodes sorted by mastery");
            check(nodes.get(0).mastery() == 0 && nodes.get(11).mastery() == 100,
                    p.id() + " tree spans M0..M100");
            check(nodes.stream().filter(n -> n.kind()
                    == com.omni.power.SkillTree.Kind.ABILITY).count() == 5,
                    p.id() + " tree has 5 ability nodes");
        }
        // Passive maths
        check(Math.abs(OmniData.passiveDamageMul(0) - 1f) < 0.001f, "passive dmg M0");
        check(Math.abs(OmniData.passiveDamageMul(10) - 1.10f) < 0.001f, "passive dmg M10 +10%");
        check(Math.abs(OmniData.passiveDamageMul(55) - 1.265f) < 0.001f, "passive dmg M55");
        check(Math.abs(OmniData.passiveDamageMul(100) - 1.518f) < 0.001f, "passive dmg M100 capstone");
        check(OmniData.effectiveCost(50f, 24) == 50f, "cost full before M25");
        check(Math.abs(OmniData.effectiveCost(50f, 25) - 45f) < 0.001f, "cost -10% at M25");
        OmniData r = new OmniData();
        check(Math.abs(r.effectiveRegenPerSecond(69) - 4f) < 0.001f, "regen base before M70");
        check(Math.abs(r.effectiveRegenPerSecond(70) - 6f) < 0.001f, "regen +50% at M70");

        // Levelling grants points / unlocks
        OmniData f = new OmniData();
        boolean leveled = f.addCharXp(10000);
        check(leveled && f.statPoints > 0 && f.charLevel > 1, "char XP levels + points");
        System.out.println("ALL TESTS PASSED");
    }
}
