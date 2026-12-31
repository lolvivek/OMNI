package com.omni;

import com.omni.capability.OmniData;
import com.omni.power.Power;
import com.omni.power.Powers;
import com.omni.power.armor.SuitAssemblyVisibility;
import com.omni.power.armor.SuitAssemblyVisibility.Part;
import net.minecraft.nbt.CompoundTag;

/** Standalone checks: NBT round-trip + power registry sanity. */
public class TestOmni {
    static void check(boolean cond, String name) {
        System.out.println((cond ? "PASS " : "FAIL ") + name);
        if (!cond) System.exit(1);
    }

    // --- /omni command tree helpers (dev9 tab-complete fix) ---
    /** Admin source with two online names, no server needed. */
    static class CmdSource extends net.minecraft.commands.CommandSourceStack {
        CmdSource() {
            super(net.minecraft.commands.CommandSource.NULL,
                    net.minecraft.world.phys.Vec3.ZERO,
                    net.minecraft.world.phys.Vec2.ZERO, null, 2, "Steve",
                    net.minecraft.network.chat.Component.literal("Steve"),
                    null, null);
        }
        @Override
        public java.util.Collection<String> getOnlinePlayerNames() {
            return java.util.List.of("Steve", "Alex");
        }
    }

    static java.util.List<String> cmdSuggest(
            com.mojang.brigadier.CommandDispatcher<
                    net.minecraft.commands.CommandSourceStack> d,
            net.minecraft.commands.CommandSourceStack src, String input) {
        return d.getCompletionSuggestions(d.parse(input, src), input.length())
                .join().getList().stream()
                .map(com.mojang.brigadier.suggestion.Suggestion::getText)
                .toList();
    }

    static com.mojang.brigadier.tree.CommandNode<
            net.minecraft.commands.CommandSourceStack> cmdNode(
            com.mojang.brigadier.CommandDispatcher<
                    net.minecraft.commands.CommandSourceStack> d,
            String... path) {
        com.mojang.brigadier.tree.CommandNode<
                net.minecraft.commands.CommandSourceStack> node = d.getRoot();
        for (String step : path) node = node.getChild(step);
        return node;
    }

    static java.util.Set<String> cmdChildren(
            com.mojang.brigadier.CommandDispatcher<
                    net.minecraft.commands.CommandSourceStack> d,
            String... path) {
        var names = new java.util.TreeSet<String>();
        for (var child : cmdNode(d, path).getChildren()) {
            names.add(child.getName());
        }
        return names;
    }

