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
        check(Powers.all().size() == 7, "7 powers registered (incl Wood v3.0)");
        check(Powers.all().stream().map(Power::id).distinct().count() == 7, "unique power ids");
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
        check(Math.abs(e.powerScale() - 1.15f) < 0.001f, "powerScale derived");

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
        check(Math.abs(OmniData.masteryScale(0) - 0.70f) < 0.001f, "scale M0 = 0.70x");
        check(Math.abs(OmniData.masteryScale(100) - 1.60f) < 0.001f, "scale M100 = 1.60x");
        check(Math.abs(OmniData.masteryScale(50) - 1.15f) < 0.001f, "scale M50 = 1.15x");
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
            check(passives.size() == 7, p.id() + " 7 passives listed");
            check(passives.get(0).mastery() == 10
                    && passives.get(6).mastery() == 100,
                    p.id() + " passives span M10..M100 capstone");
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
            check(OmniData.healAmount(0) == 4f, "heal lvl0 = 4 HP");
            check(OmniData.healAmount(10) == 8f, "heal lvl10 = 8 HP");
            check(OmniData.healAmount(50) == 24f, "heal lvl50 = 24 HP");
            check(OmniData.healAmount(999) == 24f, "heal capped 24");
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
            check(m.maxHealth(true) == 50f && m.maxHealth(false) == 35f,
                    "battle full bonus, normal 20+half bonus");
            long nonViolent = Powers.all().stream()
                    .flatMap(pw -> pw.abilities().stream())
                    .filter(a -> !a.violent()).count();
            check(nonViolent == 10, "10 non-violent (incl Ice Dash + Wood Wall) moves: " + nonViolent);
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
            hp.peakLevel = 50; // +20 HP bonus
            check(hp.maxHealth(true) == 40f, "Lv50 battle 40 HP");
            check(hp.maxHealth(false) == 30f, "Lv50 normal 30 HP (20+half)");
            hp.statHealth = 5; // +10 more bonus
            check(hp.maxHealth(true) == 50f && hp.maxHealth(false) == 35f,
                    "stat bonus full battle / half normal");
        }
        // Balance targets (docs/BALANCE.md)
        {
            float tot0 = OmniData.masteryScale(0) * OmniData.passiveDamageMul(0);
            float tot100 = OmniData.masteryScale(100) * OmniData.passiveDamageMul(100);
            check(5f * tot0 >= 3f && 5f * tot0 <= 5f, "M0 basic 3-5 dmg");
            check(5f * tot100 >= 7f && 5f * tot100 <= 11f, "M100 basic ~7-11 dmg");
            float tot85 = OmniData.masteryScale(85) * OmniData.passiveDamageMul(85);
            check(9f * tot85 >= 12f && 9f * tot85 <= 18f, "ult M85 12-18, no one-shot");
            check(9f * tot100 <= 20f, "ult M100 under full HP");
        }
        // v2.2.0 grab / boulder maths (wings removed v2.7.0)
        {
            OmniData w = new OmniData();
            w.meteorCooldownEnd = 123456L;
            OmniData w2 = new OmniData(); w2.deserializeNBT(w.serializeNBT());
            check(w2.meteorCooldownEnd == 123456L,
                    "meteor cooldown persists in NBT");
            check(OmniData.massGrabCap(85) == 16 && OmniData.massGrabCap(100) == 20,
                    "mass grab cap 16/20");
            check(OmniData.grabCap(85) == 3 && OmniData.grabCap(100) == 4,
                    "normal grab cap 3/4");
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
            check(windup.rightX() > 0.8f, "punch windup arm pulled back");
            var extended = com.omni.power.CastPose.at(
                    com.omni.power.CastType.PUNCH, 6f);
            check(extended.rightX() < -1.5f && extended.blend() > 0.9f,
                    "punch arm fully extended forward at hit tick");
            check(extended.leftArmUsed() && extended.leftX() > 0.3f,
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
                    com.omni.power.Awakening.Cause.POISON, 0).equals("wood"),
                    "cause mapping fire/lightning/fall/explosion/warden/freeze/poison");
            // Generic: weighted among 5 starters, never Warden
            java.util.Set<String> generic = new java.util.HashSet<>();
            for (double roll = 0; roll < 1.0; roll += 0.01) {
                generic.add(com.omni.power.Awakening.powerForCause(
                        com.omni.power.Awakening.Cause.GENERIC, roll));
            }
            check(generic.size() == 6 && !generic.contains("warden")
                    && generic.contains("frost") && generic.contains("wood"),
                    "generic cause = 6 starters incl frost+wood, never warden");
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
        check(com.omni.power.CastPose.at(com.omni.power.CastType.SPREAD, 13).rightZ() < -1f,
                "SPREAD arms wide");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.SKY, 9).rightX() < -2.8f,
                "SKY arm straight up");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.ROAR, 9).rightX() > 0.6f,
                "ROAR arms back");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.PULL, 9).rightX()
                > com.omni.power.CastPose.at(com.omni.power.CastType.PULL, 6).rightX(),
                "PULL yanks back");
        // Frost power (v2.9.0): moves, casts, balance, prison maths
        {
            Power frost = Powers.byId("frost");
            check(frost != null && frost.displayName().equals("Frost"),
                    "frost registered as Frost");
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
            check(Math.abs(com.omni.power.impl.FrostPower.shardBaseDamage()
                    * m0 - 3.5f) < 0.01f, "Frost Shard 3.5 dmg at M0");
            float ult100 = com.omni.power.impl.FrostPower.ultBaseDamage() * m100;
            check(ult100 > 14f && ult100 < 18f,
                    "Absolute Zero ult 14-18 at M100: " + ult100);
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
        // Wood power (v3.0.0): moves, casts, balance, passive maths
        {
            Power wood = Powers.byId("wood");
            check(wood != null && wood.displayName().equals("Wood"),
                    "wood registered as Wood");
            String[] names = {"Wood Whip", "Root Trap", "Poison Bloom",
                    "Wood Wall", "Giant Tree"};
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
                    "Wood Wall usable in Normal Mode");
            float m0 = com.omni.capability.OmniData.masteryScale(0);
            float m100 = com.omni.capability.OmniData.masteryScale(100)
                    * com.omni.capability.OmniData.passiveDamageMul(100);
            check(Math.abs(com.omni.power.impl.WoodPower.whipBaseDamage()
                    * m0 - 3.5f) < 0.01f, "Wood Whip 3.5 dmg at M0");
            float ult100 = com.omni.power.impl.WoodPower.ultBaseDamage() * m100;
            check(ult100 > 14f && ult100 < 18f,
                    "Giant Tree ult 14-18 at M100: " + ult100);
            check(com.omni.power.impl.WoodPower.rootTicks(true, 100) == 50
                    && com.omni.power.impl.WoodPower.rootTicks(false, 15) == 90,
                    "Root Trap player 2.5s / mob 4.5s");
            check(com.omni.power.impl.WoodPower.forestHealPerCheck(0) == 0.5f
                    && com.omni.power.impl.WoodPower.forestHealPerCheck(70) == 1.0f,
                    "forest heal slow: 0.5HP/2s, 1HP/2s at M70");
            check(Powers.all().size() == 7, "7 powers registered");
            // 7 ults, 7 distinct cast poses
            java.util.Set<com.omni.power.CastType> ultCasts =
                    new java.util.HashSet<>();
            for (Power pw : Powers.all()) {
                ultCasts.add(pw.abilities().get(4).castType());
            }
            check(ultCasts.size() == 7,
                    "7 ults, 7 different cast poses: " + ultCasts);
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
        System.out.println("ALL TESTS PASSED");
    }
}
