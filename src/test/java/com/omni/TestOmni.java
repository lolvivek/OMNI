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
        // Registry: 4 powers, 5 abilities each (v2.1.0, no tree)
        check(Powers.all().size() == 8, "8 powers registered (incl Spectral v3.4)");
        check(Powers.all().stream().map(Power::id).distinct().count() == 8, "unique power ids");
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
        check(e.maxStamina() == 102.5f, "maxStamina derived (+2.5/pt)");
        check(Math.abs(e.powerScale() - 1.065f) < 0.001f, "powerScale derived (+1.3%/pt)");

        // Mastery cap 100: huge XP stops at 100, no banked XP
        OmniData g = new OmniData();
        g.addMasteryXp("emberheart", 10_000_000);
        check(g.masteryLevel("emberheart") == 100, "mastery caps at 100");
        check(g.masteryXp("emberheart") == 0, "no banked XP at cap");
        check(OmniData.MAX_MASTERY == 100, "MAX_MASTERY = 100");
        // XP curve: early fast, late slow
        check(OmniData.xpForMasteryLevel(0) == 15, "M0->1 costs 15 XP (v3.1 curve)");
        check(OmniData.xpForMasteryLevel(99) > OmniData.xpForMasteryLevel(50)
                && OmniData.xpForMasteryLevel(50) > OmniData.xpForMasteryLevel(25)
                && OmniData.xpForMasteryLevel(25) > OmniData.xpForMasteryLevel(0),
                "mastery XP curve rises");
        int total = 0;
        for (int i = 0; i < 100; i++) total += OmniData.xpForMasteryLevel(i);
        check(total == 24525, "M100 total XP prestige 24525: " + total);
        // One ability-hit worth of XP nearly levels M0; unlocks reachable
        OmniData h = new OmniData();
        h.addMasteryXp("stormborn", 15);
        check(h.masteryLevel("stormborn") == 1, "15 XP = mastery 1");
        // Damage scale + visual tiers
        check(Math.abs(OmniData.masteryScale(0) - 0.50f) < 0.001f, "scale M0 = 0.50x");
        check(Math.abs(OmniData.masteryScale(100) - 1.50f) < 0.001f, "scale M100 = 1.50x");
        check(Math.abs(OmniData.masteryScale(50) - 1.00f) < 0.001f, "scale M50 = 1.00x");
        check(OmniData.fxTier(0) == 0 && OmniData.fxTier(9) == 0
                && OmniData.fxTier(10) == 1 && OmniData.fxTier(99) == 9
                && OmniData.fxTier(100) == 10, "fx tiers every 10 mastery");
        // Old save migration: mastery 10 carries over
        OmniData old = new OmniData();
        old.mastery.put("emberheart", new int[]{10, 5});
        OmniData migrated = new OmniData();
        migrated.deserializeNBT(old.serializeNBT());
        check(migrated.masteryLevel("emberheart") == 10, "old mastery carries over");

        // v2.1.0: no skill tree - 5 moves per power, unlock by
        // mastery 0/15/35/60/85, passives are a simple list.
        int[] unlocks = {0, 15, 35, 60, 85};
        for (Power p : Powers.all()) {
            check(p.abilities().size() == 5, p.id() + " has 5 abilities");
            for (int i = 0; i < 5; i++) {
                check(p.abilities().get(i).unlockMastery() == unlocks[i],
                        p.id() + " move " + i + " unlocks M" + unlocks[i]);
            }
            var passives = com.omni.power.Passives.forPower(p);
            // Spectral lists its from-awakening Soul Sword
            // passive first (8 rows, M0..M100), others 7.
            boolean spectral = p.id().equals("spectral");
            check(passives.size() == (spectral ? 8 : 7),
                    p.id() + " passives listed");
            check(passives.get(0).mastery() == (spectral ? 0 : 10)
                    && passives.get(passives.size() - 1).mastery() == 100,
                    p.id() + " passives span to M100 capstone");
            boolean sorted = true;
            for (int i = 1; i < passives.size(); i++)
                sorted &= passives.get(i).mastery() > passives.get(i - 1).mastery();
            check(sorted, p.id() + " passives sorted by mastery");
        }
        // Original v1.5 move sets restored exactly
        check(Powers.byId("emberheart").abilities().get(4).name()
                .equals("Inferno Nova"), "ember ult Inferno Nova");
        check(Powers.byId("stormborn").abilities().get(2).name()
                .equals("Chain Lightning"), "storm M35 Chain Lightning");
        check(Powers.byId("stormborn").abilities().get(4).name()
                .equals("Tempest"), "storm ult Tempest");
        check(Powers.byId("voidwalker").abilities().get(4).name()
                .equals("Void Grasp"), "void ult Void Grasp");
        check(Powers.byId("stonefist").abilities().get(4).name()
                .equals("Meteor Fist"), "stone ult Meteor Fist");
        // Passive maths
        check(Math.abs(OmniData.passiveDamageMul(0) - 1f) < 0.001f, "passive dmg M0");
        check(Math.abs(OmniData.passiveDamageMul(10) - 1.05f) < 0.001f, "passive dmg M10 +5%");
        check(Math.abs(OmniData.passiveDamageMul(55) - 1.1235f) < 0.001f, "passive dmg M55");
        check(Math.abs(OmniData.passiveDamageMul(100) - 1.274f) < 0.002f, "passive dmg M100 capped");
        check(OmniData.effectiveCost(50f, 24) == 50f, "cost full before M25");
        check(Math.abs(OmniData.effectiveCost(50f, 25) - 45f) < 0.001f, "cost -10% at M25");
        OmniData r = new OmniData();
        check(Math.abs(r.effectiveRegenPerSecond(69) - 4f) < 0.001f, "regen base before M70");
        check(Math.abs(r.effectiveRegenPerSecond(70) - 6f) < 0.001f, "regen +50% at M70");

        // Levelling grants points / unlocks
        OmniData f = new OmniData();
        boolean leveled = f.addCharXp(10000);
        check(leveled && f.charLevel > 10 && OmniData.levelStatPoints(f.charLevel, 0) == 28, "char XP levels, points gated M0 cap15");

        // Casting animations (v1.6.0): types, defaults, pose curves
        check(com.omni.power.CastType.defaultForUnlock(0)
                == com.omni.power.CastType.RAISE, "cast default M0 RAISE");
        check(com.omni.power.CastType.defaultForUnlock(15)
                == com.omni.power.CastType.RAISE, "cast default M15 RAISE");
        check(com.omni.power.CastType.defaultForUnlock(35)
                == com.omni.power.CastType.CHARGE, "cast default M35 CHARGE");
        check(com.omni.power.CastType.byOrdinal(99)
                == com.omni.power.CastType.RAISE, "cast ordinal safe");
        // Per-move poses (v2.8.0): every move mapped, ults distinct
        java.util.Set<com.omni.power.CastType> ultPoses = new java.util.HashSet<>();
        java.util.Set<com.omni.power.CastType> usedPoses = new java.util.HashSet<>();
        for (Power p : Powers.all()) {
            ultPoses.add(p.abilities().get(4).castType());
            for (var a : p.abilities()) usedPoses.add(a.castType());
        }
        check(ultPoses.size() == 7, "7 ults, 7 different poses: " + ultPoses);
        check(usedPoses.size() >= 10,
                ">=10 pose types across 25 moves: " + usedPoses.size());
        check(Powers.byId("warden").abilities().get(0).castType()
                == com.omni.power.CastType.PUNCH, "warden slot0 PUNCH pose");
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

        // ---- v2.0.0: heal quest, level/HP, no aura ----
        {
            // heal quest: 3 witches + 2 golems
            OmniData hq = new OmniData();
            check(!hq.addQuestKill(true) && !hq.addQuestKill(true)
                    && !hq.addQuestKill(true), "3 witches alone do not unlock");
            check(!hq.addQuestKill(false), "1 golem not enough");
            check(hq.addQuestKill(false) && hq.healUnlocked,
                    "2nd golem unlocks healing");
            check(!hq.addQuestKill(true), "no double unlock");
            // heal scaling + caps
            check(OmniData.healAmount(0) == 2f, "heal lvl0 = 2 HP (halved)");
            check(OmniData.healAmount(10) == 4f, "heal lvl10 = 4 HP");
            check(OmniData.healAmount(50) == 12f, "heal lvl50 = 12 HP");
            check(OmniData.healAmount(999) == 12f, "heal capped 12");
            // HP scaling + cap (still killable)
            check(OmniData.levelHealthBonus(0) == 0f, "HP bonus lvl0 = 0");
            check(OmniData.levelHealthBonus(5) == 2f, "HP bonus lvl5 = +1 heart");
            check(OmniData.levelHealthBonus(50) == 20f, "HP bonus lvl50 = +10 hearts");
            check(OmniData.levelHealthBonus(999) == 20f, "HP bonus capped");
            check(Math.abs(OmniData.levelDamageMul(50) - 1.10f) < 0.001f,
                    "level damage cap +25%");
            // peak level never drops (death loses vanilla XP, not this)
            OmniData lv = new OmniData();
            check(lv.observeVanillaLevel(30) && lv.peakLevel == 30, "peak 30");
            check(!lv.observeVanillaLevel(0) && lv.peakLevel == 30,
                    "peak survives XP loss/death");
            // NBT round-trip: heal + peak persist (death clone)
            OmniData saved = new OmniData();
            saved.peakLevel = 42; saved.witchKills = 3; saved.golemKills = 2;
            saved.healUnlocked = true;
            OmniData loaded = new OmniData();
            loaded.deserializeNBT(saved.serializeNBT());
            check(loaded.peakLevel == 42 && loaded.healUnlocked,
                    "v2 data survives NBT (death/logout)");
            // old save migration: no v2 fields = defaults, no crash
            OmniData oldSave = new OmniData();
            oldSave.deserializeNBT(new net.minecraft.nbt.CompoundTag());
            check(oldSave.peakLevel == 0 && !oldSave.healUnlocked,
                    "old save loads with v2 defaults");
            // v2.0 save with branchChoices NBT: ignored, rest loads
            net.minecraft.nbt.CompoundTag v20 = new net.minecraft.nbt.CompoundTag();
            net.minecraft.nbt.CompoundTag bc = new net.minecraft.nbt.CompoundTag();
            bc.putString("stormborn", "B");
            v20.put("branchChoices", bc);
            v20.putInt("peakLevel", 33);
            v20.putInt("selectedSlot", 7);
            OmniData migrated21 = new OmniData();
            migrated21.deserializeNBT(v20);
            check(migrated21.peakLevel == 33 && migrated21.selectedSlot == 4,
                    "v2.0 branch save loads, slot clamped to 5 moves");
            // M90 is damage now, not aura; capstone still +20%
            check(Math.abs(OmniData.passiveDamageMul(90)
                    - 1.05f * 1.07f * 1.05f) < 0.001f, "M90 Master's Focus +5%");
        }

        // Battle / Normal mode (v2.0.0)
        {
            OmniData m = new OmniData();
            check(!m.battleMode, "default Normal Mode");
            check(m.maxHealth(true) == 20f && m.maxHealth(false) == 20f,
                    "Lv0 both modes vanilla 10 hearts");
            m.peakLevel = 50; m.statHealth = 5;
            m.powerId = "stormborn";
            // Battle compressed: 62+8 lvl+0 mastery+4.5 health
            check(Math.abs(m.maxHealth(true) - 70.5f) < 0.01f
                    && Math.abs(m.maxHealth(false) - 24.25f) < 0.01f,
                    "battle compressed HP, normal vanilla-ish");
            long nonViolent = Powers.all().stream()
                    .flatMap(pw -> pw.abilities().stream())
                    .filter(a -> !a.violent()).count();
            check(nonViolent == 10, "10 non-violent (Wood Build + Normal Thunder Dash) moves: " + nonViolent);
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
        // Main Power (v2.7.0): ONE per player, permanent, migration
        {
            OmniData sc = new OmniData();
            check(!sc.isAwakened(), "no main power at start");
            check(sc.learnPower("stormborn"), "learn main power stormborn");
            check(!sc.learnPower("stormborn"), "same scroll again rejected (kept)");
            check(!sc.learnPower("emberheart"), "second power scroll rejected (kept)");
            check("stormborn".equals(sc.powerId), "main power unchanged by scrolls");
            check(sc.adminSetPower("emberheart"), "admin override replaces main");
            check("emberheart".equals(sc.powerId) && sc.learnedPowers.size() == 1,
                    "admin main power singleton");
            OmniData loadedSc = new OmniData();
            loadedSc.deserializeNBT(sc.serializeNBT());
            check("emberheart".equals(loadedSc.powerId)
                    && loadedSc.learnedPowers.size() == 1,
                    "main power survives NBT");
            // Migration: old multi-power save keeps ACTIVE as main
            net.minecraft.nbt.CompoundTag oldTag =
                    new net.minecraft.nbt.CompoundTag();
            oldTag.putString("powerId", "voidwalker");
            net.minecraft.nbt.ListTag learned = new net.minecraft.nbt.ListTag();
            learned.add(net.minecraft.nbt.StringTag.valueOf("emberheart"));
            learned.add(net.minecraft.nbt.StringTag.valueOf("voidwalker"));
            learned.add(net.minecraft.nbt.StringTag.valueOf("stormborn"));
            oldTag.put("learnedPowers", learned);
            OmniData mig = new OmniData();
            mig.deserializeNBT(oldTag);
            check("voidwalker".equals(mig.powerId)
                    && mig.learnedPowers.size() == 1
                    && mig.hasLearned("voidwalker"),
                    "migration keeps active as main, drops others");
            // Migration: no active, first learned becomes main
            net.minecraft.nbt.CompoundTag oldTag2 =
                    new net.minecraft.nbt.CompoundTag();
            oldTag2.put("learnedPowers", learned);
            OmniData mig2 = new OmniData();
            mig2.deserializeNBT(oldTag2);
            check("emberheart".equals(mig2.powerId),
                    "migration no-active: first learned is main");
        }
        // HP fix: Normal never below vanilla 20, Battle full bonus
        {
            OmniData hp = new OmniData();
            check(hp.maxHealth(false) == 20f && hp.maxHealth(true) == 20f,
                    "Lv0 both modes 10 hearts");
            hp.powerId = "stormborn";
            hp.peakLevel = 50;
            check(hp.maxHealth(true) == 66f, "Lv50 battle compressed 66 HP");
            check(hp.maxHealth(false) == 22f, "Lv50 normal vanilla-ish 22");
            hp.statHealth = 40;
            check(Math.abs(hp.maxHealth(true) - 95.5f) < 0.01f,
                    "health stat max tiered +29.5 battle");
        }
        // Balance targets (docs/BALANCE.md)
        {
            float tot0 = OmniData.masteryScale(0) * OmniData.passiveDamageMul(0);
            float tot100 = OmniData.masteryScale(100) * OmniData.passiveDamageMul(100);
            check(7.5f * tot0 >= 3f && 7.5f * tot0 <= 6f, "M0 basic 40-60% of endgame");
            check(5f * tot100 >= 8f && 5f * tot100 <= 11f, "M100 basic endgame 8-10 dmg");
            float tot85 = OmniData.masteryScale(85) * OmniData.passiveDamageMul(85);
            check(13.5f * tot85 >= 18f && 13.5f * tot85 <= 26f, "ult M85 AoE budget, PvP capped");
            check(13.5f * tot100 >= 24f && 13.5f * tot100 <= 30f, "ult M100 AoE 24-30 PvE");
        }
        // v2.2.0 grab / boulder maths (wings removed v2.7.0)
        {
            OmniData w = new OmniData();
            w.meteorCooldownEnd = 123456L;
            OmniData w2 = new OmniData(); w2.deserializeNBT(w.serializeNBT());
            check(w2.meteorCooldownEnd == 123456L,
                    "meteor cooldown persists in NBT");
            check(OmniData.massGrabCap(85) == 24 && OmniData.massGrabCap(100) == 32,
                    "mass grab cap 24/32 v3.3");
            check(OmniData.grabCap(85) == 5 && OmniData.grabCap(100) == 7,
                    "normal grab cap 5/7 v3.3");
            // Battle HP vs bosses (v3.3.0)
            OmniData boss = new OmniData();
            boss.powerId = "stormborn";
            check(boss.maxHealth(true) == 62f, "awakened Battle base 62 HP compressed");
            check(boss.maxHealth(false) == 20f, "awakened Normal stays 20 HP base");
            boss.peakLevel = 30; boss.mastery.put("stormborn", new int[]{50, 0});
            check(Math.abs(boss.maxHealth(true) - 66.4f) < 0.01f,
                    "Lv30 M50 Battle 66.4 HP: " + boss.maxHealth(true));
            boss.peakLevel = 50; boss.mastery.put("stormborn", new int[]{100, 0});
            check(boss.maxHealth(true) == 70f, "Lv50 M100 Battle 70 HP no health stat");
            boss.statHealth = 40;
            check(Math.abs(boss.maxHealth(true) - 99.5f) < 0.01f,
                    "Battle HP max 99.5 with health stat");
            // Gradual heal (v3.3.0): 4s HoT, total unchanged
            check(OmniData.HEAL_HOT_TICKS == 80, "heal HoT 80 ticks = 4s");
            check(OmniData.healAmount(50) == 12f, "heal total halved 12 at Lv50");
            // Void impact crater bigger, rock ult still biggest
            check(com.omni.power.UltDestruction.VOID_IMPACT.rx() == 3.4
                    && com.omni.power.UltDestruction.VOID_MASS.rx() == 4.2
                    && com.omni.power.UltDestruction.METEOR.rx()
                            > com.omni.power.UltDestruction.VOID_MASS.rx(),
                    "void crater up, Meteor Fist still most destructive");
            check(OmniData.boulderMaxHardness(60) >= 3f
                    && OmniData.boulderMaxHardness(100) < 50f,
                    "boulder rips deepslate, never obsidian");
            check("8:00".equals(OmniData.formatCooldown(9600)),
                    "cooldown formats 8:00");
        }
        // Warden balance sanity
        {
            check(Powers.byId("warden") != null, "warden power registered");
            float tot85 = OmniData.masteryScale(85) * OmniData.passiveDamageMul(85);
            float tot100 = OmniData.masteryScale(100) * OmniData.passiveDamageMul(100);
            check(5.5f * tot85 >= 7f && 5.5f * tot100 <= 12f, "warden punch 8-11, not vanilla 30");
            check(6f * tot85 >= 9f && 6f * tot100 <= 14f, "sonic boom 10-13 piercing");
            OmniData wd = new OmniData();
            wd.wardenWeaknessEnd = 99999L;
            OmniData wd2 = new OmniData(); wd2.deserializeNBT(wd.serializeNBT());
            check(wd2.wardenWeaknessEnd == 99999L, "warden weakness persists");
        }
        // ---- v2.3.0: blink range/mark, punch reach/pose ----
        {
            check(com.omni.power.BlinkMark.blinkRange(0) == 18.0,
                    "blink range M0 = 18 (was flat 11)");
            check(com.omni.power.BlinkMark.blinkRange(50) == 25.0,
                    "blink range M50 = 25");
            check(com.omni.power.BlinkMark.blinkRange(100) == 32.0,
                    "blink range M100 = 32");
            check(com.omni.power.BlinkMark.blinkRange(-5) == 18.0
                    && com.omni.power.BlinkMark.blinkRange(999) == 32.0,
                    "blink range clamped");
            check(com.omni.power.BlinkMark.MARK_TICKS == 30 * 20,
                    "blink mark lasts 30s");
            check(com.omni.power.BlinkMark.BRING_COST
                    > com.omni.power.BlinkMark.MARK_COST,
                    "bringing a marked target costs extra");
            // Punch reach is melee, not ranged
            check(com.omni.power.WardenForm.PUNCH_FRONT_BATTLE
                    + com.omni.power.WardenForm.PUNCH_RADIUS_BATTLE <= 3.5,
                    "battle punch max reach 3.5 blocks");
            check(com.omni.power.WardenForm.PUNCH_FRONT_NORMAL
                    + com.omni.power.WardenForm.PUNCH_RADIUS_NORMAL <= 3.0,
                    "normal punch max reach 3.0 blocks");
            // Punch pose: pulls BACK, slams FORWARD, recovers
            var windup = com.omni.power.CastPose.at(
                    com.omni.power.CastType.PUNCH, 4f);
            check(windup.rightX() > 0.4f && windup.rightX() <= 0.61f, "punch windup pulled back within human limit");
            var extended = com.omni.power.CastPose.at(
                    com.omni.power.CastType.PUNCH, 6f);
            check(extended.rightX() < -1.5f && extended.blend() > 0.9f,
                    "punch arm fully extended forward at hit tick");
            check(extended.leftArmUsed() && extended.leftX() >= 0.29f && extended.leftX() <= 0.56f,
                    "punch left arm counter-pulls");
            var recovered = com.omni.power.CastPose.at(
                    com.omni.power.CastType.PUNCH, 17.9f);
            check(Math.abs(recovered.rightX()) < 0.15f,
                    "punch recovers to sides");
        }
        {
            // Sculk Sense sonar (v2.4.0 blind navigation)
            var sense = com.omni.power.SculkSense.class;
            check(com.omni.power.SculkSense.pulseRadius(0) == 0
                    && com.omni.power.SculkSense.pulseRadius(24) == 12.0
                    && com.omni.power.SculkSense.pulseRadius(999) == 12.0,
                    "sonar pulse reaches 12 blocks");
            check(com.omni.power.SculkSense.blockAlpha(13, 30) == 0f,
                    "sonar nothing beyond radius");
            check(com.omni.power.SculkSense.blockAlpha(8, 2) == 0f,
                    "sonar block invisible before wavefront passes");
            check(com.omni.power.SculkSense.blockAlpha(6, 12) > 0.8f,
                    "sonar bright as wavefront passes");
            check(com.omni.power.SculkSense.blockAlpha(6, 40)
                    < com.omni.power.SculkSense.blockAlpha(6, 16),
                    "sonar fades after pass");
            check(com.omni.power.SculkSense.blockAlpha(6, 39) >= 0.13f,
                    "sonar faint room memory between pulses");
            check(com.omni.power.SculkSense.blockAlpha(1.0, 0) > 0.8f
                    && com.omni.power.SculkSense.blockAlpha(3.4, 0) > 0.55f,
                    "wall in face always strong, even pre-pulse");
            check(com.omni.power.SculkSense.isOffScreen(170, 0)
                    && com.omni.power.SculkSense.isOffScreen(-90, 0)
                    && !com.omni.power.SculkSense.isOffScreen(10, 5),
                    "direction marker only off-screen/behind");
            check(com.omni.power.SculkSense.distancePips(3) == 3
                    && com.omni.power.SculkSense.distancePips(10) == 2
                    && com.omni.power.SculkSense.distancePips(20) == 1,
                    "marker distance pips 3/2/1");
            double[] ahead = com.omni.power.SculkSense.markerOffset(0, 0);
            double[] right = com.omni.power.SculkSense.markerOffset(90, 0);
            double[] behind = com.omni.power.SculkSense.markerOffset(180, 0);
            check(ahead[1] < -0.9 && right[0] > 0.9 && behind[1] > 0.9,
                    "marker ahead=top right=right behind=bottom");
            check(com.omni.power.SculkSense.vibrationAlpha(8, 2, 14, 1.0) == 0f,
                    "vibration dark before wave arrives");
            check(com.omni.power.SculkSense.vibrationAlpha(7, 5, 14, 1.0) > 0.85f,
                    "sonic pulse bright as wave passes");
            check(com.omni.power.SculkSense.vibrationAlpha(7, 40, 14, 1.0)
                    < com.omni.power.SculkSense.vibrationAlpha(7, 10, 14, 1.0),
                    "vibration lighting fades");
            check(com.omni.power.SculkSense.vibrationAlpha(15, 20, 14, 1.0) == 0f
                    && com.omni.power.SculkSense.vibrationAlpha(3, 20, 6, 0.9) > 0f,
                    "walk radius smaller than sonic pulse");
            check(com.omni.power.SculkSense.SONIC_COOLDOWN_TICKS == 60,
                    "sonic pulse 3s cooldown");
            check(com.omni.power.SculkSense.MAX_BLOCKS <= 1200
                    && com.omni.power.SculkSense.MAX_MARKERS <= 8,
                    "sculk sense caps are server/laptop friendly");
        }
        {
            // v2.7.0 Meteor Call maths (wings deleted)
            var mc = com.omni.power.MeteorCall.class;
            check(com.omni.power.MeteorCall.centerDamage(35, false) >= 10f
                    && com.omni.power.MeteorCall.centerDamage(35, false) <= 12f,
                    "meteor centre ~11 at unlock M35");
            check(com.omni.power.MeteorCall.centerDamage(100, false) == 14f,
                    "meteor centre 14 at M100, no one-shot");
            check(com.omni.power.MeteorCall.centerDamage(100, true) < 20f,
                    "big sneak meteor under full HP");
            check(com.omni.power.MeteorCall.radius(100, false) > com.omni.power.MeteorCall.radius(35, false)
                    && com.omni.power.MeteorCall.radius(35, true) > com.omni.power.MeteorCall.radius(35, false),
                    "meteor radius grows with mastery, sneak bigger");
            double mr = com.omni.power.MeteorCall.radius(60, false);
            check(com.omni.power.MeteorCall.damageAt(60, false, 0) > com.omni.power.MeteorCall.damageAt(60, false, mr * 0.9)
                    && com.omni.power.MeteorCall.damageAt(60, false, mr) == 0f
                    && com.omni.power.MeteorCall.damageAt(60, false, mr * 0.99) > 0f,
                    "meteor damage falls off to edge, zero outside");
            check(com.omni.power.MeteorCall.cooldownTicks(false) == 18 * 20
                    && com.omni.power.MeteorCall.cooldownTicks(true) == 26 * 20,
                    "meteor cooldown 18s / sneak 26s");
            check(com.omni.power.MeteorCall.delayTicks(false) == 24
                    && com.omni.power.MeteorCall.delayTicks(true) > com.omni.power.MeteorCall.delayTicks(false),
                    "meteor warning delay 1.2s, sneak slower");
            var start = new net.minecraft.world.phys.Vec3(0, 30, 0);
            var tgt = new net.minecraft.world.phys.Vec3(10, 0, 0);
            check(com.omni.power.MeteorCall.fallPos(start, tgt, 0).equals(start)
                    && com.omni.power.MeteorCall.fallPos(start, tgt, 1).equals(tgt)
                    && com.omni.power.MeteorCall.fallPos(start, tgt, 0.5).y > 15,
                    "meteor fall accelerates (ease-in)");
            var ember = Powers.byId("emberheart");
            check(ember.abilities().get(2).name().equals("Meteor Call")
                    && ember.abilities().get(2).unlockMastery() == 35
                    && ember.abilities().get(2).violent(),
                    "Emberheart slot3 = Meteor Call M35 violent");
            boolean anyWings = Powers.all().stream().flatMap(p -> p.abilities().stream())
                    .anyMatch(a -> a.name().toLowerCase().contains("wing"));
            check(!anyWings, "no wing ability anywhere");
        }
        {
            // v2.8.0 rare Awakening: pity table pinned
            double[] expect = {0.03, 0.06, 0.10, 0.15, 0.22, 0.30, 0.40, 0.50};
            boolean pity = true;
            for (int i = 0; i < expect.length; i++) {
                pity &= Math.abs(com.omni.power.Awakening
                        .chanceForAttempt(i) - expect[i]) < 1e-9;
            }
            check(pity, "awakening pity 3/6/10/15/22/30/40/50%");
            check(com.omni.power.Awakening.chanceForAttempt(99) == 0.50
                    && com.omni.power.Awakening.chanceForAttempt(-3) == 0.03,
                    "awakening chance caps 50%, floors 3%");
            check(com.omni.power.Awakening.COOLDOWN_TICKS == 10L * 60 * 20,
                    "awakening cooldown 10 minutes");
            // Threshold crossing + anti-farm predicate
            var A = com.omni.power.Awakening.class;
            check(com.omni.power.Awakening.shouldRoll(false, true, 1000, 0, 10f, 4f),
                    "crossing to 2 hearts rolls");
            check(!com.omni.power.Awakening.shouldRoll(false, true, 1000, 0, 4f, 2f),
                    "already below threshold: no re-roll");
            check(!com.omni.power.Awakening.shouldRoll(false, true, 1000, 0, 10f, 5f),
                    "not near death: no roll");
            check(!com.omni.power.Awakening.shouldRoll(true, true, 1000, 0, 10f, 2f),
                    "has Main Power: no roll");
            check(!com.omni.power.Awakening.shouldRoll(false, false, 1000, 0, 10f, 2f),
                    "not re-armed (must heal above 6 HP): no roll");
            check(!com.omni.power.Awakening.shouldRoll(false, true, 1000, 2000, 10f, 2f),
                    "cooldown running: no roll");
            check(com.omni.power.Awakening.shouldRearm(false, 7f)
                    && !com.omni.power.Awakening.shouldRearm(false, 6f)
                    && !com.omni.power.Awakening.shouldRearm(true, 20f),
                    "re-arm only when healed above 6 HP");
            // Cause decides power
            check(com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.FIRE, 0).equals("emberheart")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.LIGHTNING, 0).equals("stormborn")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.PHANTOM, 0).equals("stormborn")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.STORM_CONTEXT, 0).equals("stormborn")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.FALL, 0).equals("voidwalker")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.VOID, 0).equals("voidwalker")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.ENDER, 0).equals("voidwalker")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.EXPLOSION, 0).equals("stonefist")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.CRUSH, 0).equals("stonefist")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.GOLEM, 0).equals("stonefist")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.WARDEN, 0).equals("warden")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.DEEP_DARK, 0).equals("warden")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.FREEZE, 0).equals("frost")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.POISON, 0).equals("wood")
                    && com.omni.power.Awakening.powerForCause(
                    com.omni.power.Awakening.Cause.SOUL, 0).equals("spectral"),
                    "cause mapping fire/lightning/fall/explosion/warden/freeze/poison/soul");
            // Generic: weighted among 5 starters, never Warden
            java.util.Set<String> generic = new java.util.HashSet<>();
            for (double roll = 0; roll < 1.0; roll += 0.01) {
                generic.add(com.omni.power.Awakening.powerForCause(
                        com.omni.power.Awakening.Cause.GENERIC, roll));
            }
            check(generic.size() == 7 && !generic.contains("warden")
                    && generic.contains("frost") && generic.contains("wood")
                    && generic.contains("spectral"),
                    "generic cause = 7 starters incl spectral, never warden");
            // Silent fail is structural: the fail branch in
            // ModEvents must contain no message/sound/particle/
            // sync call. Pinned by source scan in the build log;
            // here: attempts/cooldown/armed persist in NBT.
            OmniData aw = new OmniData();
            aw.awakeningAttempts = 3;
            aw.awakeningCooldownEnd = 123456L;
            aw.awakeningArmed = false;
            aw.awakeningForceNext = true;
            OmniData aw2 = new OmniData();
            aw2.deserializeNBT(aw.serializeNBT());
            check(aw2.awakeningAttempts == 3
                    && aw2.awakeningCooldownEnd == 123456L
                    && !aw2.awakeningArmed && aw2.awakeningForceNext,
                    "awakening state persists in NBT");
            OmniData legacy = new OmniData();
            legacy.deserializeNBT(new CompoundTag());
            check(legacy.awakeningArmed && legacy.awakeningAttempts == 0,
                    "legacy save starts armed, 0 attempts");
        }
        // Ult destruction hardness scaling (v2.8.0)
        check(com.omni.power.UltDestruction.maxHardnessAt(0, 4) > 5,
                "ult centre breaks iron");
        check(com.omni.power.UltDestruction.maxHardnessAt(3, 4) > 1.5,
                "ult mid breaks stone");
        check(com.omni.power.UltDestruction.maxHardnessAt(4, 4) < 1.5
                && com.omni.power.UltDestruction.maxHardnessAt(4, 4) >= 0.5,
                "ult edge soft only, breaks dirt");
        check(com.omni.power.UltDestruction.maxHardnessAt(1, 4)
                > com.omni.power.UltDestruction.maxHardnessAt(3, 4),
                "ult hardness falls with distance");
        // Per-move cast poses (v2.8.0): distinct + eased ends
        for (com.omni.power.CastType t : com.omni.power.CastType.values()) {
            check(com.omni.power.CastPose.at(t, 0).blend() == 0
                    && com.omni.power.CastPose.at(t, t.durationTicks).blend() == 0,
                    "pose " + t + " fades in/out, no snap");
            float mid = com.omni.power.CastPose.at(t, t.durationTicks / 2f).blend();
            check(mid > 0.5f, "pose " + t + " visible mid-cast");
        }
        check(com.omni.power.CastPose.at(com.omni.power.CastType.POINT, 5).rightX() < -1.4f,
                "POINT arm forward");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.SPREAD, 13).rightZ() < -0.95f,
                "SPREAD arms wide");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.SKY, 9).rightX() < -2.8f,
                "SKY arm straight up");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.ROAR, 9).rightX() < -0.6f,
                "ROAR arms forward claws, never back");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.PULL, 9).rightX()
                > com.omni.power.CastPose.at(com.omni.power.CastType.PULL, 6).rightX(),
                "PULL yanks back");
        // Frost power (v2.9.0): moves, casts, balance, prison maths
        {
            Power frost = Powers.byId("frost");
            check(frost != null && frost.displayName().equals("WINTERFALL"),
                    "frost id, display WINTERFALL");
            String[] names = {"Frost Shard", "Ice Dash", "Glacial Prison",
                    "Ice Spikes", "Absolute Zero"};
            boolean namesOk = true;
            java.util.Set<com.omni.power.CastType> frostCasts =
                    new java.util.HashSet<>();
            for (int i = 0; i < 5; i++) {
                namesOk &= frost.abilities().get(i).name().equals(names[i]);
                frostCasts.add(frost.abilities().get(i).castType());
            }
            check(namesOk, "frost move names");
            check(frostCasts.size() == 5,
                    "frost 5 moves, 5 different cast poses: " + frostCasts);
            check(!frost.abilities().get(1).violent(),
                    "Ice Dash usable in Normal Mode");
            float m0 = com.omni.capability.OmniData.masteryScale(0);
            float m100 = com.omni.capability.OmniData.masteryScale(100)
                    * com.omni.capability.OmniData.passiveDamageMul(100);
            check(com.omni.power.impl.FrostPower.shardBaseDamage() * m0 == 2.5f, "Frost Shard 2.5 dmg at M0");
            float ult100 = com.omni.power.impl.FrostPower.ultBaseDamage() * m100;
            check(ult100 > 20f && ult100 < 32f,
                    "Absolute Zero ult AoE budget at M100: " + ult100);
            check(com.omni.power.impl.FrostPower.prisonTicks(true, 100) == 40
                    && com.omni.power.impl.FrostPower.prisonTicks(false, 35) == 80
                    && com.omni.power.impl.FrostPower.prisonTicks(false, 60) == 100,
                    "Glacial Prison player 2s / mob 4-5s");
            check(frost.color() == 0x4FC3FF, "frost ice-blue colour");
        }
        // LOGICAL ult destruction (v3.0.0): freeze shatter rules
        check(com.omni.power.UltDestruction.freezeShatters(0.2f, 0)
                && !com.omni.power.UltDestruction.freezeShatters(0.2f, 1),
                "leaves shatter in cracked pattern only");
        check(com.omni.power.UltDestruction.freezeShatters(0.5f, 3)
                && !com.omni.power.UltDestruction.freezeShatters(0.5f, 4),
                "dirt shatters only in cracked pattern");
        check(!com.omni.power.UltDestruction.freezeShatters(1.5f, 0)
                && !com.omni.power.UltDestruction.freezeShatters(2.0f, 0)
                && !com.omni.power.UltDestruction.freezeShatters(-1f, 0),
                "stone/wood/bedrock never shatter from cold alone");
        // v3.2.1 signature ult destruction shapes
        {
            var U = com.omni.power.UltDestruction.class;
            check(com.omni.power.UltDestruction.METEOR.rx()
                    > com.omni.power.UltDestruction.INFERNO.rx()
                    && com.omni.power.UltDestruction.METEOR.ry()
                    > com.omni.power.UltDestruction.INFERNO.ry()
                    && com.omni.power.UltDestruction.METEOR.cap()
                    > com.omni.power.UltDestruction.INFERNO.cap(),
                    "Meteor Fist is the most destructive terrain ult");
            check(com.omni.power.UltDestruction.METEOR.cap()
                    + com.omni.power.UltDestruction.METEOR_RING.cap()
                    <= com.omni.power.UltDestruction.METEOR_MAX_BLOCKS,
                    "meteor total cap bounded");
            check(com.omni.power.UltDestruction.TEMPEST_EXTRA.rx()
                    < com.omni.power.UltDestruction.VOID_IMPACT.rx()
                    && com.omni.power.UltDestruction.FROST_SPIKE.ry()
                    > com.omni.power.UltDestruction.FROST_SPIKE.rx()
                    && com.omni.power.UltDestruction.INFERNO.rx()
                    > com.omni.power.UltDestruction.INFERNO.ry() * 2,
                    "each ult shape distinct: strike/body/spike/bowl");
            check(com.omni.power.UltDestruction.fissureCell(8, 0)
                    && com.omni.power.UltDestruction.fissureCell(0, -9)
                    && !com.omni.power.UltDestruction.fissureCell(2, 0)
                    && !com.omni.power.UltDestruction.fissureCell(8, 4)
                    && !com.omni.power.UltDestruction.fissureCell(14, 0),
                    "fissures: 8 spokes, outside core, bounded reach");
            int fiss = 0;
            for (int dx = -11; dx <= 11; dx++)
                for (int dz = -11; dz <= 11; dz++)
                    if (com.omni.power.UltDestruction.fissureCell(dx, dz)) fiss++;
            check(fiss > 40 && fiss < 160, "fissure cell count sane: " + fiss);
        }
        // Wood power (v3.0.0): moves, casts, balance, passive maths
        {
            Power wood = Powers.byId("wood");
            check(wood != null && wood.displayName().equals("HEARTWOOD"),
                    "wood id, display HEARTWOOD");
            String[] names = {"Wood Whip", "Root Trap", "Poison Bloom",
                    "Wood Build", "Giant Tree"};
            boolean namesOk = true;
            java.util.Set<com.omni.power.CastType> woodCasts =
                    new java.util.HashSet<>();
            for (int i = 0; i < 5; i++) {
                namesOk &= wood.abilities().get(i).name().equals(names[i]);
                woodCasts.add(wood.abilities().get(i).castType());
            }
            check(namesOk, "wood move names");
            check(woodCasts.size() == 5,
                    "wood 5 moves, 5 different cast poses: " + woodCasts);
            check(!wood.abilities().get(3).violent(),
                    "Wood Build usable in Normal Mode");
            float m0 = com.omni.capability.OmniData.masteryScale(0);
            float m100 = com.omni.capability.OmniData.masteryScale(100)
                    * com.omni.capability.OmniData.passiveDamageMul(100);
            check(com.omni.power.impl.WoodPower.whipBaseDamage() * m0 == 2.5f, "Wood Whip 2.5 dmg at M0");
            float ult100 = com.omni.power.impl.WoodPower.ultBaseDamage() * m100;
            check(ult100 > 18f && ult100 < 32f,
                    "Giant Tree ult AoE budget at M100: " + ult100);
            check(com.omni.power.impl.WoodPower.rootTicks(true, 100) == 50
                    && com.omni.power.impl.WoodPower.rootTicks(false, 15) == 90,
                    "Root Trap player 2.5s / mob 4.5s");
            check(com.omni.power.impl.WoodPower.forestHealPerCheck(0) == 0.5f
                    && com.omni.power.impl.WoodPower.forestHealPerCheck(70) == 1.0f,
                    "forest heal slow: 0.5HP/2s, 1HP/2s at M70");
            check(Powers.all().size() == 8, "8 powers registered");
            // 7 ults, 7 distinct cast poses
            java.util.Set<com.omni.power.CastType> ultCasts =
                    new java.util.HashSet<>();
            for (Power pw : Powers.all()) {
                ultCasts.add(pw.abilities().get(4).castType());
            }
            check(ultCasts.size() >= 7,
                    "8 ults, varied cast poses: " + ultCasts);
        }
        // Storm recolour (v2.9.0): electric blue, not yellow
        check(Powers.byId("stormborn").color() == 0x2EA6FF,
                "storm colour electric blue");
        check(com.omni.power.StormCharge.signalStrength() == 15,
                "storm connection emits redstone 15");
        check(com.omni.power.StormCharge.chunkMin(0) == 0
                && com.omni.power.StormCharge.chunkMin(15) == 0
                && com.omni.power.StormCharge.chunkMin(16) == 16
                && com.omni.power.StormCharge.chunkMin(-1) == -16
                && com.omni.power.StormCharge.chunkMin(-17) == -32,
                "storm zone is the clicked 1 chunk (16x16)");
        check(com.omni.power.DoubleSneak.isDouble(100, 108)
                && com.omni.power.DoubleSneak.isDouble(100, 112)
                && !com.omni.power.DoubleSneak.isDouble(100, 113)
                && !com.omni.power.DoubleSneak.isDouble(-1, 100)
                && !com.omni.power.DoubleSneak.isDouble(100, 100),
                "double-sneak: two taps within 12 ticks");
        check(com.omni.power.EarthSink.isEarthName("minecraft:dirt")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:grass_block")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:stone")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:deepslate")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:sand")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:diamond_ore")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:deepslate_diamond_ore")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:ancient_debris")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:bedrock")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:obsidian")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:chest")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:spawner")
                && !com.omni.power.EarthSink.isEarthName(
                        "minecraft:nether_portal"),
                "earth sink: plain earth yes, ores/valuables never");
        // v3.0.1 owner fix: crafted base blocks must NOT sink.
        String[] crafted = {"minecraft:stone_bricks",
                "minecraft:cobblestone",
                "minecraft:mossy_cobblestone",
                "minecraft:cobbled_deepslate",
                "minecraft:sandstone", "minecraft:red_sandstone",
                "minecraft:terracotta", "minecraft:white_terracotta",
                "minecraft:red_terracotta", "minecraft:farmland",
                "minecraft:dirt_path", "minecraft:packed_mud",
                "minecraft:mud_bricks", "minecraft:bricks",
                "minecraft:oak_planks", "minecraft:glass"};
        boolean craftedSafe = true;
        for (String id : crafted) {
            craftedSafe &= !com.omni.power.EarthSink
                    .isEarthName(id);
        }
        check(craftedSafe,
                "earth sink v3.0.1: crafted base blocks stay");
        check(com.omni.power.EarthSink.isEarthName(
                        "minecraft:gravel")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:clay")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:mud")
                && com.omni.power.EarthSink.isEarthName(
                        "minecraft:granite"),
                "earth sink v3.0.1: natural terrain still sinks");
        check(com.omni.power.EarthSink.offsets(2).size() >= 25
                && com.omni.power.EarthSink.offsets(2).size()
                        <= com.omni.power.EarthSink.MAX_BLOCKS
                && com.omni.power.EarthSink.STAMINA_COST > 0
                && com.omni.power.EarthSink.COOLDOWN_TICKS >= 20,
                "earth sink small radius + stamina + cooldown");
        check(com.omni.power.EarthSink.RESTORE_TICKS >= 60
                && com.omni.power.EarthSink.RESTORE_TICKS <= 200
                && com.omni.power.EarthSink.MAX_RESTORE_DELAYS >= 3,
                "earth sink temporary: restores, occupied delays");
        // v3.0.2 earth travel shapes.
        check(com.omni.power.EarthSink.modeForPitch(60f)
                        == com.omni.power.EarthSink.Mode.PIT
                && com.omni.power.EarthSink.modeForPitch(0f)
                        == com.omni.power.EarthSink.Mode.TUNNEL
                && com.omni.power.EarthSink.modeForPitch(-30f)
                        == com.omni.power.EarthSink.Mode.TUNNEL
                && com.omni.power.EarthSink.modeForPitch(-80f)
                        == com.omni.power.EarthSink.Mode.SHAFT_UP,
                "earth travel: pitch picks pit/tunnel/shaft");
        var flat = com.omni.power.EarthSink
                .tunnelOffsets(1, 0, 0.0);
        int flatMaxY = flat.stream().mapToInt(o -> o[1])
                .max().orElse(99);
        int flatMinY = flat.stream().mapToInt(o -> o[1])
                .min().orElse(-99);
        int flatMaxX = flat.stream().mapToInt(o -> o[0])
                .max().orElse(99);
        check(flat.size() == 45 && flatMinY == 0
                && flatMaxY == 2 && flatMaxX == 5,
                "earth tunnel: 5 long, 3 wide, 3 high, floor kept");
        var up = com.omni.power.EarthSink.tunnelOffsets(1, 0,
                com.omni.power.EarthSink.slopeForPitch(-45f));
        int upMaxY = up.stream().mapToInt(o -> o[1])
                .max().orElse(0);
        var down = com.omni.power.EarthSink.tunnelOffsets(0, 1,
                com.omni.power.EarthSink.slopeForPitch(30f));
        int downMinY = down.stream().mapToInt(o -> o[1])
                .min().orElse(0);
        check(upMaxY >= 5 && downMinY <= -2
                && com.omni.power.EarthSink
                        .TUNNEL_RESTORE_TICKS > com.omni.power
                        .EarthSink.RESTORE_TICKS,
                "earth tunnel: up-forward stairs out, down descends");
        check(Powers.byId("stonefist").passiveDescription()
                        .toLowerCase().contains("sneak+jump"),
                "K passives document earth sink controls");
        check(Powers.byId("stormborn").passiveDescription()
                        .toLowerCase().contains("double-sneak")
                && Powers.byId("emberheart").passiveDescription()
                        .toLowerCase().contains("double-sneak"),
                "K passives document double-sneak controls");
        // v3.1.0 connection passives
        var cp = com.omni.power.ConnectionPassives.class;
        check(com.omni.power.ConnectionPassives.isDark(7)
                && !com.omni.power.ConnectionPassives.isDark(8),
                "unseen darkness light<=7");
        check(com.omni.power.ConnectionPassives
                        .shouldLoseTarget(10, false)
                && !com.omni.power.ConnectionPassives
                        .shouldLoseTarget(10, true)
                && !com.omni.power.ConnectionPassives
                        .shouldLoseTarget(3, false),
                "unseen lose target unless hit recently/close");
        check(com.omni.power.ConnectionPassives.voidFallDamage(10f) == 5f,
                "void fall damage halved");
        int disc = 0;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                if (com.omni.power.ConnectionPassives.inFrostDisc(dx, dz)) disc++;
        check(disc == 21, "frostwalker disc 21 blocks");
        check(com.omni.power.ConnectionPassives.VIBRATION_RADIUS == 16.0
                && com.omni.power.ConnectionPassives.VIBRATION_COOLDOWN == 60,
                "vibration sense radius16 cd3s");
        check(Powers.byId("frost").passiveDescription().contains("FROSTWALKER")
                && Powers.byId("voidwalker").passiveDescription().contains("UNSEEN")
                && Powers.byId("warden").passiveDescription().contains("VIBRATION"),
                "K passives document v3.1 controls");
        // v3.1.0 mastery rebalance
        check(com.omni.power.MasteryXp.totalTo(15) == 560
                && com.omni.power.MasteryXp.totalTo(35) == 2640
                && com.omni.power.MasteryXp.totalTo(60) == 7945
                && com.omni.power.MasteryXp.totalTo(85) == 16985
                && com.omni.power.MasteryXp.totalTo(100) == 24525,
                "mastery curve totals M85 16985 M100 24525");
        check(com.omni.power.MasteryXp.killXp(4, false, false) == 6
                && com.omni.power.MasteryXp.killXp(20, false, false) == 12
                && com.omni.power.MasteryXp.killXp(26, false, false) == 25
                && com.omni.power.MasteryXp.killXp(100, false, false) == 60
                && com.omni.power.MasteryXp.killXp(500, true, false) == 500
                && com.omni.power.MasteryXp.killXp(20, false, true) == 40,
                "kill XP scales weak6 normal12 strong25 elite60 boss500");
        int castXp = 0;
        for (int i = 0; i < 20; i++)
            castXp += com.omni.power.MasteryXp.hitXp(i);
        check(castXp == com.omni.power.MasteryXp.MAX_HIT_XP_PER_CAST,
                "ability hit XP capped 7 per cast (AoE anti-farm)");
        check(!com.omni.power.MasteryXp.canSurviveXp(50, 0)
                && com.omni.power.MasteryXp.canSurviveXp(100, 0)
                && !com.omni.power.MasteryXp.canPassiveXp(600, 0)
                && com.omni.power.MasteryXp.canPassiveXp(1200, 0),
                "survive 5s + passive 60s XP cooldowns");
        // v3.1.0 config / protections
        check(com.omni.OmniConfig.DEF_SPAWN_PROTECTION == 0
                && com.omni.OmniConfig.DEF_PVP_SCALE == 0.60
                && com.omni.OmniConfig.DEF_AWAKENING_BASE == 0.03
                && com.omni.OmniConfig.DEF_AWAKENING_PITY_CAP == 0.50
                && com.omni.OmniConfig.DEF_MASTERY_RATE == 1.0
                && com.omni.OmniConfig.DEF_PARTICLE_CAP == 1800,
                "config defaults = balanced values");
        check(com.omni.OmniConfig.inSpawnProtection(10, 10, 0, 0, 64)
                && !com.omni.OmniConfig.inSpawnProtection(100, 0, 0, 0, 64)
                && !com.omni.OmniConfig.inSpawnProtection(0, 0, 0, 0, 0),
                "spawn protection opt-in radius works, default 0=off everywhere incl. spawn point");
        check(com.omni.OmniConfig.pvpDamage(10f, 0.6) == 6f,
                "pvp ability damage 60%");
        check(Math.abs(com.omni.power.Awakening.chanceForAttempt(0)
                        - 0.03) < 1e-9
                && Math.abs(com.omni.power.Awakening.chanceForAttempt(99)
                        - 0.50) < 1e-9,
                "awakening config defaults keep 3%->50% table");
        // v3.2.0 studio animation clips
        check(com.omni.power.AnimClips.count() == 47,
                "anim clips 40 moves + transform/awakening/throw/catch, NO heal clip v3.6.1: "
                        + com.omni.power.AnimClips.count());
        var throwWindup = com.omni.power.CastPose.at(
                com.omni.power.CastType.THROW, 5f);
        var throwRelease = com.omni.power.CastPose.at(
                com.omni.power.CastType.THROW, 8f);
        check(throwWindup.rightX() > 0.3f && throwWindup.rightX() <= 0.56f
                && !throwWindup.leftArmUsed()
                && throwRelease.rightX() < -1.4f
                && !throwRelease.leftArmUsed(),
                "THROW right-arm only: windup back, release forward");
        var catchExtend = com.omni.power.CastPose.at(
                com.omni.power.CastType.CATCH, 4f);
        var catchPull = com.omni.power.CastPose.at(
                com.omni.power.CastType.CATCH, 10f);
        check(catchExtend.rightX() < -1.3f
                && catchPull.rightX() > -0.9f
                && !catchExtend.leftArmUsed(),
                "CATCH right-arm extend, grab, pull to chest");
        var clipSet = new java.util.HashSet<String>();
        for (var c : com.omni.power.AnimClips.all())
            clipSet.add(c.type() + ":" + c.amp() + ":" + c.twist()
                    + ":" + c.crouch() + ":" + c.lean());
        check(clipSet.size() >= 30, "anim clips distinct per move");
        for (var power : Powers.all())
            for (var ab : power.abilities())
                check(com.omni.power.AnimClips.forMove(ab.name(),
                        ab.castType()).move().equals(ab.name()),
                        "clip for " + ab.name());
        var ultClip = com.omni.power.AnimClips.forMove(
                "Inferno Nova", com.omni.power.CastType.SPREAD);
        var midPose = com.omni.power.CastPose.fullBody(ultClip, 11f);
        var endPose = com.omni.power.CastPose.fullBody(ultClip, 21.9f);
        check(midPose.crouch() > 0.05f && midPose.blend() > 0.5f,
                "full-body pose: crouch+blend mid-ult");
        check(endPose.blend() < 0.2f,
                "full-body pose recovers at end (no snap)");
        // v3.5.0 Thunder Weapon Throw (held item, no Mjolnir)
        var storm = Powers.byId("stormborn");
        check(storm.abilities().get(0).name().equals("Lightning Strike"),
                "slot1 Lightning Strike unchanged");
        check(storm.abilities().get(1).name().equals("Thunder Weapon Throw")
                && storm.abilities().get(1).unlockMastery() == 15
                && storm.abilities().get(1).violent(),
                "slot2 Thunder Weapon Throw at mastery 15");
        check(com.omni.power.ThunderWeapon.canSmashHardness(50f, false, false)
                && com.omni.power.ThunderWeapon.canSmashHardness(1.5f, true, false)
                && !com.omni.power.ThunderWeapon.canSmashHardness(-1f, false, false),
                "FULL destruction: obsidian+containers smash, hardness<0 stays");
        check(com.omni.power.ThunderWeapon.MAX_SMASH_PER_THROW == 420
                && com.omni.power.ThunderWeapon.THROW_DAMAGE > 5f
                && com.omni.power.ThunderWeapon.THROW_DAMAGE < 10f
                && com.omni.power.ThunderWeapon.DURABILITY_COST == 2,
                "thunder smash cap, balanced dmg, small durability cost");
        // No Mjolnir anywhere in ability lists
        boolean anyMjolnir = false;
        for (var pw : Powers.all()) {
            for (var ab : pw.abilities()) {
                if (ab.name().toLowerCase().contains("mjolnir")) anyMjolnir = true;
            }
        }
        check(!anyMjolnir, "no Mjolnir ability remains");
        // Ember slot1 Fireball
        check(Powers.byId("emberheart").abilities().get(0).name()
                .equals("Fireball"), "ember slot1 is Fireball");
        // Spectral order: Spear, Chakrams, Hands, Crossbow, Hammer
        var spec = Powers.byId("spectral");
        check(spec.abilities().get(0).name().equals("Spectral Spear")
                && spec.abilities().get(1).name().equals("Chakrams")
                && spec.abilities().get(2).name().equals("Spectral Hands")
                && spec.abilities().get(2).unlockMastery() == 35
                && spec.abilities().get(3).name().equals("Spectral Crossbow")
                && spec.abilities().get(3).unlockMastery() == 60
                && spec.abilities().get(4).name().equals("Spectral Hammer"),
                "spectral slots Spear/Chakrams/Hands/Crossbow/Hammer");
        check(com.omni.power.SpectralArsenal.SPEAR_TICKS == 240
                && com.omni.power.SpectralArsenal.CHAKRAM_TICKS == 240
                && com.omni.power.SpectralArsenal.HANDS_TICKS == 280,
                "spear/chakram 12s, hands 14s durations");
        check(com.omni.power.SpectralArsenal.CROSSBOW_BOLTS == 5
                && com.omni.power.SpectralArsenal.crossbowCharge(0) == 0.2f
                && com.omni.power.SpectralArsenal.crossbowCharge(20) == 1f
                && com.omni.power.SpectralArsenal.crossbowCharge(999) == 1f
                && com.omni.power.SpectralArsenal.crossbowDamage(1f, 1f)
                        > com.omni.power.SpectralArsenal.crossbowDamage(0.2f, 1f) * 1.8f,
                "crossbow 5 bolts, charge scales damage, capped");
        // Wood vine one-hand alternation + occupied fallback
        check(com.omni.power.WoodWhip.chooseRightHand(true, true, false),
                "vine alternates: last left -> right");
        check(!com.omni.power.WoodWhip.chooseRightHand(true, true, true),
                "vine alternates: last right -> left");
        check(!com.omni.power.WoodWhip.chooseRightHand(false, true, false),
                "main hand busy -> vine from free left hand");
        check(com.omni.power.WoodWhip.chooseRightHand(true, false, true),
                "offhand busy -> vine from free right hand");
        check(!com.omni.power.WoodWhip.chooseRightHand(false, false, false),
                "both hands busy -> left hand (documented)");
        // Root Trap: miss = no stamina, hit = cost + drain
        var wood = com.omni.power.impl.WoodPower.class;
        check(com.omni.power.impl.WoodPower.rootStaminaKept(30f, 0) == 0f,
                "root trap miss keeps 0 stamina");
        check(com.omni.power.impl.WoodPower.rootStaminaKept(30f, 3) == 30f,
                "root trap hit keeps full cost");
        check(com.omni.power.impl.WoodPower.ROOT_MISS_COOLDOWN_TICKS == 40,
                "root trap miss cooldown 2s only");
        float drain = com.omni.power.impl.WoodPower.rootDrainPerPulse(2f, false);
        float bossDrain = com.omni.power.impl.WoodPower.rootDrainPerPulse(2f, true);
        check(drain > 0.8f && bossDrain < drain * 0.4f,
                "root drain pulses, boss reduced to 35%");
        float steal = com.omni.power.impl.WoodPower
                .rootLifestealPerPulse(2f, false, false, 0.6);
        float stealPvp = com.omni.power.impl.WoodPower
                .rootLifestealPerPulse(2f, false, true, 0.6);
        check(Math.abs(steal - drain * 0.5f) < 0.001f
                && stealPvp < steal,
                "root lifesteal 50% of drain, PvP scaled");
        check(com.omni.power.impl.WoodPower.ROOT_LIFESTEAL_CAP == 8f,
                "root lifesteal capped 8 HP per cast");
        // Wood Build pieces (permanent, double-sneak cycle)
        check(com.omni.power.WoodBuild.NAMES.length == 10
                && com.omni.power.WoodBuild.NAMES[0].equals("Block")
                && com.omni.power.WoodBuild.costOf(0) == 1f,
                "wood build single Block first in cycle, 1 stamina");
        check(com.omni.power.WoodBuild.cycle(0) == 1
                && com.omni.power.WoodBuild.cycle(9) == 0,
                "wood build cycle 10 pieces wraps");
        check(com.omni.power.WoodBuild.COST == 4f
                && com.omni.power.WoodBuild.DEFAULT_CAP == 256,
                "wood build permanent, cap 256, no despawn");
        var wb = Powers.byId("wood").abilities().get(3);
        check(wb.name().equals("Wood Build") && !wb.violent()
                && wb.unlockMastery() == 60,
                "slot4 Wood Build M60 non-violent (Wood Wall replaced)");
        check(Powers.byId("wood").abilities().get(2).name()
                .equals("Poison Bloom"),
                "slot3 Poison Bloom unchanged");
        // Cast lockout: hold = one cast, blocked = no stamina
        check(com.omni.capability.OmniData.castLockoutTicks(false, 20) == 20
                && com.omni.capability.OmniData.castLockoutTicks(false, 10) == 10
                && com.omni.capability.OmniData.castLockoutTicks(true, 12) == 7,
                "cast lockout = anim duration, Wood Build repeat 7t");
        // Wood Whip hold controls + bloom sneak cost maths
        check(com.omni.power.WoodWhip.GRAB_RANGE == 20
                && com.omni.power.WoodWhip.grappleRange(0) == 24
                && com.omni.power.WoodWhip.PLAYER_BREAK_FREE_TICKS == 50,
                "whip grab/grapple ranges, player break-free 2.5s");
        check(com.omni.power.WoodWhip.GRAPPLE_DRAIN_PER_SEC
                < com.omni.power.WoodWhip.GRAB_DRAIN_PER_SEC,
                "whip grapple swing drains low (2/s)");
        // Warden exit exhaustion table
        var W = com.omni.power.WardenForm.Exit.class;
        check(com.omni.power.WardenForm.weaknessSeconds(0,
                com.omni.power.WardenForm.Exit.VOLUNTARY) == 10
                && com.omni.power.WardenForm.weaknessSeconds(25,
                com.omni.power.WardenForm.Exit.VOLUNTARY) == 15
                && com.omni.power.WardenForm.weaknessSeconds(1000,
                com.omni.power.WardenForm.Exit.VOLUNTARY) == 60,
                "warden voluntary exhaustion 10+1/5s cap60");
        check(com.omni.power.WardenForm.weaknessSeconds(0,
                com.omni.power.WardenForm.Exit.FORCED) == 15
                && com.omni.power.WardenForm.weaknessSeconds(1000,
                com.omni.power.WardenForm.Exit.FORCED) == 90,
                "warden forced exhaustion x1.5 cap90");
        check(com.omni.power.WardenForm.weaknessSeconds(0,
                com.omni.power.WardenForm.Exit.DEATH_SAVE) == 90
                && com.omni.power.WardenForm.weaknessSeconds(1000,
                com.omni.power.WardenForm.Exit.DEATH_SAVE) == 120,
                "warden death-save exhaustion 90+ cap120");
        check(com.omni.power.WardenForm.weaknessAmp(30,
                com.omni.power.WardenForm.Exit.VOLUNTARY) == 0
                && com.omni.power.WardenForm.weaknessAmp(61,
                com.omni.power.WardenForm.Exit.VOLUNTARY) == 1
                && com.omni.power.WardenForm.weaknessAmp(0,
                com.omni.power.WardenForm.Exit.FORCED) == 1,
                "warden exhaustion Weakness I/II rules");
        // Stamina: regen lands EXACTLY on max, refund restores
        float st = 0f;
        for (int i = 0; i < 2000 && st < 100f; i++) {
            st = com.omni.capability.OmniData.regenTick(st, 100f, 4f);
        }
        check(st == 100f, "stamina regen 0 -> exactly 100/100");
        check(com.omni.capability.OmniData.regenTick(99.99f, 100f, 4f) == 100f
                && com.omni.capability.OmniData.regenTick(130f, 115f, 4f) == 115f,
                "stamina regen clamps at max (stat max too)");
        check(com.omni.capability.OmniData.refundedStamina(65f, 100f, 35f) == 100f
                && com.omni.capability.OmniData.refundedStamina(90f, 100f, 35f) == 100f
                && com.omni.capability.OmniData.refundedStamina(50f, 100f, 0f) == 50f,
                "failed cast refund restores stamina, capped");
        check(com.omni.capability.OmniData.cancelRefund(35f) == 17.5f
                && com.omni.capability.OmniData.cancelRefund(0f) == 0f,
                "boulder cancel refunds half, left-click throw free");
        // No backwards hands: every clip, every frame,
        // arm pitch/roll inside human joint limits.
        boolean jointsOk = true;
        for (var clip : com.omni.power.AnimClips.all()) {
            for (float age = 0; age <= 26; age += 0.5f) {
                var pose = com.omni.power.CastPose.fullBody(clip, age);
                if (pose.rightX() < com.omni.power.CastPose.ARM_X_MIN - 0.001f
                        || pose.rightX() > com.omni.power.CastPose.ARM_X_MAX + 0.001f
                        || pose.leftX() < com.omni.power.CastPose.ARM_X_MIN - 0.001f
                        || pose.leftX() > com.omni.power.CastPose.ARM_X_MAX + 0.001f
                        || Math.abs(pose.rightZ()) > com.omni.power.CastPose.ARM_Z_MAX + 0.001f
                        || Math.abs(pose.leftZ()) > com.omni.power.CastPose.ARM_Z_MAX + 0.001f) {
                    jointsOk = false;
                }
            }
        }
        check(jointsOk, "all clips: arms inside human joint limits, no backwards hands");
        check(com.omni.power.AnimClips.forMove("Transform",
                com.omni.power.CastType.ROAR).type()
                == com.omni.power.CastType.ROAR
                && com.omni.power.AnimClips.forMove("TransformBack",
                com.omni.power.CastType.BUFF).type()
                == com.omni.power.CastType.BUFF,
                "mode switch: battle=ROAR clip, normal=BUFF clip");
        check(com.omni.power.EmberFire.canIgniteGate(true, true, false)
                && !com.omni.power.EmberFire.canIgniteGate(false, true, false)
                && !com.omni.power.EmberFire.canIgniteGate(true, false, false)
                && !com.omni.power.EmberFire.canIgniteGate(true, true, true),
                "ember ignite gates: mobGriefing+config+spawn protection");
        check(com.omni.power.EmberFire.maxFires(2.6) >= 3
                && com.omni.power.EmberFire.maxFires(20) == 16,
                "ember ignite fire count capped");
                // v3.4.0 Spectral (8th power)
        check(Powers.byId("spectral") != null
                && Powers.byId("spectral").color() == 0xC9A7EB,
                "spectral registered, lilac");
        check(com.omni.power.SpectralArsenal.deflectChance(0) == 0.50
                && Math.abs(com.omni.power.SpectralArsenal.deflectChance(100) - 0.80) < 1e-9,
                "soul sword deflect 50% -> 80% by mastery");
        check(com.omni.power.SpectralArsenal.swordDurationTicks(0) == 400
                && com.omni.power.SpectralArsenal.swordDurationTicks(100) == 800,
                "soul sword duration 20s -> 40s by mastery");
        check(com.omni.power.SpectralArsenal.swordCooldownTicks(0) == 600
                && com.omni.power.SpectralArsenal.swordCooldownTicks(100) == 360,
                "soul sword cooldown 30s -> 18s by mastery");
        check(com.omni.power.UltDestruction.SPECTRAL.cap()
                < com.omni.power.UltDestruction.METEOR.cap()
                && com.omni.power.UltDestruction.SPECTRAL.rx()
                < com.omni.power.UltDestruction.METEOR.rx()
                && com.omni.power.UltDestruction.SPECTRAL.rx() == 5.0
                && com.omni.power.UltDestruction.SPECTRAL.ry() == 2.5
                && com.omni.power.UltDestruction.SPECTRAL.cap()
                        + com.omni.power.UltDestruction.SPECTRAL_FISSURE_CAP
                        < com.omni.power.UltDestruction.METEOR.cap()
                        + com.omni.power.UltDestruction.METEOR_RING.cap(),
                "spectral hammer r5/d2.5+fissures, total < Meteor Fist");
        check(com.omni.power.SpectralArsenal.punchHalf(0) == 1
                && com.omni.power.SpectralArsenal.punchHalf(32) == 2
                && com.omni.power.SpectralArsenal.chunkCap(0) == 27
                && com.omni.power.SpectralArsenal.chunkCap(40) == 40,
                "hands punch 3x3->5x5 Strength, chunk cap 27->40");
        // v3.6.0 Souls-like 6 stats + slot1 no cooldown
        {
            com.omni.capability.OmniData sd =
                    new com.omni.capability.OmniData();
            sd.statStrength = 40; sd.statDexterity = 40;
            check(Math.abs(sd.strengthBonusPct() - 40f) < 0.6f
                    && Math.abs(sd.dexSpeedPct() - 20f) < 0.3f
                    && Math.abs(sd.dexCooldownReductionPct() - 15f) < 0.3f,
                    "strength cap +40%, dex speed +20%, dex cooldown -15% at 40");
            check(sd.statValue(4) == 40 && sd.statValue(5) == 40
                    && sd.spentStatPoints() == 80
                    && com.omni.capability.OmniData.STAT_CAPS.length == 6,
                    "6 stats, strength/dex counted in spent points");
            check(com.omni.capability.OmniData.tierNextValue(0, 1.3f, 0.8f, 0.4f) == 1.3f
                    && com.omni.capability.OmniData.tierNextValue(20, 1.3f, 0.8f, 0.4f) == 0.8f
                    && com.omni.capability.OmniData.tierNextValue(35, 1.3f, 0.8f, 0.4f) == 0.4f
                    && com.omni.capability.OmniData.tierNextValue(40, 1.3f, 0.8f, 0.4f) == 0f,
                    "tier next-point values 20/35 soft caps, 40 max");
            boolean slot1NoCd = true, slot1Cost12 = true;
            for (com.omni.power.Power pw : Powers.all()) {
                com.omni.power.Ability a0 = pw.abilities().get(0);
                if (a0.cooldownTicks() != 0) slot1NoCd = false;
                if (a0.staminaCost() != 12f) slot1Cost12 = false;
            }
            check(slot1NoCd && Powers.all().size() == 8,
                    "slot1 NO cooldown all 8 powers");
            check(slot1Cost12, "slot1 stamina cost 12 (spam limiter)");
            check(com.omni.power.impl.WoodPower.rootStaminaKept(15f, 0) == 0f
                    && com.omni.power.impl.WoodPower.rootStaminaKept(15f, 3) == 15f
                    && com.omni.power.impl.WoodPower.rootTicks(true, 100) == 50,
                    "root trap: no grab no stamina, player duration shorter");
            check(!com.omni.OmniConfig.inSpawnProtection(0, 0, 0, 0,
                    com.omni.OmniConfig.DEF_SPAWN_PROTECTION),
                    "spawn point itself unprotected by default (ults work at spawn)");
        }
        // Wood Build permanent 9 pieces
        check(com.omni.power.WoodBuild.NAMES.length == 10
                && com.omni.power.WoodBuild.cycle(9) == 0
                && com.omni.power.WoodBuild.costOf(4) == 12f
                && com.omni.power.WoodBuild.costOf(8) == 2f,
                "wood build 10 pieces, cycle wraps, costs by size (double-sneak only, cast places instantly)");
        check(com.omni.power.WoodBuild.costOf(1) == 4f
                && com.omni.power.WoodBuild.costOf(9) == 5f
                && com.omni.power.WoodBuild.NAMES[4].equals("Roof")
                && com.omni.power.WoodBuild.NAMES[6].equals("Door"),
                "wood build piece names/costs (layout verified in-game)");
        check(com.omni.power.WoodWhip.grappleRange(0) == 24
                && com.omni.power.WoodWhip.grappleRange(50) == 32
                && com.omni.power.WoodWhip.grappleRange(100) == 40
                && com.omni.power.WoodWhip.GRAB_RANGE == 20
                && com.omni.power.WoodWhip.GRAPPLE_DRAIN_PER_SEC == 2f,
                "grapple range 24->32->40 mastery, grab 20, drain 2/s");
        check(com.omni.power.impl.WoodPower.ROOT_DRINK_HUNGER == 1
                && com.omni.power.impl.WoodPower.ROOT_DRINK_SATURATION == 0.5f,
                "root drink +1 hunger/2s, +0.5 saturation");
        check(Powers.byId("pyreheart").id().equals("emberheart")
                && Powers.byId("emberheart").displayName().equals("PYREHEART")
                && Powers.byId("tempest").id().equals("stormborn")
                && Powers.byId("storm") == null
                && Powers.byId("umbra").displayName().equals("UMBRA")
                && Powers.byId("titanfist").id().equals("stonefist")
                && Powers.byId("warden").displayName().equals("THE WARDEN")
                && Powers.byId("winterfall").id().equals("frost")
                && Powers.byId("heartwood").id().equals("wood")
                && Powers.byId("wood").displayName().equals("HEARTWOOD")
                && Powers.byId("soulforge").id().equals("spectral"),
                "power rename display + new names only, ids unchanged (old alias storm gone)");
        check(Math.abs(com.omni.capability.OmniData
                        .healRatePerSecond(0, 0, 1f) - 1.2f) < 0.01f
                && Math.abs(com.omni.capability.OmniData
                        .healRatePerSecond(50, 25, 1f) - 2.5f) < 0.01f
                && com.omni.capability.OmniData
                        .healRatePerSecond(100, 50, 1.4f) > 5f
                && com.omni.capability.OmniData
                        .healRatePerSecond(100, 50, 2f) == 5.5f,
                "heal rate M0 1.2, M50 2.5, M100/Lv50 ~5 HP/s cap 5.5");
        check(com.omni.power.AnimClips.all().stream()
                        .noneMatch(c -> c.move().equals("Heal")),
                "v3.6.1 heal has no pose clip (arms normal, particles only)");
        check(com.omni.power.Powers.byId("stormborn").abilities()
                        .get(1).cooldownTicks() == 80
                        && com.omni.power.ThunderWeapon.OUTBOUND_SPEED == 2.2
                        && com.omni.power.ThunderWeapon.RETURN_MAX_SPEED == 2.6
                        && com.omni.power.ThunderWeapon.rangeForMastery(0) == 32.0
                        && com.omni.power.ThunderWeapon.rangeForMastery(100) == 40.0,
                "v3.6.2 thunder cooldown 4s, outbound 2.2, return cap 2.6, range 32->40");
        double[] kbChicken = com.omni.power.ThunderWeapon.knockbackFor(4, 0.4, false, 1f, 0, false);
        double[] kbZombie = com.omni.power.ThunderWeapon.knockbackFor(20, 0.6, false, 1f, 0, false);
        double[] kbPlayer = com.omni.power.ThunderWeapon.knockbackFor(20, 0.6, true, 1f, 0, false);
        double[] kbGolem = com.omni.power.ThunderWeapon.knockbackFor(100, 1.4, false, 1f, 1.0, false);
        double[] kbBoss = com.omni.power.ThunderWeapon.knockbackFor(500, 0.9, false, 1f, 1.0, false);
        double[] kbStr = com.omni.power.ThunderWeapon.knockbackFor(20, 0.6, false, 1.4f, 0, false);
        double[] kbRet = com.omni.power.ThunderWeapon.knockbackFor(20, 0.6, false, 1f, 0, true);
        check(kbChicken[0] > kbZombie[0] * 2 && kbChicken[1] > kbZombie[1]
                        && kbPlayer[0] == kbZombie[0]
                        && kbGolem[0] > 0 && kbGolem[0] < 0.1
                        && kbBoss[0] > 0 && kbBoss[0] < kbGolem[0]
                        && kbStr[0] > kbZombie[0] * 1.3
                        && kbRet[0] < kbZombie[0] * 0.5,
                "thunder knockback weight-based chicken>zombie=player>golem>boss, strength scales, return smaller");
        check(!com.omni.power.Powers.byId("stormborn").abilities()
                        .get(3).violent(),
                "Thunder Dash usable in Normal mode (violent=false, HUD unlocked)");
        // v3.6.4: command power names = NEW names only.
        String[] cmdNames = {"pyreheart", "tempest", "umbra",
                "titanfist", "warden", "winterfall", "heartwood",
                "soulforge"};
        boolean cmdOk = Powers.COMMAND_NAMES.size() == 8;
        for (String n : cmdNames)
            cmdOk &= Powers.byCommandName(n) != null;
        check(cmdOk, "v3.6.4 all 8 new command names resolve");
        check(Powers.byCommandName("heartwood").id().equals("wood")
                        && Powers.byCommandName("pyreheart").id()
                                .equals("emberheart")
                        && Powers.byCommandName("soulforge").id()
                                .equals("spectral"),
                "v3.6.4 command names map to stable internal ids");
        String[] oldNames = {"emberheart", "stormborn", "storm",
                "voidwalker", "void", "stonefist", "stone", "frost",
                "wood", "spectral", "ember", "thewarden"};
        boolean oldRejected = true;
        for (String n : oldNames)
            oldRejected &= Powers.byCommandName(n) == null;
        check(oldRejected,
                "v3.6.4 old names/internal ids rejected in commands");
        check(Powers.byId("wood") != null
                        && Powers.byId("emberheart") != null,
                "v3.6.4 internal id lookup kept for saved data");
        // v3.6.4 Wood Build: double-sneak cycles all 10 pieces.
        int piece = 0;
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < 10; i++) {
            seen.add(piece);
            piece = com.omni.power.WoodBuild.cycle(piece);
        }
        check(seen.size() == 10 && piece == 0
                        && com.omni.power.WoodBuild.NAMES.length == 10,
                "v3.6.4 Wood Build cycle visits all 10 pieces, wraps");
        check(com.omni.power.DoubleSneak.isDouble(100, 112,
                        com.omni.power.DoubleSneak.SWORD_WINDOW_TICKS)
                        && !com.omni.power.DoubleSneak.isDouble(100, 113,
                        com.omni.power.DoubleSneak.SWORD_WINDOW_TICKS)
                        && !com.omni.power.DoubleSneak.isDouble(-1, 100,
                        com.omni.power.DoubleSneak.SWORD_WINDOW_TICKS),
                "v3.6.4 double-sneak window 0.6s (12 ticks)");
        // v3.6.5 admin panel: disabled powers gate NEW
        // awakenings only.
        java.util.Set<String> noWood = java.util.Set.of("wood");
        check(com.omni.power.Awakening.powerForCauseEnabled(
                        com.omni.power.Awakening.Cause.POISON, 0.0,
                        noWood).equals("emberheart"),
                "v3.6.5 disabled cause power rerolls to enabled starter");
        boolean genericNeverWood = true;
        for (int i = 0; i < 100; i++) {
            String id = com.omni.power.Awakening.powerForCauseEnabled(
                    com.omni.power.Awakening.Cause.GENERIC, i / 100.0,
                    noWood);
            genericNeverWood &= id != null && !id.equals("wood")
                    && !id.equals("warden");
        }
        check(genericNeverWood,
                "v3.6.5 generic pool excludes disabled + warden");
        check(com.omni.power.Awakening.powerForCauseEnabled(
                        com.omni.power.Awakening.Cause.WARDEN, 0.5,
                        noWood).equals("warden"),
                "v3.6.5 enabled warden cause still gives warden");
        java.util.Set<String> allStartersOff = new java.util.HashSet<>(
                java.util.List.of(com.omni.power.Awakening.STARTERS));
        check(com.omni.power.Awakening.powerForCauseEnabled(
                        com.omni.power.Awakening.Cause.GENERIC, 0.5,
                        allStartersOff) == null
                        && com.omni.power.Awakening.powerForCauseEnabled(
                                com.omni.power.Awakening.Cause.FIRE, 0.5,
                                allStartersOff) == null,
                "v3.6.5 all starters disabled = no awakening (null)");
        java.util.Set<String> allOff = new java.util.HashSet<>(allStartersOff);
        allOff.add("warden");
        check(com.omni.power.Awakening.powerForCauseEnabled(
                        com.omni.power.Awakening.Cause.WARDEN, 0.5,
                        allOff) == null,
                "v3.6.5 all 8 disabled = no awakening (null)");
        check(com.omni.power.Awakening.powerForCauseEnabled(
                        com.omni.power.Awakening.Cause.POISON, 0.5,
                        java.util.Set.of()).equals("wood"),
                "v3.6.5 nothing disabled = cause power unchanged");
        // Existing holder: disabling never touches cast path -
        // OmniLogic has no disabled check; holder data intact.
        OmniData holder = new OmniData();
        holder.adminSetPower("wood");
        check(holder.isAwakened() && holder.powerId.equals("wood"),
                "v3.6.5 existing holder keeps disabled power");
        // AdminSettings persistence round-trip (SavedData NBT).
        com.omni.event.AdminSettings settings =
                new com.omni.event.AdminSettings();
        check(settings.cooldownsEnabled()
                        && !settings.isDisabled("wood"),
                "v3.6.5 settings default cooldowns TRUE, all enabled");
        check(settings.togglePower("wood") && settings.isDisabled("wood")
                        && !settings.togglePower("wood")
                        && !settings.isDisabled("wood"),
                "v3.6.5 power toggle flips disabled state");
        settings.togglePower("frost");
        check(!settings.toggleCooldowns()
                        && !settings.cooldownsEnabled(),
                "v3.6.5 cooldown toggle flips to FALSE");
        com.omni.event.AdminSettings loaded =
                com.omni.event.AdminSettings.load(
                        settings.save(new net.minecraft.nbt.CompoundTag()));
        check(loaded.isDisabled("frost") && !loaded.isDisabled("wood")
                        && !loaded.cooldownsEnabled(),
                "v3.6.5 settings survive NBT save/load (restart)");
        check(com.omni.event.AdminSettings.load(
                        new net.minecraft.nbt.CompoundTag())
                        .cooldownsEnabled(),
                "v3.6.5 old save without key defaults cooldowns TRUE");
        System.out.println("ALL TESTS PASSED");
    }
}