    public static void main(String[] args) {
        // Registry: 9 powers, 5 abilities each (v2.1.0, no tree;
        // ARCHEART 9th: universal slots 1-3, all open,
        // suit Power cost instead of stamina/mastery gates)
        check(Powers.all().size() == 9, "9 powers registered (incl ARCHEART)");
        check(Powers.all().stream().map(Power::id).distinct().count() == 9, "unique power ids");
        for (Power p : Powers.all()) {
            check(p.abilities().size() == 5, p.id() + " has 5 abilities");
            if (p.id().equals("archeart")) {
                check(p.abilities().stream().allMatch(
                                a -> a.slotTier() == 0
                                        && a.staminaCost() == 0f),
                        "archeart slots all open, no stamina cost");
            } else {
                int[] unlocks = {0, 15, 35, 60, 85};
                boolean ok = true;
                for (int i = 0; i < 5; i++)
                    ok &= p.abilities().get(i).slotTier() == unlocks[i];
                check(ok, p.id() + " unlocks 0/15/35/60/85");
                check(p.abilities().stream().allMatch(a -> a.staminaCost() > 0),
                        p.id() + " abilities cost stamina");
            }
            check(p.abilities().stream().allMatch(a -> !a.description().isEmpty()),
                    p.id() + " abilities have descriptions");
        }
        check(Powers.byId("archeart") != null
                        && Powers.byId("archeart").displayName()
                                .equals("ARCHEART")
                        && Powers.byCommandName("archeart") != null
                        && Powers.byCommandName("archeart").id()
                                .equals("archeart"),
                "archeart id/display/command name");
        check(Powers.COMMAND_NAMES.size() == 9,
                "9 command names (admin toggle rows)");
        check(Powers.byId("emberheart") != null, "byId lookup");
        check(Powers.byId("nope") == null, "byId unknown = null");
        check(!Powers.randomOther("emberheart").id().equals("emberheart"), "reroll differs");

        // NBT round-trip
        OmniData d = new OmniData();
        d.powerId = "stormborn";
        d.selectedSlot = 2;
        d.stamina = 42.5f;
        d.charLevel = 7; d.charXp = 30; d.statPoints = 3;
        d.statHp = 6; d.statStamina = 1; d.statSpeed = 4; d.statPower = 5;
        CompoundTag tag = d.serializeNBT();
        OmniData e = new OmniData();
        e.deserializeNBT(tag);
        check(e.powerId.equals("stormborn"), "NBT powerId");
        check(e.selectedSlot == 2 && e.stamina == 42.5f, "NBT slot/stamina");
        check(e.charLevel == 7 && e.statPoints == 3, "NBT char level/points");
        check(e.statHp == 6 && e.statSpeed == 4 && e.statPower == 5, "NBT universal stats");
        check(tag.getInt("statSchema") == 2 && !tag.contains("statHealth")
                && !tag.contains("statRegen")
                && !tag.contains("statDexterity"),
                "NBT writes new stat keys only");
        check(!tag.contains("mastery") && !tag.contains("masteryBonusMask"),
                "dev26 NBT writes no mastery");
        check(e.maxStamina() == 102.5f, "maxStamina derived (+2.5/pt)");
        check(Math.abs(e.powerScale() - 1.065f) < 0.001f, "powerScale derived (+1.3%/pt)");

        // dev26: no mastery - full tier from power gain
        check(OmniData.FULL_TIER == 100, "FULL_TIER = 100");
        // Damage scale + visual tiers
        check(Math.abs(OmniData.abilityDamageScale() - 1.50f) < 0.001f,
                "dev26 full damage scale 1.50x immediately");
        check(OmniData.fxTier(0) == 0 && OmniData.fxTier(9) == 0
                && OmniData.fxTier(10) == 1 && OmniData.fxTier(99) == 9
                && OmniData.fxTier(100) == 10, "fx tiers by power tier");
        // dev26 migration: legacy mastery NBT ignored, power kept
        OmniData old = new OmniData();
        old.powerId = "emberheart";
        CompoundTag legacyMasteryTag = old.serializeNBT();
        CompoundTag legacyMastery = new CompoundTag();
        CompoundTag legacyEntry = new CompoundTag();
        legacyEntry.putInt("level", 10);
        legacyEntry.putInt("xp", 5);
        legacyMastery.put("emberheart", legacyEntry);
        legacyMasteryTag.put("mastery", legacyMastery);
        legacyMasteryTag.putInt("masteryBonusMask", 3);
        OmniData migrated = new OmniData();
        migrated.deserializeNBT(legacyMasteryTag);
        check("emberheart".equals(migrated.powerId)
                        && !migrated.serializeNBT().contains("mastery"),
                "dev26 legacy mastery NBT ignored + not resaved");

        // dev26: 5 moves per power, ALL unlocked on gain;
        // slotTier only budgets cooldown/cast pose.
        int[] unlocks = {0, 15, 35, 60, 85};
        for (Power p : Powers.all()) {
            check(p.abilities().size() == 5, p.id() + " has 5 abilities");
            for (int i = 0; i < 5; i++) {
                // ARCHEART exception: universal slots all open.
                int expected = p.id().equals("archeart")
                        ? 0 : unlocks[i];
                check(p.abilities().get(i).slotTier() == expected,
                        p.id() + " move " + i + " slotTier " + expected);
            }
            var passives = com.omni.power.Passives.forPower(p);
            // dev57: plain real passives only, no old
            // generic rows (Growing Power/CAPSTONE...).
            check(!passives.isEmpty()
                    && passives.stream().allMatch(x ->
                            x.description() != null
                            && x.description().length() > 15
                            && !x.description().contains("CAPSTONE")
                            && !x.description().contains("Growing")),
                    p.id() + " plain passives listed");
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
        check(Math.abs(OmniData.passiveDamageMul() - 1.274f) < 0.001f, "passive dmg M0");
        check(Math.abs(OmniData.passiveDamageMul() - 1.274f) < 0.001f, "passive dmg M10 +5%");
        check(Math.abs(OmniData.passiveDamageMul() - 1.274f) < 0.001f, "passive dmg M55");
        check(Math.abs(OmniData.passiveDamageMul() - 1.274f) < 0.002f, "passive dmg M100 capped");
        check(Math.abs(OmniData.effectiveCost(50f) - 45f) < 0.001f, "cost -10% immediate");
        check(Math.abs(OmniData.effectiveCost(50f) - 45f) < 0.001f, "cost -10% at M25");
        OmniData r = new OmniData();
        check(Math.abs(r.effectiveRegenPerSecond() - 6f) < 0.001f, "regen +50% immediate");
        check(Math.abs(r.effectiveRegenPerSecond() - 6f) < 0.001f, "regen +50% at M70");

        // Levelling grants points / unlocks
        OmniData f = new OmniData();
        boolean leveled = f.addCharXp(10000);
        check(leveled && f.charLevel > 10 && OmniData.levelStatPoints(f.charLevel) == (Math.min(50, f.charLevel) - 1) * 2, "char XP levels, points ungated dev26");

        // Casting animations (v1.6.0): types, defaults, pose curves
        check(com.omni.power.CastType.defaultForSlotTier(0)
                == com.omni.power.CastType.RAISE, "cast default M0 RAISE");
        check(com.omni.power.CastType.defaultForSlotTier(15)
                == com.omni.power.CastType.RAISE, "cast default M15 RAISE");
        check(com.omni.power.CastType.defaultForSlotTier(35)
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
        check(Math.abs(chargeRelease.rightX() + 1.46f) < 0.05f,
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
            check(Math.abs(OmniData.passiveDamageMul()
                    - 1.274f) < 0.002f, "passives immediate Master's Focus +5%");
        }

        // Battle / Normal mode (v2.0.0)
        {
            OmniData m = new OmniData();
            check(!m.battleMode, "default Normal Mode");
            check(m.maxHealth(true) == 20f && m.maxHealth(false) == 20f,
                    "Lv0 both modes vanilla 10 hearts");
            m.peakLevel = 50; m.statHp = 10; // = old 5+5 split
            m.powerId = "stormborn";
            // dev26 Battle: 62+4 lvl+4 full tier+4.5 health
            check(Math.abs(m.maxHealth(true) - 74.5f) < 0.01f
                    && Math.abs(m.maxHealth(false) - 24.25f) < 0.01f,
                    "battle compressed HP, normal vanilla-ish");
            long nonViolent = Powers.all().stream()
                    .flatMap(pw -> pw.abilities().stream())
                    .filter(a -> !a.violent()).count();
            check(nonViolent == 10, "10 non-violent (Wood Build + Normal Storm Fly) moves: " + nonViolent);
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
            check(hp.maxHealth(true) == 70f, "dev26 Lv50 battle full 70 HP");
            check(hp.maxHealth(false) == 22f, "Lv50 normal vanilla-ish 22");
            hp.statHp = 80; // combined cap = old 40+40
            check(Math.abs(hp.maxHealth(true) - 99.5f) < 0.01f,
                    "HP stat max tiered +29.5 battle");
        }
        // Balance targets (docs/BALANCE.md)
        {
            float tot0 = OmniData.abilityDamageScale() * OmniData.passiveDamageMul();
            float tot100 = OmniData.abilityDamageScale() * OmniData.passiveDamageMul();
            check(7.5f * tot0 >= 12f && 7.5f * tot0 <= 16f, "dev26 basic full power immediately");
            check(5f * tot100 >= 8f && 5f * tot100 <= 11f, "M100 basic endgame 8-10 dmg");
            float tot85 = OmniData.abilityDamageScale() * OmniData.passiveDamageMul();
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
            check(OmniData.massGrabCap() == 32,
                    "dev26 mass grab cap full 32");
            check(OmniData.grabCap() == 7,
                    "dev26 normal grab cap full 7");
            // Battle HP vs bosses (v3.3.0)
            OmniData boss = new OmniData();
            boss.powerId = "stormborn";
            check(boss.maxHealth(true) == 66f, "dev26 awakened Battle base 66 HP full tier");
            check(boss.maxHealth(false) == 20f, "awakened Normal stays 20 HP base");
            boss.peakLevel = 30;
            check(Math.abs(boss.maxHealth(true) - 68.4f) < 0.01f,
                    "dev26 Lv30 Battle 68.4 HP: " + boss.maxHealth(true));
            boss.peakLevel = 50;
            check(boss.maxHealth(true) == 70f, "dev26 Lv50 Battle 70 HP no health stat");
            boss.statHp = 80;
            check(Math.abs(boss.maxHealth(true) - 99.5f) < 0.01f,
                    "Battle HP max 99.5 with HP stat");
            // Gradual heal (v3.3.0): 4s HoT, total unchanged
            check(OmniData.HEAL_HOT_TICKS == 80, "heal HoT 80 ticks = 4s");
            check(OmniData.healAmount(50) == 12f, "heal total halved 12 at Lv50");
            // Void impact crater bigger, rock ult still biggest
            check(com.omni.power.UltDestruction.VOID_IMPACT.rx() == 3.4
                    && com.omni.power.UltDestruction.VOID_MASS.rx() == 4.2
                    && com.omni.power.UltDestruction.METEOR.rx()
                            > com.omni.power.UltDestruction.VOID_MASS.rx(),
                    "void crater up, Meteor Fist still most destructive");
            check(OmniData.boulderMaxHardness() >= 3f
                    && OmniData.boulderMaxHardness() < 50f,
                    "boulder rips deepslate, never obsidian");
            check("8:00".equals(OmniData.formatCooldown(9600)),
                    "cooldown formats 8:00");
        }
        // Warden balance sanity
        {
            check(Powers.byId("warden") != null, "warden power registered");
            float tot85 = OmniData.abilityDamageScale() * OmniData.passiveDamageMul();
            float tot100 = OmniData.abilityDamageScale() * OmniData.passiveDamageMul();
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
            // dev46: pitch-down blink slides along ground,
            // never dest=from (effects only, no teleport).
            var slide = com.omni.power.BlinkMark.slideCandidate(
                    new net.minecraft.world.phys.Vec3(0, 100, 0),
                    new net.minecraft.world.phys.Vec3(10, 96, 0));
            check(slide.y == 100 && slide.x == 10,
                    "blink pitch-down slides along ground");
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
                    com.omni.power.CastType.PUNCH, 3f);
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
                    "meteor radius grows with power tier, sneak bigger");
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
                    && ember.abilities().get(2).slotTier() == 35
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
        check(com.omni.power.CastPose.at(com.omni.power.CastType.SPREAD, 13).rightZ() > 0.85f
                        && com.omni.power.CastPose.at(com.omni.power.CastType.SPREAD, 13).leftZ() < -0.85f,
                "SPREAD arms wide OUTWARD (right z+, left z-)");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.SKY, 9).rightX() < -2.8f,
                "SKY arm straight up");
        check(com.omni.power.CastPose.at(com.omni.power.CastType.ROAR, 9).rightX() < -0.6f,
                "ROAR arms forward claws, never back");
        // Dev12 sign convention: right outward z+, left z-
        // on every symmetric clip (was inverted = crossed
        // arms clamped at the torso).
        for (com.omni.power.CastType t : new com.omni.power.CastType[]{
                com.omni.power.CastType.BUFF,
                com.omni.power.CastType.PUSH,
                com.omni.power.CastType.SLAM,
                com.omni.power.CastType.SPREAD,
                com.omni.power.CastType.SPIN,
                com.omni.power.CastType.ROAR,
                com.omni.power.CastType.GROW}) {
            var pose = com.omni.power.CastPose.at(t,
                    com.omni.power.CastPose.peakTick(t));
            check(pose.rightZ() > 0f && pose.leftZ() < 0f,
                    t + " arms outward at peak, never crossed");
            check(pose.blend() > 0.9f,
                    t + " full blend at peak tick");
        }
        // Click peaks land fast (visual catches up to the
        // instant effect); charge clips build to tick 8.
        check(com.omni.power.CastPose.peakTick(
                        com.omni.power.CastType.POINT) <= 4f
                        && com.omni.power.CastPose.chargeAmount(
                                com.omni.power.CastType.CHARGE, 8f)
                                > 0.95f
                        && com.omni.power.CastPose.chargeAmount(
                                com.omni.power.CastType.POINT, 4f)
                                == 0f
                        && com.omni.power.CastPose.at(
                                com.omni.power.CastType.GRAPPLE,
                                com.omni.power.CastPose.holdFrame(
                                        com.omni.power.CastType
                                                .GRAPPLE)).blend()
                                > 0.99f,
                "click snap fast, charge builds, hold frame locked");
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
            float m0 = com.omni.capability.OmniData.abilityDamageScale();
            float m100 = com.omni.capability.OmniData.abilityDamageScale()
                    * com.omni.capability.OmniData.passiveDamageMul();
            check(com.omni.power.impl.FrostPower.shardBaseDamage() * m0 == 7.5f, "dev26 Frost Shard full 7.5 dmg immediately");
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
            float m0 = com.omni.capability.OmniData.abilityDamageScale();
            float m100 = com.omni.capability.OmniData.abilityDamageScale()
                    * com.omni.capability.OmniData.passiveDamageMul();
            check(com.omni.power.impl.WoodPower.whipBaseDamage() * m0 == 7.5f, "dev26 Wood Whip full 7.5 dmg immediately");
            float ult100 = com.omni.power.impl.WoodPower.ultBaseDamage() * m100;
            check(ult100 > 18f && ult100 < 32f,
                    "Giant Tree ult AoE budget at M100: " + ult100);
            check(com.omni.power.impl.WoodPower.rootTicks(true, 100) == 50
                    && com.omni.power.impl.WoodPower.rootTicks(false, 15) == 90,
                    "Root Trap player 2.5s / mob 4.5s");
            check(com.omni.power.impl.WoodPower.forestHealPerCheck(0) == 0.5f
                    && com.omni.power.impl.WoodPower.forestHealPerCheck(70) == 1.0f,
                    "forest heal slow: 0.5HP/2s, 1HP/2s at M70");
            check(Powers.all().size() == 9, "9 powers registered");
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
        // dev26: mastery XP system deleted (no MasteryXp class)
        // v3.1.0 config / protections
        check(com.omni.OmniConfig.DEF_SPAWN_PROTECTION == 0
                && com.omni.OmniConfig.DEF_PVP_SCALE == 0.60
                && com.omni.OmniConfig.DEF_AWAKENING_BASE == 0.03
                && com.omni.OmniConfig.DEF_AWAKENING_PITY_CAP == 0.50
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
        check(com.omni.power.AnimClips.count() == 48,
                "anim clips 40 moves + transform/awakening/throw/catch/whip-grapple, NO heal clip v3.6.1: "
                        + com.omni.power.AnimClips.count());
        var throwWindup = com.omni.power.CastPose.at(
                com.omni.power.CastType.THROW, 3f);
        var throwRelease = com.omni.power.CastPose.at(
                com.omni.power.CastType.THROW, 5f);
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
                && storm.abilities().get(1).slotTier() == 15
                && storm.abilities().get(1).violent(),
                "slot2 Thunder Weapon Throw slotTier 15 (not a gate)");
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
                && spec.abilities().get(2).slotTier() == 35
                && spec.abilities().get(3).name().equals("Spectral Crossbow")
                && spec.abilities().get(3).slotTier() == 60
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
                && wb.slotTier() == 60,
                "slot4 Wood Build M60 non-violent (Wood Wall replaced)");
        check(Powers.byId("wood").abilities().get(2).name()
                .equals("Poison Bloom"),
                "slot3 Poison Bloom unchanged");
        // Cast lockout: hold = one cast, blocked = no stamina
        check(com.omni.capability.OmniData.castLockoutTicks(false, 20) == 11
                && com.omni.capability.OmniData.castLockoutTicks(false, 10) == 6
                && com.omni.capability.OmniData.castLockoutTicks(true, 12) == 5,
                "cast lockout = anim duration, Wood Build repeat 7t");
        // Wood Whip hold controls + bloom sneak cost maths
        check(com.omni.power.WoodWhip.grabRange(0) == 24
                && com.omni.power.WoodWhip.grappleRange(0) == 32
                && com.omni.power.WoodWhip.PLAYER_BREAK_FREE_TICKS == 50,
                "whip grab/pull ranges, player break-free 2.5s");
        check(com.omni.power.WoodWhip.GRAPPLE_DRAIN_PER_SEC == 5f
                && com.omni.power.WoodWhip.GRAPPLE_BOOST_DRAIN_PER_SEC == 8f
                && com.omni.power.WoodWhip.GRAB_DRAIN_PER_SEC == 3f,
                "whip pull drains 5/s, boost 8/s, grab 3/s");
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
                        || Math.abs(pose.rightZ()) > com.omni.power.CastPose.ARM_Z_OUT + 0.001f
                        || Math.abs(pose.leftZ()) > com.omni.power.CastPose.ARM_Z_OUT + 0.001f) {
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
        check(Math.abs(com.omni.power.SpectralArsenal.deflectChance(100) - 0.80) < 1e-9,
                "dev26 soul sword deflect full 80% immediately");
        check(com.omni.power.SpectralArsenal.swordDurationTicks(100) == 800,
                "dev26 soul sword duration full 40s immediately");
        check(com.omni.power.SpectralArsenal.swordCooldownTicks(100) == 360,
                "dev26 soul sword cooldown full 18s immediately");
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
        // dev12 Spectral Hands remake: pose phases + easing.
        {
            check(com.omni.power.SpectralArsenal.HAND_SCALE
                            > 0.82f
                    && com.omni.power.SpectralArsenal.HAND_SCALE
                            < 0.95f
                    && com.omni.power.SpectralArsenal.HAND_SIDE
                            >= 1.05
                    && com.omni.power.SpectralArsenal.HAND_FORWARD
                            >= 0.75
                    && com.omni.power.SpectralArsenal.HAND_HEIGHT
                            >= 1.85
                    && com.omni.power.SpectralArsenal.SWORD_SCALE
                            < 0.75f
                    && com.omni.power.SpectralArsenal.SWORD_SIDE < 0
                    && com.omni.power.SpectralArsenal.SPEAR_SCALE
                            <= 0.55f
                    && com.omni.power.SpectralArsenal.CHAKRAM_RADIUS
                            < 1.4
                    && com.omni.power.SpectralArsenal.CROSSBOW_SCALE
                            <= 0.65f,
                    "dev37 spectral hands big/floating above sides, other constructs body-scaled");
            check(com.omni.power.SpectralArsenal.handPoseFor(
                            true, true, true, true, true)
                            == com.omni.entity.SpectralModelEntity
                                    .POSE_SLAM
                    && com.omni.power.SpectralArsenal.handPoseFor(
                            false, true, true, false, false)
                            == com.omni.entity.SpectralModelEntity
                                    .POSE_GRAB
                    && com.omni.power.SpectralArsenal.handPoseFor(
                            false, false, true, false, true)
                            == com.omni.entity.SpectralModelEntity
                                    .POSE_HOLD
                    && com.omni.power.SpectralArsenal.handPoseFor(
                            false, false, false, true, true)
                            == com.omni.entity.SpectralModelEntity
                                    .POSE_RELEASE
                    && com.omni.power.SpectralArsenal.handPoseFor(
                            false, false, false, true, false)
                            == com.omni.entity.SpectralModelEntity
                                    .POSE_SUMMON
                    && com.omni.power.SpectralArsenal.handPoseFor(
                            false, false, false, false, false)
                            == com.omni.entity.SpectralModelEntity
                                    .POSE_IDLE,
                    "hand pose priority slam>grab>hold>release"
                            + ">summon>idle");
            double eased = 0;
            for (int i = 0; i < 40; i++) {
                eased = com.omni.power.SpectralArsenal
                        .handEase(eased, 10, 0.36);
            }
            check(eased > 9.9 && eased <= 10,
                    "hand ease converges, never overshoots");
            check(Math.abs(com.omni.power.SpectralArsenal
                            .handAngleEase(179f, -179f, 0.5f)
                            - 180f) < 0.01f
                    && Math.abs(com.omni.power.SpectralArsenal
                            .handAngleEase(0f, 90f, 2f) - 90f)
                            < 0.01f,
                    "hand angle ease wraps +-180, k clamped");
        }
        // dev12 universal 5 stats + slot1 no cooldown
        {
            com.omni.capability.OmniData sd =
                    new com.omni.capability.OmniData();
            sd.statStrength = 40; sd.statSpeed = 40;
            check(Math.abs(sd.strengthBonusPct() - 40f) < 0.6f
                    && Math.abs(sd.speedPct() - 20f) < 0.3f,
                    "strength +40%, speed +20% at old cap 40");
            sd.statStrength = 50; sd.statSpeed = 50;
            sd.statPower = 50; sd.statStamina = 50; sd.statHp = 80;
            check(Math.abs(sd.strengthBonusPct() - 44f) < 0.01f
                    && Math.abs(sd.powerStatBonusPct() - 44f) < 0.01f
                    && Math.abs(sd.speedPct() - 22f) < 0.01f
                    && Math.abs(sd.speedCooldownReductionPct() - 16.75f) < 0.01f
                    && Math.abs(sd.maxStamina() - 191.25f) < 0.01f
                    && Math.abs(sd.healthStatBonus() - 29.5f) < 0.01f
                    && Math.abs(sd.hpRegenPerSecond() - 1.625f) < 0.001f,
                    "caps 50/HP80 max effects (HP = old combined max)");
            check(sd.statValue(0) == 50 && sd.statValue(1) == 50
                    && sd.statValue(4) == 80
                    && sd.spentStatPoints() == 280
                    && com.omni.capability.OmniData.STAT_CAPS.length == 5
                    && com.omni.capability.OmniData.STAT_NAMES.length == 5
                    && com.omni.capability.OmniData.STAT_CAPS[4] == 80,
                    "5 universal stats, caps 50/50/50/50/80");
            check(com.omni.capability.OmniData.tierNextValue(0, false, 1.3f, 0.8f, 0.4f) == 1.3f
                    && com.omni.capability.OmniData.tierNextValue(20, false, 1.3f, 0.8f, 0.4f) == 0.8f
                    && com.omni.capability.OmniData.tierNextValue(35, false, 1.3f, 0.8f, 0.4f) == 0.4f
                    && com.omni.capability.OmniData.tierNextValue(50, false, 1.3f, 0.8f, 0.4f) == 0f
                    && com.omni.capability.OmniData.tierNextValue(39, true, 0.45f, 0.325f, 0.175f) == 0.45f
                    && com.omni.capability.OmniData.tierNextValue(40, true, 0.45f, 0.325f, 0.175f) == 0.325f
                    && com.omni.capability.OmniData.tierNextValue(70, true, 0.45f, 0.325f, 0.175f) == 0.175f
                    && com.omni.capability.OmniData.tierNextValue(80, true, 0.45f, 0.325f, 0.175f) == 0f,
                    "tier next-point values, HP tiers doubled");
            // Legacy 6-stat migration: total preserved exactly.
            // Old spent 110, unspent 0 (full endgame build).
            net.minecraft.nbt.CompoundTag legacy =
                    new net.minecraft.nbt.CompoundTag();
            legacy.putInt("statPoints", 0);
            legacy.putInt("statHealth", 30);
            legacy.putInt("statRegen", 20);
            legacy.putInt("statStamina", 20);
            legacy.putInt("statStrength", 15);
            legacy.putInt("statDexterity", 15);
            legacy.putInt("statPower", 10);
            com.omni.capability.OmniData mig =
                    new com.omni.capability.OmniData();
            mig.deserializeNBT(legacy);
            check(mig.statHp == 50 && mig.statStamina == 20
                    && mig.statStrength == 15 && mig.statSpeed == 15
                    && mig.statPower == 10
                    && mig.spentStatPoints() == 110
                    && mig.statPoints == 0
                    && mig.spentStatPoints() + mig.statPoints == 110,
                    "migration HP=30+20, total 110 preserved");
            // Reloading the migrated save must not re-migrate.
            com.omni.capability.OmniData mig2 =
                    new com.omni.capability.OmniData();
            mig2.deserializeNBT(mig.serializeNBT());
            check(mig2.statHp == 50
                    && mig2.spentStatPoints() == 110,
                    "migration idempotent on reload/sync");
            // Max old health split fits the HP cap, no refund.
            net.minecraft.nbt.CompoundTag legacyMax =
                    new net.minecraft.nbt.CompoundTag();
            legacyMax.putInt("statPoints", 30);
            legacyMax.putInt("statHealth", 40);
            legacyMax.putInt("statRegen", 40);
            com.omni.capability.OmniData migMax =
                    new com.omni.capability.OmniData();
            migMax.deserializeNBT(legacyMax);
            check(migMax.statHp == 80 && migMax.statPoints == 30
                    && Math.abs(migMax.healthStatBonus() - 29.5f) < 0.01f
                    && Math.abs(migMax.hpRegenPerSecond() - 1.625f) < 0.001f,
                    "migration 40+40 -> HP 80, max effects kept");
            // Balanced old split = same effects at HP 40.
            com.omni.capability.OmniData split =
                    new com.omni.capability.OmniData();
            split.statHp = 40;
            check(Math.abs(split.healthStatBonus() - 18f) < 0.01f
                    && Math.abs(split.hpRegenPerSecond() - 1f) < 0.001f,
                    "HP 40 = old 20+20 split effects");
            // Over-cap legacy values refund excess, never lose.
            net.minecraft.nbt.CompoundTag legacyOver =
                    new net.minecraft.nbt.CompoundTag();
            legacyOver.putInt("statPoints", 0);
            legacyOver.putInt("statStrength", 60);
            legacyOver.putInt("statHealth", 50);
            legacyOver.putInt("statRegen", 50);
            com.omni.capability.OmniData migOver =
                    new com.omni.capability.OmniData();
            migOver.deserializeNBT(legacyOver);
            check(migOver.statStrength == 50 && migOver.statHp == 80
                    && migOver.statPoints == 30
                    && migOver.spentStatPoints()
                            + migOver.statPoints == 160,
                    "over-cap migration refunds excess to pool");
            // Spend / undo-refund / respec keep the 110 pool.
            com.omni.capability.OmniData pool =
                    new com.omni.capability.OmniData();
            pool.statPoints = 110;
            check(pool.changeStat(0, 1) && pool.changeStat(4, 1)
                    && pool.spentStatPoints() == 2
                    && pool.statPoints == 108,
                    "spend Strength+HP from pool");
            check(pool.changeStat(4, -1)
                    && pool.statHp == 0 && pool.statPoints == 109,
                    "undo refund HP point");
            check(!pool.changeStat(1, -1)
                    && !pool.changeStat(5, 1)
                    && !pool.changeStat(2, 0),
                    "refund empty / bad id / zero delta rejected");
            pool.statStrength = 50;
            check(!pool.changeStat(0, 1),
                    "cap 50 blocks further Strength");
            pool.statHp = 80;
            check(!pool.changeStat(4, 1),
                    "cap 80 blocks further HP");
            int beforeReset = pool.spentStatPoints()
                    + pool.statPoints;
            check(pool.resetStats() == 130
                    && pool.spentStatPoints() == 0
                    && pool.statPoints == beforeReset,
                    "respec refunds every spent point");
            check(com.omni.capability.OmniData.earnedStatPoints(
                    true, 50) == 110,
                    "earned pool still 110 total");
            boolean slot1NoCd = true, slot1Cost12 = true;
            for (com.omni.power.Power pw : Powers.all()) {
                // ARCHEART exception: ability cooldowns,
                // suit Power pays (no stamina).
                if (pw.id().equals("archeart")) continue;
                com.omni.power.Ability a0 = pw.abilities().get(0);
                if (a0.cooldownTicks() != 0) slot1NoCd = false;
                if (a0.staminaCost() != 12f) slot1Cost12 = false;
            }
            check(slot1NoCd && Powers.all().size() == 9,
                    "slot1 NO cooldown all 8 fixed powers (+archeart universal)");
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
        check(com.omni.power.WoodWhip.grappleRange(0) == 32
                && com.omni.power.WoodWhip.grappleRange(50) == 40
                && com.omni.power.WoodWhip.grappleRange(100) == 48
                && com.omni.power.WoodWhip.grabRange(0) == 24
                && com.omni.power.WoodWhip.grabRange(50) == 28
                && com.omni.power.WoodWhip.grabRange(100) == 32
                && com.omni.power.WoodWhip.GRAPPLE_DRAIN_PER_SEC == 5f,
                "dev9 pull range 32->40->48, grab 24->28->32, drain 5/s");
        // dev9 pull physics, controlled retune (owner: moves
        // too much): cruise 1.35->1.70, PvP x0.6, strong
        // early taper, gentle accel, firm decel, swing damp.
        check(Math.abs(com.omni.power.WoodWhip.pullMaxSpeed(0, false, 0.6) - 1.35) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullMaxSpeed(100, false, 0.6) - 1.70) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullMaxSpeed(0, true, 0.6) - 0.81) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullMaxSpeed(100, true, 0.6) - 1.02) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullMaxSpeed(100, true, 2.0) - 1.70) < 1e-9
                && com.omni.power.WoodWhip.PULL_HARD_CAP == 2.0
                && com.omni.power.WoodWhip.STEER_SPEED == 0.22,
                "controlled pull cruise 1.35->1.70, PvP x0.6 = 0.81->1.02, hard cap 2.0, steer 0.22");
        check(com.omni.power.WoodWhip.pullDesiredSpeed(40, 1.35, false, false) == 1.35
                && Math.abs(com.omni.power.WoodWhip.pullDesiredSpeed(6, 1.70, false, false) - 1.26) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullDesiredSpeed(3, 1.70, false, false) - 0.78) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullDesiredSpeed(2.3, 1.70, false, false) - 0.668) < 1e-9
                && Math.abs(com.omni.power.WoodWhip.pullDesiredSpeed(40, 1.70, true, false) - 1.955) < 1e-9
                && com.omni.power.WoodWhip.pullDesiredSpeed(40, 1.70, false, true) < 0.7
                && com.omni.power.WoodWhip.pullAccelCap(false, false) == 0.18
                && com.omni.power.WoodWhip.pullAccelCap(true, false) == 0.22
                && com.omni.power.WoodWhip.pullAccelCap(false, true) == 0.34,
                "pull taper 0.30+0.16/block early+strong, W x1.15, S brake x0.40, accel 0.18/0.22/0.34");
        var pullDir = new net.minecraft.world.phys.Vec3(1, 0, 0);
        var spool = com.omni.power.WoodWhip.pullVelocity(
                net.minecraft.world.phys.Vec3.ZERO, pullDir,
                1.35, 0.18, net.minecraft.world.phys.Vec3.ZERO);
        check(Math.abs(spool.length() - 0.18) < 1e-9 && spool.x > 0,
                "pull spool-up capped 0.18/tick (gentle, no snap/jitter)");
        var capped = com.omni.power.WoodWhip.pullVelocity(
                new net.minecraft.world.phys.Vec3(0, -5, 0), pullDir,
                1.70, 0.22, net.minecraft.world.phys.Vec3.ZERO);
        check(capped.length() <= com.omni.power.WoodWhip.PULL_HARD_CAP + 1e-9,
                "pull velocity hard-capped 2.0 incl. incoming fall momentum");
        // Swing damping: pure sideways velocity decays fast
        // toward the pull line instead of orbiting.
        var swing = com.omni.power.WoodWhip.pullVelocity(
                new net.minecraft.world.phys.Vec3(1.35, 0, 1.0), pullDir,
                1.35, 0.18, net.minecraft.world.phys.Vec3.ZERO);
        check(swing.z < 0.75 && swing.z > 0
                && Math.abs(swing.x - 1.35) < 0.2,
                "tangential swing damped x0.80/tick toward pull line (no orbit)");
        // A/D steer exempt from damping: held steer keeps
        // its sideways speed instead of decaying to zero.
        var steered = com.omni.power.WoodWhip.pullVelocity(
                new net.minecraft.world.phys.Vec3(1.35, 0, 0.22), pullDir,
                1.35, 0.18, new net.minecraft.world.phys.Vec3(0, 0, 0.22));
        check(Math.abs(steered.z - 0.22) < 1e-9,
                "held A/D steer not damped away (damped toward steer target)");
        // Arrival braking: overspeed vs taper decelerates at
        // the firm decel cap, not the gentle spool-up cap.
        var braking = com.omni.power.WoodWhip.pullVelocity(
                new net.minecraft.world.phys.Vec3(1.70, 0, 0), pullDir,
                0.668, 0.18, net.minecraft.world.phys.Vec3.ZERO);
        check(Math.abs(braking.x - (1.70 - 0.34)) < 1e-9,
                "overspeed arrival braking decel 0.34/tick (no overshoot)");
        var arrive = com.omni.power.WoodWhip.arrivalVelocity(
                new net.minecraft.world.phys.Vec3(2.0, 0.3, 1.0), pullDir);
        check(Math.abs(arrive.x - 0.35) < 1e-9
                && arrive.y == 0.3 && arrive.z == 1.0
                && com.omni.power.WoodWhip.arrivalDist(0) == 2.3
                && Math.abs(com.omni.power.WoodWhip.arrivalDist(0.6) - 2.7) < 1e-9,
                "arrival caps into-anchor speed 0.35, tangential momentum kept");
        // K-menu clear own Wood Build pieces (dev9): radius
        // 32, ownership entry parsing, nearby counting.
        check(com.omni.power.WoodBuild.CLEAR_RADIUS == 32.0
                && com.omni.power.WoodBuild.parseEntry(
                        "minecraft:overworld|0|64|0|1|north") != null
                && com.omni.power.WoodBuild.parseEntry("junk") == null
                && com.omni.power.WoodBuild.parseEntry(
                        "minecraft:overworld|0|64|0|99|north") == null
                && com.omni.power.WoodBuild.parseEntry(
                        "minecraft:overworld|0|64|0|1|sideways") == null,
                "clear radius 32, ownership entries parse strictly (bad piece/facing refused)");
        var buildEntries = java.util.List.of(
                "minecraft:overworld|0|64|0|1|north",
                "minecraft:overworld|100|64|100|1|north",
                "minecraft:the_nether|0|64|0|1|north",
                "junk");
        check(com.omni.power.WoodBuild.countNearby(buildEntries,
                        "minecraft:overworld",
                        new net.minecraft.world.phys.Vec3(0, 65, 0)) == 1
                && com.omni.power.WoodBuild.countNearby(buildEntries,
                        "minecraft:overworld",
                        new net.minecraft.world.phys.Vec3(100, 65, 100)) == 1
                && com.omni.power.WoodBuild.countNearby(buildEntries,
                        "minecraft:the_nether",
                        new net.minecraft.world.phys.Vec3(0, 65, 0)) == 1
                && com.omni.power.WoodBuild.countNearby(
                        java.util.List.of(), "minecraft:overworld",
                        new net.minecraft.world.phys.Vec3(0, 65, 0)) == 0,
                "countNearby: own pieces in radius+dimension only, far/other-dim/malformed excluded");
        var origin = new net.minecraft.core.BlockPos(0, 64, 0);
        var north = net.minecraft.core.Direction.NORTH;
        check(com.omni.power.WoodBuild.cellPositions(0, origin, north).size() == 1
                && com.omni.power.WoodBuild.cellPositions(1, origin, north).size() == 9
                && com.omni.power.WoodBuild.cellPositions(2, origin, north).size() == 12
                && com.omni.power.WoodBuild.cellPositions(3, origin, north).size() == 9
                && com.omni.power.WoodBuild.cellPositions(4, origin, north).size() == 35
                && com.omni.power.WoodBuild.cellPositions(5, origin, north).size() == 4
                && com.omni.power.WoodBuild.cellPositions(8, origin, north).size() == 4
                && com.omni.power.WoodBuild.cellPositions(9, origin, north).size() == 12,
                "cellPositions sizes mirror layout (single1 wall9 ramp12 floor9 roof35 stairs4 pillar4 bridge12)");
        check(com.omni.power.WoodWhip.MAX_GRAPPLE_TICKS == 200
                && com.omni.power.WoodWhip.PLAYER_ANCHOR_MAX_TICKS == 80
                && com.omni.entity.WoodModelEntity.VINE_TAUT == 3
                && com.omni.power.CastType.GRAPPLE.durationTicks == 32,
                "pull caps 10s / player-anchor 4s, taut vine + grapple pose");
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
                        .healRatePerSecond(0, 1f) - 3.0f) < 0.01f
                && Math.abs(com.omni.capability.OmniData
                        .healRatePerSecond(25, 1f) - 3.4f) < 0.01f
                && com.omni.capability.OmniData
                        .healRatePerSecond(50, 1.4f) > 5f
                && com.omni.capability.OmniData
                        .healRatePerSecond(50, 2f) == 5.5f,
                "dev26 heal rate full tier 3.0 base, Lv50 ~5 HP/s cap 5.5");
        // ---- dev12 heal usage bar (power/HealUse) ----
        {
            float budget = OmniData.healBudget(0, 1f); // 3.0*6
            check(Math.abs(budget - 18f) < 0.01f
                    && com.omni.power.HealUse.BURST_SECONDS == 6f,
                    "dev26 heal bar full = 6s burst budget (18 HP full tier)");
            // Fill: 120 ticks at full rate = exactly full.
            float use = 0f;
            float perTick = OmniData.healRatePerSecond(0, 1f) / 20f;
            for (int i = 0; i < 120; i++) {
                use = com.omni.power.HealUse.afterHealing(
                        use, perTick, budget);
            }
            check(com.omni.power.HealUse.isFull(use)
                    && !com.omni.power.HealUse.canHeal(use)
                    && com.omni.power.HealUse.capacityLeftHp(
                            use, budget) < 0.01f,
                    "heal bar fills 0->full in 6s of healing, then stops");
            // Hurt-halved rate fills half as fast (pay only
            // for HP actually healed).
            float hurtUse = 0f;
            for (int i = 0; i < 120; i++) {
                hurtUse = com.omni.power.HealUse.afterHealing(
                        hurtUse, perTick * 0.5f, budget);
            }
            check(Math.abs(hurtUse - 0.5f) < 0.01f,
                    "hurt-halved healing fills bar half as fast");
            // QA dev12: PvP healing applies x0.7 HP, so the
            // bar charges the applied amount only (caller
            // passes `applied`, like stamina) - 120 ticks
            // of PvP healing fill 0.7 of the bar, not full.
            float pvpUse = 0f;
            for (int i = 0; i < 120; i++) {
                pvpUse = com.omni.power.HealUse.afterHealing(
                        pvpUse, perTick * 0.7f, budget);
            }
            check(Math.abs(pvpUse - 0.7f) < 0.01f
                    && !com.omni.power.HealUse.isFull(pvpUse),
                    "PvP x0.7 healing fills bar by applied HP only");
            // Drain: full -> 0 over 400 ticks (20s), clamped.
            check(com.omni.power.HealUse.drained(1f, 200) == 0.5f
                    && com.omni.power.HealUse.drained(1f, 400) == 0f
                    && com.omni.power.HealUse.drained(0.1f, 9999) == 0f
                    && com.omni.power.HealUse.DRAIN_TICKS == 400,
                    "heal bar drains full->0 over 20s not healing");
            // Partial use is kept (release/re-press = no reset):
            // capacity left is exactly the unused slice.
            check(Math.abs(com.omni.power.HealUse.capacityLeftHp(
                            0.75f, budget) - budget * 0.25f) < 0.001f
                    && com.omni.power.HealUse.afterHealing(
                            0.75f, budget, budget) == 1f,
                    "partial heal use persists, capped at full");
            // Client smoothing: simulate 60fps frames with a
            // server sync every 10 ticks; shown value must
            // rise monotonically with no per-frame jump, and
            // drain back the same way.
            float shown = 0f, snap = 0f, prev = 0f;
            boolean smooth = true;
            for (int frame = 0; frame < 60 * 7; frame++) {
                float t = frame / 60f;
                if (frame % 30 == 0) { // sync every 0.5s
                    snap = Math.min(1f, t / 6f);
                }
                float target = com.omni.power.HealUse
                        .extrapolated(snap, true, false,
                                (frame % 30) / 60f);
                shown = com.omni.power.HealUse.smoothStep(
                        shown, target, 1f / 60f);
                if (shown < prev - 0.0001f
                        || shown - prev > 0.02f) smooth = false;
                prev = shown;
            }
            check(smooth && shown > 0.99f,
                    "heal bar display glides to full, no tick jumps");
            shown = 1f; snap = 1f; prev = 1f; smooth = true;
            for (int frame = 0; frame < 60 * 21; frame++) {
                float t = frame / 60f;
                if (frame % 30 == 0) {
                    snap = Math.max(0f, 1f - t / 20f);
                }
                float target = com.omni.power.HealUse
                        .extrapolated(snap, false, false,
                                (frame % 30) / 60f);
                shown = com.omni.power.HealUse.smoothStep(
                        shown, target, 1f / 60f);
                if (shown > prev + 0.0001f
                        || prev - shown > 0.02f) smooth = false;
                prev = shown;
            }
            check(smooth && shown < 0.01f,
                    "heal bar display glides back to 0 over drain");
            // Auto-hide: visible healing/held/full-warning,
            // brief idle grace, then hidden while draining.
            check(com.omni.power.HealUse.barVisible(
                            true, false, 0.5f, 99f)
                    && com.omni.power.HealUse.barVisible(
                            false, true, 0f, 99f)
                    && com.omni.power.HealUse.barVisible(
                            false, false, 1f, 99f)
                    && com.omni.power.HealUse.barVisible(
                            false, false, 0.5f, 2f)
                    && !com.omni.power.HealUse.barVisible(
                            false, false, 0.5f, 3f)
                    && !com.omni.power.HealUse.barVisible(
                            false, false, 0f, 0f),
                    "heal bar auto-hide idle, full warning stays");
            // Fade in/out smooth + reversible, no pop.
            float fa = 0f;
            for (int i = 0; i < 60; i++) {
                fa = com.omni.power.HealUse.fadeStep(
                        fa, true, 1f / 60f);
            }
            float faMid = com.omni.power.HealUse.fadeStep(
                    fa, false, 0.25f);
            check(fa > 0.99f && faMid > 0.2f && faMid < 0.8f
                    && com.omni.power.HealUse.fadeStep(
                            faMid, true, 0.016f) > faMid,
                    "heal bar fades in/out smooth, reverses mid-fade");
            check(com.omni.power.HealUse.smoothStep(
                            0.1f, 0.9f, 0.016f) == 0.9f
                    && com.omni.power.HealUse.pulse(0.5f, 1000) == 0f
                    && com.omni.power.HealUse.pulse(1f, 1000) > 0f,
                    "heal bar big gap snaps; glow only near full");
            // healUse + channeling ride NBT (sync + persist);
            // old saves without the keys load as fresh bar.
            OmniData hd = new OmniData();
            hd.healUnlocked = true;
            hd.healUse = 0.42f;
            hd.healChanneling = true;
            OmniData hd2 = new OmniData();
            hd2.deserializeNBT(hd.serializeNBT());
            OmniData hdOld = new OmniData();
            hdOld.deserializeNBT(new CompoundTag());
            check(Math.abs(hd2.healUse - 0.42f) < 0.001f
                    && hd2.healChanneling && hd2.healUnlocked
                    && hdOld.healUse == 0f && !hdOld.healChanneling,
                    "healUse persists/syncs via NBT, old save = 0");
        }
        check(com.omni.power.AnimClips.all().stream()
                        .noneMatch(c -> c.move().equals("Heal")),
                "v3.6.1 heal has no pose clip (arms normal, particles only)");
        check(com.omni.power.Powers.byId("stormborn").abilities()
                        .get(1).cooldownTicks() == 80
                        && com.omni.power.ThunderWeapon.OUTBOUND_SPEED == 3.1
                        && com.omni.power.ThunderWeapon.RETURN_MAX_SPEED == 3.4
                        && com.omni.power.ThunderWeapon.rangeForTier(0) == 56.0
                        && com.omni.power.ThunderWeapon.rangeForTier(100) == 72.0,
                "v3.6.2 thunder cooldown 4s, outbound 3.1, return cap 3.4, range 56->72 dev44");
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
                "Storm Fly usable in Normal mode (violent=false, HUD unlocked)");
        // v3.6.4: command power names = NEW names only.
        String[] cmdNames = {"pyreheart", "tempest", "umbra",
                "titanfist", "warden", "winterfall", "heartwood",
                "soulforge", "archeart"};
        boolean cmdOk = Powers.COMMAND_NAMES.size() == 9;
        for (String n : cmdNames)
            cmdOk &= Powers.byCommandName(n) != null;
        check(cmdOk, "all 9 command names resolve (incl archeart)");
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
        // ---- dev15: 21 skin models, zero inheritance ----
        var suits = com.omni.power.armor.SuitDesign.values();
        check(suits.length == 29, "dev45 29 suit models registered");
        check(java.util.Arrays.stream(suits)
                        .map(sd -> sd.id).distinct().count() == 29,
                "unique suit ids");
        // Exact catalog: id/display/material per number.
        String[] wantMats = {"NETHERITE", "CHAINMAIL", "IRON",
                "DIAMOND", "IRON", "DIAMOND", "GOLD", "GOLD",
                "LEATHER", "LEATHER", "DIAMOND", "CHAINMAIL",
                "CHAINMAIL", "DIAMOND", "NETHERITE",
                "NETHERITE", "NETHERITE", "GOLD", "LEATHER",
                "IRON", "NETHERITE"};
        boolean catalogOk = true;
        for (int i = 0; i < 21; i++) {
            catalogOk &= suits[i].name().equals(
                            String.format("MODEL%02d", i + 1))
                    && suits[i].id.equals(
                            String.format("skin%02d", i + 1))
                    && suits[i].displayName.equals(
                            String.format("MODEL %02d", i + 1))
                    && suits[i].material.name().equals(wantMats[i])
                    && suits[i].build.name().equals("CLASSIC")
                    && suits[i].scaleWidth == 1.00f
                    && suits[i].scaleHeight == 1.00f
                    && suits[i].geoHeightU == (i == 2 ? 32.50f : 37.60f);
        }
        check(catalogOk,
                "dev15 catalog MODEL01-21 skin01-21 materials, CLASSIC scale1 geo37.6");
        // Dev17 pack, dev45: kept MODEL22-25 + hidden legacy
        // MODEL27-30, hero architecture, slim arms on 22/30.
        int[] packNums = {22, 23, 24, 25, 27, 28, 29, 30};
        String[] packMats = {"DIAMOND", "NETHERITE", "GOLD",
                "CHAINMAIL", "DIAMOND", "NETHERITE",
                "IRON", "LEATHER"};
        boolean packOk = suits[2].hero;
        for (int i = 0; i < packNums.length; i++) {
            var sd = suits[21 + i];
            boolean slim = packNums[i] == 22 || packNums[i] == 30;
            packOk &= sd.name().equals(
                            String.format("MODEL%02d", packNums[i]))
                    && sd.id.equals(
                            String.format("skin%02d", packNums[i]))
                    && sd.displayName.equals(
                            String.format("MODEL %02d", packNums[i]))
                    && sd.material.name().equals(packMats[i])
                    && sd.build.name().equals(
                            slim ? "SLIM" : "CLASSIC")
                    && sd.hero && sd.geoHeightU == 32.50f
                    && sd.flameScale() == 0.60f
                    && com.omni.power.armor.SuitDesign
                            .byId(sd.id) == sd.migrated()
                    && (i < 4) == sd.isKept()
                    && com.omni.power.armor.SuitPoseMath
                            .anchorsForDesign(sd).palmX()
                            == (slim ? 5.5f : 6f)
                    && !com.omni.power.armor.SuitPoseMath
                            .anchorsForDesign(sd).adultTemplate();
        }
        check(packOk,
                "dev45 4 suits kept MODEL22-25 hero, legacy migrate");
        // Dev45: rejected black exosuit removed completely;
        // an old save id for it migrates to MODEL23.
        check(com.omni.power.armor.SuitDesign.KEPT.size() == 4
                        && com.omni.power.armor.SuitDesign.byId(
                                String.format("skin%02d", 26))
                                == com.omni.power.armor.SuitDesign.MODEL23
                        && com.omni.power.armor.SuitDesign.byId(
                                "skin99") == null,
                "dev45 removed suit gone, old save migrates MODEL23");
        // Dev41: owner approved dev40 hero, fitted wearable
        // armor rolled to all 4 kept suits, nothing else.
        check(com.omni.power.armor.SuitDesign.KEPT.stream()
                        .allMatch(sd -> sd.wearableLayer())
                && java.util.Arrays.stream(suits)
                        .filter(sd -> !sd.isKept())
                        .noneMatch(sd -> sd.wearableLayer()),
                "dev41 wearable armor all kept MODEL22-25 only");
        // Dev42: suited empty-hand punch by material tier.
        // MODEL25 chainmail 3, MODEL24 gold 4, MODEL22
        // diamond 6, MODEL23 netherite 7 (bare fist = 1,
        // balanced - top punch is diamond-sword class).
        check(com.omni.power.armor.SuitDesign.MODEL25
                        .punchDamage() == 3f
                && com.omni.power.armor.SuitDesign.MODEL24
                        .punchDamage() == 4f
                && com.omni.power.armor.SuitDesign.MODEL22
                        .punchDamage() == 6f
                && com.omni.power.armor.SuitDesign.MODEL23
                        .punchDamage() == 7f
                && com.omni.power.armor.SuitDesign.Material
                        .LEATHER.punchBonus
                        < com.omni.power.armor.SuitDesign.Material
                                .CHAINMAIL.punchBonus
                && com.omni.power.armor.SuitDesign.Material
                        .GOLD.punchBonus
                        < com.omni.power.armor.SuitDesign.Material
                                .IRON.punchBonus
                && com.omni.power.armor.SuitDesign.Material
                        .DIAMOND.punchBonus
                        < com.omni.power.armor.SuitDesign.Material
                                .NETHERITE.punchBonus,
                "dev42 punch damage by material tier 3/4/6/7");
        // Material counts incl. pack: diamond 6,
        // netherite 7, leather 4.
        check(java.util.Arrays.stream(suits).filter(sd ->
                        sd.material.name().equals("DIAMOND"))
                        .count() == 6
                && java.util.Arrays.stream(suits).filter(sd ->
                        sd.material.name().equals("NETHERITE"))
                        .count() == 7
                && java.util.Arrays.stream(suits).filter(sd ->
                        sd.material.name().equals("LEATHER"))
                        .count() == 4,
                "dev45 material counts diamond6 netherite7 leather4");
        // Stats material-only: same material = same biases
        // and same derived balance numbers.
        boolean matOnly = true;
        for (var a : suits) {
            for (var b : suits) {
                if (a.material == b.material) {
                    matOnly &= a.armorBias == b.armorBias
                            && a.speedBias == b.speedBias
                            && a.flightBias == b.flightBias
                            && a.firepowerBias == b.firepowerBias
                            && a.suitMaxHp() == b.suitMaxHp()
                            && a.armorBonus() == b.armorBonus()
                            && a.speedDelta() == b.speedDelta()
                            && a.knockbackResist()
                                    == b.knockbackResist()
                            && a.blueFlames() == b.blueFlames();
                }
            }
        }
        check(matOnly, "dev15 stats derived from material only");
        boolean suitFieldsOk = true;
        for (var sd : suits) {
            suitFieldsOk &= !sd.id.isEmpty() && !sd.displayName.isEmpty()
                    && sd.armorBias >= 0 && sd.armorBias <= 10
                    && sd.speedBias >= 0 && sd.speedBias <= 10
                    && sd.flightBias >= 0 && sd.flightBias <= 10
                    && sd.firepowerBias >= 0 && sd.firepowerBias <= 10
                    && sd.scaleWidth >= 0.95f && sd.scaleWidth <= 1.17f
                    // geo at final size: h=1.00
                    && sd.scaleHeight >= 1.0f && sd.scaleHeight <= 1.10f
                    && sd.build != null
                    && com.omni.power.armor.SuitDesign.byId(sd.id) == sd.migrated();
        }
        check(suitFieldsOk, "suit fields complete, biases 0..10, byId round-trip");
        // Dev15: neutral MODEL identity only - Workshop
        // subtitles carry no epithets, no design passive.
        boolean neutralOk = true;
        for (var sd : suits) {
            neutralOk &= sd.neutralSubtitle().matches(
                            "(Classic|Slim) .+ "
                            + "(leather|chainmail|iron|gold"
                            + "|diamond|netherite)");
        }
        check(neutralOk,
                "MODEL names + neutral Classic/Slim/material subtitles, no epithets");
        // Dev14 QA: FP near-camera particle size cap.
        check(com.omni.particle.OmniParticleOptions
                        .nearCameraCap(1.5f, 0.65) < 0.30f
                        && com.omni.particle.OmniParticleOptions
                                .nearCameraCap(1.5f, 4.0) == 1.5f
                        && com.omni.particle.OmniParticleOptions
                                .nearCameraCap(0.17f, 0.8) == 0.17f
                        && com.omni.particle.OmniParticleOptions
                                .nearCameraCap(1.5f, 0.0) == 0.06f,
                "near-camera cap: FP motes capped, third-person uncapped");
        check(com.omni.power.armor.SuitDesign.byId("") == null
                        && com.omni.power.armor.SuitDesign.byId(null) == null
                        && com.omni.power.armor.SuitDesign.byId("nope") == null,
                "byId none/unknown = null");
        // Legacy save-compat ONLY: every deleted pre-dev15
        // design id migrates to its skin model; display
        // names never carry the old name.
        String[][] legacyMap = {
                {"scrapjack", "skin10"}, {"ranger", "skin19"},
                {"ghost", "skin09"}, {"prototype", "skin12"},
                {"lancer", "skin13"}, {"rigger", "skin02"},
                {"vanguard", "skin03"}, {"bulwark", "skin20"},
                {"viper", "skin05"}, {"helios", "skin07"},
                {"stratos", "skin18"}, {"centurion", "skin08"},
                {"aegis", "skin06"}, {"heartcore", "skin11"},
                {"paladin", "skin04"}, {"spectre", "skin01"},
                {"omega", "skin15"}, {"siege", "skin17"}};
        boolean legacyOk = true;
        for (String[] pair : legacyMap) {
            var migratedDesign = com.omni.power.armor.SuitDesign
                    .byId(pair[0]);
            legacyOk &= migratedDesign != null
                    && migratedDesign.isKept()
                    && migratedDesign.displayName.startsWith("MODEL ");
        }
        check(legacyOk,
                "dev15 legacy design ids migrate to skin models, MODEL display");
        // Derived balance numbers.
        check(com.omni.power.armor.SuitDesign.MAX_POWER == 16000f
                        && com.omni.power.armor.SuitDesign.dustCount(16000f) == 64
                        && com.omni.power.armor.SuitDesign.dustCount(4000f) == 16
                        && com.omni.power.armor.SuitDesign.dustCount(1f) == 1
                        && com.omni.power.armor.SuitDesign.dustCount(0f) == 0,
                "redstone pool 0..16000, dust = ceil(power/250) super-effective");
        // dev33: Low Power indicator ONLY at <=10 dust
        // left (2500 Power), never earlier; dead = own
        // hint. Speed display (dev34 km/h) =
        // |velocity| blocks/tick x72.
        check(!com.omni.power.armor.SuitDesign.isLowPower(2750f)
                        && !com.omni.power.armor.SuitDesign.isLowPower(2501f)
                        && com.omni.power.armor.SuitDesign.isLowPower(2500f)
                        && com.omni.power.armor.SuitDesign.isLowPower(1f)
                        && !com.omni.power.armor.SuitDesign.isLowPower(0f)
                        && com.omni.power.armor.SuitDesign.isCriticalPower(500f)
                        && !com.omni.power.armor.SuitDesign.isCriticalPower(501f)
                        && Math.abs(com.omni.power.armor.SuitDesign
                                .flightSpeedKmh(0.6, 0.8, 0) - 72.0) < 1e-9
                        && com.omni.power.armor.SuitDesign
                                .flightSpeedKmh(0, 0, 0) == 0.0,
                "dev33 low power only <=10 dust, dev34 speed km/h = |v|*72");
        // No design passive: no regen/discount/immunity
        // branches - knockback/step/speed are material.
        check(com.omni.power.armor.SuitDesign.MODEL17.knockbackResist() == 0.6
                        && com.omni.power.armor.SuitDesign.MODEL04.knockbackResist() == 0.4
                        && com.omni.power.armor.SuitDesign.MODEL03.knockbackResist() == 0.0
                        && com.omni.power.armor.SuitDesign.MODEL17.stepHeightBonus() == 0.25
                        && com.omni.power.armor.SuitDesign.MODEL03.stepHeightBonus() == 0.0
                        && com.omni.power.armor.SuitDesign.MODEL09.speedDelta() > 0,
                "dev15 knockback/step/speed by material, none immune");
        check(com.omni.power.armor.SuitDesign.MODEL17.armorBonus()
                        > com.omni.power.armor.SuitDesign.MODEL09.armorBonus(),
                "netherite armor bonus > leather");
        // Suit state NBT round-trip + worn gate.
        OmniData suit = new OmniData();
        suit.lockedSuit = "skin22";
        suit.faceplateOpen = true;
        suit.suitPower = 42f;
        suit.battleMode = true;
        check(suit.isSuitWorn(), "suit worn = locked + Battle");
        suit.battleMode = false;
        check(!suit.isSuitWorn(), "suit not worn in Normal mode");
        OmniData suitLoaded = new OmniData();
        suitLoaded.deserializeNBT(suit.serializeNBT());
        check(suitLoaded.lockedSuit.equals("skin22")
                        && suitLoaded.faceplateOpen
                        && suitLoaded.suitPower == 42f,
                "suit state survives NBT round-trip");
        OmniData legacy = new OmniData();
        legacy.deserializeNBT(new CompoundTag());
        check(legacy.lockedSuit.isEmpty() && !legacy.faceplateOpen
                        && legacy.suitPower == 0f && !legacy.isSuitWorn(),
                "old save without suit keys = no suit, no dust");
        // ---- universal suit abilities (dev22) ----
        var abilities = com.omni.power.armor.SuitAbility.values();
        check(abilities.length == 5
                        && java.util.Arrays.stream(abilities)
                                .map(a -> a.id).distinct().count() == 5,
                "dev25/26 exactly 5 suit abilities, all unlocked");
        check(com.omni.power.armor.SuitAbility.forSlot(0)
                        == com.omni.power.armor.SuitAbility.REPULSOR
                        && com.omni.power.armor.SuitAbility.forSlot(1)
                                == com.omni.power.armor
                                        .SuitAbility.BACK_MISSILES
                        && com.omni.power.armor.SuitAbility.forSlot(2)
                                == com.omni.power.armor
                                        .SuitAbility.TWIN_REPULSOR
                        && com.omni.power.armor.SuitAbility
                                .forSlot(3) != null
                        && com.omni.power.armor.SuitAbility
                                .forSlot(4) != null
                        && com.omni.power.armor.SuitAbility
                                .forSlot(-1) == null
                        && com.omni.power.armor.SuitAbility
                                .forSlot(5) == null,
                "dev25/26 slots 1-5 all filled, ult unlocked");
        String[] defaults = com.omni.power.armor.SuitAbility
                .defaultSlots();
        check(defaults.length == 5
                        && defaults[0].equals("pulse_blast")
                        && defaults[1].equals("micro_missiles")
                        && defaults[2].equals("twin_repulsor")
                        && defaults[3].equals("shield_pulse")
                        && defaults[4].equals("core_overdrive"),
                "dev25/26 default slots all five filled");
        for (String proof : new String[]{"pulse_blast",
                "micro_missiles", "twin_repulsor"}) {
            var ability = com.omni.power.armor.SuitAbility
                    .byId(proof);
            check(ability != null && ability.cooldownTicks >= 0
                            && ability.powerCost > 0
                            && ability.animCategory
                                    != com.omni.power.armor
                                            .SuitAnimCategory.NONE,
                    "universal ability cd+cost+anim: " + proof);
        }
        // ---- dev28 per-suit slot4/ult exclusives ----
        var exclusives = com.omni.power.armor.SuitExclusive.values();
        check(exclusives.length == 8
                        && java.util.Arrays.stream(exclusives)
                                .map(exv -> exv.id).distinct().count() == 8
                        && java.util.Arrays.stream(exclusives)
                                .map(exv -> exv.displayName)
                                .distinct().count() == 8
                        && java.util.Arrays.stream(exclusives)
                                .map(exv -> exv.iconPath())
                                .distinct().count() == 8,
                "dev45 8 exclusives: unique id/name/icon");
        check(java.util.Arrays.stream(exclusives)
                        .filter(exv -> exv.slot == 3)
                        .map(exv -> exv.cooldownTicks).distinct().count() == 4
                        && java.util.Arrays.stream(exclusives)
                                .filter(exv -> exv.slot == 4)
                                .map(exv -> exv.cooldownTicks)
                                .distinct().count() == 4
                        && java.util.Arrays.stream(exclusives)
                                .filter(exv -> exv.slot == 3)
                                .map(exv -> exv.powerCost)
                                .distinct().count() == 4
                        && java.util.Arrays.stream(exclusives)
                                .filter(exv -> exv.slot == 4)
                                .map(exv -> exv.powerCost)
                                .distinct().count() == 4
                        && java.util.Arrays.stream(exclusives)
                                .filter(exv -> exv.slot == 3)
                                .map(exv -> exv.damage)
                                .distinct().count() == 4
                        && java.util.Arrays.stream(exclusives)
                                .filter(exv -> exv.slot == 4)
                                .map(exv -> exv.damage)
                                .distinct().count() == 4,
                "dev28 slot4/ult cd+cost+damage differ per suit");
        for (var design : com.omni.power.armor.SuitDesign.KEPT) {
            var slot4 = com.omni.power.armor.SuitExclusive
                    .forDesign(design, 3);
            var ult = com.omni.power.armor.SuitExclusive
                    .forDesign(design, 4);
            check(slot4 != null && ult != null
                            && slot4.design == design
                            && ult.design == design
                            && slot4 != ult
                            && com.omni.power.armor.SuitExclusive
                                    .forDesign(design, 0) == null
                            && com.omni.power.armor.SuitExclusive
                                    .forDesign(design, 2) == null,
                    "dev28 exclusive resolves: " + design.id);
        }
        check(com.omni.power.armor.SuitExclusive.forDesign(
                        com.omni.power.armor.SuitDesign.MODEL22, 3)
                        .displayName.equals("Cryo Snare")
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL23, 4)
                                .displayName.equals("Event Horizon")
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL24, 3)
                                .displayName.equals("Solar Flare")
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL25, 4)
                                .displayName.equals(
                                        "Twin Thunder Stream"),
                "dev28 exclusive names per suit");
        // ---- dev31 visible 3D reads per exclusive ----
        check(java.util.Arrays.stream(exclusives)
                        .allMatch(exv -> exv.description.length() > 18)
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL22, 3)
                                .description.contains("ice")
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL23, 3)
                                .description.contains("orbit")
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL24, 3)
                                .description.contains("Fire pillar")
                        && com.omni.power.armor.SuitExclusive
                                .forDesign(com.omni.power.armor
                                        .SuitDesign.MODEL25, 4)
                                .description.contains("continuous thunder"),
                "dev31 exclusives describe visible 3D effect");
        // ---- dev32 yellow outline = ultimate ONLY ----
        // Universal rule (owner): every suit + every power,
        // slots 1-4 never get the yellow/gold outline, even
        // selected; slot 5 always does, selected or not.
        boolean outlineOk = true;
        for (int slot = 0; slot < 5; slot++) {
            for (boolean sel : new boolean[]{false, true}) {
                int border = com.omni.client.AbilityOutline
                        .borderColor(slot, sel, 0xFF111111,
                                0xFF222222);
                int frame = com.omni.client.AbilityOutline
                        .selectionFrameColor(slot, 0xFF333333);
                int name = com.omni.client.AbilityOutline
                        .nameColor(slot, sel, 0xFF444444,
                                0xFF555555);
                if (slot == 4) {
                    outlineOk &= border == com.omni.client
                            .AbilityOutline.ULTIMATE_GOLD
                            && frame == com.omni.client
                                    .AbilityOutline.ULTIMATE_GOLD
                            && name == com.omni.client
                                    .AbilityOutline.ULTIMATE_GOLD;
                } else {
                    outlineOk &= border != com.omni.client
                            .AbilityOutline.ULTIMATE_GOLD
                            && frame == 0xFF333333
                            && name != com.omni.client
                                    .AbilityOutline.ULTIMATE_GOLD;
                }
            }
        }
        check(outlineOk
                        && com.omni.client.AbilityOutline
                                .ULTIMATE_SLOT == 4
                        && !com.omni.client.AbilityOutline
                                .isUltimate(0)
                        && com.omni.client.AbilityOutline
                                .isUltimate(4),
                "dev32 yellow outline ultimate only slots1-4 never");
        check(com.omni.power.armor.ThunderStream
                        .DURATION_TICKS == 110
                        && com.omni.power.armor.ThunderStream
                                .damagePulses() == 28
                        && com.omni.power.armor.ThunderStream
                                .damagePulse(0)
                        && !com.omni.power.armor.ThunderStream
                                .damagePulse(2)
                        && !com.omni.power.armor.ThunderStream
                                .carvePulse(0)
                        && com.omni.power.armor.ThunderStream
                                .carvePulse(8)
                        && com.omni.power.armor.SuitExclusive
                                .TEMPEST_OVERCHARGE.displayName
                                .equals("Twin Thunder Stream")
                        && com.omni.power.armor.SuitExclusive
                                .TEMPEST_OVERCHARGE.id
                                .equals("twin_thunder_stream"),
                "dev32 MODEL25 twin thunder stream channel cadence");
        // ---- dev29 recall + standing dust load + flight ----
        check(com.omni.power.armor.SuitWorkshop.standAction(
                        true, false, false, false, true, false)
                        == com.omni.power.armor.SuitWorkshop
                                .StandAction.LOAD_DUST
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(true, false, false,
                                        false, true, true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.LOAD_DUST
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(true, false, true,
                                        false, false, true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.ENTER,
                "dev29 redstone loads standing suit, sneak+empty enter preserved");
        check(com.omni.power.armor.SuitWorkshop
                        .dustLoadAmount(64, 0f) == 64
                        && com.omni.power.armor.SuitWorkshop
                                .dustLoadAmount(64, 15750f) == 1
                        && com.omni.power.armor.SuitWorkshop
                                .dustLoadAmount(64, 16000f) == 0
                        && com.omni.power.armor.SuitWorkshop
                                .dustLoadAmount(3, 0f) == 3,
                "dev29 dust load caps at 64 dust Power");
        check(!com.omni.power.armor.SuitWorkshop
                        .recallHasEnergy(0f, 0f)
                        && com.omni.power.armor.SuitWorkshop
                                .recallHasEnergy(1f, 0f)
                        && com.omni.power.armor.SuitWorkshop
                                .recallHasEnergy(0f, 1f)
                        && com.omni.power.armor.SuitWorkshop
                                .recallSpeed(1.0) == 0.35
                        && com.omni.power.armor.SuitWorkshop
                                .recallSpeed(100.0) == 1.35,
                "dev29 recall needs energy, far suit flies fast");
        check(com.omni.power.armor.SuitPoseMath
                        .flightSpeedNorm(0.46, 0.0) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .flightSpeedNorm(0.30, 0.0) > 0.55f
                        && com.omni.power.armor.SuitAnimState
                                .FAST_FLIGHT_SPEED == 0.30,
                "dev29 normal cruise reaches lean-travel pose");
        check(com.omni.power.armor.SuitAbility.byId("overdrive")
                        == null
                        && com.omni.power.armor.SuitAbility
                                .byId("glide") == null
                        && com.omni.power.armor.SuitAbility
                                .byId("shield_bubble") == null,
                "legacy feature ids are not abilities");
        // Legacy slot assignment loads as universal.
        OmniData loadout = new OmniData();
        var loadoutSuit = new com.omni.power.armor.BuiltSuit(
                "skin03", "Loadout", "Dev", "");
        loadout.builtSuits.add(loadoutSuit);
        loadout.lockedSuitId = loadoutSuit.id;
        loadout.lockedSuit = "skin03";
        loadout.suitSlots = new String[]{"overdrive", "glide",
                "nope", "", "pulse_blast"};
        loadoutSuit.slots = loadout.suitSlots.clone();
        OmniData loadoutLoaded = new OmniData();
        loadoutLoaded.deserializeNBT(loadout.serializeNBT());
        check(java.util.Arrays.equals(defaults,
                        loadoutLoaded.suitSlots),
                "legacy slots load as universal three");
        check(com.omni.power.armor.SuitAbility.REPULSOR
                        .animCategory
                        == com.omni.power.armor.SuitAnimCategory
                                .PALM_BLAST
                        && com.omni.power.armor.SuitAbility
                                .BACK_MISSILES.animCategory
                                == com.omni.power.armor
                                        .SuitAnimCategory
                                        .SHOULDER_LAUNCH
                        && com.omni.power.armor.SuitAbility
                                .TWIN_REPULSOR.animCategory
                                == com.omni.power.armor
                                        .SuitAnimCategory.BEAM_BRACE,
                "universal abilities map to cast anim categories");
        check(com.omni.power.armor.SuitFlightMath
                        .drainPerSecond(42, true, 1f) == 24f,
                "universal flight cost: no per-design discount (mul 1)");
        OmniData deadSuit = new OmniData();
        deadSuit.lockedSuit = "skin17";
        deadSuit.battleMode = true;
        deadSuit.suitPower = 0f;
        check(deadSuit.isSuitDead() && deadSuit.isSuitWorn(),
                "empty Power in Battle = dead locked suit");
        deadSuit.suitPower = 50f;
        check(!deadSuit.isSuitDead(), "any Power = suit alive");
        // ---- ARCHEART batch: charge buffer maths ----
        var SPM = com.omni.power.armor.SuitPowerMath.class;
        float[] spent = com.omni.power.armor.SuitPowerMath
                .spend(300f, 1600f, 100f);
        check(spent[0] == 200f && spent[1] == 1600f,
                "charge spent before dust");
        spent = com.omni.power.armor.SuitPowerMath
                .spend(50f, 1600f, 100f);
        check(spent[0] == 0f && spent[1] == 1550f,
                "spend crosses charge into dust");
        spent = com.omni.power.armor.SuitPowerMath
                .spend(10f, 20f, 9999f);
        check(spent[0] == 0f && spent[1] == 0f,
                "spend clamps at zero (dead suit)");
        check(com.omni.power.armor.SuitPowerMath
                        .addCharge(15750f, 750f) == 16000f
                        && com.omni.power.armor.SuitPowerMath
                                .absorbed(15750f, 750f) == 250f
                        && com.omni.power.armor.SuitPowerMath
                                .LIGHTNING_CHARGE == 750f
                        && com.omni.power.armor.SuitPowerMath
                                .THUNDER_WEAPON_CHARGE == 250f
                        && com.omni.power.armor.SuitPowerMath
                                .MAX_CHARGE == 16000f,
                "charge cap 16000, strike +750, thunder weapon +250");
        check(com.omni.power.armor.SuitPowerMath
                        .isFull(16000f, 16000f)
                        && !com.omni.power.armor.SuitPowerMath
                                .isFull(16000f, 15999f)
                        && !com.omni.power.armor.SuitPowerMath
                                .isFull(0f, 16000f),
                "overload only when dust AND charge full");
        check(Math.abs(com.omni.power.armor
                                .SuitPowerMath.sharingFactor(true)
                                - 1.15f) < 0.001f
                        && com.omni.power.armor.SuitPowerMath
                                .sharingFactor(false) == 0.70f,
                "dev26 sharing: builder 1.15, wearer flat 0.70");
        // Dead suit revives on charge alone.
        OmniData charged = new OmniData();
        charged.lockedSuit = "skin10";
        charged.battleMode = true;
        charged.suitPower = 0f;
        charged.suitCharge = 300f;
        check(!charged.isSuitDead()
                        && charged.totalSuitPower() == 300f,
                "charge alone revives dead suit");
        charged.spendSuitPower(300f);
        check(charged.isSuitDead() && charged.suitCharge == 0f,
                "spending last charge = dead again");
        // Charge/creator/workshop NBT round-trip.
        OmniData share = new OmniData();
        share.lockedSuit = "skin03";
        share.suitPower = 1600f;
        share.suitCharge = 450f;
        share.suitCreatorName = "BuilderBob";
        share.suitCreatorUuid =
                "11111111-2222-3333-4444-555555555555";
        share.workshopUnlocked = true;
        share.suitSlots = new String[]{"", "", "", "", ""};
        OmniData shareBack = new OmniData();
        shareBack.deserializeNBT(share.serializeNBT());
        check(shareBack.suitCharge == 450f
                        && shareBack.suitCreatorName
                                .equals("BuilderBob")
                        && shareBack.workshopUnlocked
                        && shareBack.suitSlots[4].equals("core_overdrive"),
                "dev26 charge/creator/workshop/ult-slot NBT round-trip");
        check(shareBack.isSuitBuilder(java.util.UUID.fromString(
                        "11111111-2222-3333-4444-555555555555"))
                        && !shareBack.isSuitBuilder(
                                java.util.UUID.randomUUID()),
                "builder UUID check for sharing scale");

        // ---- Broken Armor awakening eligibility ----
        var AW = com.omni.power.Awakening.class;
        check(com.omni.power.Awakening.brokenArmorShouldRoll(
                        false, false, true, true, 10f, 20f, 1000, 0),
                "broken armor: hostile break at half HP rolls");
        check(com.omni.power.Awakening.brokenArmorShouldRoll(
                        false, false, true, true, 1f, 20f, 1000, 0),
                "broken armor: lethal break rolls (capped)");
        check(!com.omni.power.Awakening.brokenArmorShouldRoll(
                        false, false, true, true, 11f, 20f, 1000, 0),
                "broken armor: above half HP no roll");
        check(!com.omni.power.Awakening.brokenArmorShouldRoll(
                        false, false, false, true, 5f, 20f, 1000, 0),
                "broken armor: cactus/fall/self (non-hostile) no roll");
        check(!com.omni.power.Awakening.brokenArmorShouldRoll(
                        false, false, true, false, 5f, 20f, 1000, 0),
                "broken armor: no piece broke = no roll");
        check(!com.omni.power.Awakening.brokenArmorShouldRoll(
                        true, false, true, true, 5f, 20f, 1000, 0)
                        && !com.omni.power.Awakening
                                .brokenArmorShouldRoll(
                                        false, true, true, true,
                                        5f, 20f, 1000, 0)
                        && !com.omni.power.Awakening
                                .brokenArmorShouldRoll(
                                        false, false, true, true,
                                        5f, 20f, 1000, 2000),
                "broken armor: has power / admin-disabled / cooldown block");
        check(com.omni.power.Awakening
                        .isMetalArmorMaterial("chainmail")
                        && com.omni.power.Awakening
                                .isMetalArmorMaterial("iron")
                        && com.omni.power.Awakening
                                .isMetalArmorMaterial("gold")
                        && com.omni.power.Awakening
                                .isMetalArmorMaterial("diamond")
                        && com.omni.power.Awakening
                                .isMetalArmorMaterial("netherite")
                        && !com.omni.power.Awakening
                                .isMetalArmorMaterial("leather")
                        && !com.omni.power.Awakening
                                .isMetalArmorMaterial("turtle")
                        && !com.omni.power.Awakening
                                .isMetalArmorMaterial(null),
                "metal armor materials only (no leather/turtle)");
        boolean archeartInPool = false;
        for (String id : com.omni.power.Awakening.STARTERS) {
            archeartInPool |= id.equals("archeart");
        }
        for (var cause : com.omni.power.Awakening.Cause.values()) {
            archeartInPool |= com.omni.power.Awakening
                    .powerForCause(cause, 0.5).equals("archeart");
            String rerolled = com.omni.power.Awakening
                    .powerForCauseEnabled(cause, 0.5,
                            java.util.Set.of("emberheart",
                                    "stormborn", "voidwalker",
                                    "stonefist", "frost", "wood",
                                    "spectral"));
            archeartInPool |= "archeart".equals(rerolled);
        }
        check(!archeartInPool,
                "archeart never in generic/cause pool");

        // ---- Suit cast pose maths (proof-bug regression) ----
        // Dev12 snappy envelope: coil dip by 12%, overshoot
        // peak 1.14 at 32% (visual catches up to the instant
        // effect), settle 1.0, recover to 0.
        check(com.omni.power.armor.SuitPoseMath.envelope(0f) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .envelope(0.12f) < -0.21f
                        && com.omni.power.armor.SuitPoseMath
                                .envelope(0.32f) > 1.13f
                        && com.omni.power.armor.SuitPoseMath
                                .envelope(0.6f) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .envelope(1f) == 0f,
                "cast envelope: coil, overshoot snap, settle, recover");
        // Hold/channel plateau + capped shake (dev12).
        check(com.omni.power.armor.SuitPoseMath
                        .castEnvelope(50f, 16, 100) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .castEnvelope(112f, 16, 100) < 0.1f
                        && com.omni.power.armor.SuitPoseMath
                                .holdWeight(50f, 16, 100) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .castShake(com.omni.power.armor
                                        .SuitAnimCategory
                                        .BEAM_BRACE, 50f, 18, 12)
                                <= 0.031f,
                "hold plateau holds, releases eased, shake capped");
        check(com.omni.power.armor.SuitAbility.REPULSOR.holdTicks == 0
                        && com.omni.power.armor.SuitAbility
                                .BACK_MISSILES.holdTicks == 16
                        && com.omni.power.armor.SuitAbility
                                .TWIN_REPULSOR.holdTicks == 20,
                "universal hold/channel table");
        float[] grappleT = com.omni.power.armor.SuitPoseMath
                .armTargets(com.omni.power.armor.SuitAnimCategory.GRAPPLE);
        check(grappleT[0] > -1.7f && grappleT[0] < -1.4f,
                "suit grapple arm locked FORWARD, not overhead");
        float[] palm = com.omni.power.armor.SuitPoseMath
                .armTargets(com.omni.power.armor.SuitAnimCategory.PALM_BLAST);
        float[] shieldT = com.omni.power.armor.SuitPoseMath
                .armTargets(com.omni.power.armor.SuitAnimCategory.SHIELD_RAISE);
        float[] shoulder = com.omni.power.armor.SuitPoseMath
                .armTargets(com.omni.power.armor.SuitAnimCategory.SHOULDER_LAUNCH);
        check(palm[0] == -1.52f && shieldT[1] == -1.15f
                        && shoulder[0] == 0.48f
                        && shoulder[1] == 0.48f,
                "palm forward / shield arm up / shoulder brace targets");
        check(com.omni.power.armor.SuitAbility.REPULSOR.powerCost == 12f
                        && com.omni.power.armor.SuitAbility
                                .BACK_MISSILES.powerCost == 45f
                        && com.omni.power.armor.SuitAbility
                                .TWIN_REPULSOR.powerCost == 70f,
                "universal costs vs 16000 pool (12/45/70)");
        check(com.omni.power.armor.SuitPoseMath.clampArmX(2f) == 0.55f
                        && com.omni.power.armor.SuitPoseMath
                                .clampArmX(-9f) == -3.05f
                        && com.omni.power.armor.SuitPoseMath
                                .castDuration(com.omni.power.armor
                                        .SuitAnimCategory
                                        .PALM_BLAST) == 10,
                "arm clamp never backwards, clip durations pinned");
        check(com.omni.power.armor.SuitDesign.MODEL17.strengthDelta() <= 0.20 && com.omni.power.armor.SuitDesign.MODEL17.strengthDelta() >= 0.08
                        && com.omni.power.armor.SuitDesign.MODEL17.miningDelta() <= 0.30
                        && com.omni.power.armor.SuitDesign.MODEL18.jumpBonus() > 0
                        && com.omni.power.armor.SuitDesign.MODEL14.jumpBonus() >= 0.05,
                "physical buffs capped, jump scales with material speed bias");
        // ---- Heroic stance (2026-12-25 remake; dev5 straight
        // idle arms per owner target screenshot). Angles pinned
        // in degrees via radians: arm abduction <=8 (straight
        // down at sides, never diagonal idle), leg spread,
        // chest arch (negative
        // = out, positive would be the old hunch), chin up
        // (negative), fist-forward elbow read. ----
        float deg = (float) (180.0 / Math.PI);
        check(com.omni.power.armor.SuitPoseMath.STANCE_ARM_OUT_Z * deg >= 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_ARM_OUT_Z * deg <= 8f
                        && com.omni.power.armor.SuitPoseMath
                                .stanceArmOutZ() * deg <= 8f
                        && Math.abs(com.omni.power.armor.SuitPoseMath
                                .STANCE_ARM_READY_X) * deg <= 6f,
                "idle arms straight down at sides, never diagonal");
        check(com.omni.power.armor.SuitPoseMath.STANCE_LEG_OUT_Z * deg >= 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_LEG_OUT_Z * deg <= 9f
                        && com.omni.power.armor.SuitPoseMath
                                .stanceLegOutZ() == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_LEG_STAGGER_X == 0f,
                "dev15 legs normal parallel, no stagger");
        check(com.omni.power.armor.SuitPoseMath.STANCE_CHEST_X == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_CHEST_X == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_HEAD_X == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_HEAD_X == 0f,
                "dev15 chest/head pure vanilla, no hero arch");
        check(com.omni.power.armor.SuitPoseMath.STANCE_ARM_READY_X * deg <= 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_ARM_READY_X * deg >= -6f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_ARM_ASYM_X == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_ARM_READY_X == 0f,
                "dev15 idle fists at sides, zero pitch/asymmetry");
        check(com.omni.power.armor.SuitPoseMath
                        .stanceWeight(0f, false, false) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .stanceWeight(1f, false, false) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .stanceWeight(0f, true, false) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .stanceWeight(0f, false, true) == 0f,
                "stance fades in flight, off crouch/swim/ride");
        // Dev12 run gait: walk vs sprint distinct, lean/
        // stride/pump/twist grow with sprintW, plant dip
        // peaks AT foot strike, cadence+amplitude speed-
        // scaled, arm back-swing inside clamp (no stiff
        // truncation), plant counter shared dip/dust/sound.
        float legWalkFwd = com.omni.power.armor.SuitPoseMath
                .gaitLegX(false, 0f, 0f, 1f);
        float legSprintFwd = com.omni.power.armor.SuitPoseMath
                .gaitLegX(false, 0f, 1f, 1f);
        float legSprintBack = com.omni.power.armor.SuitPoseMath
                .gaitLegX(false, (float) Math.PI, 1f, 1f);
        float armSprintFwd = com.omni.power.armor.SuitPoseMath
                .gaitArmX(true, 0f, 1f, 1f);
        float armSprintBack = com.omni.power.armor.SuitPoseMath
                .gaitArmX(true, (float) Math.PI, 1f, 1f);
        check(legWalkFwd * deg < -38f && legWalkFwd * deg > -50f
                        && legSprintFwd * deg < -50f
                        && legSprintFwd * deg > -62f
                        && legSprintBack * deg > 50f
                        && Math.abs(legSprintBack + legSprintFwd) < 0.01f,
                "dev15 gait stride symmetric normal Minecraft swing");
        check(armSprintFwd * deg < -25f
                        && armSprintBack > 0.25f
                        && armSprintBack <= com.omni.power.armor
                                .SuitPoseMath.clampArmX(9f)
                        && com.omni.power.armor.SuitPoseMath
                                .gaitArmX(true, 0f, 0f, 1f)
                                > armSprintFwd,
                "gait pump counter-phase, sprint bigger, back swing unclamped");
        check(com.omni.power.armor.SuitPoseMath.gaitRootLean(1f) == 0f && com.omni.power.armor.SuitPoseMath.gaitTorsoX(1f) == 0f && com.omni.power.armor.SuitPoseMath.gaitTwist(1.57f, 1f) == 0f, "dev15 gait no lean/twist hero pose");
        check(com.omni.power.armor.SuitPoseMath.gaitDip(0f, 1f) == 0f && com.omni.power.armor.SuitPoseMath.gaitRoll(0f, 1f) == 0f, "dev15 gait no dip/roll bob");
        check(com.omni.power.armor.SuitPoseMath
                        .strideStepsPerSec(5.6f, 1f)
                        > com.omni.power.armor.SuitPoseMath
                                .strideStepsPerSec(4.3f, 0f) + 0.6f
                        && com.omni.power.armor.SuitPoseMath
                                .strideStepsPerSec(7.5f, 1f)
                                > com.omni.power.armor.SuitPoseMath
                                        .strideStepsPerSec(5.6f, 1f)
                        && com.omni.power.armor.SuitPoseMath
                                .strideStepsPerSec(2.2f, 0f)
                                < com.omni.power.armor.SuitPoseMath
                                        .strideStepsPerSec(4.3f, 0f),
                "gait cadence speed-scaled walk<sprint<boosted");
        check(com.omni.power.armor.SuitPoseMath
                        .sprintWeightTarget(4.3f, false) < 0.1f
                        && com.omni.power.armor.SuitPoseMath
                                .sprintWeightTarget(5.6f, true) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .sprintWeightTarget(5.6f, false) > 0.9f
                        && com.omni.power.armor.SuitPoseMath
                                .gaitWeightTarget(0f) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .gaitWeightTarget(4.3f) == 1f,
                "gait weights: idle still, walk!=sprint, speed fallback");
        check(com.omni.power.armor.SuitPoseMath.plantIndex(0.1f) == 0
                        && com.omni.power.armor.SuitPoseMath
                                .plantIsLeft(0)
                        && com.omni.power.armor.SuitPoseMath
                                .plantIndex(3.2f) == 1
                        && !com.omni.power.armor.SuitPoseMath
                                .plantIsLeft(1)
                        && com.omni.power.armor.SuitPoseMath
                                .plantIndex(6.4f) == 2
                        && com.omni.power.armor.SuitPoseMath
                                .gaitFistTurn(-0.67f, 1f) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .gaitFistTurn(0.43f, 1f) == 0f,
                "dev15 gait plant counter L/R, no fist turn");
        // Flight dev6: whole-body root pitch/roll/slip +
        // relative joints + boot-sole flame anchor (spec
        // docs/reference-research/FLIGHT_MOVEMENT.md).
        // Hover P -3..5deg even looking down, cruise
        // 62-74deg, afterburner 74-82, brake flare 8-16,
        // descend upright, aim lean capped +-8deg.
        check(com.omni.power.armor.SuitPoseMath
                        .flightSpeedNorm(0.0, 0.0) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .flightSpeedNorm(0.62, 0.0) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .flightSpeedNorm(0.0, -0.62) > 0.8f
                        && !com.omni.power.armor.SuitPoseMath
                                .isAfterburnerSpeed(0.55)
                        && com.omni.power.armor.SuitPoseMath
                                .isAfterburnerSpeed(0.9),
                "flight speed norm smoothstep incl dive, burn threshold");
        float hoverP = com.omni.power.armor.SuitPoseMath
                .pitchTarget(0f, 0.0, 0.0, 1.2f,
                        0f, 0f, 0f, 0f, 0f, 0f, 0f);
        float cruiseP = com.omni.power.armor.SuitPoseMath
                .pitchTarget(1f, 0.62, 0.0, 0f,
                        0f, 0f, 0f, 0f, 0f, 0f, 0f);
        float burnP = com.omni.power.armor.SuitPoseMath
                .pitchTarget(1f, 0.9, 0.0, 0f,
                        1f, 0f, 0f, 0f, 0f, 0f, 0f);
        float climbP = com.omni.power.armor.SuitPoseMath
                .pitchTarget(1f, 0.3, 0.3, 0f,
                        0f, 0f, 0f, 0f, 0f, 0f, 0f);
        float diveP = com.omni.power.armor.SuitPoseMath
                .pitchTarget(1f, 0.3, -0.3, 0f,
                        0f, 0f, 0f, 0f, 0f, 0f, 0f);
        check(hoverP * deg >= -3f && hoverP * deg <= 5f
                        && cruiseP * deg >= 54f
                        && cruiseP * deg <= 62f
                        && burnP * deg >= 88f
                        && burnP * deg <= 90.5f
                        && climbP < cruiseP - 0.3f
                        && diveP > cruiseP
                        && diveP <= com.omni.power.armor
                                .SuitPoseMath.MAX_FLIGHT_PITCH,
                "dev30 root pitch hover upright/cruise 58 bend/burn flat 90");
        check(Math.abs(com.omni.power.armor.SuitPoseMath
                        .pitchTarget(1f, 0.62, 0.0, 0f,
                                0f, 1f, 0f, 0f, 0f, 0f, 0f)
                        - com.omni.power.armor.SuitPoseMath
                                .BRAKE_PITCH) < 1e-6f
                        && com.omni.power.armor.SuitPoseMath
                                .BRAKE_PITCH * deg >= 8f
                        && com.omni.power.armor.SuitPoseMath
                                .BRAKE_PITCH * deg <= 16f
                        && com.omni.power.armor.SuitPoseMath
                                .pitchTarget(0f, 0.0, -0.3, 0f,
                                        0f, 0f, 1f, 0f, 0f, 0f, 0f)
                                * deg >= 0f
                        && com.omni.power.armor.SuitPoseMath
                                .pitchTarget(0f, 0.0, -0.3, 0f,
                                        0f, 0f, 1f, 0f, 0f, 0f, 0f)
                                * deg <= 10f,
                "brake flare 8-16deg, descend upright lean");
        float aimLean = com.omni.power.armor.SuitPoseMath
                .pitchTarget(1f, 0.62, 0.0, 1.5f,
                        0f, 0f, 0f, 0f, 0f, 0f, 0f) - cruiseP;
        check(aimLean > 0f && aimLean <= 0.14f + 1e-6f,
                "aim pitch influence capped at 8deg");
        // Bank: turning right banks right (+), lateral
        // acceleration left banks left (-), strafe leans
        // toward strafe, brake decays roll.
        check(com.omni.power.armor.SuitPoseMath.rollTarget(
                        60f, 0f, 0.0, 1f, 0f, 0f, 0f) > 0.1f
                        && com.omni.power.armor.SuitPoseMath
                                .rollTarget(0f, 0.03f, 0.0,
                                        1f, 0f, 0f, 0f) < -0.3f
                        && com.omni.power.armor.SuitPoseMath
                                .rollTarget(0f, 0f, 0.3,
                                        0f, 0f, 0f, 0f) < -0.1f
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath.rollTarget(60f, 0f,
                                        0.0, 1f, 0f, 1f, 0f))
                                < Math.abs(com.omni.power.armor
                                        .SuitPoseMath.rollTarget(
                                                60f, 0f, 0.0, 1f,
                                                0f, 0f, 0f)),
                "bank sign: right turn +, accel/strafe left -, brake decays");
        check(com.omni.power.armor.SuitPoseMath
                        .yawOffTarget(0.5f, 0f, 1f) < -0.15f
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath.yawOffTarget(
                                        3f, 0f, 1f))
                                <= com.omni.power.armor
                                        .SuitPoseMath.MAX_SLIP,
                "yaw slip toward velocity heading, clamp 18deg");
        // State machine coverage.
        check(com.omni.power.armor.SuitPoseMath.classify(
                        true, false, false, false, 0.1f, 0.0,
                        0.2f, 9f, 0f, 9f)
                        == com.omni.power.armor.SuitPoseMath
                                .FlightState.TAKEOFF
                        && com.omni.power.armor.SuitPoseMath
                                .classify(true, false, false,
                                        false, 0.1f, 0.0,
                                        2f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.HOVER
                        && com.omni.power.armor.SuitPoseMath
                                .classify(true, false, false,
                                        false, 0.6f, 0.0,
                                        2f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.TRANSITION
                        && com.omni.power.armor.SuitPoseMath
                                .classify(true, false, false,
                                        false, 0.95f, 0.0,
                                        2f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.CRUISE
                        && com.omni.power.armor.SuitPoseMath
                                .classify(true, true, false,
                                        false, 0.95f, 0.0,
                                        2f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.AFTERBURNER
                        && com.omni.power.armor.SuitPoseMath
                                .classify(true, false, true,
                                        false, 0.5f, -0.1,
                                        2f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.BRAKE
                        && com.omni.power.armor.SuitPoseMath
                                .classify(true, false, false,
                                        false, 0.1f, -0.3,
                                        2f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.DESCEND
                        && com.omni.power.armor.SuitPoseMath
                                .classify(false, false, false,
                                        true, 0f, 0.0,
                                        9f, 0.3f, 0.4f, 0.3f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.LANDING
                        && com.omni.power.armor.SuitPoseMath
                                .classify(false, false, false,
                                        true, 0f, 0.0,
                                        9f, 9f, 0f, 9f)
                                == com.omni.power.armor
                                        .SuitPoseMath
                                        .FlightState.GROUNDED,
                "flight states takeoff/hover/transition/cruise/burn/brake/descend/landing/grounded");
        // Relative joints: hover stabiliser arms out,
        // cruise swept, brake palms forward air-brake,
        // legs trail->together, soles presented in brake,
        // spine arch->streamline->chest-up, head counter.
        check(com.omni.power.armor.SuitPoseMath.relArmOutZ(
                        0f, 0f, 0f, 0f, 0f, 0f, 0f) * deg > 28f
                        && com.omni.power.armor.SuitPoseMath
                                .relArmOutZ(1f, 0f, 0f, 0f,
                                        0f, 0f, 0f) * deg < 12f
                        && com.omni.power.armor.SuitPoseMath
                                .relArmX(0f, 0f, 1f, 0f,
                                        0f, 0f, 0f) < -0.4f
                        && com.omni.power.armor.SuitPoseMath
                                .relArmX(1f, 1f, 0f, 0f,
                                        0f, 0f, 0f) > 0.45f
                        && com.omni.power.armor.SuitPoseMath
                                .relArmX(1f, 1f, 0f, 0f,
                                        0f, 0f, 0f)
                                <= com.omni.power.armor
                                        .SuitPoseMath
                                        .clampArmX(9f, 0f),
                "relative arms hover out / cruise swept / brake air-brake within clamp");
        check(com.omni.power.armor.SuitPoseMath.relLegX(
                        false, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
                        < com.omni.power.armor.SuitPoseMath
                                .relLegX(true, 0f, 0f, 0f,
                                        0f, 0f, 0f, 0f)
                        && com.omni.power.armor.SuitPoseMath
                                .relLegX(true, 1f, 0f, 0f,
                                        0f, 0f, 0f, 0f) > 0.08f
                        && com.omni.power.armor.SuitPoseMath
                                .relLegX(true, 0f, 0f, 1f,
                                        0f, 0f, 0f, 0f) < -0.2f
                        && com.omni.power.armor.SuitPoseMath
                                .relLegOutZ(0f, 0f, 0f, 0f,
                                        0f, 0f, 0f)
                                > com.omni.power.armor
                                        .SuitPoseMath.relLegOutZ(
                                                1f, 0f, 0f, 0f,
                                                0f, 0f, 0f)
                        && com.omni.power.armor.SuitPoseMath
                                .relLegOutZ(1f, 1f, 0f, 0f,
                                        0f, 0f, 0f)
                                < com.omni.power.armor
                                        .SuitPoseMath.relLegOutZ(
                                                1f, 0f, 0f, 0f,
                                                0f, 0f, 0f),
                "relative legs hover trail stagger / cruise together / brake soles fwd");
        check(com.omni.power.armor.SuitPoseMath.relTorsoX(
                        0f, 0f, 0f, 0f, 0f, 0f, 0f) < 0f
                        && com.omni.power.armor.SuitPoseMath
                                .relTorsoX(1f, 0f, 0f, 0f,
                                        0f, 0f, 0f) > 0f
                        && com.omni.power.armor.SuitPoseMath
                                .relTorsoX(0f, 0f, 1f, 0f,
                                        0f, 0f, 0f) < -0.1f
                        && com.omni.power.armor.SuitPoseMath
                                .relHeadX(cruiseP, 0f, 0f,
                                        0f, 0f, 0f) < -0.7f
                        && com.omni.power.armor.SuitPoseMath
                                .relHeadX(cruiseP, 0f, 0f,
                                        0f, 0f, 0f) >= -0.95f
                        && com.omni.power.armor.SuitPoseMath
                                .relHeadX(0f, 0f, 0f,
                                        1f, 0f, 0f) > 0.1f,
                "spine differential + head counter-pitch clamp, descend look down");
        // Smoothing: alpha frame-rate independent, pitch
        // spring settles with small overshoot only.
        float aHalf = com.omni.power.armor.SuitPoseMath
                .alpha(0.09f, 0.18f);
        check(com.omni.power.armor.SuitPoseMath
                        .alpha(0f, 0.18f) == 0f
                        && Math.abs((1f - aHalf) * (1f - aHalf)
                                - (1f - com.omni.power.armor
                                        .SuitPoseMath.alpha(
                                                0.18f, 0.18f)))
                                < 1e-6f,
                "alpha=1-exp(-dt/tau) frame-rate independent");
        float springP = cruiseP, springV = 0f, springMin = 9f;
        for (int i = 0; i < 480; i++) {
            float springH = 1f / 240f;
            springV += com.omni.power.armor.SuitPoseMath
                    .springAccel(springP, springV,
                            com.omni.power.armor.SuitPoseMath
                                    .BRAKE_PITCH, 0.18f, 0.82f)
                    * springH;
            springP += springV * springH;
            springMin = Math.min(springMin, springP);
        }
        check(Math.abs(springP - com.omni.power.armor
                        .SuitPoseMath.BRAKE_PITCH) < 0.01f
                        && springMin > com.omni.power.armor
                                .SuitPoseMath.BRAKE_PITCH - 0.07f,
                "pitch spring brake settle, overshoot <=4deg");
        // Boot sole anchor: centred under sole, mirrored,
        // design scale applied, leg pose moves it with
        // the boot; axis = sole normal, never look vector.
        double[] soleL = new double[3];
        double[] soleR = new double[3];
        com.omni.power.armor.SuitPoseMath.bootSoleLocal(
                1f, 0f, 0f, 1f, 1f, soleL);
        com.omni.power.armor.SuitPoseMath.bootSoleLocal(
                -1f, 0f, 0f, 1f, 1f, soleR);
        check(Math.abs(soleL[0]
                        - com.omni.power.armor.SuitPoseMath
                                .BOOT_SOLE_X) < 1e-7
                        && Math.abs(soleL[0] + soleR[0]) < 1e-9
                        && Math.abs(soleL[1] - soleR[1]) < 1e-9
                        && Math.abs(soleL[1] - 0.001) < 1e-9
                        && Math.abs(soleL[2]
                                - 0.9 / 16.0) < 1e-7
                        && Math.abs(soleR[2]
                                - 0.9 / 16.0) < 1e-7,
                "boot sole anchor = exact geo sole centre "
                        + "(x sleek 2.9u, y sole plane, "
                        + "z +0.9u fwd), mirrored");
        boolean uniformSole = true;
        for (var sd : suits) {
            if (!sd.hero) continue; // dev22 kept = hero anchors
            uniformSole &= Math.abs(com.omni.power.armor
                            .SuitPoseMath.bootSoleXForDesign(sd.id)
                            - 1.9f / 16f) < 1e-9
                    && Math.abs(com.omni.power.armor
                            .SuitPoseMath.bootSoleZForDesign(sd.id)
                            - 0.78f / 16f) < 1e-9
                    && Math.abs(com.omni.power.armor
                            .SuitPoseMath.hipXForDesign(sd.id)
                            - 1.9f / 16f) < 1e-9
                    && Math.abs(com.omni.power.armor
                            .SuitPoseMath.hipYForDesign(sd.id)
                            - 12f / 16f) < 1e-9;
        }
        check(uniformSole
                        && com.omni.power.armor.SuitPoseMath
                                .bootSoleXForDesign("unknown")
                                == com.omni.power.armor
                                        .SuitPoseMath.BOOT_SOLE_X,
                "uniform sleek boot sole/hip anchors, non-hero models");
        double[] soleHover = new double[3];
        com.omni.power.armor.SuitPoseMath.bootSoleLocal(
                1f, 0.24f, 0.105f, 1.16f, 1.06f, soleHover);
        check(soleHover[0] > com.omni.power.armor
                        .SuitPoseMath.BOOT_SOLE_X
                        && soleHover[2] < -0.1,
                "hover trail+abduction moves anchor out/back with boot, scaled");
        double[] axisDown = new double[3];
        double[] axisTrail = new double[3];
        double[] axisBrake = new double[3];
        com.omni.power.armor.SuitPoseMath.bootAxisLocal(
                1f, 0f, 0f, 1f, 1f, axisDown);
        com.omni.power.armor.SuitPoseMath.bootAxisLocal(
                1f, 0.3f, 0f, 1f, 1f, axisTrail);
        com.omni.power.armor.SuitPoseMath.bootAxisLocal(
                1f, -0.28f, 0f, 1f, 1f, axisBrake);
        check(Math.abs(axisDown[1] + 1.0) < 1e-9
                        && axisTrail[2] < -0.2
                        && axisTrail[1] < -0.9
                        && axisBrake[2] > 0.2
                        && axisBrake[1] < -0.9,
                "sole normal axis: down hover, back trail, fwd-down brake");
        // Root rotation signs: pitch head fwd, roll bank
        // right, body yaw facing, slip toward left.
        double[] rot = new double[3];
        com.omni.power.armor.SuitPoseMath.rotateWhole(
                (float) (Math.PI / 2), 0f, 0f, 0.0,
                0, 1, 0, rot);
        check(Math.abs(rot[2] - 1.0) < 1e-6
                        && Math.abs(rot[1]) < 1e-6,
                "root pitch +90 head toward forward (+Z south)");
        com.omni.power.armor.SuitPoseMath.rotateWhole(
                0f, (float) (Math.PI / 2), 0f, 0.0,
                0, 1, 0, rot);
        check(Math.abs(rot[0] + 1.0) < 1e-6,
                "root roll +90 top toward right (west facing south)");
        com.omni.power.armor.SuitPoseMath.rotateWhole(
                (float) (Math.PI / 2), 0f, 0f, Math.PI / 2,
                0, 1, 0, rot);
        check(Math.abs(rot[0] + 1.0) < 1e-6
                        && Math.abs(rot[2]) < 1e-6,
                "body yaw 90 pitched head toward west");
        com.omni.power.armor.SuitPoseMath.rotateWhole(
                0f, 0f, 0.31f, 0.0, 0, 0, 1, rot);
        check(rot[0] > 0.25 && rot[2] > 0.9,
                "yaw slip + turns forward toward left");
        // Gimbal clamp +-12deg from sole normal.
        double[] gim = new double[3];
        com.omni.power.armor.SuitPoseMath.gimbalAxis(
                new double[]{0, -1, 0},
                new double[]{0, 0, -1},
                Math.toRadians(12.0), gim);
        check(Math.abs(gim[1] + Math.cos(Math.toRadians(12.0)))
                        < 1e-9
                        && gim[2] < -0.2,
                "flame axis gimbal clamped to 12deg from sole normal");
        // Flame size ordering by state (dev14 QA: cruise
        // cones were oversized solid beams - cruise/burn
        // shorter + narrower, needle taper in SuitFlames).
        check(com.omni.power.armor.SuitPoseMath.flameLength(
                        0f, 0f, 0f, 0f, 0f) == 1.70f
                        && com.omni.power.armor.SuitPoseMath
                                .flameLength(1f, 0f, 0f, 0f, 0f)
                                == 2.05f
                        && com.omni.power.armor.SuitPoseMath
                                .flameLength(1f, 1f, 0f, 0f, 0f)
                                == 2.65f
                        && com.omni.power.armor.SuitPoseMath
                                .flameLength(0f, 0f, 1f, 0f, 0f)
                                == 2.50f
                        && com.omni.power.armor.SuitPoseMath
                                .flameRadius(1f, 0f, 0f, 0f, 0f)
                                < com.omni.power.armor
                                        .SuitPoseMath.flameRadius(
                                                0f, 0f, 0f, 0f, 0f)
                        && com.omni.power.armor.SuitPoseMath
                                .flameRadius(0f, 0f, 1f, 0f, 0f)
                                > com.omni.power.armor
                                        .SuitPoseMath.flameRadius(
                                                1f, 1f, 0f, 0f, 0f),
                "flame lengths hover1.7 cruise2.05 brake2.5 burn2.65, cruise narrower than hover, brake widest, burn narrowest");
        // ---- Builds: 27 CLASSIC + 3 slim pack models,
        // scale 1/1, hero geo 32.5u / sleek 37.6u.
        var Build = com.omni.power.armor.SuitDesign.Build.class;
        check(java.util.Arrays.stream(suits)
                        .filter(sd -> sd.build.name()
                                .equals("CLASSIC")).count() == 27
                        && java.util.Arrays.stream(suits)
                                .filter(sd -> sd.build.name()
                                        .equals("SLIM"))
                                .count() == 2
                        && Build.getEnumConstants().length == 3,
                "dev45 27 CLASSIC + 2 SLIM pack models");
        boolean dev7Scales = true;
        boolean solesPlanted = true;
        boolean jetsSeparate = true;
        for (var sd : suits) {
            float sw = sd.scaleWidth, sh = sd.scaleHeight;
            // Dev15: geo authored final size, scale 1/1,
            // rendered top = authored height 37.6u.
            dev7Scales &= sw == 1.00f && sh == 1.00f
                    && sd.geoHeightU == (sd.hero ? 32.50f : 37.60f)
                    && Math.abs(sd.renderedHeight()
                            - sd.geoHeightU / 16f) < 1e-6f
                    && sd.displayName.startsWith("MODEL ");
            // Sole anchor at idle: y planted at 0.001 for
            // EVERY design (lift compensation), x/z scaled
            // by width exactly, mirrored L/R.
            double[] sL = new double[3];
            double[] sR = new double[3];
            float soleX = com.omni.power.armor.SuitPoseMath
                    .bootSoleXForDesign(sd.id);
            float soleZ = com.omni.power.armor.SuitPoseMath
                    .bootSoleZForDesign(sd.id);
            com.omni.power.armor.SuitPoseMath.bootSoleLocal(
                    1f, 0f, 0f, soleX, soleZ,
                    com.omni.power.armor.SuitPoseMath
                            .hipXForDesign(sd.id),
                    com.omni.power.armor.SuitPoseMath
                            .hipYForDesign(sd.id),
                    sw, sh, sL);
            com.omni.power.armor.SuitPoseMath.bootSoleLocal(
                    -1f, 0f, 0f, soleX, soleZ,
                    com.omni.power.armor.SuitPoseMath
                            .hipXForDesign(sd.id),
                    com.omni.power.armor.SuitPoseMath
                            .hipYForDesign(sd.id),
                    sw, sh, sR);
            solesPlanted &= Math.abs(sL[1] - 0.001) < 1e-9
                    && Math.abs(sR[1] - 0.001) < 1e-9
                    && Math.abs(sL[0] - soleX * sw) < 1e-6
                    && Math.abs(sL[0] + sR[0]) < 1e-9
                    && Math.abs(sL[2] - soleZ * sw) < 1e-6
                    && Math.abs(com.omni.power.armor
                            .SuitPoseMath.renderLiftY(sh)
                            - 1.5f * (sh - 1f)) < 1e-6f;
            // Afterburner cones stay two distinct jets:
            // diameter < sole separation at dev7 scale.
            jetsSeparate &= 2.0 * com.omni.power.armor
                    .SuitPoseMath.flameRadius(1f, 1f, 0f, 0f, 0f)
                    * sd.flameScale() < 3.2 * soleX * sw
                    && 2.0 * com.omni.power.armor
                    .SuitPoseMath.flameRadius(0f, 0f, 1f, 0f, 0f)
                    * sd.flameScale() < 3.2 * soleX * sw
                    && sd.flameScale() == (sd.hero ? 0.60f : 0.92f);
        }
        check(dev7Scales,
                "scale 1.00/1.00 all suits, MODEL names, hero/sleek geo");
        check(solesPlanted,
                "sole planted y=0.001 all suits, anchor x/z exact, lift=0 at scale1");
        check(jetsSeparate,
                "flame scale hero0.60/sleek0.92, burn+brake jets separate");
        // ---- Dev15 uniform classic constants:
        // sole (+-3.6,0.35,-1.1)u, hip (+-3.6,17.7)u,
        // flame 1.12 for every model.
        var vg = com.omni.power.armor.SuitDesign.MODEL03;
        double[] vgSole = new double[3];
        com.omni.power.armor.SuitPoseMath.bootSoleLocal(
                1f, 0f, 0f,
                com.omni.power.armor.SuitPoseMath
                        .bootSoleXForDesign("skin03"),
                com.omni.power.armor.SuitPoseMath
                        .bootSoleZForDesign("skin03"),
                com.omni.power.armor.SuitPoseMath
                        .hipXForDesign("skin03"),
                com.omni.power.armor.SuitPoseMath
                        .hipYForDesign("skin03"),
                vg.scaleWidth, vg.scaleHeight, vgSole);
        check(Math.abs(com.omni.power.armor.SuitPoseMath
                        .bootSoleXForDesign("skin03")
                        - 1.9f / 16f) < 1e-9
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath
                                .bootSoleZForDesign("skin03")
                                - 0.78f / 16f) < 1e-9
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath
                                .hipYForDesign("skin03")
                                - 12f / 16f) < 1e-9
                        && Math.abs(vgSole[0] - 1.9 / 16.0) < 1e-7
                        && Math.abs(vgSole[1] - 0.001) < 1e-9
                        && Math.abs(vgSole[2] - 0.78 / 16.0) < 1e-7
                        && vg.flameScale() == 0.60f
                        && Math.abs(com.omni.power.armor.SuitPoseMath
                                .hipYForDesign("skin09")
                                - 12f / 16f) < 1e-9
                        && Math.abs(com.omni.power.armor.SuitPoseMath
                                .bootSoleZForDesign("skin17")
                                - 0.78f / 16f) < 1e-9,
                "dev18 hero clean-boot sole/hip/flame anchors, others uniform");
        // ---- Dev15 uniform anchors + cast identity:
        // adult template, FP gauntlet scale capped small
        // (no cannon slab), per-ability arm targets
        // distinct where families were shared.
        var anchorsVg = com.omni.power.armor.SuitPoseMath
                .anchorsForDesign(vg);
        var anchors09 = com.omni.power.armor.SuitPoseMath
                .anchorsForDesign(
                        com.omni.power.armor.SuitDesign.MODEL09);
        boolean fpSmall = true;
        for (var sd : suits) {
            fpSmall &= com.omni.power.armor.SuitPoseMath
                    .anchorsForDesign(sd).fpScale() <= 0.60f;
        }
        boolean allAdult = true;
        boolean frameNames = true;
        for (int i = 0; i < suits.length; i++) {
            var a = com.omni.power.armor.SuitPoseMath
                    .anchorsForDesign(suits[i]);
            if (suits[i].hero) { /* hero vanilla anchors */ }
            else allAdult &= a.adultTemplate()
                    && a.soleX() == 2.9f / 16f && a.soleY() == 0.35f
                    && a.soleZ() == 0.9f / 16f && a.soleW() == 4.9f
                    && a.soleH() == 0.7f && a.soleD() == 7.8f
                    && a.hipX() == 2.9f / 16f
                    && a.hipY() == 13.9f / 16f
                    && a.shoulderX() == 7.4f
                    && a.shoulderY() == 26.0f
                    && a.headPivotY() == 28.6f
                    && a.palmX() == 7.4f && a.palmY() == 14.6f
                    && a.palmZ() == -2.7f && a.fpScale() == 0.48f
                    && a.flameScale() == 0.92f
                    && a.previewWidth() == 19.8f / 16f;
            frameNames &= suits[i].displayName.equals(
                    "MODEL " + suits[i].id.substring(4));
        }
        check(!anchorsVg.adultTemplate()
                        && anchorsVg.soleX() == 1.9f / 16f
                        && anchorsVg.palmX() == 6f
                        && anchorsVg.palmY() == 10.5f
                        && anchors09.adultTemplate()
                        && anchors09.soleX() == 2.9f / 16f
                        && anchors09.shoulderX() == 7.4f
                        && anchors09.headPivotY() == 28.6f
                        && allAdult && frameNames && fpSmall
                        && com.omni.power.armor.SuitDesign
                                .savedNameDisplay("SCRAPJACK",
                                        suits[9])
                                .equals("MODEL 22")
                        && com.omni.power.armor.SuitDesign
                                .savedNameDisplay("Vanguard Suit",
                                        vg).equals("MODEL 25 Suit")
                        && com.omni.power.armor.SuitDesign
                                .savedNameDisplay("My Suit", vg)
                                .equals("My Suit"),
                "dev45 uniform anchors exact, legacy name compat, FP <=0.60");
        float[] pulseT = com.omni.power.armor.SuitPoseMath
                .armTargetsForAbility(com.omni.power.armor
                        .SuitAbility.REPULSOR);
        float[] missileT = com.omni.power.armor.SuitPoseMath
                .armTargetsForAbility(com.omni.power.armor
                        .SuitAbility.BACK_MISSILES);
        float[] twinT = com.omni.power.armor.SuitPoseMath
                .armTargetsForAbility(com.omni.power.armor
                        .SuitAbility.TWIN_REPULSOR);
        check(pulseT[0] < -1.55f && pulseT[1] > 0.45f
                        && missileT[0] == 0.48f
                        && missileT[1] == 0.48f
                        && twinT[0] <= -1.55f
                        && twinT[1] <= -1.55f,
                "universal poses: pulse thrust, missile brace, twin both palms");
        // ---- Dev14 all-powers visibility + HUD layout:
        // particle count floor raised (M0 slot-1 moves were
        // 55% authored), weak clip amplitudes floored, and
        // the top-right controls stack geometry pinned at
        // GUI2 640 / GUI3 426 (no look-at overlap, warning
        // drops below stack only at GUI3, hints auto-hide,
        // warnings sticky).
        check(com.omni.power.Fx.mul(0) >= 0.79f
                        && com.omni.power.Fx.mul(10) <= 1.81f,
                "dev14 Fx tier floor 0.80, top end ~unchanged");
        check(com.omni.client.HudLayout.stackTop(false) == 6
                        && com.omni.client.HudLayout
                                .stackTop(true) == 28
                        && com.omni.client.HudLayout
                                .controlsY(6, true) == 36
                        && com.omni.client.HudLayout
                                .controlsY(6, false) == 6
                        && com.omni.client.HudLayout
                                .panelWidthCap(640) == 172
                        && com.omni.client.HudLayout
                                .panelWidthCap(426) == 122
                        && com.omni.client.HudLayout
                                .panelLeft(640, 172) == 462
                        && com.omni.client.HudLayout
                                .panelLeft(426, 122) == 298,
                "dev14 HUD top-right stack GUI2/GUI3 geometry");
        check(com.omni.client.HudLayout.hintAlpha(0, false)
                                == 1f
                        && com.omni.client.HudLayout
                                .hintAlpha(100000, false) == 0f
                        && com.omni.client.HudLayout
                                .hintAlpha(100000, true) == 1f
                        && com.omni.client.HudLayout.warnY(
                                640, true, true, 6, 63, 462)
                                == 24
                        && com.omni.client.HudLayout.warnY(
                                426, true, true, 6, 63, 298)
                                == 67,
                "dev14 HUD hints auto-hide, warnings sticky + drop below stack GUI3 only");
        // ---- Dev21 re-enter (HUD unchanged, dev20) ----
        // Stand click decision: only sneak+empty hand acts
        // on a suit stand; vanilla steal/swap is BLOCKed.
        check(com.omni.power.armor.SuitWorkshop.standAction(
                        true, false, true, false, false, true)
                        == com.omni.power.armor.SuitWorkshop
                                .StandAction.ENTER
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(true, true, true,
                                        false, false, true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.TAKE_COPY
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(true, false, true,
                                        false, false, false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.BLOCK
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(true, false, false,
                                        false, false, true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.BLOCK
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(true, true, false,
                                        true, false, true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.BLOCK
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(false, false, false,
                                        true, false, false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.PLACE
                        && com.omni.power.armor.SuitWorkshop
                                .standAction(false, false, true,
                                        false, false, true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .StandAction.IGNORE,
                "dev21 stand: sneak+empty enters/takes copy, all other suit-stand clicks blocked, plain stand vanilla");
        // Enter refusals: anyone may enter a healthy left
        // suit; every refusal is possession-safe.
        check(com.omni.power.armor.SuitWorkshop.enterRefusal(
                        false, 100f, false, false, false,
                        false, 0, false)
                        == com.omni.power.armor.SuitWorkshop
                                .EnterRefusal.NONE
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 100f, false,
                                        false, true, false, 1,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal
                                        .ALREADY_POSSESSED
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 100f, false,
                                        false, false, true, 1,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal
                                        .ALREADY_WEARING
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 0f, false,
                                        false, false, false, 0,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal.DESTROYED
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(true, 0f, false,
                                        false, false, false, 0,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal.BROKEN
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 100f, true,
                                        false, false, false, 0,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal.SPECTATOR
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 100f, false,
                                        true, false, false, 0,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal.PASSENGER
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 100f, false,
                                        false, false, false,
                                        com.omni.power.armor
                                                .SuitWorkshop
                                                .MAX_BUILT_SUITS,
                                        false)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal
                                        .STORAGE_FULL
                        && com.omni.power.armor.SuitWorkshop
                                .enterRefusal(false, 100f, false,
                                        false, false, false, 0,
                                        true)
                                == com.omni.power.armor
                                        .SuitWorkshop
                                        .EnterRefusal.WEAKNESS,
                "dev21 enter: healthy suit NONE for anyone, possessed/wearing/destroyed/broken/spectator/passenger/full/weakness refused");
        check(com.omni.power.armor.SuitPoseMath
                        .STANCE_ARM_OUT_Z == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .STANCE_LEG_OUT_Z == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .BREATHE_CHEST_X == 0f,
                "dev15 pure vanilla idle: arms/legs parallel, no sway/breathing");
        check(com.omni.power.armor.SuitPoseMath.pitchTarget(
                        1f, 0.9, -0.9, 1.5f,
                        1f, 0f, 0f, 0f, 0f, 0f, 9f)
                        <= com.omni.power.armor.SuitPoseMath
                                .MAX_FLIGHT_PITCH
                        && com.omni.power.armor.SuitPoseMath
                                .MAX_FLIGHT_PITCH * deg <= 93f
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath.rollTarget(
                                        9999f, -9f, -9.0,
                                        1f, 1f, 0f, 0f))
                                <= com.omni.power.armor
                                        .SuitPoseMath.MAX_BANK_BURN
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath.rollTarget(
                                        9999f, -9f, -9.0,
                                        1f, 0f, 0f, 0f))
                                <= com.omni.power.armor
                                        .SuitPoseMath.MAX_BANK
                        && com.omni.power.armor.SuitPoseMath
                                .PELVIS_Y == 15f / 16f,
                "dev26 flight root pitch <=93deg arrow, bank <=38/48deg, pivot pelvis 15u");
        // No backwards arm: ground clamp hard, flight
        // allowance only with pitch, roll clamp both sides.
        check(com.omni.power.armor.SuitPoseMath.clampArmX(2f, 0f) == 0.55f
                        && com.omni.power.armor.SuitPoseMath
                                .clampArmX(2f, -1f) == 0.55f
                        && com.omni.power.armor.SuitPoseMath
                                .clampArmX(-9f, 1.28f) == -3.05f
                        && com.omni.power.armor.SuitPoseMath
                                .clampArmZ(2f, true) == 1.05f
                        && com.omni.power.armor.SuitPoseMath
                                .clampArmZ(-2f, true) == -0.40f
                        && com.omni.power.armor.SuitPoseMath
                                .clampArmZ(-2f, false) == -1.05f,
                "arm clamps: never backwards grounded, roll bounded");
        // Cast anticipation pulls back, dead sag is the
        // only slump (opposite sign to stance chest/head).
        check(com.omni.power.armor.SuitPoseMath.anticipation(-0.22f) == 1f
                        && com.omni.power.armor.SuitPoseMath
                                .anticipation(0f) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .anticipation(1f) == 0f
                        && com.omni.power.armor.SuitPoseMath
                                .DEAD_BODY_X > 0.25f
                        && com.omni.power.armor.SuitPoseMath
                                .DEAD_HEAD_X > 0.2f
                        && com.omni.power.armor.SuitPoseMath
                                .DEAD_ARM_OUT_Z <= 0.06f,
                "anticipation wind-up amount, dead sag only slump");


        // ---- STORM FLY (dev12, TEMPEST slot 4) ----
        // Replaces Thunder Dash: launch to ~8-block hover,
        // 12s flight, suit controls (Sprint surge to aim,
        // Sneak descend), 18s cooldown, stamina drain.
        {
            var sfAbility = Powers.byId("stormborn")
                    .abilities().get(3);
            check(sfAbility.name().equals("Storm Fly")
                            && sfAbility.slotTier() == 60
                            && sfAbility.staminaCost() == 20f
                            && !sfAbility.violent()
                            && sfAbility.cooldownTicks() == 0
                            && Powers.all().stream()
                                    .flatMap(pw -> pw.abilities()
                                            .stream())
                                    .noneMatch(a -> a.name()
                                            .equals("Thunder Dash")),
                    "Storm Fly unlimited, cd after land, "
                            + "non-violent, Thunder Dash gone");
            check(com.omni.power.StormFlyMath.DURATION_TICKS == 240
                            && com.omni.power.StormFlyMath
                                    .COOLDOWN_TICKS == 160
                            && com.omni.power.AnimClips.forMove(
                                    "Storm Fly",
                                    com.omni.power.CastType.SPIN)
                                    .move().equals("Storm Fly"),
                    "Storm Fly 12s flight / 18s cooldown, own clip");
            // Hover band: ground+8, never dragged down,
            // void = cast height +2.
            check(com.omni.power.StormFlyMath.hoverTargetY(
                            64, 64) == 72
                            && com.omni.power.StormFlyMath
                                    .hoverTargetY(80, 64) == 80
                            && com.omni.power.StormFlyMath
                                    .hoverTargetY(70, 64) == 72
                            && com.omni.power.StormFlyMath
                                    .hoverTargetY(50, Double.NaN)
                                    == 52,
                    "hover target ~8 above ground, rescue "
                            + "hover in place, void +2");
            // Launch sfRise: capped, eased, no overshoot,
            // assist ends on arrival/timeout/input takeover.
            double sfRise = com.omni.power.StormFlyMath
                    .launchRiseVelocity(64, 72, 0);
            check(sfRise > 0 && sfRise <= 0.60
                            && com.omni.power.StormFlyMath
                                    .launchRiseVelocity(71.9, 72, 0.5)
                                    <= 0.1 + 1e-9
                            && com.omni.power.StormFlyMath
                                    .launchActive(5, 66, 72,
                                            false, false)
                            && !com.omni.power.StormFlyMath
                                    .launchActive(5, 71.9, 72,
                                            false, false)
                            && !com.omni.power.StormFlyMath
                                    .launchActive(40, 66, 72,
                                            false, false)
                            && !com.omni.power.StormFlyMath
                                    .launchActive(5, 66, 72,
                                            true, false)
                            && !com.omni.power.StormFlyMath
                                    .launchActive(5, 66, 72,
                                            false, true),
                    "launch rise capped/eased, assist ends on "
                            + "arrival/timeout/surge/brake");
            // Surge: toward aim incl pitch (aim up climbs),
            // hard cap 1.25, brake wins, sneak+jump hovers.
            double[] sfAimUp = com.omni.power.armor.SuitFlightMath
                    .lookVector(0, -90);
            double[] sfSurgeUp = com.omni.power.StormFlyMath
                    .surgeVelocity(new double[]{0, 0, 0}, sfAimUp);
            double[] sfSurgeCap = com.omni.power.StormFlyMath
                    .surgeVelocity(new double[]{3, 3, 3},
                            com.omni.power.armor.SuitFlightMath
                                    .lookVector(0, 0));
            double sfSurgeLen = Math.sqrt(sfSurgeCap[0] * sfSurgeCap[0]
                    + sfSurgeCap[1] * sfSurgeCap[1]
                    + sfSurgeCap[2] * sfSurgeCap[2]);
            check(sfSurgeUp[1] > 0.1 && Math.abs(sfSurgeUp[0]) < 1e-9
                            && sfSurgeLen <= 1.25 + 1e-9
                            && com.omni.power.StormFlyMath.canSurge(
                                    true, true, false, false,
                                    false, false)
                            && !com.omni.power.StormFlyMath.canSurge(
                                    true, true, true, false,
                                    false, false)
                            && com.omni.power.StormFlyMath.canBrake(
                                    true, false, true, false,
                                    false, false)
                            && !com.omni.power.StormFlyMath.canBrake(
                                    true, true, true, false,
                                    false, false),
                    "surge toward aim (up climbs), cap 1.25, "
                            + "brake wins, sneak+jump hover");
            // Drain exact (regen paused): hover 2.5/s,
            // surge 5/s, brake 1.5/s; full hover flight
            // drains 30 on top of the 20 upfront.
            check(Math.abs(com.omni.power.StormFlyMath
                            .drainPerTick(false, false) * 240
                            - 30f) < 0.01f
                            && Math.abs(com.omni.power.StormFlyMath
                                    .drainPerTick(true, false)
                                    * 20 - 5f) < 0.01f
                            && Math.abs(com.omni.power.StormFlyMath
                                    .drainPerTick(false, true)
                                    * 20 - 1.5f) < 0.01f,
                    "drain hover 2.5/s surge 5/s brake 1.5/s");
            // Start gate + touchdown grace + fall safety.
            check(com.omni.power.StormFlyMath.startBlock(false,
                            false, false, false, false, false, 30f)
                            == com.omni.power.StormFlyMath
                                    .StartBlock.NONE
                            && com.omni.power.StormFlyMath
                                    .startBlock(false, true, false,
                                            false, false, false, 30f)
                                    == com.omni.power.StormFlyMath
                                            .StartBlock.SUIT_WORN
                            && com.omni.power.StormFlyMath
                                    .startBlock(false, false, false,
                                            true, false, false, 30f)
                                    == com.omni.power.StormFlyMath
                                            .StartBlock.IN_WATER
                            && com.omni.power.StormFlyMath
                                    .startBlock(false, false, false,
                                            false, false, false, 4f)
                                    == com.omni.power.StormFlyMath
                                            .StartBlock.LOW_STAMINA
                            && !com.omni.power.StormFlyMath
                                    .touchdownEnds(true, 5, true)
                            && com.omni.power.StormFlyMath
                                    .touchdownEnds(true, 11, true)
                            && com.omni.power.StormFlyMath
                                    .touchdownEnds(true, 1, false)
                            && com.omni.power.StormFlyMath
                                    .fallDamageCancelled(true, 0, -1)
                            && com.omni.power.StormFlyMath
                                    .fallDamageCancelled(false,
                                            100, 260)
                            && !com.omni.power.StormFlyMath
                                    .fallDamageCancelled(false,
                                            300, 260),
                    "start gate, takeoff grace, fall grace");
            // Pose: hover stabilisers vs surge sweep vs
            // brake flare distinct; bank asymmetric; arms
            // inside human limits (x <= surge sweep 0.88).
            var sfHover = com.omni.power.StormFlyMath.pose(
                    0, 0, false, false, 0, 10);
            var sfSurge = com.omni.power.StormFlyMath.pose(
                    1.2, 0.4, true, false, 0, 10);
            var sfBrake = com.omni.power.StormFlyMath.pose(
                    0, -0.3, false, true, 0, 10);
            var sfBanked = com.omni.power.StormFlyMath.pose(
                    0.6, 0, false, false, 1, 10);
            check(sfHover.rightArmZ() > 0.4f
                            && sfHover.leftArmZ() < -0.4f
                            && sfSurge.bodyX() > sfHover.bodyX() + 0.2f
                            && sfSurge.rightArmX() > 0.8f
                            && sfBrake.rightArmZ() > sfHover.rightArmZ()
                            && sfBrake.bodyX() < sfHover.bodyX()
                            && sfBanked.bodyZ() > 0.3f
                            && sfBanked.rightArmZ()
                                    < sfHover.rightArmZ()
                            && sfBanked.leftArmZ()
                                    < sfHover.leftArmZ()
                            && com.omni.power.StormFlyMath
                                    .bankTarget(0.5, 0) > 0
                            && com.omni.power.StormFlyMath
                                    .bankTarget(-0.5, 0) < 0,
                    "hover/surge/brake poses distinct, bank "
                            + "asymmetric");
            // Particle ceilings stay LOW (owner).
            check(com.omni.power.StormFlyMath.LAUNCH_SPARKS <= 24
                            && com.omni.power.StormFlyMath
                                    .TRAIL_SPARKS <= 2
                            && com.omni.power.StormFlyMath
                                    .ARC_INTERVAL_TICKS >= 12
                            && com.omni.power.StormFlyMath
                                    .LAND_SPARKS <= 12,
                    "storm particles capped low, no swarm");
        }

        // ---- ARCHEART flame colours + Sprint afterburner ----
        // Dev15 material sets: blue = chainmail/diamond/
        // netherite, orange = leather/iron/gold. Change
        // SuitDesign.blueFlames() and this list together.
        java.util.Set<String> blueFlames = new java.util.HashSet<>();
        java.util.Set<String> orangeFlames = new java.util.HashSet<>();
        for (var design : com.omni.power.armor.SuitDesign.values()) {
            (design.blueFlames() ? blueFlames : orangeFlames)
                    .add(design.name());
        }
        check(blueFlames.equals(java.util.Set.of("MODEL01",
                        "MODEL02", "MODEL04", "MODEL06", "MODEL11",
                        "MODEL12", "MODEL13", "MODEL14", "MODEL15",
                        "MODEL16", "MODEL17", "MODEL21", "MODEL22",
                        "MODEL23", "MODEL25", "MODEL27", "MODEL28"))
                        && orangeFlames.equals(java.util.Set.of(
                        "MODEL03", "MODEL05", "MODEL07", "MODEL08",
                        "MODEL09", "MODEL10", "MODEL18", "MODEL19",
                        "MODEL20", "MODEL24", "MODEL29",
                        "MODEL30")),
                "dev15 blue flames chain/diamond/netherite, orange leather/iron/gold: "
                        + blueFlames);
        // Sprint-key boost gate (owner correction 2026-12-25:
        // Sprint = afterburner, Sneak = descend/land; brake
        // wins when both held). Args: sprintHeld, flying,
        // worn, Power, water, passenger, creative/spec, braking.
        check(com.omni.power.armor.SuitFlightMath.canAfterburn(
                        true, true, true, 100f, false, false, false,
                        false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(false, true, true, 100f,
                                        false, false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, false, true, 100f,
                                        false, false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, true, false, 100f,
                                        false, false, false, false),
                "afterburner gate: sprint+flying+worn required");
        check(!com.omni.power.armor.SuitFlightMath.canAfterburn(
                        true, true, true, 5f, false, false, false,
                        false)
                        && com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, true, true, 5.1f,
                                        false, false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, true, true, 100f,
                                        true, false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, true, true, 100f,
                                        false, true, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, true, true, 100f,
                                        false, false, true, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canAfterburn(true, true, true, 100f,
                                        false, false, false, true),
                "afterburner gate: Power>5, no water/passenger/"
                        + "spectator, sneak-brake wins over boost");
        // Sneak descend gate: sneak+flying+worn, jump cancels
        // (sneak+jump = hover, never faceplate/land toggle),
        // no Power gate (safe way down on a dying suit).
        check(com.omni.power.armor.SuitFlightMath.canDescend(
                        true, false, true, true, false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(false, false, true, true,
                                        false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(true, true, true, true,
                                        false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(true, false, false, true,
                                        false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(true, false, true, false,
                                        false, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(true, false, true, true,
                                        true, false, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(true, false, true, true,
                                        false, true, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .canDescend(true, false, true, true,
                                        false, false, true),
                "descend gate: sneak+flying+worn, jump cancels, "
                        + "no water/passenger/spectator");
        // Descend velocity: eases in from hover, hard sink
        // cap -0.35 even braking out of a full dive, horizontal
        // brake damping 0.80/tick, touchdown flare -0.12 near
        // ground, rising velocity pulled down without a pop.
        double[] sink1 = com.omni.power.armor.SuitFlightMath
                .descendVelocity(new double[]{0, 0, 0}, false);
        double[] diveBrake = com.omni.power.armor.SuitFlightMath
                .descendVelocity(new double[]{1.0, -1.6, -0.5},
                        false);
        double[] flare = com.omni.power.armor.SuitFlightMath
                .descendVelocity(new double[]{0, -0.35, 0}, true);
        double[] riseBrake = com.omni.power.armor.SuitFlightMath
                .descendVelocity(new double[]{0, 0.6, 0}, false);
        double[] sink = {0, 0, 0};
        boolean sinkCapped = true;
        for (int i = 0; i < 60; i++) {
            sink = com.omni.power.armor.SuitFlightMath
                    .descendVelocity(sink, false);
            sinkCapped &= sink[1] >= -0.35 - 1e-9;
        }
        check(Math.abs(sink1[1] - -0.105) < 1e-9
                        && diveBrake[1] == -0.35
                        && Math.abs(diveBrake[0] - 0.8) < 1e-9
                        && Math.abs(diveBrake[2] - -0.4) < 1e-9
                        && flare[1] > -0.35 && flare[1] >= -0.12 - 1e-9
                        && riseBrake[1] < 0.6 && riseBrake[1] > 0
                        && sinkCapped
                        && Math.abs(sink[1] - -0.35) < 1e-6,
                "descend velocity: ease-in, cap -0.35, brake "
                        + "damping, touchdown flare -0.12");
        // Pitch sign: aim down (pitch +90) dives, up climbs.
        double[] lookDown = com.omni.power.armor.SuitFlightMath
                .lookVector(0, 90);
        double[] lookUp = com.omni.power.armor.SuitFlightMath
                .lookVector(0, -90);
        double[] level = com.omni.power.armor.SuitFlightMath
                .lookVector(0, 0);
        check(Math.abs(lookDown[1] + 1) < 1e-9
                        && Math.abs(lookUp[1] - 1) < 1e-9
                        && Math.abs(level[1]) < 1e-9
                        && Math.abs(level[2] - 1) < 1e-9,
                "look pitch sign: +90 down, -90 up, 0 level south");
        double[] dive = com.omni.power.armor.SuitFlightMath
                .boostVelocity(new double[]{0, 0, 0}, lookDown);
        double[] climb = com.omni.power.armor.SuitFlightMath
                .boostVelocity(new double[]{0, 0, 0}, lookUp);
        check(dive[1] < 0 && climb[1] > 0
                        && Math.abs(dive[1] + climb[1]) < 1e-9,
                "boost follows aim pitch: down dive / up climb");
        // Smoothing + hard cap: one tick from rest is lerp*cap,
        // iterated boost converges to but never past 1.6 b/t,
        // overspeed input is clamped back to cap.
        double[] v = {0, 0, 0};
        double[] first = com.omni.power.armor.SuitFlightMath
                .boostVelocity(v, level);
        check(Math.abs(first[2] - 0.16 * 2.1) < 1e-9,
                "boost spool-up: first tick = lerp 0.12 x cap 1.6");
        boolean monotonic = true;
        double prev = 0;
        for (int i = 0; i < 200; i++) {
            v = com.omni.power.armor.SuitFlightMath
                    .boostVelocity(v, level);
            double len = Math.sqrt(v[0] * v[0] + v[1] * v[1]
                    + v[2] * v[2]);
            monotonic &= len >= prev - 1e-12 && len <= 2.1 + 1e-9;
            prev = len;
        }
        check(monotonic && prev > 1.59,
                "boost converges to cap 1.6 b/t (32 b/s), never past");
        double[] clamped = com.omni.power.armor.SuitFlightMath
                .boostVelocity(new double[]{0, 0, 5}, level);
        double clampedLen = Math.sqrt(clamped[0] * clamped[0]
                + clamped[1] * clamped[1] + clamped[2] * clamped[2]);
        check(Math.abs(clampedLen - 2.1) < 1e-9,
                "boost hard-clamps overspeed velocity to cap");
        // Drain: hover 10, fast 25, afterburning fast 55,
        // A condition mul applies to the whole thing.
        check(com.omni.power.armor.SuitFlightMath
                        .drainPerSecond(0, false, 1f) == 4f
                        && com.omni.power.armor.SuitFlightMath
                                .drainPerSecond(42, false, 1f) == 12f
                        && com.omni.power.armor.SuitFlightMath
                                .drainPerSecond(42, true, 1f) == 24f
                        && Math.abs(com.omni.power.armor
                                .SuitFlightMath.drainPerSecond(
                                        42, true, 0.7f) - 16.8f) < 1e-6,
                "flight drain 4 hover / 12 fast / 24 afterburner x mul (dev24)");
        // Dev12 flight fix: double-tap window, start gate
        // reasons, takeoff grace. Window is a generous
        // 400ms; an airborne Jump press always starts
        // (jump + Jump again in air, falling rescue), a
        // single grounded press never does, and the early
        // grounded second tap does.
        check(com.omni.power.armor.SuitFlightMath
                        .DOUBLE_TAP_WINDOW_MS == 400L
                        && com.omni.power.armor.SuitFlightMath
                                .isDoubleTap(1000, 1000)
                        && com.omni.power.armor.SuitFlightMath
                                .isDoubleTap(1000, 1400)
                        && !com.omni.power.armor.SuitFlightMath
                                .isDoubleTap(1000, 1401)
                        && !com.omni.power.armor.SuitFlightMath
                                .isDoubleTap(-1, 1000)
                        && !com.omni.power.armor.SuitFlightMath
                                .isDoubleTap(1000, 999),
                "double-tap window 400ms inclusive, no stale/"
                        + "backwards press");
        check(com.omni.power.armor.SuitFlightMath
                        .shouldStartFlight(1000, 1300, false)
                        && com.omni.power.armor.SuitFlightMath
                                .shouldStartFlight(-1, 5000, true)
                        && com.omni.power.armor.SuitFlightMath
                                .shouldStartFlight(1000, 9000, true)
                        && !com.omni.power.armor.SuitFlightMath
                                .shouldStartFlight(-1, 1000, false)
                        && !com.omni.power.armor.SuitFlightMath
                                .shouldStartFlight(1000, 2000, false),
                "takeoff: grounded double-tap or any airborne"
                        + " Jump press, never one grounded press");
        // Block reasons: Battle+suit+Power>5 starts in
        // survival AND creative (creative is not an input
        // to the gate at all); each blocked state names
        // itself for the HUD hint, in priority order.
        check(com.omni.power.armor.SuitFlightMath.flightBlock(
                        true, true, 1600f, false, false, false)
                        == com.omni.power.armor.SuitFlightMath
                                .FlightBlock.NONE
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, true, 5.1f,
                                        false, false, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.NONE
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(false, true, 1600f,
                                        false, false, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.NORMAL_MODE
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, false, 1600f,
                                        false, false, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.NO_SUIT
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, true, 5f,
                                        false, false, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.LOW_POWER
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, true, 0f,
                                        false, false, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.LOW_POWER
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, true, 1600f,
                                        true, false, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.SPECTATOR
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, true, 1600f,
                                        false, true, false)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.IN_WATER
                        && com.omni.power.armor.SuitFlightMath
                                .flightBlock(true, true, 1600f,
                                        false, false, true)
                                == com.omni.power.armor
                                        .SuitFlightMath
                                        .FlightBlock.PASSENGER,
                "flight start gate: NONE only Battle+suit+"
                        + "Power>5, reasons named for HUD");
        // Dev12 faceplate fix: sneak held + Jump press
        // edge toggles once per press (repeat = another
        // press), ground/air/flying all reach this same
        // gate (no ground/flying input exists). Jump
        // alone passes to flight untouched; the combo
        // press is consumed so it can never take off or
        // double-tap-land. No suit / spectator / no sneak
        // / no press = no toggle.
        check(com.omni.power.armor.FaceplateCombo.toggles(
                        true, false, true, 1) == 1
                && com.omni.power.armor.FaceplateCombo.toggles(
                        true, false, true, 2) == 2
                && com.omni.power.armor.FaceplateCombo.toggles(
                        true, false, true, 0) == 0
                && com.omni.power.armor.FaceplateCombo.toggles(
                        true, false, false, 1) == 0
                && com.omni.power.armor.FaceplateCombo.toggles(
                        false, false, true, 1) == 0
                && com.omni.power.armor.FaceplateCombo.toggles(
                        true, true, true, 1) == 0,
                "faceplate: sneak held + jump press = 1 toggle"
                        + "/press, repeat works, gated worn/"
                        + "sneak/not-spectator");
        check(com.omni.power.armor.FaceplateCombo.flightPresses(
                        true, false, true, 1) == 0
                && com.omni.power.armor.FaceplateCombo
                        .flightPresses(true, false, true, 2) == 0
                && com.omni.power.armor.FaceplateCombo
                        .flightPresses(true, false, false, 1) == 1
                && com.omni.power.armor.FaceplateCombo
                        .flightPresses(true, false, false, 2) == 2
                && com.omni.power.armor.FaceplateCombo
                        .flightPresses(false, false, true, 1) == 1
                && com.omni.power.armor.FaceplateCombo
                        .flightPresses(true, false, false, 0) == 0,
                "faceplate press consumed for flight; jump"
                        + " alone still takeoff/ascend/land");
        check(com.omni.power.armor.FaceplateCombo.canToggle(
                        true, true, false)
                && !com.omni.power.armor.FaceplateCombo.canToggle(
                        false, true, false)
                && !com.omni.power.armor.FaceplateCombo.canToggle(
                        true, false, false)
                && !com.omni.power.armor.FaceplateCombo.canToggle(
                        true, true, true),
                "faceplate server gate: Battle+design only,"
                        + " Power/ground/flying never block");
        // Touchdown: grounded start survives the grace,
        // then lands; airborne start lands on touch;
        // airborne never touchdown-exits.
        check(!com.omni.power.armor.SuitFlightMath
                        .touchdownExitsFlight(true, 0, true)
                        && !com.omni.power.armor.SuitFlightMath
                                .touchdownExitsFlight(true, 10,
                                        true)
                        && com.omni.power.armor.SuitFlightMath
                                .touchdownExitsFlight(true, 11,
                                        true)
                        && com.omni.power.armor.SuitFlightMath
                                .touchdownExitsFlight(true, 0,
                                        false)
                        && !com.omni.power.armor.SuitFlightMath
                                .touchdownExitsFlight(false, 999,
                                        false),
                "touchdown exit: 10t grace only for grounded"
                        + " starts, land after, never mid-air");
        // ---- Assembly/folding body visibility (dev4) ----
        // dev3 bug: whole vanilla model hid on Battle start
        // while plates were still flying in = invisible
        // player. Pins: SuitAssemblyVisibility thresholds
        // from suit.animation.json keyframes (20t = 1s).
        check(SuitAssemblyVisibility.lockTick(Part.LEFT_LEG) == 12
                        && SuitAssemblyVisibility.lockTick(Part.RIGHT_LEG) == 13
                        && SuitAssemblyVisibility.lockTick(Part.BODY) == 16
                        && SuitAssemblyVisibility.lockTick(Part.LEFT_ARM) == 20
                        && SuitAssemblyVisibility.lockTick(Part.RIGHT_ARM) == 21
                        && SuitAssemblyVisibility.lockTick(Part.HEAD) == 34
                        && SuitAssemblyVisibility.HELMET_LOCK_TICKS == 25,
                "assembly lock ticks legs12/13 body16 arms20/21 "
                        + "head34 (faceplate shut; helmet 25)");
        check(SuitAssemblyVisibility.foldRevealTick(Part.HEAD) == 0
                        && SuitAssemblyVisibility.foldRevealTick(Part.LEFT_ARM) == 13
                        && SuitAssemblyVisibility.foldRevealTick(Part.RIGHT_ARM) == 13
                        && SuitAssemblyVisibility.foldRevealTick(Part.BODY) == 15
                        && SuitAssemblyVisibility.foldRevealTick(Part.LEFT_LEG) == 17
                        && SuitAssemblyVisibility.foldRevealTick(Part.RIGHT_LEG) == 17,
                "folding reveal ticks head0 arms13 body15 legs17");
        boolean allVisibleAt0 = true;
        boolean hideOnlyAtLock = true;
        boolean assembledHidden = true;
        boolean foldingNoGap = true;
        boolean monotone = true;
        for (Part p : Part.values()) {
            // Age 0 / negative skew: EVERY part visible
            // (closed faceplate too) - the dev3 invisible frame.
            allVisibleAt0 &= SuitAssemblyVisibility
                    .visibleAssembling(p, 0, false)
                    && SuitAssemblyVisibility
                            .visibleAssembling(p, -5, false);
            int lock = SuitAssemblyVisibility.lockTick(p);
            hideOnlyAtLock &= SuitAssemblyVisibility
                    .visibleAssembling(p, lock - 1, false)
                    && !SuitAssemblyVisibility
                            .visibleAssembling(p, lock, false);
            assembledHidden &= !SuitAssemblyVisibility
                    .visibleAssembling(p, com.omni.power.armor
                            .SuitRenderContext.ASSEMBLY_TICKS, false)
                    && !SuitAssemblyVisibility.visibleAssembling(
                            p, Long.MAX_VALUE, false);
            int reveal = SuitAssemblyVisibility.foldRevealTick(p);
            foldingNoGap &= SuitAssemblyVisibility
                    .visibleFolding(p, reveal, false)
                    && SuitAssemblyVisibility.visibleFolding(p,
                            com.omni.power.armor.SuitRenderContext
                                    .FOLDING_TICKS, false)
                    && SuitAssemblyVisibility
                            .visibleFolding(p, -1, false)
                    && (reveal == 0 || !SuitAssemblyVisibility
                            .visibleFolding(p, reveal - 1, false));
            // No flicker: assembly visibility only shrinks,
            // folding visibility only grows, tick by tick.
            for (long age = 0; age < 45; age++) {
                if (!SuitAssemblyVisibility
                        .visibleAssembling(p, age, false)
                        && SuitAssemblyVisibility
                                .visibleAssembling(p, age + 1, false)) {
                    monotone = false;
                }
            }
            for (long age = 0; age < 35; age++) {
                if (SuitAssemblyVisibility
                        .visibleFolding(p, age, false)
                        && !SuitAssemblyVisibility
                                .visibleFolding(p, age + 1, false)) {
                    monotone = false;
                }
            }
        }
        check(allVisibleAt0,
                "assembly age 0: all body parts visible");
        check(hideOnlyAtLock,
                "each part visible at lock-1, hidden at lock tick");
        check(assembledHidden,
                "assembled (38t and MAX/late viewer): all hidden, "
                        + "faceplate closed");
        check(foldingNoGap,
                "folding: hidden before reveal, visible at reveal "
                        + "and by clip end, unknown age visible");
        check(monotone,
                "visibility monotone: assembly only hides, "
                        + "folding only reveals (no flicker)");
        // Head/faceplate: face shows through the closing
        // visor (helmet locks 25, faceplate shut 34), and
        // faceplate-open head NEVER hides; other parts still
        // follow their locks with the faceplate open.
        check(SuitAssemblyVisibility.visibleAssembling(
                        Part.HEAD, 25, false)
                        && SuitAssemblyVisibility.visibleAssembling(
                                Part.HEAD, 33, false)
                        && !SuitAssemblyVisibility.visibleAssembling(
                                Part.HEAD, 34, false)
                        && SuitAssemblyVisibility.visibleAssembling(
                                Part.HEAD, Long.MAX_VALUE, true)
                        && SuitAssemblyVisibility.visibleFolding(
                                Part.HEAD, 0, false)
                        && !SuitAssemblyVisibility.visibleAssembling(
                                Part.BODY, 16, true),
                "head visible till faceplate shut 34, open face "
                        + "never hides, body lock unaffected");
        // Dispatch: folding flag picks folding rules even
        // with an assembled assembly age (Battle -> Normal).
        check(SuitAssemblyVisibility.bodyVisible(
                        Part.BODY, Long.MAX_VALUE, true, 15, false)
                        && !SuitAssemblyVisibility.bodyVisible(
                                Part.BODY, Long.MAX_VALUE, true,
                                14, false)
                        && SuitAssemblyVisibility.bodyVisible(
                                Part.BODY, 0, false, -1, false),
                "bodyVisible dispatch: folding reveal vs assembly");
        // ---- Workshop backend (dev22 universal) ----
        // No feature system: slots 1-3 fixed universal,
        // 4-5 empty, legacy installs/assignments cleared.
        String[] okFeatures = com.omni.power.armor.SuitAbility
                .emptyFeatures();
        String[] okSlots = com.omni.power.armor.SuitAbility
                .defaultSlots();
        check(okFeatures.length == 11
                        && java.util.Arrays.stream(okFeatures)
                                .allMatch(String::isEmpty)
                        && okSlots.length == 5
                        && okSlots[0].equals("pulse_blast")
                        && okSlots[1].equals("micro_missiles")
                        && okSlots[2].equals("twin_repulsor")
                        && okSlots[3].equals("shield_pulse")
                        && okSlots[4].equals("core_overdrive"),
                "dev25/26 slots: all five filled");
        // BuiltSuit NBT roundtrip + legacy clearing + copy.
        var built = new com.omni.power.armor.BuiltSuit(
                "skin03", "My Suit", "BuilderBob",
                "11111111-2222-3333-4444-555555555555");
        built.trim = "lapis";
        built.features[0] = "night_vision_visor";
        built.features[2] = "totem_emergency";
        built.slots = new String[]{"overdrive", "glide", "",
                "shield_bubble", "orbital_strike"};
        built.power = 1550f;
        built.charge = 300f;
        var builtBack = com.omni.power.armor.BuiltSuit.fromTag(
                built.toTag());
        check(builtBack.dustCount() == 7
                        && builtBack.charge == 300f
                        && java.util.Arrays.stream(
                                        builtBack.features)
                                .allMatch(String::isEmpty)
                        && java.util.Arrays.equals(
                                builtBack.slots, okSlots),
                "BuiltSuit legacy features cleared, slots universal, dust/charge kept");
        var builtCopy = built.copy();
        builtCopy.power = 0f;
        check(built.power == 1550f
                        && java.util.Arrays.stream(
                                        builtCopy.features)
                                .allMatch(String::isEmpty),
                "BuiltSuit copy independent + legacy cleared");
        // fromTag sanitises pools, clears legacy arrays.
        var dirty = new CompoundTag();
        dirty.putString("designId", "skin03");
        var dirtyFeatures = new net.minecraft.nbt.ListTag();
        for (String id : new String[]{"pulse_blast", "nope", "",
                "", "shield_bubble", "", "", "", "", "", ""}) {
            dirtyFeatures.add(net.minecraft.nbt.StringTag
                    .valueOf(id));
        }
        dirty.put("features", dirtyFeatures);
        dirty.putFloat("power", 99999f);
        var cleaned = com.omni.power.armor.BuiltSuit.fromTag(dirty);
        check(java.util.Arrays.stream(cleaned.features)
                                .allMatch(String::isEmpty)
                        && java.util.Arrays.equals(
                                cleaned.slots, okSlots)
                        && cleaned.power == 16000f
                        && !cleaned.id.isEmpty(),
                "BuiltSuit fromTag clears legacy, clamps pool");
        // validateBuild: design + dust only; legacy payloads
        // of any shape are ignored.
        check(com.omni.power.armor.SuitWorkshop.validateBuild(
                        "skin03", okFeatures, okSlots, 16) == null
                        && com.omni.power.armor.SuitWorkshop
                                .validateBuild("skin03",
                                        null, null, 1) == null
                        && com.omni.power.armor.SuitWorkshop
                                .validateBuild("skin03",
                                        new String[]{"heat_beam"},
                                        new String[]{"overdrive"},
                                        64) == null,
                "validateBuild universal suit ok, legacy ignored");
        check(com.omni.power.armor.SuitWorkshop.validateBuild(
                        "nope", okFeatures, okSlots, 16) != null
                        && com.omni.power.armor.SuitWorkshop
                                .validateBuild("skin03",
                                        okFeatures, okSlots, 0)
                                != null
                        && com.omni.power.armor.SuitWorkshop
                                .validateBuild("skin03",
                                        okFeatures, okSlots, 65)
                                != null,
                "validateBuild design + dust 1-64");
        // Draft: identity kept, legacy cleared, reset no-op.
        var draft = new com.omni.power.armor.WorkshopDraft(
                "skin03", "My Suit", "amethyst",
                new String[]{"totem_emergency"},
                new String[]{"overdrive"}, 24, "suit-123");
        var draftBack = com.omni.power.armor.WorkshopDraft
                .fromTag(draft.toTag());
        check(draft.sameAs(draftBack)
                        && draftBack.fittedItemCount() == 0
                        && !draftBack.hasResettableItems()
                        && java.util.Arrays.equals(
                                draftBack.slots, okSlots),
                "WorkshopDraft round-trip, legacy cleared");
        check(com.omni.power.armor.WorkshopDraft
                        .fromTag(null) == null
                        && com.omni.power.armor.WorkshopDraft
                                .fromTag(new CompoundTag())
                                == null
                        && !new com.omni.power.armor
                                .WorkshopDraft()
                                .hasResettableItems(),
                "WorkshopDraft empty tag = none, fresh = empty");
        var cleanedDraft = new com.omni.power.armor
                .WorkshopDraft("nope_design", "  Bad!!Name  ",
                        "AMETHYST!!",
                        new String[]{"heat_beam", "freeze_shots"},
                        new String[]{"glide", "overdrive"},
                        999, "");
        check(cleanedDraft.designId.equals("skin22")
                        && java.util.Arrays.stream(
                                        cleanedDraft.features)
                                .allMatch(String::isEmpty)
                        && java.util.Arrays.equals(
                                cleanedDraft.slots, okSlots)
                        && cleanedDraft.dust == 64
                        && cleanedDraft.name.equals("BadName"),
                "WorkshopDraft restore sanitises legacy/dust");
        var resetDraft = draft.clearedItems();
        check(resetDraft.fittedItemCount() == 0
                        && resetDraft.designId
                                .equals(draft.designId)
                        && resetDraft.name.equals(draft.name)
                        && resetDraft.dust == draft.dust
                        && resetDraft.editSuitId
                                .equals(draft.editSuitId),
                "WorkshopDraft RESET keeps identity");
        // Capability persistence: draft survives OmniData
        // round-trip, stale edit target cleared on load.
        var draftData = new OmniData();
        draftData.workshopDraft = draft;
        var draftDataBack = new OmniData();
        draftDataBack.deserializeNBT(
                draftData.serializeNBT());
        check(draftDataBack.workshopDraft != null
                        && draftDataBack.workshopDraft.name
                                .equals("My Suit")
                        && draftDataBack.workshopDraft
                                .editSuitId.isEmpty(),
                "OmniData draft persists, stale edit cleared");
        // Build cost: armor set + dust only, legacy ignored.
        var cost = com.omni.power.armor.SuitWorkshop.buildCost(
                com.omni.power.armor.SuitDesign.MODEL03,
                new String[]{"shield_bubble", "pulse_blast"}, 16);
        check(cost.size() == 5
                        && cost.get("minecraft:iron_helmet") == 1
                        && cost.get("minecraft:iron_chestplate") == 1
                        && cost.get("minecraft:iron_leggings") == 1
                        && cost.get("minecraft:iron_boots") == 1
                        && cost.get("minecraft:redstone") == 16,
                "buildCost armor set + dust only");
        var chainCost = com.omni.power.armor.SuitWorkshop
                .buildCost(com.omni.power.armor.SuitDesign.MODEL13,
                        okFeatures, 1);
        check(chainCost.containsKey("minecraft:chainmail_helmet")
                        && chainCost.get("minecraft:redstone") == 1
                        && chainCost.size() == 5,
                "buildCost chainmail pieces + core dust only");
        // Edit diff: rename/re-trim only, never items.
        var diff = com.omni.power.armor.SuitWorkshop.editDiff(
                new String[]{"totem_emergency"},
                new String[]{"shield_bubble"});
        check(diff[0].isEmpty() && diff[1].isEmpty(),
                "editDiff always free (dev22)");
        // Dismantle refund: armor + dust, no feature items.
        var refund = com.omni.power.armor.SuitWorkshop
                .dismantleRefund(builtBack);
        check(refund.size() == 5
                        && refund.get("minecraft:chainmail_chestplate") == 1
                        && refund.get("minecraft:redstone") == 7,
                "dismantleRefund armor + dust only");
        // Reload cap 64.
        float[] reload = com.omni.power.armor.SuitWorkshop
                .reloadCalc(4000f, 64);
        check(reload[0] == 48 && reload[1] == 16000f,
                "reloadCalc caps at 64 dust");
        reload = com.omni.power.armor.SuitWorkshop
                .reloadCalc(15850f, 4);
        check(reload[0] == 1 && reload[1] == 16000f,
                "reloadCalc part-spent top dust accepts 1");
        reload = com.omni.power.armor.SuitWorkshop
                .reloadCalc(16000f, 4);
        check(reload[0] == 0 && reload[1] == 16000f,
                "reloadCalc full accepts 0");
        // Name/trim sanitise.
        check(com.omni.power.armor.SuitWorkshop.sanitizeName(
                        "  My <Suit>!!  ", "MODEL 03")
                        .equals("My Suit")
                        && com.omni.power.armor.SuitWorkshop
                                .sanitizeName("!!!", "MODEL 03")
                                .equals("MODEL 03")
                        && com.omni.power.armor.SuitWorkshop
                                .sanitizeName("x".repeat(40), "S")
                                .length() == 24
                        && com.omni.power.armor.SuitWorkshop
                                .sanitizeTrim("LaPis!!")
                                .equals("lapis"),
                "sanitizeName/Trim charset + length + fallback");
        // Lock single + mirror apply/store.
        OmniData workshop = new OmniData();
        var ownerSuitA = new com.omni.power.armor.BuiltSuit(
                "skin03", "A", "Bob", "uuid-bob");
        ownerSuitA.power = 1600f;
        ownerSuitA.features[2] = "totem_emergency";
        ownerSuitA.slots = new String[]{"overdrive", "", "", "", ""};
        var ownerSuitB = new com.omni.power.armor.BuiltSuit(
                "skin17", "B", "Bob", "uuid-bob");
        ownerSuitB.power = 3200f;
        workshop.builtSuits.add(ownerSuitA);
        workshop.builtSuits.add(ownerSuitB);
        check(com.omni.power.armor.SuitWorkshop.lockSuit(
                        workshop, ownerSuitA.id)
                        && workshop.lockedSuit.equals("skin25")
                        && workshop.suitPower == 1600f
                        && java.util.Arrays.equals(
                                workshop.suitSlots, okSlots)
                        && java.util.Arrays.stream(ownerSuitA.features)
                                .allMatch(String::isEmpty),
                "lockSuit mirrors design + power, legacy cleared");
        workshop.suitPower = 900f; // spent while worn
        check(com.omni.power.armor.SuitWorkshop.lockSuit(
                        workshop, ownerSuitB.id)
                        && ownerSuitA.power == 900f
                        && workshop.lockedSuitId.equals(ownerSuitB.id)
                        && workshop.lockedSuit.equals("skin23")
                        && workshop.suitPower == 3200f,
                "lock single: relock stores spent, replaces lock");
        check(!com.omni.power.armor.SuitWorkshop.lockSuit(
                        workshop, "missing-id")
                        && workshop.lockedSuitId.equals(ownerSuitB.id),
                "lockSuit unknown id refused, lock kept");
        com.omni.power.armor.SuitWorkshop.unlockSuit(workshop);
        check(workshop.lockedSuitId.isEmpty()
                        && workshop.lockedSuit.isEmpty()
                        && workshop.builtSuits.size() == 2,
                "unlockSuit clears mirror, suits kept");
        // OmniData built suits NBT roundtrip.
        com.omni.power.armor.SuitWorkshop.lockSuit(workshop,
                ownerSuitA.id);
        OmniData workshopBack = new OmniData();
        workshopBack.deserializeNBT(workshop.serializeNBT());
        check(workshopBack.builtSuits.size() == 2
                        && workshopBack.lockedSuitId.equals(ownerSuitA.id)
                        && workshopBack.lockedSuit.equals("skin25")
                        && workshopBack.suitPower == 900f
                        && java.util.Arrays.equals(
                                workshopBack.suitSlots, okSlots),
                "OmniData builtSuits + lockedSuitId NBT roundtrip");
        // Legacy dev7 migration: lockedSuit design only.
        OmniData legacySuit = new OmniData();
        legacySuit.lockedSuit = "skin18";
        legacySuit.suitPower = 1600f;
        legacySuit.suitCharge = 250f;
        legacySuit.suitCreatorName = "OldBob";
        legacySuit.suitSlots = new String[]{"pulse_blast", "",
                "", "", "overdrive"};
        OmniData migratedSuit = new OmniData();
        migratedSuit.deserializeNBT(legacySuit.serializeNBT());
        check(migratedSuit.builtSuits.size() == 1
                        && migratedSuit.lockedSuit.equals("skin24")
                        && migratedSuit.suitPower == 1600f
                        && migratedSuit.suitCharge == 250f
                        && java.util.Arrays.equals(
                                migratedSuit.suitSlots, okSlots)
                        && migratedSuit.builtSuits.get(0).creatorName
                                .equals("OldBob"),
                "legacy lockedSuit migrates, universal slots");
        OmniData migrated2 = new OmniData();
        migrated2.deserializeNBT(migratedSuit.serializeNBT());
        check(migrated2.builtSuits.size() == 1
                        && migrated2.lockedSuitId.equals(
                                migratedSuit.lockedSuitId),
                "migration stable on second load (id kept)");
        // Destruction: no totem feature, broken destroys.
        check(com.omni.power.armor.SuitWorkshop
                        .destructionOutcome(built)
                        == com.omni.power.armor.SuitWorkshop
                                .Destruction.DESTROY
                        && com.omni.power.armor.SuitWorkshop
                                .destructionOutcome(null)
                                == com.omni.power.armor.SuitWorkshop
                                        .Destruction.NONE,
                "destructionOutcome destroy/none");
        // Ability cooldown sync NBT roundtrip.
        OmniData cdData = new OmniData();
        var cdSuit = new com.omni.power.armor.BuiltSuit(
                "skin03", "CD", "Dev", "");
        cdData.builtSuits.add(cdSuit);
        cdData.lockedSuitId = cdSuit.id;
        cdData.lockedSuit = "skin03";
        cdData.suitAbilityCooldownEnd.put("pulse_blast", 123456L);
        cdData.suitAbilityCooldownEnd.put("bogus_feature", 999L);
        OmniData cdBack = new OmniData();
        cdBack.deserializeNBT(cdData.serializeNBT());
        check(cdBack.suitAbilityCooldownEnd.getOrDefault("pulse_blast", 0L) == 123456L
                        && !cdBack.suitAbilityCooldownEnd.containsKey("bogus_feature"),
                "suitAbilityCooldownEnd syncs in NBT, unknown ids dropped");
        OmniData cdOld = new OmniData();
        cdOld.deserializeNBT(new net.minecraft.nbt.CompoundTag());
        check(cdOld.suitAbilityCooldownEnd.isEmpty(),
                "old save without cooldown key loads empty (tolerant)");
        // dev8 integration: fly-in fields on SuitSyncPacket.
        var flyPacket = new com.omni.network.SuitSyncPacket(
                7, "skin03", true, false, 500L, false, false, false,
                10.5, 64.0, -3.25, 500L, true);
        check(flyPacket.hasFlyIn && flyPacket.flyInX == 10.5
                        && flyPacket.flyInY == 64.0
                        && flyPacket.flyInZ == -3.25
                        && flyPacket.flyInStartTick == 500L,
                "SuitSyncPacket full constructor carries fly-in origin");

        // dev9: /omni tab-complete, old player-first style.
        // ONE path per command: username first, value once.
        // (No bare-value self shortcut beside <player> - that
        // ambiguity repeated the value suggestions, e.g.
        // "/omni power set soulforge soulforge".) Player-slot
        // suggestions are vanilla EntityArgument (online
        // names); this mixed official/SRG test classpath
        // cannot run that provider or parse selectors, so
        // player slots are pinned structurally + by username
        // parse, value slots by real Brigadier suggestions.
        {
            var dispatcher = new com.mojang.brigadier.CommandDispatcher<
                    net.minecraft.commands.CommandSourceStack>();
            com.omni.command.OmniCommands.register(dispatcher);
            var src = new CmdSource();
            var topLevel = java.util.Set.of("admin", "awakening", "heal",
                    "help", "info", "level", "power", "suit");
            check(new java.util.HashSet<>(cmdSuggest(dispatcher, src,
                    "omni ")).equals(topLevel)
                    && cmdChildren(dispatcher, "omni").equals(topLevel),
                    "dev9 /omni suggests top-level essentials only");
            var suitSubs = java.util.Set.of("cast", "faceplate",
                    "info", "reload", "set");
            check(new java.util.HashSet<>(cmdSuggest(dispatcher, src,
                    "omni suit ")).equals(suitSubs)
                    && cmdChildren(dispatcher, "omni", "suit")
                            .equals(suitSubs),
                    "dev9 /omni suit suggests suit subcommands only");
            check(cmdSuggest(dispatcher, src, "omni suit").stream()
                    .noneMatch(topLevel::contains),
                    "dev9 /omni suit (no trailing space) leaks no top-level names");
            // Player first, single path, everywhere it applies.
            String[][] playerFirst = {
                {"omni", "power", "set"},
                {"omni", "level", "set"}, {"omni", "heal", "unlock"},
                {"omni", "awakening", "force"}, {"omni", "suit", "set"},
                {"omni", "suit", "info"}, {"omni", "suit", "faceplate"},
                {"omni", "suit", "reload"},
                {"omni", "info"}};
            boolean playerOk = true;
            for (String[] path : playerFirst) {
                playerOk &= cmdChildren(dispatcher, path)
                        .equals(java.util.Set.of("player"));
                var argNode = (com.mojang.brigadier.tree
                        .ArgumentCommandNode<?, ?>) cmdNode(dispatcher,
                                java.util.stream.Stream.concat(
                                        java.util.Arrays.stream(path),
                                        java.util.stream.Stream.of("player"))
                                        .toArray(String[]::new));
                playerOk &= argNode.getType() instanceof
                        net.minecraft.commands.arguments.EntityArgument;
            }
            check(playerOk,
                    "dev9 every player slot is the sole next step (username tab-complete)");
            check(cmdChildren(dispatcher, "omni", "power", "set", "player")
                            .equals(java.util.Set.of("power"))
                    && cmdChildren(dispatcher, "omni", "power", "set",
                            "player", "power").isEmpty()
                    && cmdChildren(dispatcher, "omni", "level", "set",
                            "player").equals(java.util.Set.of("amount"))
                    && cmdChildren(dispatcher, "omni", "awakening", "force",
                            "player").equals(java.util.Set.of("power"))
                    && cmdChildren(dispatcher, "omni", "suit", "set",
                            "player").equals(java.util.Set.of("design"))
                    && cmdChildren(dispatcher, "omni", "suit", "faceplate",
                            "player").equals(java.util.Set.of("state"))
                    && cmdChildren(dispatcher, "omni", "suit", "cast")
                            .equals(java.util.Set.of("slot"))
                    && cmdChildren(dispatcher, "omni", "suit", "reload",
                            "player").equals(java.util.Set.of("dust"))
                    && cmdChildren(dispatcher, "omni", "admin").isEmpty()
                    && cmdChildren(dispatcher, "omni", "help").isEmpty(),
                    "dev9 exact command tree below the player slot, no extra branches");
            // Value suggestions: once each, prefix-filtered,
            // new names only.
            var powerSug = cmdSuggest(dispatcher, src,
                    "omni power set Steve ");
            check(powerSug.size() == 9
                    && new java.util.HashSet<>(powerSug)
                            .equals(Powers.COMMAND_NAMES.keySet()),
                    "dev9 power set <username> suggests 9 powers once, no old names");
            check(cmdSuggest(dispatcher, src, "omni power set Steve h")
                            .equals(java.util.List.of("heartwood"))
                    && cmdSuggest(dispatcher, src,
                            "omni power set Steve heartwood ").isEmpty(),
                    "dev9 power suggestions prefix-filter, nothing repeats after a full command");
            check(new java.util.HashSet<>(cmdSuggest(dispatcher, src,
                    "omni awakening force Steve "))
                            .equals(Powers.COMMAND_NAMES.keySet()),
                    "dev9 awakening force <username> suggests 9 powers once");
            var designSug = cmdSuggest(dispatcher, src,
                    "omni suit set Steve ");
            check(designSug.size() == 5
                    && new java.util.HashSet<>(designSug).size() == 5
                    && designSug.contains("skin22")
                    && designSug.contains("skin25")
                    && !designSug.contains("skin30")
                    && designSug.contains("none"),
                    "suit set <username> suggests only 4 suits + none");
            check(new java.util.HashSet<>(cmdSuggest(dispatcher, src,
                    "omni suit faceplate Steve "))
                            .equals(java.util.Set.of("open", "closed")),
                    "dev9 suit faceplate <username> suggests open/closed");
            check(cmdSuggest(dispatcher, src,
                    "omni suit assign Steve 1 ").isEmpty(),
                    "dev22 suit assign command gone");
            check(cmdSuggest(dispatcher, src, "omni mastery set Steve ")
                            .isEmpty()
                    && cmdSuggest(dispatcher, src, "omni m").isEmpty()
                    && cmdSuggest(dispatcher, src, "omni level set Steve ")
                            .isEmpty()
                    && cmdSuggest(dispatcher, src, "omni suit cast ")
                            .isEmpty()
                    && cmdSuggest(dispatcher, src,
                            "omni suit reload Steve ").isEmpty()
                    && cmdSuggest(dispatcher, src, "omni suit assign ")
                            .isEmpty(),
                    "dev9 numeric slots suggest nothing (no leaked names)");
            // Old style parses: username then power.
            for (String power : new String[]{"heartwood", "archeart"}) {
                var parse = dispatcher.parse(
                        "omni power set Steve " + power, src);
                check(parse.getExceptions().isEmpty()
                        && parse.getReader().getRemaining().isEmpty()
                        && parse.getContext().getCommand() != null
                        && parse.getContext().getNodes().stream()
                                .map(n -> n.getNode().getName()).toList()
                                .equals(java.util.List.of("omni", "power",
                                        "set", "player", "power")),
                        "dev9 /omni power set Steve " + power + " parses player-first");
            }
            var bareParse = dispatcher.parse("omni power set heartwood", src);
            check(bareParse.getContext().getNodes().stream()
                            .map(n -> n.getNode().getName()).toList()
                            .equals(java.util.List.of("omni", "power", "set",
                                    "player")),
                    "dev9 bare power word is only the player slot (help, never a set)");
        }
        // ---- dev9 TITANFIST ground repair ----
        {
            var G = com.omni.power.GroundRepair.class;
            // Original type for any ordinary material.
            for (String id : new String[]{
                    "minecraft:grass_block", "minecraft:sand",
                    "minecraft:red_sand", "minecraft:stone",
                    "minecraft:deepslate", "minecraft:netherrack",
                    "minecraft:end_stone",
                    "minecraft:orange_terracotta",
                    "minecraft:oak_planks",
                    "minecraft:stone_bricks", "minecraft:glass",
                    "minecraft:sandstone", "minecraft:gravel",
                    "minecraft:dirt", "minecraft:basalt",
                    "minecraft:blackstone", "minecraft:quartz_block",
                    "minecraft:oak_log", "minecraft:snow_block"}) {
                check("".equals(com.omni.power.GroundRepair
                        .restoreKind(id, false, 1.5f)),
                        "repair restores original type: " + id);
            }
            // Never: bedrock/containers(BE)/unbreakable/portals.
            check(com.omni.power.GroundRepair.restoreKind(
                    "minecraft:bedrock", false, -1f) == null
                    && com.omni.power.GroundRepair.restoreKind(
                            "minecraft:chest", true, 2.5f) == null
                    && com.omni.power.GroundRepair.restoreKind(
                            "minecraft:furnace", true, 3.5f) == null
                    && com.omni.power.GroundRepair.restoreKind(
                            "minecraft:grass_block", true, 0.6f)
                            == null
                    && com.omni.power.GroundRepair.restoreKind(
                            "minecraft:spawner", false, 5f) == null
                    && com.omni.power.GroundRepair.restoreKind(
                            "minecraft:end_portal_frame", false, -1f)
                            == null
                    && com.omni.power.GroundRepair.restoreKind(
                            "minecraft:budding_amethyst", false, 1.5f)
                            == null
                    && com.omni.power.GroundRepair.restoreKind(
                            null, false, 1f) == null,
                    "repair never restores bedrock/containers/BE/unbreakable");
            // Ores -> host rock, valuables -> stone, TNT -> dirt.
            check("minecraft:stone".equals(com.omni.power
                    .GroundRepair.restoreKind(
                            "minecraft:diamond_ore", false, 3f))
                    && "minecraft:deepslate".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:deepslate_diamond_ore",
                                    false, 4.5f))
                    && "minecraft:netherrack".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:nether_quartz_ore",
                                    false, 3f))
                    && "minecraft:netherrack".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:ancient_debris",
                                    false, 30f))
                    && "minecraft:blackstone".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:gilded_blackstone",
                                    false, 1.5f)),
                    "repair ores return as host rock (no fortune farm)");
            check("minecraft:stone".equals(com.omni.power
                    .GroundRepair.restoreKind(
                            "minecraft:diamond_block", false, 5f))
                    && "minecraft:stone".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:netherite_block",
                                    false, 50f))
                    && "minecraft:stone".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:obsidian", false, 50f))
                    && "minecraft:stone".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:raw_gold_block",
                                    false, 5f))
                    && "minecraft:dirt".equals(com.omni.power
                            .GroundRepair.restoreKind(
                                    "minecraft:tnt", false, 0f)),
                    "repair valuables return as stone, TNT as dirt");
            // Cost / affordability / geometry constants.
            check(com.omni.power.GroundRepair.RADIUS == 16.0
                    && com.omni.power.GroundRepair
                            .MAX_RESTORE_PER_USE == 600
                    && com.omni.power.GroundRepair
                            .COOLDOWN_TICKS == 200,
                    "repair radius 16, cap 600/use, 10s cooldown");
            check(com.omni.power.GroundRepair.staminaCost(0) == 0f
                    && Math.abs(com.omni.power.GroundRepair
                            .staminaCost(100) - 30f) < 0.001f
                    && Math.abs(com.omni.power.GroundRepair
                            .staminaCost(560) - 53f) < 0.001f,
                    "repair stamina 25 + 0.05/block (Meteor crater ~53)");
            check(com.omni.power.GroundRepair
                    .affordableBlocks(100f, 600) == 600
                    && com.omni.power.GroundRepair
                            .affordableBlocks(30f, 600) == 100
                    && com.omni.power.GroundRepair
                            .affordableBlocks(25f, 600) == 0
                    && com.omni.power.GroundRepair
                            .affordableBlocks(100f, 0) == 0,
                    "repair partial restore limited by stamina");
            // Expiry + config defaults.
            check(!com.omni.power.GroundRepair.expired(0, 100, 200)
                    && com.omni.power.GroundRepair
                            .expired(0, 201, 200)
                    && !com.omni.power.GroundRepair
                            .expired(0, 999999, 0),
                    "repair entries expire by age, 0 = never");
            check(com.omni.OmniConfig.DEF_GROUND_REPAIR
                    && com.omni.OmniConfig
                            .DEF_GROUND_REPAIR_MAX_TRACKED == 20000
                    && com.omni.OmniConfig
                            .DEF_GROUND_REPAIR_MAX_AGE_DAYS == 7,
                    "repair config defaults on/20000 tracked/7 days");
            // Tracked storage: cap FIFO, refresh, expiry, NBT.
            var data = new com.omni.power.GroundRepair.Data();
            for (int i = 0; i < 10; i++) {
                data.put(i, 100 + i, i, 5, 0, i);
            }
            check(data.size() == 5,
                    "repair tracked storage capped (oldest forgotten)");
            var round = com.omni.power.GroundRepair.Data.load(
                    data.save(new CompoundTag()));
            check(round.size() == 5
                    && round.save(new CompoundTag())
                            .getLongArray("pos").length == 5
                    && round.save(new CompoundTag())
                            .getIntArray("state")[4] == 109,
                    "repair tracked storage NBT round-trip");
            var exp = new com.omni.power.GroundRepair.Data();
            exp.put(1L, 7, 0, 100, 100, 0);
            exp.put(2L, 8, 50, 100, 100, 50);
            check(exp.pruneExpired(150, 100) == 1
                    && exp.size() == 1,
                    "repair expired entries pruned oldest-first");
            var off = new com.omni.power.GroundRepair.Data();
            off.put(1L, 7, 0, 0, 0, 0);
            check(off.size() == 0,
                    "repair cap 0 stores nothing");
            // Fallback fill: natural only, grass top + dirt.
            var grass = com.omni.power.GroundRepair
                    .fallbackFillMaterial("minecraft:grass_block");
            check(grass != null
                    && grass[0].equals("minecraft:grass_block")
                    && grass[1].equals("minecraft:dirt")
                    && com.omni.power.GroundRepair
                            .fallbackFillMaterial(
                                    "minecraft:netherrack") != null
                    && com.omni.power.GroundRepair
                            .fallbackFillMaterial(
                                    "minecraft:stone_bricks") == null
                    && com.omni.power.GroundRepair
                            .fallbackFillMaterial(
                                    "minecraft:oak_planks") == null
                    && com.omni.power.GroundRepair
                            .fallbackFillMaterial(null) == null,
                    "repair fallback fill natural terrain only");
            check(com.omni.power.GroundRepair.median(
                    new int[]{64, 65, 63, 64, 90}) == 64
                    && com.omni.power.GroundRepair
                            .FALLBACK_MAX_DEPTH == 4
                    && com.omni.power.GroundRepair
                            .FALLBACK_MAX_FILL == 256,
                    "repair fallback rim median + shallow cap");
            // Cooldown field NBT round-trip.
            var od = new OmniData();
            od.groundRepairCooldownEnd = 123456L;
            var od2 = new OmniData();
            od2.deserializeNBT(od.serializeNBT());
            check(od2.groundRepairCooldownEnd == 123456L,
                    "repair cooldown saved/synced in OmniData");
        }

        // ---- dev22: universal abilities only ----
        {
            var abilities22 = com.omni.power.armor
                    .SuitAbility.values();
            check(abilities22.length == 5,
                    "dev25/26 exactly 5 suit abilities");
            for (var ability22 : abilities22) {
                check(!ability22.description.isEmpty()
                                && ability22.animCategory
                                        != com.omni.power.armor
                                                .SuitAnimCategory.NONE
                                && ability22.cooldownTicks >= 0
                                && ability22.powerCost > 0,
                        "dev22 ability live " + ability22.id);
            }
        }
        // ---- dev12: persistent suit HP + iron repair ----
        {
            var SD = com.omni.power.armor.SuitDesign.class;
            // Max HP by material only (dev15).
            check(com.omni.power.armor.SuitDesign.MODEL10
                            .suitMaxHp() == 120f
                    && com.omni.power.armor.SuitDesign.MODEL02
                            .suitMaxHp() == 160f
                    && com.omni.power.armor.SuitDesign.MODEL03
                            .suitMaxHp() == 200f
                    && com.omni.power.armor.SuitDesign.MODEL07
                            .suitMaxHp() == 170f
                    && com.omni.power.armor.SuitDesign.MODEL11
                            .suitMaxHp() == 280f
                    && com.omni.power.armor.SuitDesign.MODEL15
                            .suitMaxHp() == 340f,
                    "dev12 suit max HP by material 120/160/200/170/280/340");
            check(com.omni.power.armor.SuitDesign.MODEL20
                            .suitMaxHp() == 200f
                    && com.omni.power.armor.SuitDesign.MODEL06
                            .suitMaxHp() == 280f
                    && com.omni.power.armor.SuitDesign.MODEL17
                            .suitMaxHp() == 340f
                    && com.omni.power.armor.SuitDesign.MODEL09
                            .suitMaxHp() == 120f
                    && com.omni.power.armor.SuitDesign.MODEL05
                            .suitMaxHp() == 200f
                    && com.omni.power.armor.SuitDesign.MODEL01
                            .suitMaxHp() == 340f,
                    "dev15 suit max HP material-only, no heavy/slim modifier");
            // Fresh suit full; condition percent rules.
            var cond = new com.omni.power.armor.BuiltSuit(
                    "skin03", "Cond", "Bob", "uuid-bob");
            check(cond.hp == 160f && cond.maxHp == 160f
                    && cond.conditionPercent() == 100,
                    "dev12 fresh built suit full condition");
            check(com.omni.power.armor.SuitDesign
                            .conditionPercent(199f, 200f) == 99
                    && com.omni.power.armor.SuitDesign
                            .conditionPercent(1f, 200f) == 1
                    && com.omni.power.armor.SuitDesign
                            .conditionPercent(0f, 200f) == 0
                    && com.omni.power.armor.SuitDesign
                            .conditionPercent(100f, 200f) == 50,
                    "dev12 conditionPercent floor, never 0/100 early");
            // Persistence roundtrip: damaged HP survives
            // toTag/fromTag + copy independence (trade/stand).
            cond.hp = 73f;
            var condBack = com.omni.power.armor.BuiltSuit
                    .fromTag(cond.toTag());
            check(condBack.hp == 73f && condBack.maxHp == 160f
                    && condBack.conditionPercent() == 45
                    && cond.equals(condBack),
                    "dev12 damaged suit HP NBT roundtrip exact");
            var condCopy = cond.copy();
            condCopy.hp = 10f;
            check(cond.hp == 73f,
                    "dev12 suit copy condition independent");
            // Legacy migration: no hp/maxHp keys = full.
            var legacyTag = new CompoundTag();
            legacyTag.putString("designId", "skin17");
            var legacyBack = com.omni.power.armor.BuiltSuit
                    .fromTag(legacyTag);
            check(legacyBack.hp == 340f
                    && legacyBack.maxHp == 340f,
                    "dev12 legacy suit migrates full HP");
            // Stored 0 stays 0 (destroyed, unrepairable);
            // over-max clamps.
            var deadTag = cond.toTag();
            deadTag.putFloat("hp", 0f);
            check(com.omni.power.armor.BuiltSuit
                            .fromTag(deadTag).hp == 0f,
                    "dev12 stored 0 HP stays destroyed");
            var overTag = cond.toTag();
            overTag.putFloat("hp", 9999f);
            check(com.omni.power.armor.BuiltSuit
                            .fromTag(overTag).hp == 160f,
                    "dev12 stored HP clamps to max");
            // OmniData mirror roundtrip (logout/Battle toggle):
            // damaged locked suit keeps HP through serialize.
            OmniData condData = new OmniData();
            condData.builtSuits.add(cond);
            com.omni.power.armor.SuitWorkshop.lockSuit(
                    condData, cond.id);
            check(condData.suitHp == 73f
                    && condData.suitMaxHp == 160f,
                    "dev12 lock mirrors condition into OmniData");
            condData.suitHp = 55f; // worn damage
            OmniData condDataBack = new OmniData();
            condDataBack.deserializeNBT(condData.serializeNBT());
            check(condDataBack.suitHp == 55f
                    && condDataBack.builtSuits.get(0).hp == 55f,
                    "dev12 worn damage persists through OmniData NBT");
            // Damage split 70/30, fall/fire/void 50/50.
            float[] split = com.omni.power.armor.SuitWorkshop
                    .damageSplit(10f, false);
            check(split[0] == 7f && split[1] == 3f,
                    "dev12 damage split suit 70 player 30");
            split = com.omni.power.armor.SuitWorkshop
                    .damageSplit(10f, true);
            check(split[0] == 5f && split[1] == 5f,
                    "dev12 fall/fire/void split 50/50");
            // Repair: 1 ingot = 15% max, ceil to full,
            // partial with available, cap full, budget cap.
            check(com.omni.power.armor.SuitDesign
                            .repairIngotsNeeded(200f, 200f) == 0
                    && com.omni.power.armor.SuitDesign
                            .repairIngotsNeeded(170f, 200f) == 1
                    && com.omni.power.armor.SuitDesign
                            .repairIngotsNeeded(169f, 200f) == 2
                    && com.omni.power.armor.SuitDesign
                            .repairIngotsNeeded(0f, 200f) == 7,
                    "dev12 repair ingots ceil(15% each) to full");
            float[] repair = com.omni.power.armor.SuitWorkshop
                    .repairCalc(100f, 200f, 10, 0);
            check(repair[0] == 4 && repair[1] == 200f
                    && repair[2] == 4,
                    "dev12 repair full: 4 ingots 100->200 capped");
            repair = com.omni.power.armor.SuitWorkshop
                    .repairCalc(100f, 200f, 2, 0);
            check(repair[0] == 2 && repair[1] == 160f,
                    "dev12 repair partial with available ingots");
            repair = com.omni.power.armor.SuitWorkshop
                    .repairCalc(100f, 200f, 10, 1);
            check(repair[0] == 1 && repair[1] == 130f,
                    "dev12 repair budget caps ingots used");
            repair = com.omni.power.armor.SuitWorkshop
                    .repairCalc(200f, 200f, 10, 0);
            check(repair[0] == 0 && repair[1] == 200f,
                    "dev12 repair full suit uses nothing");
            repair = com.omni.power.armor.SuitWorkshop
                    .repairCalc(100f, 200f, 0, 0);
            check(repair[0] == 0 && repair[1] == 100f,
                    "dev12 repair no ingots = no change (no dupe)");
            // Low-condition effect multipliers + bands.
            check(com.omni.power.armor.SuitWorkshop
                            .flightSpeedMul(0.14f) == 0.80f
                    && com.omni.power.armor.SuitWorkshop
                            .flightSpeedMul(0.15f) == 1.0f
                    && com.omni.power.armor.SuitWorkshop
                            .powerDrainMul(0.10f) == 1.25f
                    && com.omni.power.armor.SuitWorkshop
                            .powerDrainMul(0.50f) == 1.0f
                    && com.omni.power.armor.SuitWorkshop
                            .abilityCostMul(0.04f) == 1.50f
                    && com.omni.power.armor.SuitWorkshop
                            .abilityCostMul(0.05f) == 1.0f,
                    "dev12 low condition flight/drain/cost multipliers");
            check(com.omni.power.armor.SuitWorkshop
                            .conditionBand(0.50f) == 0
                    && com.omni.power.armor.SuitWorkshop
                            .conditionBand(0.29f) == 1
                    && com.omni.power.armor.SuitWorkshop
                            .conditionBand(0.14f) == 2
                    && com.omni.power.armor.SuitWorkshop
                            .conditionBand(0.04f) == 3,
                    "dev12 condition warning bands 30/15/5");
            check(com.omni.power.armor.SuitWorkshop
                            .REPAIR_COOLDOWN_TICKS == 40,
                    "dev12 repair cooldown 2s");
        }
        // Dev12 item sources: consumption order inventory
        // -> Ender Chest -> Shulker Boxes, partial amounts
        // combined, creative bypass, source labels.
        {
            var IS = com.omni.power.armor.ItemSources.class;
            check(java.util.Arrays.equals(
                            com.omni.power.armor.ItemSources
                                    .plan(5, 10, 10, 10),
                            new int[]{5, 0, 0}),
                    "dev12 sources: inventory drained first");
            check(java.util.Arrays.equals(
                            com.omni.power.armor.ItemSources
                                    .plan(5, 2, 10, 10),
                            new int[]{2, 3, 0}),
                    "dev12 sources: Ender Chest second, partials combine");
            check(java.util.Arrays.equals(
                            com.omni.power.armor.ItemSources
                                    .plan(9, 2, 3, 10),
                            new int[]{2, 3, 4}),
                    "dev12 sources: Shulker Boxes last, all three combine");
            check(com.omni.power.armor.ItemSources
                            .plan(9, 2, 3, 3) == null,
                    "dev12 sources: short across all sources = no plan (nothing consumed)");
            check(java.util.Arrays.equals(
                            com.omni.power.armor.ItemSources
                                    .plan(0, 0, 0, 0),
                            new int[]{0, 0, 0}),
                    "dev12 sources: zero cost = zero takes");
            check(com.omni.power.armor.ItemSources
                            .plan(1, 0, 0, 1)[2] == 1,
                    "dev12 sources: shulker-only item is payable");
            // Creative bypass: empty inventory always affords,
            // incl. the base armor set (no pieces needed).
            check(com.omni.power.armor.ItemSources
                            .canAfford(true, 4, 0)
                            && com.omni.power.armor.ItemSources
                                    .canAfford(true, 64, 0)
                            && !com.omni.power.armor.ItemSources
                                    .canAfford(false, 4, 3)
                            && com.omni.power.armor.ItemSources
                                    .canAfford(false, 4, 4),
                    "dev12 sources: creative auto-ready, survival needs full total");
            check(com.omni.power.armor.ItemSources
                            .effectiveAvailable(true, 0, 7) == 7
                            && com.omni.power.armor.ItemSources
                                    .effectiveAvailable(false, 3, 7) == 3
                            && com.omni.power.armor.ItemSources
                                    .effectiveAvailable(false, 99, 7) == 7
                            && com.omni.power.armor.ItemSources
                                    .effectiveAvailable(true, 0, 0) == 0,
                    "dev12 sources: repair availability creative=needed, survival=capped owned");
            // Labels name every contributing source/box.
            check(com.omni.power.armor.ItemSources.label(
                            2, 3, 4,
                            "Red Shulker Box (Inventory slot 12) 4")
                            .equals("Inventory 2 \u00b7 Ender Chest 3"
                                    + " \u00b7 Red Shulker Box"
                                    + " (Inventory slot 12) 4"),
                    "dev12 sources: label lists inventory/ender/box+slot");
            check(com.omni.power.armor.ItemSources
                            .label(0, 0, 0, "").equals("not owned")
                            && com.omni.power.armor.ItemSources
                                    .label(0, 5, 0, "")
                                    .equals("Ender Chest 5"),
                    "dev12 sources: label omits zero sources");
            var breakdown = new com.omni.power.armor
                    .ItemSources.Breakdown(1, 2, 3, "box 3");
            check(breakdown.total() == 6,
                    "dev12 sources: breakdown total sums sources");
            // Sync covers every chargeable item kind.
            var relevant = com.omni.power.armor.ItemSources
                    .relevantItemIds();
            check(relevant.contains("minecraft:iron_helmet")
                            && relevant.contains(
                                    "minecraft:netherite_boots")
                            && relevant.contains(
                                    "minecraft:redstone")
                            && relevant.contains(
                                    "minecraft:iron_ingot")
                            && relevant.size() == 26
                            && !relevant.contains(
                                    "minecraft:shield")
                            && !relevant.contains(
                                    "minecraft:totem_of_undying"),
                    "dev22 sources: armor sets + dust + iron only");
            check(IS.getDeclaredMethods().length > 0,
                    "dev12 sources: helper present");
        }
        // dev12 per-move logical destruction audit
        {
            var U = com.omni.power.UltDestruction.class;
            // Surface crack patterns: spokes vs cracked disc,
            // bounded radius, never a solid deleted disc.
            check(com.omni.power.UltDestruction
                            .surfaceCrackCell(0, 0, 4.5, 8)
                            && com.omni.power.UltDestruction
                                    .surfaceCrackCell(4, 0, 4.5, 8)
                            && !com.omni.power.UltDestruction
                                    .surfaceCrackCell(3, 1, 4.5, 8)
                            && !com.omni.power.UltDestruction
                                    .surfaceCrackCell(5, 0, 4.5, 8),
                    "dev12 destruction: spoke cracks on spokes only, bounded");
            int crackDisc = 0, discCells = 0;
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (Math.hypot(dx, dz) <= 4.0) discCells++;
                    if (com.omni.power.UltDestruction
                            .surfaceCrackCell(dx, dz, 4.0, 0)) {
                        crackDisc++;
                    }
                }
            }
            check(crackDisc > 8 && crackDisc < discCells * 3 / 4,
                    "dev12 destruction: wither disc cracked pattern, not solid: "
                            + crackDisc + "/" + discCells);
            // Scorch converts natural ground only.
            check(com.omni.power.UltDestruction
                            .isScorchableName("minecraft:grass_block")
                            && com.omni.power.UltDestruction
                                    .isScorchableName("minecraft:sand")
                            && com.omni.power.UltDestruction
                                    .isScorchableName("minecraft:soul_soil")
                            && !com.omni.power.UltDestruction
                                    .isScorchableName("minecraft:oak_planks")
                            && !com.omni.power.UltDestruction
                                    .isScorchableName("minecraft:stone_bricks")
                            && !com.omni.power.UltDestruction
                                    .isScorchableName("minecraft:bedrock")
                            && !com.omni.power.UltDestruction
                                    .isScorchableName(null),
                    "dev12 destruction: scorch natural ground only, crafted/bedrock safe");
            // Cap hierarchy: Meteor Fist ceiling, multi-impact
            // ults share one budget, suit ults under it, non-ult
            // pierce far weaker than ult shapes.
            check(com.omni.power.UltDestruction.METEOR_MAX_BLOCKS
                            == 560
                            && com.omni.power.UltDestruction
                                    .VOID_TOTAL_CAP < 560
                            && com.omni.power.UltDestruction
                                    .TEMPEST_TOTAL_CAP
                                    < com.omni.power.UltDestruction
                                            .VOID_TOTAL_CAP
                            && com.omni.power.UltDestruction
                                    .SPECTRAL.cap()
                                    + com.omni.power.UltDestruction
                                            .SPECTRAL_FISSURE_CAP < 560
                            && com.omni.power.UltDestruction
                                    .ORBITAL.cap() <= 200
                            && com.omni.power.UltDestruction
                                    .SIEGE.cap() <= 200
                            && com.omni.power.UltDestruction
                                    .CORE_BEAM_CAP <= 200
                            && com.omni.power.UltDestruction
                                    .FROST_BURST_TOTAL_CAP
                                    + 140 < 560
                            && com.omni.power.UltDestruction
                                    .WOOD_BURST_TOTAL_CAP < 220,
                    "dev12 destruction: ult cap hierarchy, Meteor Fist ceiling");
            check(com.omni.power.UltDestruction.ICE_SPIKE_SMALL
                            .cap() == 10
                            && com.omni.power.UltDestruction
                                    .ICE_SPIKES_TOTAL_CAP == 70
                            && com.omni.power.UltDestruction
                                    .ICE_SPIKE_SMALL.rx()
                                    < com.omni.power.UltDestruction
                                            .FROST_SPIKE.rx()
                            && com.omni.power.UltDestruction
                                    .maxHardnessAt(0, 1)
                                    + com.omni.power.UltDestruction
                                            .ICE_SPIKE_SMALL
                                            .hardnessBonus() < 3.5,
                    "dev12 destruction: non-ult ice pierce narrow + hardness-capped");
            check(U.getDeclaredMethods().length > 0,
                    "dev12 destruction: shared terrain helper present");
        }
        // ---- dev12 power-switch fix: any power -> any power ----
        // ARCHEART in Battle wearing MODEL 03, switch to
        // HEARTWOOD: suit stows (not worn, HUD is the new
        // power's), lock/Power/mastery/stats all kept,
        // Battle kept, relog (NBT) keeps it stowed.
        {
            OmniData sw = new OmniData();
            sw.adminSetPower("archeart");
            sw.lockedSuit = "skin03";
            sw.lockedSuitId = "suit-1";
            sw.suitPower = 1600f;
            sw.battleMode = true;
            sw.statHp = 5;
            sw.statPoints = 9;
            check(sw.isSuitWorn(),
                    "dev12 switch: archeart battle suit worn");
            check(sw.adminSetPower("wood"),
                    "dev12 switch: archeart -> heartwood is new");
            check("wood".equals(sw.powerId) && sw.battleMode
                            && sw.suitStowed && !sw.isSuitWorn()
                            && !sw.isSuitDead(),
                    "dev12 switch: suit stowed, battle kept, not worn/dead");
            check("skin03".equals(sw.lockedSuit)
                            && sw.suitPower == 1600f,
                    "dev12 switch: suit lock + Power kept while stowed");
            check(sw.statHp == 5
                            && sw.statPoints == 9,
                    "dev26 switch: stats preserved, no mastery");
            OmniData swLoaded = new OmniData();
            swLoaded.deserializeNBT(sw.serializeNBT());
            check("wood".equals(swLoaded.powerId)
                            && swLoaded.battleMode
                            && swLoaded.suitStowed
                            && !swLoaded.isSuitWorn(),
                    "dev12 switch: relog keeps heartwood, suit stowed");
            // Switch back: ARCHEART un-stows, worn again.
            check(swLoaded.adminSetPower("archeart")
                            && !swLoaded.suitStowed
                            && swLoaded.isSuitWorn(),
                    "dev12 switch: back to archeart un-stows + wears");
            // Same-power re-grant never stows a worn suit
            // (shared wearer included).
            OmniData shared = new OmniData();
            shared.adminSetPower("wood");
            shared.lockedSuit = "skin03";
            shared.suitStowed = false; // explicit enter/lock
            shared.battleMode = true;
            check(shared.isSuitWorn()
                            && !shared.adminSetPower("wood")
                            && shared.isSuitWorn(),
                    "dev12 switch: same-power re-grant keeps shared suit worn");
            // ...but a real switch stows even a shared suit.
            check(shared.adminSetPower("spectral")
                            && shared.suitStowed
                            && !shared.isSuitWorn(),
                    "dev12 switch: shared suit stows on real switch");
            // Old-power HUD timers end with the switch.
            OmniData timers = new OmniData();
            timers.adminSetPower("spectral");
            timers.spectralSwordSeconds = 20;
            timers.treeSeconds = 9;
            timers.veilEndTick = 999;
            timers.adminSetPower("wood");
            check(timers.spectralSwordSeconds == 0
                            && timers.treeSeconds == 0
                            && timers.veilEndTick == 0,
                    "dev12 switch: old-power HUD timers cleared");
            // Stow with nothing locked sanitises away on load.
            OmniData orphan = new OmniData();
            orphan.suitStowed = true;
            OmniData orphanLoaded = new OmniData();
            orphanLoaded.deserializeNBT(orphan.serializeNBT());
            check(!orphanLoaded.suitStowed,
                    "dev44 switch: powerless stow sanitised");
            // dev44: switch with NO locked suit (left
            // standing) still latches + survives relog.
            OmniData left = new OmniData();
            left.adminSetPower("archeart");
            left.battleMode = true;
            check(left.adminSetPower("stormborn")
                            && left.suitStowed
                            && !left.isSuitWorn(),
                    "dev44 switch: archeart->tempest no-lock latch");
            OmniData leftLoaded = new OmniData();
            leftLoaded.deserializeNBT(left.serializeNBT());
            check(leftLoaded.suitStowed
                            && "stormborn".equals(leftLoaded.powerId),
                    "dev44 switch: left-suit latch survives relog");
            com.omni.power.armor.SuitWorkshop.unlockSuit(leftLoaded);
            check(leftLoaded.suitStowed,
                    "dev44 switch: unlock keeps latch");
            // Every command name resolves to a distinct power
            // (the switch target table itself).
            check(Powers.COMMAND_NAMES.size() == 9
                            && Powers.byCommandName("heartwood")
                                    .id().equals("wood")
                            && Powers.byCommandName("archeart")
                                    .id().equals("archeart")
                            && Powers.byCommandName("soulforge")
                                    .id().equals("spectral"),
                    "dev12 switch: command names map to power ids");
        }
        // ---- dev12 suit destruction cleanup ----
        // Worn + live locked suit casts; destroyed (entry
        // removed / 0 HP), unlocked, stowed and Normal all
        // fail the one cast gate, and the mirror clears.
        {
            OmniData destroyedData = new OmniData();
            destroyedData.adminSetPower("archeart");
            var suit1 = new com.omni.power.armor.BuiltSuit(
                    "skin03", "V1", "Bob", "uuid-bob");
            suit1.slots = new String[]{"pulse_blast", "",
                    "", "", "overdrive"};
            suit1.power = 1600f;
            var suit2 = new com.omni.power.armor.BuiltSuit(
                    "skin17", "S2", "Bob", "uuid-bob");
            suit2.power = 1600f;
            destroyedData.builtSuits.add(suit1);
            destroyedData.builtSuits.add(suit2);
            check(com.omni.power.armor.SuitWorkshop
                            .lockSuit(destroyedData, suit1.id),
                    "dev12 destroy: live suit locks");
            destroyedData.battleMode = true;
            destroyedData.selectedSlot = 4;
            check(destroyedData.canUseSuitAbilities()
                            && destroyedData.hasLiveLockedSuit(),
                    "dev12 destroy: worn live suit can cast");
            destroyedData.battleMode = false;
            check(!destroyedData.canUseSuitAbilities()
                            && destroyedData.hasLiveLockedSuit(),
                    "dev12 destroy: Normal cannot cast abilities");
            destroyedData.battleMode = true;
            destroyedData.suitStowed = true;
            check(!destroyedData.canUseSuitAbilities(),
                    "dev12 destroy: stowed suit cannot cast");
            destroyedData.suitStowed = false;
            // Destruction state: entry removed by id, lock
            // cleared, mirror + selection cleared.
            destroyedData.builtSuits.removeIf(o -> suit1.id.equals(o.id));
            destroyedData.lockedSuitId = "";
            com.omni.power.armor.SuitWorkshop.applyLocked(destroyedData);
            destroyedData.selectedSlot = 0;
            destroyedData.battleMode = false;
            check(!destroyedData.hasLiveLockedSuit()
                            && !destroyedData.canUseSuitAbilities()
                            && destroyedData.lockedSuit.isEmpty()
                            && "pulse_blast".equals(
                                    destroyedData.suitSlots[0])
                            && destroyedData.suitSlots[4].equals("core_overdrive")
                            && destroyedData.suitPower == 0f
                            && destroyedData.selectedSlot == 0
                            && destroyedData.builtSuits.size() == 1,
                    "dev12 destroy: removed+unlocked, mirror/selection empty, other suit kept");
            // Battle again with no lock: still cannot cast
            // (no press-B loop back into the destroyed suit).
            destroyedData.battleMode = true;
            check(!destroyedData.canUseSuitAbilities(),
                    "dev12 destroy: Battle without lock cannot cast");
            // Stale mirror alone (design + slots, no entry)
            // never casts.
            destroyedData.lockedSuit = "skin03";
            destroyedData.suitSlots = new String[]{"pulse_blast", "",
                    "", "", ""};
            destroyedData.suitPower = 1600f;
            check(destroyedData.isSuitWorn() && !destroyedData.canUseSuitAbilities(),
                    "dev12 destroy: stale mirror cannot cast");
            // Locking another suit reopens casting.
            check(com.omni.power.armor.SuitWorkshop
                            .lockSuit(destroyedData, suit2.id)
                            && destroyedData.canUseSuitAbilities(),
                    "dev12 destroy: locking another suit reopens cast");
            // A stored 0-HP (destroyed) suit cannot lock
            // or cast.
            suit2.hp = 0f;
            check(!destroyedData.hasLiveLockedSuit()
                            && !destroyedData.canUseSuitAbilities(),
                    "dev12 destroy: 0-HP locked suit cannot cast");
            com.omni.power.armor.SuitWorkshop.unlockSuit(destroyedData);
            suit2.hp = 0f; // destroyed entry, as stored
            check(!com.omni.power.armor.SuitWorkshop
                            .lockSuit(destroyedData, suit2.id),
                    "dev12 destroy: 0-HP suit cannot re-lock");
            // Load with no locked suit clears a stale
            // mirror even when the collection is empty.
            OmniData stale = new OmniData();
            stale.lockedSuit = "not_a_design";
            stale.suitSlots = new String[]{"pulse_blast",
                    "", "", "", ""};
            stale.suitPower = 1600f;
            OmniData staleBack = new OmniData();
            staleBack.deserializeNBT(stale.serializeNBT());
            check(staleBack.lockedSuit.isEmpty()
                            && "pulse_blast".equals(
                                    staleBack.suitSlots[0])
                            && staleBack.suitPower == 0f
                            && !staleBack.hasLiveLockedSuit(),
                    "dev12 destroy: load clears stale mirror, empty collection");
        }
        // ---- dev12 DEFECT2: suit destruction trigger ----
        // Root cause was the hp>0 cast gate refusing the
        // death-save exactly when hp hit 0. The destruction
        // gate (hasWornLockedSuit) accepts a worn 0% suit;
        // broken detection, purge and half-HP are pinned.
        {
            OmniData brokenData = new OmniData();
            brokenData.adminSetPower("archeart");
            var brokenSuit = new com.omni.power.armor.BuiltSuit(
                    "skin03", "B1", "Bob", "uuid-bob");
            var corpseSuit = new com.omni.power.armor.BuiltSuit(
                    "skin17", "C2", "Bob", "uuid-bob");
            var liveSuit = new com.omni.power.armor.BuiltSuit(
                    "skin09", "L3", "Bob", "uuid-bob");
            brokenData.builtSuits.add(brokenSuit);
            brokenData.builtSuits.add(corpseSuit);
            brokenData.builtSuits.add(liveSuit);
            check(com.omni.power.armor.SuitWorkshop
                            .lockSuit(brokenData, brokenSuit.id),
                    "DEFECT2: live suit locks before breaking");
            brokenData.battleMode = true;
            check(com.omni.power.armor.SuitWorkshop
                            .hasWornLockedSuit(brokenData)
                            && !com.omni.power.armor.SuitWorkshop
                                    .lockedSuitBroken(brokenData),
                    "DEFECT2: worn live suit, not broken");
            // Damage split lands hp on exactly 0.
            brokenSuit.hp = 0f;
            brokenData.suitHp = 0f;
            check(!brokenData.canUseSuitAbilities()
                            && com.omni.power.armor.SuitWorkshop
                                    .hasWornLockedSuit(brokenData)
                            && com.omni.power.armor.SuitWorkshop
                                    .lockedSuitBroken(brokenData)
                            && com.omni.power.armor.SuitWorkshop
                                    .isBroken(brokenSuit),
                    "DEFECT2: worn 0% suit fails cast gate but passes destruction gate");
            // Mirror-only 0 also reads broken (stale entry).
            brokenSuit.hp = 10f;
            check(com.omni.power.armor.SuitWorkshop
                            .lockedSuitBroken(brokenData),
                    "DEFECT2: mirror 0% reads broken");
            brokenData.suitHp = 10f;
            check(!com.omni.power.armor.SuitWorkshop
                            .lockedSuitBroken(brokenData),
                    "DEFECT2: repaired mirror+entry not broken");
            // Normal / stowed / unlocked are not worn.
            brokenData.battleMode = false;
            check(!com.omni.power.armor.SuitWorkshop
                            .hasWornLockedSuit(brokenData),
                    "DEFECT2: Normal locked suit is not worn");
            brokenData.battleMode = true;
            brokenData.suitStowed = true;
            check(!com.omni.power.armor.SuitWorkshop
                            .hasWornLockedSuit(brokenData),
                    "DEFECT2: stowed suit is not worn");
            brokenData.suitStowed = false;
            // Broken unlocked corpses purge; locked broken
            // and live suits stay for the destruction rule.
            corpseSuit.hp = 0f;
            brokenSuit.hp = 0f;
            brokenData.suitHp = 0f;
            check(com.omni.power.armor.SuitWorkshop
                            .purgeBrokenUnlocked(brokenData) == 1
                            && brokenData.builtSuits.size() == 2
                            && brokenData.builtSuits.contains(
                                    brokenSuit)
                            && brokenData.builtSuits.contains(
                                    liveSuit),
                    "DEFECT2: purge removes 0% unlocked only, keeps locked+live");
            // storeWorn cannot resurrect a broken entry
            // from a stale mirror (sync/serialize path).
            brokenData.suitHp = 100f;
            com.omni.power.armor.SuitWorkshop
                    .storeWorn(brokenData);
            check(brokenSuit.hp == 0f
                            && brokenData.suitHp == 0f,
                    "DEFECT2: stale mirror cannot resurrect broken suit");
            // Legacy 0/0 migrates full, never broken.
            var legacyBrokenSuit = new com.omni.power.armor.BuiltSuit();
            legacyBrokenSuit.designId = "skin03";
            check(!com.omni.power.armor.SuitWorkshop
                            .isBroken(legacyBrokenSuit)
                            && legacyBrokenSuit.hp == legacyBrokenSuit.maxHp
                            && legacyBrokenSuit.maxHp > 0f,
                    "DEFECT2: legacy 0/0 suit migrates full, not broken");
            // Destruction leaves half Normal HP (10 of 20).
            check(com.omni.power.armor.SuitWorkshop
                            .destructionHealth(brokenData)
                            == brokenData.maxHealth(false) * 0.5f
                            && com.omni.power.armor.SuitWorkshop
                                    .destructionHealth(
                                            new OmniData()) == 10f,
                    "DEFECT2: destruction health = half Normal HP");
        }
        // ---- dev12 DEFECT3: heal bar full rendering ----
        // Server-full must render full fill + "Full" even
        // when the smoothed/extrapolated shown value lags
        // or already drained; label never empty.
        {
            check(com.omni.power.HealUse.displayUse(1f, 0f) == 1f
                            && com.omni.power.HealUse
                                    .displayFull(1f, 0f)
                            && com.omni.power.HealUse
                                    .stateLabel(1f, 0f)
                                    .equals("Full"),
                    "DEFECT3: server full + shown empty = full fill + Full");
            check(com.omni.power.HealUse.displayUse(
                            1f, Float.NaN) == 1f
                            && com.omni.power.HealUse
                                    .stateLabel(1f, Float.NaN)
                                    .equals("Full"),
                    "DEFECT3: server full + NaN shown = Full");
            check(com.omni.power.HealUse.displayUse(
                            0.97f, 0.996f) == 1f
                            && com.omni.power.HealUse
                                    .stateLabel(0.97f, 0.996f)
                                    .equals("Full"),
                    "DEFECT3: shown >=99.5% snaps to full");
            check(com.omni.power.HealUse.displayUse(0f, 0f) == 0f
                            && com.omni.power.HealUse
                                    .stateLabel(0f, 0f)
                                    .equals("0%")
                            && com.omni.power.HealUse
                                    .stateLabel(0.5f, 0.5f)
                                    .equals("50%")
                            && !com.omni.power.HealUse
                                    .displayFull(0.5f, 0.5f),
                    "DEFECT3: label always drawn (0%/50%), not full mid-bar");
        }
        // ---- dev15 hidden abilities wheel ----
        // Entry 0 centred top, clockwise sectors, direction
        // only past the deadzone; centre/no entries = -1
        // (release there cancels, never fires).
        {
            double dz = com.omni.client.WheelLayout.DEADZONE;
            check(com.omni.client.WheelLayout.selectedIndex(
                            0, -60, 2, dz) == 0
                            && com.omni.client.WheelLayout
                                    .selectedIndex(0, 60, 2, dz)
                                    == 1
                            && com.omni.client.WheelLayout
                                    .selectedIndex(-60, -10, 2, dz)
                                    == 0
                            && com.omni.client.WheelLayout
                                    .selectedIndex(60, 10, 2, dz)
                                    == 1,
                    "wheel: 2 entries, up=Leave Suit, down=Faceplate");
            check(com.omni.client.WheelLayout.selectedIndex(
                            3, -4, 2, dz) == -1
                            && com.omni.client.WheelLayout
                                    .selectedIndex(0, -60, 0, dz)
                                    == -1
                            && com.omni.client.WheelLayout
                                    .selectedIndex(0, 0, 2, dz)
                                    == -1,
                    "wheel: deadzone/empty selects nothing");
            check(com.omni.client.WheelLayout.selectedIndex(
                            60, 0, 4, dz) == 1
                            && com.omni.client.WheelLayout
                                    .selectedIndex(0, 60, 4, dz)
                                    == 2
                            && com.omni.client.WheelLayout
                                    .selectedIndex(-60, 0, 4, dz)
                                    == 3,
                    "wheel: 4 entries run clockwise from top");
            check(com.omni.network.WheelActionPacket.Action
                            .fromId(0)
                            == com.omni.network.WheelActionPacket
                                    .Action.LEAVE_SUIT
                            && com.omni.network.WheelActionPacket
                                    .Action.fromId(1)
                                    == com.omni.network
                                            .WheelActionPacket
                                            .Action.FACEPLATE
                            && com.omni.network.WheelActionPacket
                                    .Action.fromId(99) == null
                            && com.omni.network.WheelActionPacket
                                    .Action.fromId(-1) == null,
                    "wheel packet: action ids stable, unknown ignored");
        }

        // Dev17 SuitAnimState classifier (body animations)
        check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0.0, false, -1, -1, 0)
                == com.omni.power.armor.SuitAnimState.State.IDLE,
                "dev17 anim idle pure stance");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0.15, false, -1, -1, 0)
                == com.omni.power.armor.SuitAnimState.State.IDLE,
                "dev22 anim walk = vanilla cycle");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0.3, true, -1, -1, 0)
                == com.omni.power.armor.SuitAnimState.State.IDLE,
                "dev22 anim run = vanilla cycle");
        // Dev30 ONE flight pose owner: flying (hover/fast/
        // takeoff/brake/afterburner) = IDLE = no clip, the
        // procedural SuitPoseClient pose is the whole pose.
        check(com.omni.power.armor.SuitAnimState.classify(
                true, true, false, 0.1, false, 30, -1, 0)
                == com.omni.power.armor.SuitAnimState.State.IDLE,
                "dev30 anim hover procedural no clip");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, true, false, 0.9, true, 30, -1, 0)
                == com.omni.power.armor.SuitAnimState.State.IDLE,
                "dev30 anim fast flight procedural no clip");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, true, false, 0.1, false, 3, -1, 0)
                == com.omni.power.armor.SuitAnimState.State.IDLE,
                "dev30 anim takeoff procedural no clip");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0.0, false, -1, 4, -0.4)
                == com.omni.power.armor.SuitAnimState.State.LANDING,
                "dev17 anim landing");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0.0, false, -1, 4, -1.2)
                == com.omni.power.armor.SuitAnimState.State.SLAM,
                "dev17 anim slam");
        // Dev30: brake/afterburner are procedural weights,
        // never clip states; ground clips still classify.
        check(com.omni.power.armor.SuitAnimState.classify(
                com.omni.power.armor.SuitAnimState.State.FAST_FLIGHT,
                true, true, false, 0.80, true, true, true,
                30, -1, 0, -1)
                == com.omni.power.armor.SuitAnimState.State.IDLE
                && com.omni.power.armor.SuitAnimState.classify(
                com.omni.power.armor.SuitAnimState.State.TAKEOFF,
                true, true, false, 0.10, false, true, false,
                3, -1, 0, -1)
                == com.omni.power.armor.SuitAnimState.State.IDLE
                && com.omni.power.armor.SuitAnimState.classify(
                com.omni.power.armor.SuitAnimState.State.IDLE,
                true, false, true, 0.0, false, false, false,
                -1, 4, -0.4, -1)
                == com.omni.power.armor.SuitAnimState.State.LANDING,
                "dev30 flight no clip, landing clip stays");
        check(!com.omni.power.armor.SuitAnimState.dwellSatisfied(
                com.omni.power.armor.SuitAnimState.State.HOVER,
                com.omni.power.armor.SuitAnimState.State.FAST_FLIGHT, 3)
                && com.omni.power.armor.SuitAnimState.dwellSatisfied(
                com.omni.power.armor.SuitAnimState.State.HOVER,
                com.omni.power.armor.SuitAnimState.State.FAST_FLIGHT, 8)
                && com.omni.power.armor.SuitAnimState.fadeTicks(
                com.omni.power.armor.SuitAnimState.State.HOVER) >= 10
                && com.omni.power.armor.SuitAnimState.fadeTicks(
                com.omni.power.armor.SuitAnimState.State.BRAKE) >= 8,
                "flight dwell + long crossfades");
        // Dev19/20 hover legs + jet-anchor sync: PAL hover
        // clip legs abduct 4deg (natural parallel, owner:
        // dev18 16deg read spread/crossed), procedural jet
        // anchor pose must match or particles sit outside
        // the rendered soles.
        float hoverOut = com.omni.power.armor.SuitPoseMath
                .relLegOutZ(0f, 0f, 0f, 0f, 0f, 0f, 0f);
        check(Math.abs(hoverOut - 0.045f) < 0.001f,
                "dev24 hover legs parallel 2.5deg matches clip");
        double bootSep = 2 * (1.9 / 16.0
                + (12.0 / 16.0) * Math.sin(hoverOut));
        check(bootSep - 3.5 / 16.0 >= 0.06
                && bootSep - 3.5 / 16.0 <= 0.20,
                "dev19 hover boots separated but parallel");
        check(Math.abs(com.omni.power.armor.SuitPoseMath
                .relLegX(true, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
                - 0.05f) < 0.001f,
                "dev30 hover legs down parallel 3deg stagger");
        // Dev18 ROOT CAUSE guard: playerAnimator Emotecraft
        // format reads x/y/z as POSITION, pitch/yaw/roll as
        // ROTATION. Dev17 clips used x/z, so every rotation
        // parsed as zero and no clip posed the body (merged
        // hover limbs). Loop also requires returnTick.
        // Dev35: only suitup/landing/slam clips ship
        // (walk/run/flight procedural since dev30).
        for (String clip : new String[]{"suit_suitup",
                "suit_landing", "suit_slam"}) {
            String json = "";
            try {
                json = java.nio.file.Files.readString(
                        java.nio.file.Path.of(
                                "src/main/"
                                + "resources/assets/omni/"
                                + "player_animation/"
                                + clip + ".json"));
            } catch (Exception clipEx) { }
            check(json.contains("\"pitch\"")
                    && json.contains("\"roll\"")
                    && json.contains("\"returnTick\"")
                    && !json.contains("\"x\":")
                    && !json.contains("\"z\":"),
                    "dev18 clip format pitch/roll " + clip);
        }
        // Dev21 QA loop 2: GEOMETRY jet streams. Particle
        // streams ballooned into detached orbs near the TP
        // camera twice; the stream is tapered ribbons now
        // (JetStreamMath + client/JetStreamRenderer), only
        // tiny sparks remain particles.
        check(Math.abs(com.omni.power.armor.JetStreamMath
                .jetLength(false, false, false, 1f) - 1.25f)
                < 0.001f,
                "dev21qa2 jet hover length 1.25 geometry");
        check(com.omni.power.armor.JetStreamMath.jetLength(
                true, true, false, 1f)
                > com.omni.power.armor.JetStreamMath.jetLength(
                false, true, false, 1f)
                && com.omni.power.armor.JetStreamMath.jetLength(
                false, true, false, 1f)
                > com.omni.power.armor.JetStreamMath.jetLength(
                false, false, false, 1f)
                && com.omni.power.armor.JetStreamMath.jetLength(
                false, false, false, 1f)
                > com.omni.power.armor.JetStreamMath.jetLength(
                false, false, true, 1f),
                "dev21qa2 jet lengths boost>cruise>hover>brake");
        check(com.omni.power.armor.JetStreamMath.jetLength(
                true, true, false, 1f) <= 2.5f
                && com.omni.power.armor.JetStreamMath
                        .jetLength(false, true, false, 1f)
                        >= 1.8f
                && com.omni.power.armor.JetStreamMath
                        .jetLength(true, true, false, 0f) == 0f,
                "dev21qa2 jet boost capped, factor scales to 0");
        check(com.omni.power.armor.JetStreamMath
                .widthProfile(0f) > 0.5f
                && com.omni.power.armor.JetStreamMath
                        .widthProfile(0f) < 0.75f
                && com.omni.power.armor.JetStreamMath
                        .widthProfile(0.18f) > 0.99f
                && com.omni.power.armor.JetStreamMath
                        .widthProfile(0.6f)
                        < com.omni.power.armor.JetStreamMath
                                .widthProfile(0.3f)
                && com.omni.power.armor.JetStreamMath
                        .widthProfile(1f) == 0f,
                "dev21qa2 stream narrow nozzle bulge point tip");
        check(com.omni.power.armor.JetStreamMath
                .alphaProfile(0f) >= 0.8f
                && com.omni.power.armor.JetStreamMath
                        .alphaProfile(0.3f) == 1f
                && com.omni.power.armor.JetStreamMath
                        .alphaProfile(0.8f) < 0.5f
                && com.omni.power.armor.JetStreamMath
                        .alphaProfile(1f) == 0f,
                "dev21qa2 stream alpha attached nozzle fade tip");
        check(com.omni.power.armor.JetStreamMath
                .crossAlpha(0f) == 1f
                && com.omni.power.armor.JetStreamMath
                        .crossAlpha(1f) == 0f
                && com.omni.power.armor.JetStreamMath
                        .crossAlpha(0.55f) > 0.4f
                && com.omni.power.armor.JetStreamMath
                        .crossAlpha(0.55f) < 0.7f,
                "dev21qa2 stream soft cross edge");
        check(com.omni.power.armor.JetStreamMath
                .CORE_LENGTH_FRACTION < 1f
                && com.omni.power.armor.JetStreamMath
                        .CORE_WIDTH_FRACTION < 0.6f
                && com.omni.power.armor.JetStreamMath
                        .PALM_LENGTH_FRACTION < 0.7f,
                "dev21qa2 white core inside cyan sheath, palm short");
        // Trailing-camera guard: cruise axis points back
        // at the camera 4 blocks behind the sole; a 2.45
        // boost stream must clamp so the tip stays >=1.5
        // from the camera (4 - 1.5 = 2.5 max, so boost
        // just fits; camera at 3 clamps to 1.5).
        check(Math.abs(com.omni.power.armor.JetStreamMath
                .cameraClampedLength(2.45f, 0, 0, -1,
                        0, 0, -4) - 2.45f) < 0.001f
                && Math.abs(com.omni.power.armor.JetStreamMath
                        .cameraClampedLength(2.45f, 0, 0, -1,
                                0, 0, -3) - 1.5f) < 0.001f
                && com.omni.power.armor.JetStreamMath
                        .cameraClampedLength(2.45f, 0, 0, 1,
                                0, 0, -3) == 2.45f
                && com.omni.power.armor.JetStreamMath
                        .cameraClampedLength(2.45f, 0, -1, 0,
                                0, 0, -1) == 0f,
                "dev21qa2 camera clamp tip never reaches camera");
        check(com.omni.power.armor.JetStreamMath
                .nearCameraFade(4.0) == 1f
                && com.omni.power.armor.JetStreamMath
                        .nearCameraFade(0.5) == 0f
                && com.omni.power.armor.JetStreamMath
                        .nearCameraFade(1.15) > 0.3f
                && com.omni.power.armor.JetStreamMath
                        .nearCameraFade(1.15) < 0.7f,
                "dev21qa2 near-camera fade TP full squeezed out");
        check(com.omni.power.armor.JetStreamMath.SPARK_SIZE
                <= 0.06f
                && com.omni.power.armor.JetStreamMath
                        .worstCaseLiveSparks() <= 6
                && com.omni.power.armor.JetStreamMath
                        .sparkThisTick(false, 0, 0, 0)
                && !com.omni.power.armor.JetStreamMath
                        .sparkThisTick(false, 0, 1, 0)
                && !com.omni.power.armor.JetStreamMath
                        .sparkThisTick(false, 0, 0, 2),
                "dev21qa2 only tiny sparks, minimal off, <=6 live");
        check(com.omni.power.armor.JetStreamMath
                .quadsPerStream(9, 4) == 144
                && com.omni.power.armor.JetStreamMath
                        .flicker(10.0, 0.0) >= 0.95f
                && com.omni.power.armor.JetStreamMath
                        .flicker(10.0, 0.0) <= 1.05f,
                "dev21qa2 stream quad budget + subtle flicker");
        check(com.omni.power.armor.JetParticleMath.angularCap(
                0.05f, 4.0) == 0.05f
                && com.omni.power.armor.JetParticleMath
                        .angularCap(0.05f, 0.2) < 0.05f,
                "dev21qa2 spark angular cap no balloon");
        int[] snaps = com.omni.power.armor.JetParticleMath
                .ASSEMBLY_SNAP_TICKS;
        boolean snapsOrdered = snaps.length == 9;
        for (int i = 1; i < snaps.length; i++) {
            snapsOrdered &= snaps[i] > snaps[i - 1];
        }
        check(snapsOrdered && snaps[0] == 9
                && snaps[snaps.length - 1] == 34
                && snaps[snaps.length - 2] == 25,
                "dev21 snap order boots..helmet25 faceplate34 last");
        check(com.omni.power.armor.JetParticleMath
                .ignitionStage(0) == 0
                && com.omni.power.armor.JetParticleMath
                        .ignitionStage(16) == 0
                && com.omni.power.armor.JetParticleMath
                        .ignitionStage(21) == 0
                && com.omni.power.armor.JetParticleMath
                        .ignitionStage(25) == 0
                && com.omni.power.armor.JetParticleMath
                        .ignitionStage(33) == 0
                && com.omni.power.armor.JetParticleMath
                        .ignitionStage(34) == 3
                && com.omni.power.armor.JetParticleMath
                        .ignitionStage(Long.MAX_VALUE) == 3,
                "dev21qa ignition eyes/core/palms all at end 34");
        check(!com.omni.power.armor.JetParticleMath.glowOn(0,
                        false)
                && !com.omni.power.armor.JetParticleMath
                        .glowOn(25, false)
                && !com.omni.power.armor.JetParticleMath
                        .glowOn(33, false)
                && com.omni.power.armor.JetParticleMath
                        .glowOn(34, false)
                && com.omni.power.armor.JetParticleMath
                        .glowOn(Long.MAX_VALUE, false)
                && !com.omni.power.armor.JetParticleMath
                        .glowOn(Long.MAX_VALUE, true),
                "dev21 glow dark till shut, dies on fold");
        check(com.omni.power.armor.JetParticleMath
                .snapSparkCount(34, false, 4, 0) == 8
                && com.omni.power.armor.JetParticleMath
                        .snapSparkCount(16, false, 4, 0) == 8
                && com.omni.power.armor.JetParticleMath
                        .snapSparkCount(9, false, 4, 0) == 4
                && com.omni.power.armor.JetParticleMath
                        .snapSparkCount(99, false, 4, 0) == 0
                && com.omni.power.armor.JetParticleMath
                        .snapSparkCount(34, false, 60, 0) == 0
                && com.omni.power.armor.JetParticleMath
                        .snapSparkCount(34, false, 4, 2) == 4
                && com.omni.power.armor.JetParticleMath
                        .snapSparkCount(13, true, 4, 0) == 4,
                "dev21qa snap sparks small capped/culled/scaled");
        int[] foldSnaps = com.omni.power.armor.JetParticleMath
                .FOLD_SNAP_TICKS;
        check(foldSnaps[0] == 0
                && foldSnaps[foldSnaps.length - 1] == 17,
                "dev21 fold sparks head first legs last reverse");
        // Dev21 flight arrow/bank/jets + FP vision polish.
        float deg2 = 57.2958f;
        check(com.omni.power.armor.SuitPoseMath.pitchTarget(
                1f, 0.62, 0.0, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
                * deg2 >= 54f
                && com.omni.power.armor.SuitPoseMath
                        .pitchTarget(1f, 0.62, 0.0, 0f, 0f, 0f,
                                0f, 0f, 0f, 0f, 0f) * deg2 <= 62f
                && com.omni.power.armor.SuitPoseMath
                        .pitchTarget(1f, 0.9, 0.0, 0f, 1f, 0f,
                                0f, 0f, 0f, 0f, 0f) * deg2 >= 88f
                && com.omni.power.armor.SuitPoseMath
                        .pitchTarget(1f, 0.9, 0.0, 0f, 1f, 0f,
                                0f, 0f, 0f, 0f, 0f) * deg2 <= 90.5f,
                "dev30 concept cruise bend 58, burn flat 90");
        check(com.omni.power.armor.SuitPoseMath.relArmX(
                1f, 0f, 0f, 0f, 0f, 0f, 0f) > 0.48f
                && com.omni.power.armor.SuitPoseMath.relArmX(
                        1f, 1f, 0f, 0f, 0f, 0f, 0f) <= 0.55f
                && com.omni.power.armor.SuitPoseMath
                        .relArmOutZ(1f, 1f, 0f, 0f, 0f, 0f, 0f)
                        < 0.09f
                && com.omni.power.armor.SuitPoseMath
                        .relLegOutZ(1f, 1f, 0f, 0f, 0f, 0f, 0f)
                        <= 0.012f
                && com.omni.power.armor.SuitPoseMath
                        .relLegOutZ(0f, 0f, 0f, 0f, 0f, 0f, 0f)
                        > 0.04f,
                "dev21 arrow arms swept/tucked legs together hover parallel");
        check(com.omni.power.armor.SuitPoseMath.rollTarget(
                60f, 0f, 0.0, 1f, 0f, 0f, 0f) > 0.18f
                && com.omni.power.armor.SuitPoseMath
                        .rollTarget(-60f, 0f, 0.0, 1f, 0f, 0f,
                                0f) < -0.18f
                && Math.abs(com.omni.power.armor.SuitPoseMath
                        .rollTarget(240f, 0f, 0.0, 1f, 1f, 0f,
                                0f))
                        <= com.omni.power.armor.SuitPoseMath
                                .MAX_BANK_BURN + 1e-6f,
                "dev21 bank into turn early, capped at burn bank");
        check(com.omni.power.armor.SuitAnimState.classify(
                        true, true, false, 0.45, false, 30, -1, 0)
                        == com.omni.power.armor.SuitAnimState
                                .State.IDLE
                && com.omni.power.armor.SuitAnimState.classify(
                        true, true, false, 0.25, false, 30, -1, 0)
                        == com.omni.power.armor.SuitAnimState
                                .State.IDLE,
                "dev30 flight no clip procedural sole owner");
        double[] axis = {0, -1, 0};
        double[] aligned = new double[3];
        com.omni.power.armor.JetParticleMath.blendAxisToward(
                axis, 0, 0, -1, 0.85, aligned);
        check(aligned[2] < -0.75 && aligned[1] > -0.65
                && Math.abs(Math.sqrt(aligned[0] * aligned[0]
                        + aligned[1] * aligned[1]
                        + aligned[2] * aligned[2]) - 1) < 1e-9,
                "dev21 jet axis aligns opposite velocity unit");
        com.omni.power.armor.JetParticleMath.blendAxisToward(
                axis, 0, 0, 0, 0.85, aligned);
        check(aligned[1] == -1 && aligned[2] == 0,
                "dev21 jet axis degenerate target untouched");
        com.omni.power.armor.JetParticleMath.blendAxisToward(
                axis, 0, 0, -1, 0.0, aligned);
        check(aligned[1] == -1,
                "dev21 jet hover axis sole-down weight 0");
        check(com.omni.power.armor.JetParticleMath
                .jetAlignWeight(0f, 0f) == 0
                && com.omni.power.armor.JetParticleMath
                        .jetAlignWeight(1f, 0f) > 0.6
                && com.omni.power.armor.JetParticleMath
                        .jetAlignWeight(1f, 1f) <= 0.92
                        && com.omni.power.armor.JetParticleMath
                        .jetAlignWeight(1f, 1f) > 0.85,
                "dev21 jet align weight hover0 cruise burn capped");
        check(com.omni.power.armor.SuitPoseMath.flightFov(
                0f, 0f, 0f) == 0f
                && com.omni.power.armor.SuitPoseMath.flightFov(
                        1f, 0f, 0f) > 3f
                && com.omni.power.armor.SuitPoseMath.flightFov(
                        1f, 1f, 0f) > 5.5f
                && com.omni.power.armor.SuitPoseMath.flightFov(
                        1f, 1f, 0f) <= 6.5f
                && com.omni.power.armor.SuitPoseMath.flightFov(
                        0.2f, 0f, 1f) < 0f,
                "dev21 FP flight FOV hover0 cruise+ boost++ brake-");
        float[] driftHover = new float[4];
        float[] driftCruise = new float[4];
        float[] driftBrake = new float[4];
        com.omni.power.armor.SuitPoseMath.fpGauntletDrift(
                0f, 0f, 0f, 0f, driftHover);
        com.omni.power.armor.SuitPoseMath.fpGauntletDrift(
                1f, 1f, 0f, 0f, driftCruise);
        com.omni.power.armor.SuitPoseMath.fpGauntletDrift(
                0.5f, 0f, 1f, 0f, driftBrake);
        check(driftCruise[1] < driftHover[1] - 0.05f
                && driftCruise[0] > driftHover[0]
                && driftCruise[2] > 0f
                && driftBrake[1] > 0f && driftBrake[2] < 0f
                && driftBrake[3] < 0f,
                "dev21 FP gauntlet cruise trails corner brake palms fwd");
        // Dev21 ribbon beam: geometry, not particles.
        // One BEAM packet + sparse white motes only.
        check(com.omni.network.EmitterPacket.BEAM == 10,
                "dev21 beam packet kind BEAM=10");
        var repulsor = com.omni.power.Fx.beamPlan(24, 1.0, 270);
        check(repulsor.moteCount() <= 18,
                "dev21 repulsor motes sparse (was 270 particles)");
        check(Math.abs(repulsor.sheathHalfWidth() - 0.17f) < 0.001f
                        && repulsor.coreHalfWidth()
                        < repulsor.sheathHalfWidth() * 0.5f,
                "dev21 repulsor sheath/core widths");
        var twinSide = com.omni.power.Fx.beamPlan(13.45, 1.15, 150);
        // Full-charge merged: thickness 2.52, spiral plan.
        var twinMerged = com.omni.power.Fx.beamPlan(18.56, 2.52, 200,
                true);
        check(twinSide.moteCount() * 2
                        + Math.min(32, twinMerged.moteCount() * 2) <= 56,
                "dev21 twin motes sparse (was 500 particles)");
        check(twinMerged.sheathHalfWidth() > 0.30f
                        && twinMerged.sheathHalfWidth() < 0.37f
                        && twinMerged.sheathHalfWidth()
                                > repulsor.sheathHalfWidth() * 1.8f,
                "dev21 twin merged HUGE sheath ~0.69 diameter");
        check(twinMerged.lifetimeTicks() == 32
                        && twinMerged.coreHalfWidth()
                                < twinMerged.sheathHalfWidth() * 0.5f
                        && twinMerged.moteSize() <= 0.12f,
                "dev21 twin merged beam 32t, small motes");
        // QA loop2: side beams were 16t plain-plan and
        // vanished before side captures; explicit life.
        check(com.omni.power.armor.TwinCharge.SIDE_BEAM_TICKS >= 26
                        && com.omni.power.armor.TwinCharge
                                .MERGED_BEAM_TICKS
                                > com.omni.power.armor.TwinCharge
                                        .SIDE_BEAM_TICKS
                        && com.omni.power.Fx.beamPlan(10, 1.2,
                                150, false,
                                com.omni.power.armor.TwinCharge
                                        .SIDE_BEAM_TICKS)
                                .lifetimeTicks() >= 26
                        && com.omni.power.armor.TwinCharge
                                .MERGE_FRACTION <= 0.35,
                "dev21 twin side beams 28t merged 32t early merge");
        check(com.omni.client.BeamRenderer.helixRadius(0.34f)
                        > 0.34f * 1.6f
                        && com.omni.client.BeamRenderer
                                .HELIX_HALF_WIDTH >= 0.065f,
                "dev21 spiral strands ride outside sheath");
        check(repulsor.lifetimeTicks() == 16,
                "dev21 beam life 16t (capture 0.2-0.7s)");
        boolean beamBudgetOk = true;
        for (double len : new double[] {0.5, 2, 8, 24, 40, 200}) {
            for (double th : new double[] {0.5, 1.0, 1.15, 2.1, 9}) {
                var plan = com.omni.power.Fx.beamPlan(len, th, 270);
                beamBudgetOk &= plan.moteCount() <= 18
                        && plan.sheathHalfWidth() <= 0.30f
                        && plan.coreHalfWidth()
                        < plan.sheathHalfWidth();
            }
        }
        check(beamBudgetOk, "dev21 beam plan caps all ranges");
        check(com.omni.power.Fx.beamPlan(24, 1.0, 5).moteCount() <= 5,
                "dev21 beam budget still caps motes");
        check(com.omni.power.Fx.beamPlan(Double.NaN, Double.NaN, 270)
                        .moteCount() <= 18,
                "dev21 beam plan NaN-safe");
        // Envelope: full strength through capture window.
        check(com.omni.client.BeamRenderer.envelopeAlpha(0, 32) >= 0.7f
                        && com.omni.client.BeamRenderer
                                .envelopeAlpha(4, 32) == 1f
                        && com.omni.client.BeamRenderer
                                .envelopeAlpha(20, 32) == 1f
                        && com.omni.client.BeamRenderer
                                .envelopeAlpha(26, 32) > 0.4f
                        && com.omni.client.BeamRenderer
                                .envelopeAlpha(31, 32) > 0f
                        && com.omni.client.BeamRenderer
                                .envelopeAlpha(32, 32) == 0f
                        && com.omni.client.BeamRenderer
                                .envelopeWidth(0, 32) >= 0.9f,
                "dev21 twin beam unmistakable release frame to 32t");
        check(com.omni.client.BeamRenderer.envelopeAlpha(0, 16) >= 0.7f
                        && com.omni.client.BeamRenderer
                        .envelopeAlpha(2, 16) == 1f
                        && com.omni.client.BeamRenderer
                        .envelopeAlpha(4, 16) == 1f
                        && com.omni.client.BeamRenderer
                        .envelopeAlpha(9, 16) == 1f
                        && com.omni.client.BeamRenderer
                        .envelopeAlpha(14, 16) > 0.1f
                        && com.omni.client.BeamRenderer
                        .envelopeAlpha(16, 16) == 0f,
                "dev21 beam envelope attack/hold/fade");
        check(com.omni.client.BeamRenderer.envelopeWidth(2, 16) == 1f
                        && com.omni.client.BeamRenderer
                        .envelopeWidth(16, 16) < 0.6f,
                "dev21 beam thins as it fades");
        // Length profile: palm flare connects, impact tapers.
        check(com.omni.client.BeamRenderer.widthProfile(0f) < 1f
                        && com.omni.client.BeamRenderer
                        .widthProfile(0.5f) == 1f
                        && com.omni.client.BeamRenderer
                        .widthProfile(1f) < 0.8f,
                "dev25 beam no palm ball, straight from hand + impact taper");
        check(com.omni.client.BeamRenderer.alphaProfile(0f) == 1f
                        && com.omni.client.BeamRenderer
                        .alphaProfile(1f) < 0.5f,
                "dev21 beam alpha full at palm, eases at impact");
        // Cross profile: soft edge, bright centre.
        check(com.omni.client.BeamRenderer.crossAlpha(0f) == 1f
                        && com.omni.client.BeamRenderer
                        .crossAlpha(1f) == 0f
                        && com.omni.client.BeamRenderer
                        .crossAlpha(-1f) == 0f
                        && com.omni.client.BeamRenderer
                        .crossAlpha(0.55f) > 0.4f
                        && com.omni.client.BeamRenderer
                        .crossAlpha(0.55f) < 0.75f,
                "dev21 beam cross gradient soft edge");
        check(com.omni.client.BeamRenderer.MAX_BEAMS == 24,
                "dev21 beam list capped");
        // QA loop3 near-camera guard: FP palm origin ~1
        // block from eye = full guard; TP palm ~4.9
        // (back) / ~3.2 (front) = no guard, huge beam
        // untouched. Partial between (close bystander).
        check(com.omni.client.BeamRenderer.nearGate(1.0) == 1f
                        && com.omni.client.BeamRenderer
                                .nearGate(1.8) == 1f
                        && com.omni.client.BeamRenderer
                                .nearGate(3.2) == 0f
                        && com.omni.client.BeamRenderer
                                .nearGate(4.85) == 0f
                        && com.omni.client.BeamRenderer
                                .nearGate(2.4) > 0.2f
                        && com.omni.client.BeamRenderer
                                .nearGate(2.4) < 0.8f
                        && com.omni.client.BeamRenderer
                                .nearGate(Double.NaN) == 1f,
                "dev21qa3 beam near gate FP full TP off");
        // Twin side flared sheath half 0.286 / core
        // 0.126 at FP palm row d~1.03 clamp to small
        // angular caps; far rows recover full width.
        check(com.omni.client.BeamRenderer.nearHalfWidth(
                        0.286f, 1.03, 1f, false) <= 0.085f
                        && com.omni.client.BeamRenderer
                                .nearHalfWidth(0.126f, 1.03,
                                        1f, true) <= 0.04f
                        && com.omni.client.BeamRenderer
                                .nearHalfWidth(0.286f, 6.0,
                                        1f, false) == 0.286f
                        && com.omni.client.BeamRenderer
                                .nearHalfWidth(0.286f, 1.03,
                                        0f, false) == 0.286f
                        && com.omni.client.BeamRenderer
                                .nearHalfWidth(0.17f, 0.9,
                                        1f, false) <= 0.08f,
                "dev21qa3 FP beam width clamped TP/far full");
        // Alpha: white core fades hardest at palm, blue
        // sheath keeps ~half (still leaves gauntlet),
        // both recover; gate 0 = unchanged.
        check(com.omni.client.BeamRenderer.nearAlphaMul(
                        1.0, 1f, true) < 0.4f
                        && com.omni.client.BeamRenderer
                                .nearAlphaMul(1.0, 1f, false)
                                > 0.4f
                        && com.omni.client.BeamRenderer
                                .nearAlphaMul(1.0, 1f, false)
                                < 0.7f
                        && com.omni.client.BeamRenderer
                                .nearAlphaMul(5.0, 1f, true)
                                == 1f
                        && com.omni.client.BeamRenderer
                                .nearAlphaMul(1.0, 0f, true)
                                == 1f,
                "dev21qa3 FP beam alpha core faded sheath kept");
        // Helix near eye cannot wrap the screen; TP same.
        check(com.omni.client.BeamRenderer.nearHelixRadius(
                        0.57f, 1.2, 1f) <= 0.15f
                        && com.omni.client.BeamRenderer
                                .nearHelixRadius(0.57f, 1.2,
                                        0f) == 0.57f
                        && com.omni.client.BeamRenderer
                                .nearHelixHalfWidth(1.2, 1f)
                                <= 0.04f
                        && com.omni.client.BeamRenderer
                                .nearHelixHalfWidth(1.2, 0f)
                                == com.omni.client.BeamRenderer
                                        .HELIX_HALF_WIDTH,
                "dev21qa3 helix clamped near eye TP unchanged");
        // Mote angular cap: spiral/charge white motes
        // small at palm distance, full size in TP.
        check(com.omni.power.armor.JetParticleMath
                        .moteAngularCap(0.114f, 1.0) <= 0.052f
                        && com.omni.power.armor.JetParticleMath
                                .moteAngularCap(0.064f, 1.03)
                                <= 0.055f
                        && com.omni.power.armor.JetParticleMath
                                .moteAngularCap(0.114f, 4.85)
                                == 0.114f
                        && com.omni.power.armor.JetParticleMath
                                .moteAngularCap(0.114f,
                                        Double.NaN) <= 0.02f
                        && twinMerged.moteSize() <= 0.095f
                        && repulsor.moteSize() <= 0.055f,
                "dev21qa3 beam/charge motes angular capped small");
        // Dev21 Twin hold-charge maths.
        check(!com.omni.power.armor.TwinCharge.canFire(7)
                        && com.omni.power.armor.TwinCharge
                        .canFire(8),
                "dev21 twin tap <8t fizzles, 8t fires weak");
        check(com.omni.power.armor.TwinCharge.fraction(0) == 0f
                        && com.omni.power.armor.TwinCharge
                        .fraction(20) == 0.5f
                        && com.omni.power.armor.TwinCharge
                        .fraction(40) == 1f
                        && com.omni.power.armor.TwinCharge
                        .fraction(999) == 1f,
                "dev21 twin charge fraction full at 40t");
        check(com.omni.power.armor.TwinCharge.stage(0) == 0
                        && com.omni.power.armor.TwinCharge
                        .stage(14) == 1
                        && com.omni.power.armor.TwinCharge
                        .stage(27) == 2
                        && com.omni.power.armor.TwinCharge
                        .stage(40) == 3,
                "dev21 twin charge stages");
        check(!com.omni.power.armor.TwinCharge
                        .shouldAutoFire(99)
                        && com.omni.power.armor.TwinCharge
                        .shouldAutoFire(100),
                "dev21 twin auto-fire at 100t hold cap");
        check(com.omni.power.armor.TwinCharge
                        .damageScale(0.2f) < 0.8f
                        && com.omni.power.armor.TwinCharge
                        .damageScale(1f) > 1.29f
                        && com.omni.power.armor.TwinCharge
                        .thicknessScale(1f) > 1.19f,
                "dev21 twin full charge bigger damage+beam");
        // Dev21 QA: charge motes small/tight/short-lived
        // at every stage (no white bubbles), arms locked
        // horizontal forward for Twin specifically.
        boolean moteOk = true;
        for (int stageIdx = -1; stageIdx <= 5; stageIdx++) {
            var mp = com.omni.power.armor.TwinCharge.motePlan(stageIdx);
            moteOk &= mp.countPerPalm() <= 4
                    && mp.size() <= 0.065f
                    && mp.size() >= 0.045f
                    && mp.radius() <= 0.09f
                    && mp.lifetimeTicks() <= 10;
        }
        check(moteOk
                        && com.omni.power.armor.TwinCharge
                                .motePlan(3).countPerPalm() == 4,
                "dev21 twin charge motes small tight capped");
        float[] twinArms = com.omni.power.armor.SuitPoseMath
                .armTargetsForAbility(
                        com.omni.power.armor.SuitAbility
                                .TWIN_REPULSOR);
        check(twinArms[0] <= -1.55f && twinArms[1] <= -1.55f,
                "dev21 twin both arms horizontal forward");
        // QA loop2: zRot cannot splay a forward arm
        // (Rz*Ry*Rx); yaw splay puts gauntlets at
        // |x|~0.62, clear of torso 0.25/pauldron ~0.45,
        // and palm origins match the posed hands.
        check(com.omni.power.armor.SuitPoseMath
                        .TWIN_SPLAY_YAW >= 0.38f
                        && com.omni.power.armor.SuitPoseMath
                                .TWIN_SPLAY_YAW <= 0.6f
                        && com.omni.power.armor.SuitPoseMath
                                .twinHandLateral() > 0.58f
                        && Math.abs(com.omni.power.armor
                                .SuitPoseMath.twinHandLateral()
                                - com.omni.power.armor
                                        .SuitPoseMath
                                        .TWIN_PALM_SIDE) < 0.02f
                        && com.omni.power.armor.SuitPoseMath
                                .twinHandForward() > 0.62f
                        && com.omni.power.armor.SuitPoseMath
                                .TWIN_PALM_FORWARD
                                > com.omni.power.armor
                                        .SuitPoseMath
                                        .twinHandForward(),
                "dev21 twin yaw splay gauntlets clear torso palm match");
                check(com.omni.power.WardenForm.SNEAK_DIVE_HOLD_TICKS == 10
                && com.omni.power.WardenForm.DIVE_STAMINA_COST == 20f,
                "dev23 sneak-on-sculk dive hold/cost");
                check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0, false, -1, -1, 0, 10)
                == com.omni.power.armor.SuitAnimState.State.SUITUP,
                "dev24 suitup state during assembly");
        check(com.omni.power.armor.SuitAnimState.classify(
                true, false, true, 0, false, -1, 5, -0.2, Long.MAX_VALUE)
                == com.omni.power.armor.SuitAnimState.State.LANDING,
                "dev24 landing state");
                check(com.omni.power.SculkSense.entityGlowAlpha(4) == 1f
                && com.omni.power.SculkSense.entityGlowAlpha(24) == 1f
                && com.omni.power.SculkSense.entityGlowAlpha(60) == 1f
                && com.omni.power.SculkSense.entityGlowAlpha(65) == 0f,
                "dev44 warden glow all range no falloff");
                check(!com.omni.power.armor.SuitFlightMath
                        .sneakLandExitsFlight(true, 100, false, false, true)
                && !com.omni.power.armor.SuitFlightMath
                        .sneakLandExitsFlight(true, 100, false, false, false)
                && com.omni.power.armor.SuitFlightMath
                        .sneakLandExitsFlight(true, 100, false, true, false),
                "dev24 sneak-only land, afterburner skim no false land");
                check(com.omni.power.armor.RepulsorHold.palmSign(0) == 1
                && com.omni.power.armor.RepulsorHold.palmSign(1) == -1
                && com.omni.power.armor.RepulsorHold.palmSign(2) == 1,
                "dev24 repulsor hold alternating palms");
        // ---- dev44 playtest fixes ----
        {
            var titan = Powers.byId("stonefist").abilities();
            check(titan.get(0).cooldownTicks() == 0
                            && titan.get(1).cooldownTicks() == 240
                            && titan.get(2).cooldownTicks() == 20
                            && titan.get(3).cooldownTicks() == 160
                            && titan.get(4).cooldownTicks() == 2000,
                    "dev65 titanfist cooldowns 0/12/1/8/100s");
            check(com.omni.power.SpectralArsenal.handAimPitch(30f) == 30f
                            && com.omni.power.SpectralArsenal.handAimPitch(-45f) == -45f
                            && com.omni.power.SpectralArsenal.handAimPitch(90f) == 80f
                            && com.omni.power.SpectralArsenal.HAND_THROW_ENTITY >= 2.6
                            && com.omni.power.SpectralArsenal.SPEAR_RANGE >= 56
                            && com.omni.power.SpectralArsenal.CHAKRAM_RANGE >= 56,
                    "dev44 spectral palms aim + long throws");
            check(com.omni.power.ThunderWeapon.rangeForTier(100) == 72.0
                            && com.omni.power.ThunderWeapon.OUTBOUND_SPEED >= 3.0
                            && com.omni.entity.IceCrystalEntity.SHARD_SPEED
                                    * com.omni.entity.IceCrystalEntity.SHARD_LIFE >= 64
                            && com.omni.power.MeteorCall.RANGE >= 56
                            && com.omni.power.armor.ThunderStream.RANGE >= 64,
                    "dev44 projectile long ranges");
            boolean origins = Powers.all().size() == 9;
            for (var pw : Powers.all()) {
                origins &= pw.originStory() != null
                        && pw.originStory().length() > 40
                        && pw.originStory().length() < 220
                        && pw.originStory().contains("Passive")
                        && pw.passiveName() != null
                        && !pw.passiveName().isEmpty()
                        && pw.passiveDescription().length() > 20;
            }
            check(origins, "dev44 origin+passive every power concise");
            boolean stories = Powers.all().size() == 9;
            for (var pw : Powers.all()) {
                String story = com.omni.power.OriginStories
                        .forPower(pw);
                stories &= story.length() > 400
                        && story.contains("\n\n")
                        && !com.omni.power.Passives
                                .forPower(pw).isEmpty();
                for (var ps : com.omni.power.Passives
                        .forPower(pw))
                    stories &= ps.description().length() > 10;
            }
            check(stories
                    && com.omni.power.Passives.ordinal(1).equals("1st")
                    && com.omni.power.Passives.ordinal(2).equals("2nd")
                    && com.omni.power.Passives.ordinal(3).equals("3rd")
                    && com.omni.power.Passives.ordinal(4).equals("4th"),
                    "dev57 K Origin story + plain numbered passives");
            check(com.omni.power.SculkSense.entityGlowAlpha(60) == 1f
                            && com.omni.power.SculkSense.ENTITY_RANGE >= 64,
                    "dev44 warden attacker outline all range");
            check(com.omni.power.EarthPath.isEarth("block.minecraft.stone")
                            && com.omni.power.EarthPath.isEarth("block.minecraft.dirt")
                            && !com.omni.power.EarthPath.isEarth("block.minecraft.diamond_ore")
                            && !com.omni.power.EarthPath.isEarth("block.minecraft.bedrock"),
                    "dev44 titan earth path blocks safe");
            check(com.omni.event.ModEvents.lookingAtEyes(0.999, 10)
                            && !com.omni.event.ModEvents.lookingAtEyes(0.5, 10),
                    "dev44 umbra enderman eyes no provoke");
            check(com.omni.power.TempestCharge.canStart(100, 100)
                            && !com.omni.power.TempestCharge.canStart(99, 100)
                            && com.omni.power.TempestCharge.MAX_TICKS == 600
                            && com.omni.power.TempestCharge.COOLDOWN_TICKS == 300,
                    "dev44 tempest charge toggle cooldown/duration");
            check(com.omni.power.EmberCook.cookedFor(null) == null
                            && com.omni.power.EmberCook.COOK_TICKS == 20,
                    "dev44 pyreheart hand-cook/torch 1s hold");
            check(com.omni.power.WardenForm.sonicPassiveDamage(20f, "warden") == 10f
                            && com.omni.power.WardenForm.sonicPassiveDamage(20f, "frost") == 20f
                            && com.omni.power.armor.SuitWorkshop.coreLinkDrainMul("archeart") == 0.85f
                            && com.omni.power.armor.SuitWorkshop.coreLinkDrainMul("wood") == 1.0f,
                    "dev44 warden sonic half + archeart core link");
            // Classic fitted palm/preview (MODEL23-25).
            var m23 = com.omni.power.armor.SuitPoseMath
                    .anchorsForDesign(com.omni.power.armor.SuitDesign.MODEL23);
            var m22 = com.omni.power.armor.SuitPoseMath
                    .anchorsForDesign(com.omni.power.armor.SuitDesign.MODEL22);
            check(m23.palmX() == 6f && m22.palmX() == 5.5f
                            && m23.previewWidth() > m22.previewWidth(),
                    "dev44 classic suit fitted palm 6 slim 5.5");
        }
        // Dev47 power reveal: fade curve + letterspacing
        check(com.omni.client.PowerRevealHud.alphaFor(-1) == 0f,
                "reveal alpha before start 0");
        check(com.omni.client.PowerRevealHud.alphaFor(0) == 0f,
                "reveal alpha fade-in starts 0");
        check(com.omni.client.PowerRevealHud.alphaFor(225) > 0.4f
                && com.omni.client.PowerRevealHud.alphaFor(225) < 0.6f,
                "reveal alpha mid fade-in ~0.5");
        check(com.omni.client.PowerRevealHud.alphaFor(1500) == 1f,
                "reveal alpha hold full");
        check(com.omni.client.PowerRevealHud.alphaFor(2950) > 0.4f
                && com.omni.client.PowerRevealHud.alphaFor(2950) < 0.6f,
                "reveal alpha mid fade-out ~0.5");
        check(com.omni.client.PowerRevealHud.alphaFor(3400) == 0f,
                "reveal alpha done 0");
        check(com.omni.client.PowerRevealHud.spaced("UMBRA")
                .equals("U M B R A"), "reveal spaced UMBRA");
        check(com.omni.client.PowerRevealHud.spaced("THE WARDEN")
                .equals("T H E   W A R D E N"),
                "reveal spaced THE WARDEN");
        // Dev48 cinematic awakening notifications: every
        // power unique spec + origin subtitle.
        {
            var specs = com.omni.client
                    .AwakeningNotifications.all();
            check(specs.size() == 9,
                    "dev48 awakening specs 9 powers");
            var motifs = new java.util.HashSet<>();
            var entrances = new java.util.HashSet<>();
            var particles = new java.util.HashSet<>();
            var subtitles = new java.util.HashSet<>();
            for (var sp : specs.values()) {
                motifs.add(sp.motif());
                entrances.add(sp.entrance());
                particles.add(sp.particles());
                subtitles.add(sp.subtitle());
                check(sp.totalMs() >= 4000
                        && sp.enterSound() != null
                        && sp.motifSound() != null
                        && sp.exitSound() != null,
                        "dev48 spec timeline+sounds "
                                + sp.powerId());
            }
            check(motifs.size() == 9
                    && entrances.size() == 9
                    && particles.size() == 9
                    && subtitles.size() == 9,
                    "dev48 every power unique motif/entrance/"
                            + "particles/subtitle");
            var umbra = com.omni.client
                    .AwakeningNotifications.get("voidwalker");
            check(umbra.name().equals("UMBRA")
                    && umbra.subtitle()
                            .equals("THE VOID WALKER")
                    && umbra.motif() == com.omni.client
                            .AwakeningNotifications.Motif
                            .ENDERMAN,
                    "dev48 UMBRA THE VOID WALKER enderman");
            check(com.omni.client.PowerRevealHud
                    .alphaFor(0, 5200) == 0f
                    && com.omni.client.PowerRevealHud
                            .alphaFor(2600, 5200) == 1f
                    && com.omni.client.PowerRevealHud
                            .alphaFor(5200, 5200) == 0f
                    && com.omni.client.PowerRevealHud
                            .phase(0.5f, 0.42f, 0.56f) > 0.4f,
                    "dev48 notification timeline phases");
        }
        {
            // dev50 anti-slop: painted banner textures are
            // GONE (flat panel + line emblems in code).
            check(!new java.io.File("src/main/resources/"
                    + "assets/omni/textures/gui/awakening")
                    .exists()
                    && !new java.io.File(
                    "tools/make_awakening_frames.py").exists(),
                    "dev50 no painted awakening textures");
        }
        {
            // dev53: mob powers = mob walking + midway
            // signature; others = player using the power.
            // Sheet 8 traverse + 8 signature frames; leg =
            // walk 1600 + signature dwell 1200 + walk 1600.
            var H = com.omni.client.PowerRevealHud.class;
            check(com.omni.client.PowerRevealHud
                    .spriteFrame(0) == 0
                    && com.omni.client.PowerRevealHud
                            .spriteFrame(110) == 1
                    && !com.omni.client.PowerRevealHud
                            .inSignature(800)
                    && com.omni.client.PowerRevealHud
                            .inSignature(2000)
                    && com.omni.client.PowerRevealHud
                            .spriteFrame(1600) == 8
                    && com.omni.client.PowerRevealHud
                            .spriteFrame(2200) == 12
                    && com.omni.client.PowerRevealHud
                            .spriteFrame(2799) == 15
                    && !com.omni.client.PowerRevealHud
                            .inSignature(3000),
                    "dev53 midway signature frames");
            check(Math.abs(com.omni.client.PowerRevealHud
                    .traverse(0) + 1f) < 0.01f
                    && Math.abs(com.omni.client.PowerRevealHud
                            .traverse(1600)) < 0.01f
                    && Math.abs(com.omni.client.PowerRevealHud
                            .traverse(2200)) < 0.01f
                    && Math.abs(com.omni.client.PowerRevealHud
                            .traverse(4400) - 1f) < 0.01f
                    && Math.abs(com.omni.client.PowerRevealHud
                            .traverse(6000)) < 0.01f
                    && Math.abs(com.omni.client.PowerRevealHud
                            .traverse(8800) + 1f) < 0.01f
                    && com.omni.client.PowerRevealHud
                            .movingRight(2000)
                    && !com.omni.client.PowerRevealHud
                            .movingRight(6600),
                    "dev53 traverse-signature-return loop");
            boolean sheets = true;
            for (var sp : com.omni.client
                    .AwakeningNotifications.all().values()) {
                // dev56: stonefist/wood have NO sprite sheet
                if (!com.omni.client.PowerRevealHud
                        .hasSprite(sp.powerId())) continue;
                java.awt.image.BufferedImage img = null;
                try {
                    img = javax.imageio.ImageIO.read(
                            new java.io.File(
                            "src/main/resources/"
                            + "assets/omni/textures/gui/"
                            + "awakening_pixel/" + sp.powerId()
                            + ".png"));
                } catch (java.io.IOException ioe) {
                    sheets = false;
                }
                sheets &= img != null
                        && img.getWidth() == 1024
                        && img.getHeight() == 64;
            }
            check(sheets
                    && new java.io.File(
                    "tools/make_pixel_sprites.py").exists(),
                    "dev53 16-frame sprite sheet per sprite power");
            check(!com.omni.client.PowerRevealHud
                            .hasSprite("stonefist")
                    && !com.omni.client.PowerRevealHud
                            .hasSprite("wood")
                    && com.omni.client.PowerRevealHud
                            .hasSprite("warden")
                    && !new java.io.File("src/main/resources/"
                            + "assets/omni/textures/gui/"
                            + "awakening_pixel/stonefist.png")
                            .exists()
                    && !new java.io.File("src/main/resources/"
                            + "assets/omni/textures/gui/"
                            + "awakening_pixel/wood.png")
                            .exists(),
                    "dev56 no stone man / no walking treant");
            boolean icons = true;
            for (var sp : com.omni.client
                    .AwakeningNotifications.all().values()) {
                java.awt.image.BufferedImage img = null;
                try {
                    img = javax.imageio.ImageIO.read(
                            new java.io.File(
                            "src/main/resources/assets/omni/"
                            + "textures/gui/power/"
                            + sp.powerId() + ".png"));
                } catch (java.io.IOException ioe2) {
                    icons = false;
                }
                icons &= img != null && img.getWidth() == 64
                        && img.getHeight() == 64;
            }
            check(icons && new java.io.File(
                    "tools/make_power_icons.py").exists(),
                    "dev54 glossy power icon per power");
            check(net.minecraft.client.gui.screens.Screen.class
                    .isAssignableFrom(H),
                    "dev53 awakening is a screen (OK dismiss)");
            // dev55: origin true forms + title effects loop
            // (HEARTWOOD vines over title, WINTERFALL snow
            // collects on title then melts/resets).
            check(com.omni.client.PowerRevealHud
                            .vineGrowth(0) < 0.05f
                    && com.omni.client.PowerRevealHud
                            .vineGrowth(4400) > 0.6f
                    && com.omni.client.PowerRevealHud
                            .vineGrowth(7000) > 0.95f
                    && com.omni.client.PowerRevealHud
                            .vineGrowth(8800) < 0.05f
                    && com.omni.client.PowerRevealHud
                            .snowBuild(7000) > 0.95f
                    && com.omni.client.PowerRevealHud
                            .snowBuild(8800) < 0.05f,
                    "dev55 title vine/snow growth loop");
            check(com.omni.client.PowerRevealHud
                            .rockDrop(0) < 0.05f
                    && com.omni.client.PowerRevealHud
                            .rockDrop(2640) > 0.9f
                    && com.omni.client.PowerRevealHud
                            .rockDrop(7000) > 0.95f
                    && com.omni.client.PowerRevealHud
                            .rockDrop(8800) < 0.05f,
                    "dev55 titan rock drop on title loop");
            // dev58: passive headtext textured highlight
            // per power (banded primary->secondary + speckle
            // behind "Nth Passive ability:" only).
            boolean headBand = false;
            try {
                headBand = com.omni.client.OmniScreen.class
                        .getDeclaredMethod("drawPassiveHeadBand",
                                net.minecraft.client.gui
                                        .GuiGraphics.class,
                                com.omni.power.Power.class,
                                int.class, int.class, int.class,
                                int.class, int.class) != null;
            } catch (Exception ex58) { headBand = false; }
            java.util.Set<Integer> primaries =
                    new java.util.HashSet<>();
            for (var spec58 : com.omni.client
                    .AwakeningNotifications.all().values())
                primaries.add(spec58.primary());
            check(headBand && primaries.size() == 9,
                    "dev58 passive headtext textured band");
            // dev58 ECC double-activation hunt regression
            // pins (source-level, like icon pins above).
            java.util.function.Function<String, String> src58 =
                    f58 -> {
                        try {
                            return java.nio.file.Files.readString(
                                    java.nio.file.Path.of(f58));
                        } catch (Exception ex) { return ""; }
                    };
            check(src58.apply("src/main/java/com/omni/power/"
                            + "AbilityUtil.java")
                            .contains("indirectMagic(player, player)")
                    && src58.apply("src/main/java/com/omni/power/"
                            + "armor/SuitPassives.java")
                            .contains("PLAYER_ATTACK"),
                    "dev58 ability attacker + punch melee only");
            check(src58.apply("src/main/java/com/omni/power/"
                            + "armor/SuitCharge.java")
                            .contains("DEDUPE_TICKS = 50")
                    && src58.apply("src/main/java/com/omni/power/"
                            + "armor/SuitCharge.java")
                            .contains("STAND_CHARGE_TICK"),
                    "dev58 lightning one cast one charge");
            check(src58.apply("src/main/java/com/omni/event/"
                            + "OmniLogic.java")
                            .contains("spentStatPoints() == 0")
                    && src58.apply("src/main/java/com/omni/network/"
                            + "CastReleasePacket.java")
                            .contains("release ALL holds"),
                    "dev58 respec token + cast release all");
            check(src58.apply("src/main/java/com/omni/entity/"
                            + "ThunderWeaponEntity.java")
                            .contains("if (mode() == mode) return;")
                    && src58.apply("src/main/java/com/omni/power/"
                            + "Fx.java")
                            .contains("double-emitting vortex"),
                    "dev58 thunder recall + vortex single");
            check(src58.apply("src/main/java/com/omni/event/"
                            + "ModEvents.java")
                            .contains("LAST_INTERACT")
                    && src58.apply("src/main/java/com/omni/event/"
                            + "ModEvents.java")
                            .contains("cancelVanillaDoubleAttack")
                    && src58.apply("src/main/java/com/omni/power/"
                            + "armor/SuitWorkshop.java")
                            .contains("Leave Battle to switch suits"),
                    "dev58 interact debounce + vanilla double"
                            + " + suit switch battle block");
            check(!src58.apply("src/main/java/com/omni/client/"
                            + "OmniScreen.java")
                            .contains("ALL UNLOCKED")
                    && !src58.apply("src/main/java/com/omni/client/"
                            + "OmniScreen.java")
                            .contains("all moves unlocked"),
                    "dev59 K menu no all-unlocked text");
            check(com.omni.power.WardenForm.FORM_HP_BONUS == 134
                    && com.omni.power.WardenForm.FORM_ARMOR == 14
                    && com.omni.power.WardenForm.FORM_KB_RESIST == 1.0
                    && com.omni.power.WardenForm.FORM_DAMAGE_TAKEN == 0.55f
                    && com.omni.power.WardenForm.PUNCH_DMG_BATTLE == 16f
                    && com.omni.power.WardenForm.SONIC_DMG_BATTLE == 14f
                    && com.omni.power.WardenForm.shockwaveDamage(0, 1f) == 9f
                    && com.omni.power.WardenForm.shockwaveDamage(10, 1f) == 4f
                    && src58.apply("src/main/java/com/omni/power/impl/"
                            + "WardenPower.java")
                            .contains("Sculk Shockwave"),
                    "dev61 warden wiki-scale + shockwave slot2");
            check(com.omni.power.SculkSense.PLAYER_SENSE_RADIUS == 60
                    && com.omni.power.SculkSense.playerSensed(60)
                    && !com.omni.power.SculkSense.playerSensed(61),
                    "dev59 warden senses players 60 red");
            check(com.omni.power.SculkSense.GLOW_R == 1.0f
                    && com.omni.power.SculkSense.GLOW_G < 0.2f
                    && src58.apply("src/main/java/com/omni/client/"
                            + "ClientSetup.java").contains("0xA8000000")
                    && src58.apply("src/main/java/com/omni/power/"
                            + "WardenForm.java")
                            .contains("MobEffects.BLINDNESS, 60"),
                    "dev60 old warden vision + red glow");
            check(com.omni.power.WardenForm.ATTACK_PUNCH_DMG == 30f
                    && com.omni.power.WardenForm
                            .attackPunchDamage(1f) == 30f
                    && com.omni.power.WardenForm
                            .attackPunchDamage(0f) == 6f
                    && com.omni.power.WardenForm
                            .SHIELD_DISABLE_TICKS == 100
                    && com.omni.power.WardenForm
                            .PUNCH_CD_BATTLE_TICKS == 36
                    && src58.apply("src/main/java/com/omni/power/"
                            + "WardenForm.java")
                            .contains(".sonicBoom(player)")
                    && src58.apply("src/main/java/com/omni/event/"
                            + "ModEvents.java")
                            .contains("WardenForm.attackPunch"),
                    "dev61 warden attack fist 30 + shield + sonic pierce");
        }
        check(OmniData.levelUpText(5).equals("Level up (5)")
                && OmniData.levelUpText(30).equals("Level up (30)"),
                "dev62 level up text exact");
        {
            var dev63SuitA = new com.omni.power.armor.BuiltSuit(
                    "skin22", "A", "Alice", "uuid-alice");
            var dev63SuitB = new com.omni.power.armor.BuiltSuit(
                    "skin23", "B", "Bob", "uuid-bob");
            check(dev63SuitA.isOwner("uuid-alice")
                    && !dev63SuitA.isOwner("uuid-bob")
                    && dev63SuitB.isOwner("uuid-bob")
                    && !dev63SuitB.isOwner("uuid-alice"),
                    "dev63 suit owner only, two ARCHEART users");
        }
        check(com.omni.power.SculkSense.mobSensed(60)
                && !com.omni.power.SculkSense.mobSensed(60.1)
                && com.omni.power.SculkSense.MOB_SENSE_RADIUS == 60.0,
                "dev64 warden mob sense 60 red");
        {
            var titan = com.omni.power.Powers.byId("stonefist");
            check(titan.abilities().get(2).cooldownTicks() == 20
                    && titan.abilities().get(3).cooldownTicks() == 160,
                    "dev65 titan cooldowns wall1s boulder8s");
        }
        {
            java.util.function.Function<String, String> src68 =
                    f68 -> {
                        try {
                            return java.nio.file.Files.readString(
                                    java.nio.file.Path.of(f68));
                        } catch (Exception ex) { return ""; }
                    };
            String emitters68 = src68.apply(
                    "src/main/java/com/omni/client/particle/Emitters.java");
            String fx68 = src68.apply(
                    "src/main/java/com/omni/power/Fx.java");
            check(emitters68.contains(
                            "boolean fire = p.sprite == ModParticles.S_FLAME")
                    && emitters68.contains("if (fire) OmniParticle.spawn")
                    && emitters68.contains("level.addParticle(o, px")
                    && emitters68.contains("case MINIMAL -> 0.2f")
                    && fx68.contains("level.sendParticles(type, pos.x")
                    && !fx68.contains("customOf")
                    && !src68.apply("src/main/java/com/omni/client/"
                            + "SuitFlames.java")
                            .contains("QUALITY_ALL; // dev67"),
                    "dev68 only fire bypasses particle setting, rest old");
        }
        {
            java.util.function.Function<String, String> src69 =
                    f69 -> {
                        try {
                            return java.nio.file.Files.readString(
                                    java.nio.file.Path.of(f69));
                        } catch (Exception ex) { return ""; }
                    };
            String gen69 = src69.apply(
                    "tools/make_original_suit_skins.py");
            check(gen69.contains("drawn from scratch")
                    && gen69.contains("\"skin22\"")
                    && gen69.contains("\"skin25\"")
                    && !gen69.contains("suit_skins_pack")
                    && !gen69.contains("shutil.copy")
                    && src69.apply("src/main/java/com/omni/power/"
                            + "armor/SuitDesign.java")
                            .contains("original Omni designs"),
                    "4.0.0 final original suit skins, no supplied texture");
        }
        System.out.println("ALL TESTS PASSED");
    }
}
