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
 * cause decides the power, failure is silent. Scrolls
 * deleted in v3.6.4. ONE Main Power, permanent, no switching.
 */
public class OmniData implements INBTSerializable<CompoundTag> {

    /** Id of the MAIN power, "" = none learned yet. ONE per
     *  player, permanent - only admin /omni power set or the
     *  admin GUI can override it. */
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

    /** Universal 5 stats (dev12): Strength, Speed, Stamina,
     *  Power, HP. Ids in that order (9 = respec packet,
     *  10-14 = refund). HP is the combined health stat: it
     *  gives max HP, HP/s recovery and heal rate together. */
    public static final int STAT_STRENGTH = 0;
    public static final int STAT_SPEED = 1;
    public static final int STAT_STAMINA = 2;
    public static final int STAT_POWER = 3;
    public static final int STAT_HP = 4;
    public static final String[] STAT_NAMES = {
            "Strength", "Speed", "Stamina", "Power", "HP"};
    public int statStrength = 0; // melee/thrown dmg, knockback
    public int statSpeed = 0;    // move/attack/cast/projectile
    public int statStamina = 0;  // stamina pool + recovery
    public int statPower = 0;    // ability dmg, heal/2
    public int statHp = 0;       // max HP + HP/s + heal rate
    /** 110 total points: awakening +12, +2/level (Lv2-50 = 98).
     *  No mastery system (dev26): every ability/passive is
     *  unlocked the moment the power is gained, and the
     *  former milestone points are granted up front so the
     *  110 total is unchanged. Caps: 50 per
     *  stat, HP 80 (it replaces two old 40-cap stats, so a
     *  fully invested old build migrates with no loss).
     *  Soft tiers: points 1-20 full, 21-35 ~68%, 36-50 ~35%;
     *  HP tiers are doubled (1-40 / 41-70 / 71-80) at half
     *  rate per effect, so 80 HP = the old combined max of
     *  both health effects and 40 HP = a 20+20 old split. */
    public static final int[] STAT_CAPS = {50, 50, 50, 50, 80};
    public static float tiered(int points, float t1, float t2, float t3) {
        int v = Math.max(0, Math.min(50, points));
        return Math.min(v, 20) * t1
                + Math.max(0, Math.min(v, 35) - 20) * t2
                + Math.max(0, v - 35) * t3;
    }
    /** HP tiers: doubled widths, half rates (see above). */
    public static float tieredHp(int points, float t1, float t2, float t3) {
        int v = Math.max(0, Math.min(80, points));
        return Math.min(v, 40) * t1
                + Math.max(0, Math.min(v, 70) - 40) * t2
                + Math.max(0, v - 70) * t3;
    }
    public static float effectiveStat(int points) {
        return tiered(points, 1f, 0.68f, 0.35f);
    }
    /** HP stat: bonus max HP, max +29.5 at 80. */
    public float healthStatBonus() {
        return tieredHp(statHp, 0.45f, 0.325f, 0.175f);
    }
    public float staminaStatBonus() {
        return tiered(statStamina, 2.5f, 1.75f, 1.0f);
    }
    /** HP/s passive recovery from the HP stat, max ~1.63. */
    public float hpRegenPerSecond() {
        return tieredHp(statHp, 0.025f, 0.0175f, 0.010f);
    }
    public float powerStatBonusPct() {
        return Math.min(44f, tiered(statPower, 1.3f, 0.8f, 0.4f));
    }
    /** Per-point value of the NEXT point (K tooltip exact).
     *  hp=true uses the doubled HP tier widths. */
    public static float tierNextValue(int points, boolean hp,
                                      float t1, float t2, float t3) {
        if (points >= (hp ? 80 : 50)) return 0f;
        int first = hp ? 40 : 20;
        int second = hp ? 70 : 35;
        return points < first ? t1 : points < second ? t2 : t3;
    }
    /** Strength: melee + thrown damage %, max +44 at 50
     *  (+40 at 40, the old cap value). */
    public float strengthBonusPct() {
        return Math.min(44f, tiered(statStrength, 1.3f, 0.8f, 0.4f));
    }
    public float strengthMul() { return 1f + strengthBonusPct() / 100f; }
    /** Strength knockback (ATTACK_KNOCKBACK addition, max ~0.37). */
    public float strengthKnockback() {
        return tiered(statStrength, 0.010f, 0.007f, 0.004f);
    }
    /** Stamina knockback resistance, max ~0.073 at 50. */
    public float staminaKbResist() {
        return tiered(statStamina, 0.002f, 0.0014f, 0.0008f);
    }
    /** Speed move speed %, max +22 at 50 (+20 at 40). */
    public float speedPct() {
        return Math.min(22f, tiered(statSpeed, 0.65f, 0.4f, 0.2f));
    }
    /** Speed attack speed %, same curve. */
    public float speedAttackPct() { return speedPct(); }
    /** Speed projectile speed %, same curve. */
    public float speedProjectilePct() { return speedPct(); }
    public float speedProjectileMul() { return 1f + speedProjectilePct() / 100f; }
    /** Speed cooldown + cast-lockout reduction %, max ~16.8. */
    public float speedCooldownReductionPct() {
        return Math.min(16.75f, tiered(statSpeed, 0.5f, 0.3f, 0.15f));
    }
    /** Level points: +2 per level 2..50, no gate (dev26). */
    public static int levelStatPoints(int charLevel) {
        int lvl = Math.min(50, Math.max(1, charLevel));
        return Math.max(0, lvl - 1) * 2;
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
            case STAT_STRENGTH -> statStrength;
            case STAT_SPEED -> statSpeed;
            case STAT_STAMINA -> statStamina;
            case STAT_POWER -> statPower;
            case STAT_HP -> statHp;
            default -> 0;
        };
    }
    public int spentStatPoints() {
        return statStrength + statSpeed + statStamina
                + statPower + statHp;
    }
    /** Spend (+1) or refund (-1) one point, cap/pool safe.
     *  Total points (spent + unspent) never changes. Pure. */
    public boolean changeStat(int stat, int delta) {
        if (stat < 0 || stat >= STAT_CAPS.length) return false;
        if (delta > 0 && (statPoints <= 0
                || statValue(stat) >= STAT_CAPS[stat])) return false;
        if (delta < 0 && statValue(stat) <= 0) return false;
        if (delta != 1 && delta != -1) return false;
        switch (stat) {
            case STAT_STRENGTH -> statStrength += delta;
            case STAT_SPEED -> statSpeed += delta;
            case STAT_STAMINA -> statStamina += delta;
            case STAT_POWER -> statPower += delta;
            case STAT_HP -> statHp += delta;
            default -> { return false; }
        }
        statPoints -= delta;
        return true;
    }
    /** Respec: every spent point back to the pool. Pure. */
    public int resetStats() {
        int refund = spentStatPoints();
        statStrength = statSpeed = statStamina = 0;
        statPower = statHp = 0;
        statPoints += refund;
        return refund;
    }
    /** Dev26 migration: old saves may carry mastery NBT;
     *  it is ignored on load and the former milestone
     *  points are reconciled once (see OmniLogic). */
    public boolean noMasteryMigration = false;
    public boolean statMigrationV35 = false;
    public boolean statMigrationV35b = false;
    public boolean statMigrationV35c = false;
    /** Total points earned: awakening 12 + level(<=98) = 110. */
    public static int earnedStatPoints(boolean awakened,
                                       int charLevel) {
        return (awakened ? 12 : 0) + levelStatPoints(charLevel);
    }
    public static int retroStatPoints(boolean awakened,
            int charLevel, int spent, int unspent) {
        return Math.max(0, earnedStatPoints(awakened, charLevel)
                - spent - unspent);
    }
    /** Ability cooldown end ticks per slot (synced for HUD). */
    public long[] abilityCooldownEnd = new long[5];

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
    /**
     * Heal usage 0..1 (dev12 bar): 0 = fresh, 1 = limit
     * reached, healing stops. Fills by HP healed, drains
     * over ~20s while not healing (power/HealUse). Saved +
     * synced: death/logout/re-press never reset it.
     */
    public float healUse = 0f;
    /**
     * Battle Mode (press B). false = Normal Mode (default): half
     * max HP, attacking abilities locked, healing + non-violent
     * moves allowed. true = Battle Mode: full max HP, all powers.
     * Respawn returns to Normal Mode.
     */
    public boolean battleMode = false;
    /** Game tick when mode can be toggled again (3s anti-abuse). */
    public long modeCooldownEnd = 0;

    // ---------- ARCHEART armor power (v4.0.0-dev) ----------
    /** Locked-in suit design id (SuitDesign), "" = none.
     *  The suit is WORN only in Battle mode; Normal mode
     *  hides it. Stage 1: set by admin /omni suit set
     *  (Workshop building is NOT built yet). Saved. */
    public String lockedSuit = "";
    /** Faceplate open (face visible, visor off). Saved. */
    public boolean faceplateOpen = false;
    /** Suit Power pool: redstone dust stack in chest slot 3,
     *  1 dust = 100 Power, 0..6400, dust = ceil(power/100).
     *  Drains in Battle only. Saved per suit. */
    public float suitPower = 0f; // redstone pool 0..6400
    /** Thunder charge buffer 0..6400, separate from dust,
     *  spent FIRST (SuitPowerMath). Saved per suit. */
    public float suitCharge = 0f;
    /** Sharing: who built this suit. Creator name is shown
     *  on the suit; builder UUID decides tier scaling
     *  (non-builder = flat reduced factor, SuitPowerMath).
     *  Empty = legacy/admin suit, treated as own. Saved.
     *  Physical suit item/trade UI is stage 2. */
    public String suitCreatorName = "";
    public String suitCreatorUuid = "";
    /** Workshop unlocked (ARCHEART awakening / power grant).
     *  The Workshop screen itself is a later stage; the flag
     *  is the persistent unlock it will check. Saved. */
    public boolean workshopUnlocked = false;
    /** Dev29 Leave Suit recall: real standing suit left in
     *  the world. Battle (B) calls it back if it has Power;
     *  no Power = "No Power" and Battle cancels. Saved. */
    public String leftSuitId = "";
    public String leftSuitStandUuid = "";
    /** Transient recall flight in progress (stand entity
     *  flies to the player, then attaches). Never saved. */
    public transient String recallStandUuid = "";
    public transient String recallSuitId = "";
    public transient long recallStartTick = -1;
    /** Transient: last thunder-charge tick (strike dedupe). */
    public transient long lastSuitChargeTick = -1000;
    /** Total usable suit Power: charge + dust. */
    public float totalSuitPower() {
        return com.omni.power.armor.SuitPowerMath.total(
                suitPower, suitCharge);
    }
    /** Spend suit Power, charge buffer first, then dust.
     *  Partial spend clamps at zero (drains); ability casts
     *  check totalSuitPower() >= cost before calling. */
    public void spendSuitPower(float cost) {
        float[] left = com.omni.power.armor.SuitPowerMath
                .spend(suitCharge, suitPower, cost);
        suitCharge = left[0];
        suitPower = left[1];
    }
    /** Is this player the suit's builder (sharing rule)?
     *  Empty creator (legacy/admin) counts as own suit. */
    public boolean isSuitBuilder(java.util.UUID playerUuid) {
        return suitCreatorUuid == null || suitCreatorUuid.isEmpty()
                || suitCreatorUuid.equals(playerUuid.toString());
    }
    /** Transient: game tick the suit started assembling
     *  (entering Battle), -1 = already assembled / not worn.
     *  Synced to viewers via SuitSyncPacket, never saved:
     *  login/respawn always starts assembled or in Normal. */
    public transient long suitAssemblyStartTick = -1;
    /** Suit folded away by a Main Power switch (dev12 fix):
     *  /omni power set to a non-ARCHEART power stows the
     *  locked suit so Battle shows the NEW power's moves,
     *  not the suit HUD/visor/flight. The suit stays owned
     *  + locked (Power/condition/slots kept); it wears
     *  again only on an explicit re-lock (Workshop / suit
     *  item / admin suit set) or an ARCHEART grant - Battle
     *  toggles alone never un-stow it. Saved, so relogging
     *  in Battle keeps the new power, suit still folded. */
    public boolean suitStowed = false;
    /** Suit actually on the body right now. Battle mode works
     *  with no Main Power (see toggleMode), so a locked suit
     *  renders/passives apply in Battle regardless of powerId
     *  (shared suits: other players can wear a built suit;
     *  building/editing stays ARCHEART's Workshop job) -
     *  unless a power switch stowed it (suitStowed). */
    public boolean isSuitWorn() {
        return battleMode && !suitStowed
                && lockedSuit != null && !lockedSuit.isEmpty();
    }
    /** The locked BuiltSuit itself, or null. The mirror
     *  fields (lockedSuit/suitSlots/suitPower) are only a
     *  copy of this entry - never proof a suit exists. */
    public com.omni.power.armor.BuiltSuit lockedBuiltSuit() {
        if (lockedSuitId == null || lockedSuitId.isEmpty()) {
            return null;
        }
        for (var suit : builtSuits) {
            if (lockedSuitId.equals(suit.id)) return suit;
        }
        return null;
    }
    /** A real, not-destroyed suit is locked in: the entry
     *  exists in builtSuits and its condition is above 0
     *  (a stored 0 HP = destroyed, repair refuses it; a
     *  legacy 0/0 entry migrates at full HP, so it counts
     *  as live). Destruction removes the entry + lock, so
     *  this goes false at once and stays false until the
     *  player locks another suit - a stale mirror alone
     *  (lockedSuit design + old suitSlots) can never cast,
     *  fly, show the visor or run passives again. */
    public boolean hasLiveLockedSuit() {
        var suit = lockedBuiltSuit();
        return suit != null
                && (suit.maxHp <= 0f || suit.hp > 0f);
    }
    /** THE suit cast gate (dev12 destruction fix):
     *  Battle + not stowed + a live locked suit. Normal
     *  mode, a destroyed/removed suit, an unlocked suit
     *  and a power-switch stow all fail here, so R, the
     *  /omni suit cast test command and the ArcheartPower
     *  fallback shells share one refusal. */
    public boolean canUseSuitAbilities() {
        return isSuitWorn() && hasLiveLockedSuit();
    }
    /** Legacy alias (client/SuitFlames still calls this). */
    public boolean canCastSuitFeature() {
        return canUseSuitAbilities();
    }
    /** Dead locked suit: worn but Power empty. Cannot move
     *  (very slow), no abilities/flight, faceplate still
     *  opens, only exit is B Normal mode + Workshop reload. */
    public boolean isSuitDead() {
        return isSuitWorn() && totalSuitPower() <= 0f;
    }
    /** Ability slots 1-5: universal three + empty 4-5,
     *  always (dev22). Saved + self-synced via
     *  SyncDataPacket NBT for the HUD. */
    public String[] suitSlots =
            com.omni.power.armor.SuitAbility.defaultSlots();
    /** Universal-ability cooldown end ticks by ability id.
     *  Serialised into the OmniData tag so SyncDataPacket
     *  carries it to the client VisorHud sweep; cleared on
     *  login, respawn and logout (ModEvents), so a saved
     *  tag never restores a running suit cooldown. */
    public transient java.util.Map<String, Long>
            suitAbilityCooldownEnd = new java.util.HashMap<>();
    /** Transient universal suit flight active (double jump).
     *  Never saved: login/respawn starts grounded. */
    public transient boolean suitFlying = false;
    /** Transient server tick suit flight started + whether
     *  it started grounded (early double-tap): drives the
     *  takeoff grace in SuitLogic.tickFlight so the
     *  touchdown exit cannot kill a grounded start on
     *  the next tick. Cleared on flight stop / login. */
    public transient long suitFlightStartTick = -1;
    public transient boolean suitFlightStartedGrounded = false;
    /** Transient Sprint-key afterburner active this tick
     *  (SuitLogic.tickFlight, SuitFlightMath gate). Synced
     *  to viewers via SuitSyncPacket so other players see
     *  the long flames; never saved, cleared on flight
     *  stop / login. */
    public transient boolean suitAfterburning = false;
    /** Transient sneak-descend/brake active this tick
     *  (SuitLogic.tickFlight). Synced to viewers via
     *  SuitSyncPacket so other players see the brake flame
     *  flare; never saved, cleared like suitAfterburning. */
    public transient boolean suitBraking = false;
    /** Transient Y-wheel "Jets: Stop Flying" safe descend
     *  (dev26): jets cut, controlled sink to touchdown,
     *  no fall damage. Never saved. */
    public transient boolean suitSafeDescend = false;
    /** Built suits owned (Workshop stage 2, dev8): the
     *  physical suits that can be locked, traded as items,
     *  displayed and destroyed. The lockedSuit/suitPower/
     *  suitCharge/suitSlots fields above are the WORN
     *  mirror of the locked entry (SuitWorkshop.applyLocked
     *  / storeWorn). Saved. */
    public final java.util.List<com.omni.power.armor.BuiltSuit>
            builtSuits = new java.util.ArrayList<>();
    /** BuiltSuit.id locked in for Battle, "" = none.
     *  Only ONE suit locked at a time. Saved. */
    public String lockedSuitId = "";
    /** Unsaved Workshop builder draft (dev12): blueprint,
     *  fitted items, slots, name, trim, dust + edit
     *  target. Saved, so closing the menu, logging out
     *  or restarting the server keeps it; null = never
     *  drafted. No items are held by a draft. */
    public com.omni.power.armor.WorkshopDraft workshopDraft;
    /** Transient workshop packet rate limit. */
    public transient long lastWorkshopTick = -1000;
    /** Worn mirror of the locked built suit's condition
     *  (dev12): suitHp/suitMaxHp follow applyLocked /
     *  storeWorn exactly like suitPower. Saved + self-synced
     *  so HUD/K read condition without the Workshop list;
     *  the BuiltSuit entry stays the persistent truth. */
    public float suitHp = 0f;
    public float suitMaxHp = 0f;
    /** Transient: last damage that hit the worn suit
     *  (dev12 HUD situation feed, carried by
     *  SuitSyncPacket). Server game tick; -1 = none yet.
     *  Never saved: a stale hit after logout is noise. */
    public transient String lastDamageLabel = "";
    public transient long lastDamageTick = -1;
    /** Transient: last successful Workshop repair tick
     *  (dev12 2s repair cooldown, server-enforced). */
    public transient long lastSuitRepairTick = -1000;
    /** Transient armor-stand/storage fly-in origin for the
     *  assembly animation (SuitWorkshop.prepareFlyIn on
     *  Battle entry; carried by SuitSyncPacket). Never
     *  saved: login/respawn starts assembled or Normal. */
    public transient double flyInX = 0;
    public transient double flyInY = 0;
    public transient double flyInZ = 0;
    public transient long flyInStartTick = -1;
    public transient boolean hasFlyIn = false;
    /** Transient client held-key intent while suit-flying
     *  (SuitFlightInputPacket, change-only): Sprint key =
     *  boost, Jump key = sneak+jump hover cancel. A claim
     *  only - tickFlight re-validates everything. Never
     *  saved; cleared on flight stop / login, and a true
     *  is only accepted while actually suit-flying. */
    public transient boolean suitBoostHeld = false;
    public transient boolean suitJumpHeld = false;
    /** Transient STORM FLY state (TEMPEST slot 4, dev12;
     *  power/StormFly + StormFlyMath). Never saved: login/
     *  respawn/death/dimension start grounded. stormEndTick
     *  = server tick the 12s flight expires;
     *  stormLaunchTargetY = initial ~8-above-ground hover
     *  band; stormSurgeHeld/stormJumpHeld = held-key intent
     *  (same SuitFlightInputPacket as suit flight);
     *  stormSurging/stormBraking = this tick's resolved
     *  state, synced to viewers for the pose;
     *  stormFallGraceEnd = landing fall-damage grace after
     *  an airborne end. */
    public transient boolean stormFlying = false;
    public transient long stormStartTick = -1;
    public transient long stormEndTick = -1;
    public transient double stormLaunchTargetY = 0;
    public transient boolean stormStartedGrounded = false;
    public transient boolean stormSurgeHeld = false;
    public transient boolean stormJumpHeld = false;
    public transient boolean stormSurging = false;
    public transient boolean stormBraking = false;
    public transient long stormFallGraceEnd = -1;
    /** Transient sneak+jump faceplate anti-spam stamp
     *  (SuitLogic.toggleFaceplate, 3-tick floor). */
    public transient long lastFaceplateToggleTick = -1000;

    /** Transient (not saved): tick of last ability use. */
    public long lastAbilityTick = -1000;
    // ---------- v2.7.0: Meteor Call (wings removed) ----------
    /** Game tick Meteor Call is ready again. Saved (HUD timer). */
    public long meteorCooldownEnd = 0;
    /** Game tick TITANFIST ground repair is ready again.
     *  Saved + synced (K-menu button shows the wait). */
    public long groundRepairCooldownEnd = 0;
    /** Transient: game tick Void Grasp can grab again after a throw. */
    public transient long grabCooldownEnd = 0;
    /** Transient heal-over-time (v3.3.0): HP left to drip in,
     *  and ticks left. Not saved: death/logout ends it. */
    public transient float healOverTimeLeft = 0f;
    public transient int healOverTimeTicks = 0;
    // Hold-to-heal channel (v3.5.0). healChanneling rides
    // the sync NBT so the client bar knows fill vs drain;
    // login/respawn/logout clear it server-side (like the
    // suit cooldowns) so persistence never restores it.
    public boolean healChanneling = false;
    /** Heal key currently held (server intent). Transient:
     *  a stopped channel (full bar/HP/stamina) does not
     *  auto-resume while held - release + press again. */
    public transient boolean healHeld = false;
    /** Shadow Veil end game-tick (UMBRA slot 2, transient). */
    public transient long veilEndTick = 0;
    public static final int GRAB_COOLDOWN_TICKS = 100; // 5s after throw
    /** Mass-grab cap (server perf cap), full from awakening. */
    public static int massGrabCap() { return 32; }
    /** Boulder hardness you can rip (obsidian 50: never). */
    public static float boulderMaxHardness() {
        return 2f + FULL_TIER / 12f;
    }
    public static String formatCooldown(long ticks) {
        long sec = (ticks + 19) / 20;
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }
    /** Normal grab cap, full from awakening. */
    public static int grabCap() { return 7; }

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
    /** Admin test hook (admin GUI Force Awaken): next roll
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
        return woodBuild ? 5 : Math.max(4,
                Math.round(animDurationTicks * 0.55f)); // dev24 responsive
    }
    public transient long lastCycleTick = -1000;

    // ---------- derived values ----------
    /** Has an active Main Power (awakened / admin-set). */
    public boolean isAwakened() { return powerId != null && !powerId.isEmpty(); }
    public boolean hasLearned(String id) { return learnedPowers.contains(id); }

    /**
     * Learn a MAIN power (awakening). Only works if the player
     * has no main power yet - it is permanent; only admin
     * commands / admin GUI can override it.
     * @return true if this became the main power.
     */
    public boolean learnPower(String id) {
        if (isAwakened()) return false;
        powerId = id;
        learnedPowers.clear();
        learnedPowers.add(id);
        return true;
    }

    /**
     * Admin override (/omni power set / awakening grant):
     * replace main power. Stats are power-independent
     * and survive a switch untouched; every ability of
     * the new power is unlocked immediately (dev26).
     * A real switch to a non-ARCHEART power stows any
     * locked suit (suitStowed - it folds away instead of
     * covering the new power's HUD/moves in Battle); an
     * ARCHEART grant un-stows it. Re-granting the SAME
     * power changes nothing about the suit. Old-power HUD
     * timers (Soul Sword / Giant Tree / Shadow Veil) end
     * with the switch. Pure state only - OmniLogic stops
     * the live entities/forms/flight and syncs.
     */
    public boolean adminSetPower(String id) {
        boolean isNew = !id.equals(powerId);
        powerId = id;
        learnedPowers.clear();
        learnedPowers.add(id);
        if ("archeart".equals(id)) {
            suitStowed = false;
        } else if (isNew) {
            // dev44: latch ALWAYS on a real switch away,
            // even with no locked suit (suit left standing
            // nearby must not recall into Battle either).
            suitStowed = true;
        }
        if (isNew) {
            spectralSwordSeconds = 0;
            treeSeconds = 0;
            veilEndTick = 0;
        }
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
    /** Stamina owns stamina recovery: 4/s base, max ~7.2/s. */
    public float staminaRegenPerSecond() {
        return 4f + tiered(statStamina, 0.09f, 0.06f, 0.03f);
    }
    /** Heal channel rate: HP full + Power at half rate. */
    public float healMul() {
        return 1f + tieredHp(statHp, 0.005f, 0.0035f, 0.002f)
                + powerStatBonusPct() / 200f;
    }
    /** Multiplier applied to ability damage. */
    public float powerScale() { return 1f + powerStatBonusPct() / 100f; }

    /** Fixed full power tier (dev26, no mastery): every
     *  ability, passive and ult is unlocked at full
     *  former-max scaling the moment a power is gained.
     *  Ability actions receive this as {@code powerTier}
     *  for range/duration/FX formulas. */
    public static final int FULL_TIER = 100;

    /** Fixed ability damage multiplier (former max). */
    public static float abilityDamageScale() { return 1.50f; }

    // ---------- passives: all on from awakening ----------
    public static float passiveDamageMul() {
        return 1.05f * 1.07f * 1.05f * 1.08f;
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
    /** Hard cap on Battle max HP (50 hearts). */
    public static final float BATTLE_HP_CAP = 100f;
    /** Heal-over-time duration: 4 seconds, drip every 4 ticks. */
    public static final int HEAL_HOT_TICKS = 80;
    /** Legacy channel length, kept for healPerTick maths. */
    public static final int HEAL_CHANNEL_TICKS = 100;
    /**
     * Hold-H heal rate HP/s: full base from awakening,
     * plus level + HP stat (healMul = HP full + Power
     * half), up to ~5.5 invested. Pure, unit-tested.
     */
    public static float healRatePerSecond(int peakLevel,
                                          float healMul) {
        float base = 1.2f + FULL_TIER * 0.018f
                + Math.max(0, Math.min(50, peakLevel)) * 0.016f;
        return Math.min(5.5f, base * Math.max(1f, healMul));
    }
    /**
     * Full heal bar in HP: HealUse.BURST_SECONDS (6s) at
     * the current rate - the same burst the old per-press
     * budget gave, now tracked by healUse instead.
     */
    public static float healBudget(int peakLevel,
                                   float healMul) {
        return healRatePerSecond(peakLevel, healMul)
                * com.omni.power.HealUse.BURST_SECONDS;
    }
    /** This player's full heal bar in HP. */
    public float healBudget() {
        return healBudget(peakLevel,
                healMul());
    }
    /** Stamina per HP healed (constant, fair at every rate). */
    public static final float HEAL_STAMINA_PER_HP = 1.6f;
    public float healRatePerSecond() {
        return healRatePerSecond(peakLevel,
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
        // (cap +4) +full-power (cap +4) +health stat (max +29.5)
        // = max 99.5. No health stat endgame = 70.
        float total = 62f
                + Math.min(4f, Math.max(0, peakLevel) * 0.08f)
                + Math.min(4f, FULL_TIER * 0.04f)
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
    /** Owner dev62: leveling up says exactly this, nothing else. */
    public static String levelUpText(int level) {
        return "Level up (" + level + ")";
    }

    public boolean observeVanillaLevel(int vanillaLevel) {
        if (vanillaLevel > peakLevel) {
            peakLevel = vanillaLevel;
            return true;
        }
        return false;
    }

    public static float effectiveCost(float baseCost) {
        return baseCost * 0.9f; // passive on from awakening
    }
    public float effectiveRegenPerSecond() {
        return staminaRegenPerSecond() * 1.5f; // passive on
    }

    /** Visual tier 0..10 from a power tier (full = 10). */
    public static int fxTier(int powerTier) {
        return Math.min(10, Math.max(0, powerTier) / 10);
    }
    public static int xpForCharLevel(int level) { return 80 + level * 60; }

    /** @return true if a character level-up happened (+1 pt, +1 extra every 3 levels). */
    public boolean addCharXp(int amount) {
        charXp += amount;
        boolean leveled = false;
        while (charXp >= xpForCharLevel(charLevel)) {
            charXp -= xpForCharLevel(charLevel);
            charLevel++; // points reconciled by OmniLogic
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
        // Universal 5 stats (dev12). Legacy keys are never
        // written again; deserialize migrates them once.
        tag.putInt("statSchema", 2);
        tag.putInt("statStrength", statStrength);
        tag.putInt("statSpeed", statSpeed);
        tag.putInt("statStamina", statStamina);
        tag.putInt("statPower", statPower);
        tag.putInt("statHp", statHp);
        tag.putInt("peakLevel", peakLevel);
        tag.putInt("witchKills", witchKills);
        tag.putInt("golemKills", golemKills);
        tag.putBoolean("healUnlocked", healUnlocked);
        tag.putFloat("healUse", healUse);
        tag.putBoolean("healChanneling", healChanneling);
        tag.putLongArray("abilityCooldownEnd", abilityCooldownEnd);
        tag.putBoolean("noMasteryMigration", noMasteryMigration);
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
        tag.putBoolean("suitStowed", suitStowed);
        tag.putString("lockedSuit", lockedSuit == null ? "" : lockedSuit);
        tag.putBoolean("faceplateOpen", faceplateOpen);
        tag.putFloat("suitPower", suitPower);
        tag.putFloat("suitCharge", suitCharge);
        tag.putFloat("suitHp", suitHp);
        tag.putFloat("suitMaxHp", suitMaxHp);
        tag.putString("suitCreatorName",
                suitCreatorName == null ? "" : suitCreatorName);
        tag.putString("suitCreatorUuid",
                suitCreatorUuid == null ? "" : suitCreatorUuid);
        tag.putBoolean("workshopUnlocked", workshopUnlocked);
        tag.putString("leftSuitId",
                leftSuitId == null ? "" : leftSuitId);
        tag.putString("leftSuitStandUuid",
                leftSuitStandUuid == null ? ""
                        : leftSuitStandUuid);
        net.minecraft.nbt.ListTag slots = new net.minecraft.nbt.ListTag();
        for (String id : com.omni.power.armor.SuitAbility
                .defaultSlots()) {
            slots.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        tag.put("suitSlots", slots);
        // Ability cooldowns ride the sync tag (VisorHud
        // sweep). Only the three universal ids with a
        // future end tick are written.
        CompoundTag suitCds = new CompoundTag();
        if (suitAbilityCooldownEnd != null) {
            suitAbilityCooldownEnd.forEach((id, end) -> {
                if (end != null && end > 0
                        && (com.omni.power.armor.SuitAbility
                                .byId(id) != null
                        || com.omni.power.armor.SuitExclusive
                                .byId(id) != null)) {
                    suitCds.putLong(id, end);
                }
            });
        }
        tag.put("suitAbilityCooldownEnd", suitCds);
        // Workshop stage 2: built suits + lock. storeWorn
        // first so the saved/synced list carries the Power
        // actually spent while worn (cheap field copies).
        com.omni.power.armor.SuitWorkshop.storeWorn(this);
        net.minecraft.nbt.ListTag built = new net.minecraft.nbt.ListTag();
        for (var suit : builtSuits) built.add(suit.toTag());
        tag.put("builtSuits", built);
        tag.putString("lockedSuitId",
                lockedSuitId == null ? "" : lockedSuitId);
        // Builder draft (dev12): empty compound = none.
        tag.put("workshopDraft", workshopDraft == null
                ? new CompoundTag() : workshopDraft.toTag());
        tag.putLong("modeCooldownEnd", modeCooldownEnd);
        tag.putLong("meteorCooldownEnd", meteorCooldownEnd);
        tag.putLong("groundRepairCooldownEnd",
                groundRepairCooldownEnd);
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
        statPoints = Math.max(0, tag.getInt("statPoints"));
        if (tag.getInt("statSchema") >= 2
                || tag.contains("statHp")
                || tag.contains("statSpeed")) {
            statStrength = tag.getInt("statStrength");
            statSpeed = tag.getInt("statSpeed");
            statStamina = tag.getInt("statStamina");
            statPower = tag.getInt("statPower");
            statHp = tag.getInt("statHp");
        } else {
            // Legacy 6-stat migration (dev12), no point loss:
            // HP = old max-HP points + old HP-recovery points
            // combined (cap 80 covers 40+40), Speed = old
            // speed points, Stamina/Strength/Power keep theirs.
            // Spent + unspent total is preserved exactly.
            statStrength = tag.getInt("statStrength");
            statSpeed = tag.getInt("statDexterity");
            statStamina = tag.getInt("statStamina");
            statPower = tag.getInt("statPower");
            statHp = Math.max(0, tag.getInt("statHealth"))
                    + Math.max(0, tag.getInt("statRegen"));
        }
        // Clamp to caps; any excess (corrupt/over-cap save)
        // is refunded to the pool, never deleted.
        int[] migrated = {statStrength, statSpeed, statStamina,
                statPower, statHp};
        for (int i = 0; i < migrated.length; i++) {
            if (migrated[i] > STAT_CAPS[i]) {
                statPoints += migrated[i] - STAT_CAPS[i];
                migrated[i] = STAT_CAPS[i];
            }
            migrated[i] = Math.max(0, migrated[i]);
        }
        statStrength = migrated[STAT_STRENGTH];
        statSpeed = migrated[STAT_SPEED];
        statStamina = migrated[STAT_STAMINA];
        statPower = migrated[STAT_POWER];
        statHp = migrated[STAT_HP];
        peakLevel = Math.max(0, tag.getInt("peakLevel"));
        witchKills = Math.max(0, tag.getInt("witchKills"));
        golemKills = Math.max(0, tag.getInt("golemKills"));
        healUnlocked = tag.getBoolean("healUnlocked");
        healUse = com.omni.power.HealUse.clamp01(
                tag.getFloat("healUse"));
        healChanneling = tag.getBoolean("healChanneling");
        long[] cds = tag.getLongArray("abilityCooldownEnd");
        abilityCooldownEnd = new long[5];
        System.arraycopy(cds, 0, abilityCooldownEnd, 0,
                Math.min(5, cds.length));
        noMasteryMigration = tag.getBoolean("noMasteryMigration");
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
        // is ignored on load - old saves keep heal/level.
        battleMode = tag.getBoolean("battleMode");
        // Power-switch suit stow (dev12): old saves have no
        // key -> false, suit wears exactly as before.
        suitStowed = tag.getBoolean("suitStowed");
        // Armor stage 1: old saves have no keys -> no suit.
        lockedSuit = tag.getString("lockedSuit");
        faceplateOpen = tag.getBoolean("faceplateOpen");
        suitPower = tag.contains("suitPower")
                ? Math.max(0f, Math.min(16000f,
                        tag.getFloat("suitPower"))) : 0f;
        suitCharge = tag.contains("suitCharge")
                ? com.omni.power.armor.SuitPowerMath
                        .clampCharge(tag.getFloat("suitCharge"))
                : 0f;
        // Condition mirror (dev12): legacy saves have no
        // keys -> 0/0 here, then applyLocked below fills
        // the true (migrated full) values from the suit.
        suitHp = Math.max(0f, tag.getFloat("suitHp"));
        suitMaxHp = Math.max(0f, tag.getFloat("suitMaxHp"));
        suitCreatorName = tag.getString("suitCreatorName");
        suitCreatorUuid = tag.getString("suitCreatorUuid");
        workshopUnlocked = tag.getBoolean("workshopUnlocked");
        leftSuitId = tag.getString("leftSuitId");
        leftSuitStandUuid = tag.getString("leftSuitStandUuid");
        // Dev22: legacy slot assignments are ignored -
        // slots 1-3 are always the universal abilities.
        suitSlots = com.omni.power.armor.SuitAbility
                .defaultSlots();
        // Ability cooldowns: tolerant load, universal ids
        // only; the pre-dev22 key is read too so a sync tag
        // from an older build still sweeps correctly.
        suitAbilityCooldownEnd = new java.util.HashMap<>();
        for (String key : new String[]{
                "suitAbilityCooldownEnd",
                "suitFeatureCooldownEnd"}) {
            CompoundTag suitCds = tag.getCompound(key);
            for (String id : suitCds.getAllKeys()) {
                long end = suitCds.getLong(id);
                if (end > 0 && (com.omni.power.armor
                        .SuitAbility.byId(id) != null
                        || com.omni.power.armor.SuitExclusive
                                .byId(id) != null)) {
                    suitAbilityCooldownEnd.put(id, end);
                }
            }
        }
        // Workshop stage 2: built suits + lock, with legacy
        // migration. A dev7 save has lockedSuit (design) but
        // no builtSuits: it becomes one built suit keeping
        // Power, charge and creator, locked in (universal
        // slots, legacy features cleared).
        builtSuits.clear();
        net.minecraft.nbt.ListTag built = tag.getList("builtSuits", 10);
        java.util.Set<String> seenSuitIds = new java.util.HashSet<>();
        for (int i = 0; i < built.size()
                && builtSuits.size()
                        < com.omni.power.armor.SuitWorkshop
                                .MAX_BUILT_SUITS; i++) {
            var suit = com.omni.power.armor.BuiltSuit.fromTag(
                    built.getCompound(i));
            // Dedupe by id on load (first wins): a duplicated
            // entry must never become two suits.
            if (seenSuitIds.add(suit.id)) builtSuits.add(suit);
        }
        lockedSuitId = tag.getString("lockedSuitId");
        var lockedBuilt = com.omni.power.armor.SuitWorkshop
                .find(this, lockedSuitId);
        if (lockedBuilt == null
                && com.omni.power.armor.SuitDesign
                        .byId(lockedSuit) != null) {
            // Legacy locked design with no matching built
            // suit: migrate it (also covers mixed saves).
            var design = com.omni.power.armor.SuitDesign
                    .byId(lockedSuit);
            var migratedSuit = new com.omni.power.armor
                    .BuiltSuit(design.id, design.displayName,
                    suitCreatorName, suitCreatorUuid);
            migratedSuit.features = com.omni.power.armor
                    .SuitAbility.emptyFeatures();
            migratedSuit.slots = com.omni.power.armor
                    .SuitAbility.defaultSlots();
            migratedSuit.power = suitPower;
            migratedSuit.charge = suitCharge;
            builtSuits.add(migratedSuit);
            lockedSuitId = migratedSuit.id;
            lockedBuilt = migratedSuit;
        }
        if (lockedBuilt != null) {
            // Worn mirror follows the locked built suit.
            com.omni.power.armor.SuitWorkshop.applyLocked(this);
        } else {
            // No locked built suit (none locked, destroyed,
            // or an unknown legacy design with an empty
            // collection): the mirror must not survive on
            // its own - a stale design + old slot assignment
            // would otherwise read as a worn, castable suit.
            lockedSuitId = "";
            com.omni.power.armor.SuitWorkshop.applyLocked(this);
        }
        // dev44: stow latch survives with nothing locked
        // (left-standing suit recall block) while a
        // non-ARCHEART power is held. Only a powerless /
        // ARCHEART save sanitises it away; an explicit
        // lock/enter always un-stows, so no future lock
        // is ever blocked.
        if (powerId == null || powerId.isEmpty()
                || "archeart".equals(powerId)) {
            suitStowed = false;
        }
        // Builder draft (dev12): sanitised on load
        // (legacy features cleared, universal slots); an
        // edit target that no longer exists is cleared
        // so the draft reopens as a new-suit builder.
        workshopDraft = com.omni.power.armor.WorkshopDraft
                .fromTag(tag.getCompound("workshopDraft"));
        if (workshopDraft != null
                && !workshopDraft.editSuitId.isEmpty()
                && com.omni.power.armor.SuitWorkshop.find(
                        this, workshopDraft.editSuitId) == null) {
            workshopDraft = workshopDraft.withEditSuitId("");
        }
        modeCooldownEnd = tag.getLong("modeCooldownEnd");
        // v2.7.0: old wingsHp/wingsCooldownEnd NBT ignored on load.
        meteorCooldownEnd = tag.getLong("meteorCooldownEnd");
        groundRepairCooldownEnd =
                tag.getLong("groundRepairCooldownEnd");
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
        // Dev26: legacy "mastery" / "masteryBonusMask" NBT
        // is ignored on load; stat points are reconciled
        // once on login (OmniLogic.reconcileStatPoints).
    }
}
