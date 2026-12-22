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
        // Registry: 4 powers, 8 abilities each (2 common + 3A + 3B)
        check(Powers.all().size() == 4, "4 powers registered");
        check(Powers.all().stream().map(Power::id).distinct().count() == 4, "unique power ids");
        for (Power p : Powers.all()) {
            check(p.abilities().size() == 8, p.id() + " has 8 abilities");
            int[] unlocks = {0, 15, 35, 60, 85, 35, 60, 85};
            boolean ok = true;
            for (int i = 0; i < 8; i++)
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

        // Skill tree v2: 8 abilities (2 common + 3A + 3B) + 6 passives + capstone = 15 nodes
        for (Power p : Powers.all()) {
            var nodes = com.omni.power.SkillTree.nodesFor(p);
            check(nodes.size() == 15, p.id() + " skill tree has 15 nodes");
            boolean sorted = true;
            for (int i = 1; i < nodes.size(); i++)
                sorted &= nodes.get(i).mastery() >= nodes.get(i - 1).mastery();
            check(sorted, p.id() + " tree nodes sorted by mastery");
            check(nodes.get(0).mastery() == 0 && nodes.get(14).mastery() == 100,
                    p.id() + " tree spans M0..M100");
            check(nodes.stream().filter(n -> n.kind()
                    == com.omni.power.SkillTree.Kind.ABILITY).count() == 8,
                    p.id() + " tree has 8 ability nodes");
            check(p.abilities().size() == 8, p.id() + " has 8 abilities");
            check(p.abilities().stream().filter(a -> a.branch()
                    == com.omni.power.Branch.COMMON).count() == 2,
                    p.id() + " 2 common basics");
            check(p.abilities().stream().filter(a -> a.branch()
                    == com.omni.power.Branch.A).count() == 3,
                    p.id() + " 3 branch A abilities");
            check(p.abilities().stream().filter(a -> a.branch()
                    == com.omni.power.Branch.B).count() == 3,
                    p.id() + " 3 branch B abilities");
        }
        // Passive maths
        check(Math.abs(OmniData.passiveDamageMul(0) - 1f) < 0.001f, "passive dmg M0");
        check(Math.abs(OmniData.passiveDamageMul(10) - 1.10f) < 0.001f, "passive dmg M10 +10%");
        check(Math.abs(OmniData.passiveDamageMul(55) - 1.265f) < 0.001f, "passive dmg M55");
        check(Math.abs(OmniData.passiveDamageMul(100) - 1.670f) < 0.001f, "passive dmg M100 capstone");
        check(OmniData.effectiveCost(50f, 24) == 50f, "cost full before M25");
        check(Math.abs(OmniData.effectiveCost(50f, 25) - 45f) < 0.001f, "cost -10% at M25");
        OmniData r = new OmniData();
        check(Math.abs(r.effectiveRegenPerSecond(69) - 4f) < 0.001f, "regen base before M70");
        check(Math.abs(r.effectiveRegenPerSecond(70) - 6f) < 0.001f, "regen +50% at M70");

        // Levelling grants points / unlocks
        OmniData f = new OmniData();
        boolean leveled = f.addCharXp(10000);
        check(leveled && f.statPoints > 0 && f.charLevel > 1, "char XP levels + points");

        // Casting animations (v1.6.0): types, defaults, pose curves
        check(com.omni.power.CastType.defaultForUnlock(0)
                == com.omni.power.CastType.RAISE, "cast default M0 RAISE");
        check(com.omni.power.CastType.defaultForUnlock(15)
                == com.omni.power.CastType.RAISE, "cast default M15 RAISE");
        check(com.omni.power.CastType.defaultForUnlock(35)
                == com.omni.power.CastType.CHARGE, "cast default M35 CHARGE");
        check(com.omni.power.CastType.byOrdinal(99)
                == com.omni.power.CastType.RAISE, "cast ordinal safe");
        int raise = 0, buff = 0, charge = 0;
        for (Power p : Powers.all()) {
            check(p.abilities().get(0).castType()
                    == com.omni.power.CastType.RAISE, p.id() + " slot0 RAISE");
            check(p.abilities().get(4).castType()
                    == com.omni.power.CastType.CHARGE, p.id() + " ult A CHARGE");
            check(p.abilities().get(7).castType()
                    == com.omni.power.CastType.CHARGE, p.id() + " ult B CHARGE");
            for (var a : p.abilities()) {
                switch (a.castType()) {
                    case RAISE -> raise++;
                    case BUFF -> buff++;
                    case CHARGE -> charge++;
                }
            }
        }
        check(raise == 5 && buff == 3 && charge == 24,
                "cast mix 5/3/24: " + raise + "/" + buff + "/" + charge);
        // Pose curves: blend 0 at both ends (no snap), peaks raised
        for (com.omni.power.CastType t : com.omni.power.CastType.values()) {
            check(com.omni.power.CastPose.at(t, 0f).blend() == 0f,
                    t + " blend 0 at start");
            check(com.omni.power.CastPose.at(t, t.durationTicks).blend() == 0f,
                    t + " blend 0 at end");
        }
        var raisePeak = com.omni.power.CastPose.at(
                com.omni.power.CastType.RAISE, 4.5f);
        check(raisePeak.rightX() < -2.4f && !raisePeak.leftArmUsed()
                && raisePeak.blend() > 0.9f, "RAISE one hand up at peak");
        var buffPeak = com.omni.power.CastPose.at(
                com.omni.power.CastType.BUFF, 6f);
        check(buffPeak.leftArmUsed() && buffPeak.leftX() < -2.7f
                && buffPeak.rightX() < -2.7f, "BUFF both hands up");
        var chargeHold = com.omni.power.CastPose.at(
                com.omni.power.CastType.CHARGE, 7f);
        check(chargeHold.rightX() < -2.85f && chargeHold.leftX() < -2.85f,
                "CHARGE both arms overhead while gathering");
        var chargeRelease = com.omni.power.CastPose.at(
                com.omni.power.CastType.CHARGE, 13f);
        check(Math.abs(chargeRelease.rightX() + 1.35f) < 0.01f,
                "CHARGE thrusts forward on release");
        var chargeEnd = com.omni.power.CastPose.at(
                com.omni.power.CastType.CHARGE, 19.9f);
        check(Math.abs(chargeEnd.rightX()) < 0.1f, "CHARGE recovers to sides");

        // ---- v2.0.0: branches, heal quest, level/HP, no aura ----
        {
            OmniData bd = new OmniData();
            check(!bd.chooseBranch("stormborn", "A", 34),
                    "branch cannot choose before M35");
            check(bd.chooseBranch("stormborn", "B", 35),
                    "branch B chosen at M35");
            check(!bd.chooseBranch("stormborn", "A", 100),
                    "branch locked forever after choice");
            check("B".equals(bd.branchFor("stormborn")), "branch saved B");
            // visible abilities: basics only before choice, 5 after
            var storm = Powers.byId("stormborn");
            check(com.omni.power.Branches.visible(storm, null).size() == 2,
                    "unchosen = 2 basics visible");
            check(com.omni.power.Branches.visible(storm, "A").size() == 5,
                    "branch A = 5 visible");
            check(com.omni.power.Branches.visible(storm, "B").size() == 5,
                    "branch B = 5 visible");
            check(com.omni.power.Branches.visible(storm, "B").stream()
                    .noneMatch(a -> a.branch() == com.omni.power.Branch.A),
                    "branch B player has no A abilities");
            check(com.omni.power.Branches.lockedForever(
                    storm.abilities().get(2), "B"), "A ability locked forever for B");
            check(!com.omni.power.Branches.lockedForever(
                    storm.abilities().get(0), "B"), "common never locked");
            // heal quest: 3 witches + 2 golems
            OmniData hq = new OmniData();
            check(!hq.addQuestKill(true) && !hq.addQuestKill(true)
                    && !hq.addQuestKill(true), "3 witches alone do not unlock");
            check(!hq.addQuestKill(false), "1 golem not enough");
            check(hq.addQuestKill(false) && hq.healUnlocked,
                    "2nd golem unlocks healing");
            check(!hq.addQuestKill(true), "no double unlock");
            // heal scaling + caps
            check(OmniData.healAmount(0) == 4f, "heal lvl0 = 4 HP");
            check(OmniData.healAmount(10) == 8f, "heal lvl10 = 8 HP");
            check(OmniData.healAmount(50) == 24f, "heal lvl50 = 24 HP");
            check(OmniData.healAmount(999) == 24f, "heal capped 24");
            // HP scaling + cap (still killable)
            check(OmniData.levelHealthBonus(0) == 0f, "HP bonus lvl0 = 0");
            check(OmniData.levelHealthBonus(5) == 2f, "HP bonus lvl5 = +1 heart");
            check(OmniData.levelHealthBonus(50) == 20f, "HP bonus lvl50 = +10 hearts");
            check(OmniData.levelHealthBonus(999) == 20f, "HP bonus capped");
            check(Math.abs(OmniData.levelDamageMul(50) - 1.25f) < 0.001f,
                    "level damage cap +25%");
            // peak level never drops (death loses vanilla XP, not this)
            OmniData lv = new OmniData();
            check(lv.observeVanillaLevel(30) && lv.peakLevel == 30, "peak 30");
            check(!lv.observeVanillaLevel(0) && lv.peakLevel == 30,
                    "peak survives XP loss/death");
            // NBT round-trip: branch + heal + peak persist (death clone)
            OmniData saved = new OmniData();
            saved.peakLevel = 42; saved.witchKills = 3; saved.golemKills = 2;
            saved.healUnlocked = true;
            saved.branchChoices.put("emberheart", "A");
            OmniData loaded = new OmniData();
            loaded.deserializeNBT(saved.serializeNBT());
            check(loaded.peakLevel == 42 && loaded.healUnlocked
                    && "A".equals(loaded.branchFor("emberheart")),
                    "v2 data survives NBT (death/logout)");
            // old save migration: no v2 fields = defaults, no crash
            OmniData oldSave = new OmniData();
            oldSave.deserializeNBT(new net.minecraft.nbt.CompoundTag());
            check(oldSave.peakLevel == 0 && !oldSave.healUnlocked
                    && oldSave.branchFor("stormborn") == null,
                    "old save loads with v2 defaults");
            // M90 is damage now, not aura; capstone still +20%
            check(Math.abs(OmniData.passiveDamageMul(90)
                    - 1.10f * 1.15f * 1.10f) < 0.001f, "M90 Master's Focus +10%");
        }

        // Battle / Normal mode (v2.0.0)
        {
            OmniData m = new OmniData();
            check(!m.battleMode, "default Normal Mode");
            check(m.maxHealth(true) == 20f && m.maxHealth(false) == 10f,
                    "normal HP = half battle HP");
            m.peakLevel = 50; m.statHealth = 5;
            check(m.maxHealth(true) == 50f && m.maxHealth(false) == 25f,
                    "level/stat HP halved in Normal");
            long nonViolent = Powers.all().stream()
                    .flatMap(pw -> pw.abilities().stream())
                    .filter(a -> !a.violent()).count();
            check(nonViolent == 7, "7 non-violent moves: " + nonViolent);
            check(Powers.byId("voidwalker").abilities().get(0).violent() == false,
                    "Blink non-violent (Normal ok)");
            check(Powers.byId("stormborn").abilities().get(0).violent(),
                    "Lightning Strike violent (Battle only)");
            OmniData savedMode = new OmniData();
            savedMode.battleMode = true;
            OmniData loadedMode = new OmniData();
            loadedMode.deserializeNBT(savedMode.serializeNBT());
            check(loadedMode.battleMode, "mode persists in NBT");
        }
        System.out.println("ALL TESTS PASSED");
    }
}
