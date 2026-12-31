package com.omni.power;

import net.minecraft.server.level.ServerPlayer;

/**
 * One usable ability. Stamina + per-slot cooldowns (v3.5.0
 * balance pass) prevent spam: basic ~1.2s, utility 4s, mid
 * 6s, strong 11s, ult 60s. Toggle/recall second casts are
 * free and bypass cooldown.
 * Each power has 5 abilities, ALL unlocked the moment
 * the power is gained (dev26, no mastery system).
 *
 * @param name          shown on the HUD / screen
 * @param staminaCost   stamina drained on use
 * @param slotTier internal slot budget tier (0/15/35/60/85:
 *                      cooldown + cast-pose guess only, NOT a gate)
 * @param description   one line shown when hovering the move on the K
 *                      screen. Optional - shorter constructors
 *                      leave it empty.
 * @param castType      body animation while casting: RAISE = small
 *                      attack, one hand up; BUFF = both hands up
 *                      briefly; CHARGE = big attack, both arms
 *                      raised while power gathers, then a thrust
 *                      release. Optional - shorter constructors
 *                      guess from slotTier (<= 15 RAISE,
 *                      above CHARGE).
 * @param violent       attacking ability? Violent abilities need
 *                      BATTLE MODE (press B). Non-violent moves
 *                      (dash/blink/veil/shield/wall/flight) and
 *                      healing work in Normal Mode too. Default true.
 * @param action        what happens, server-side. {@code scale} already
 *                      includes your Power stat + full-power scale,
 *                      so just multiply your base damage by it.
 *                      {@code powerTier} is always
 *                      OmniData.FULL_TIER (100) - use
 *                      {@code Fx.tier(powerTier)} for visuals.
 */
public record Ability(String name, float staminaCost, int slotTier,
                      String description, CastType castType,
                      boolean violent, Action action) {

    /** Constructor with cast type; violent = true. */
    public Ability(String name, float staminaCost, int slotTier,
                   String description, CastType castType, Action action) {
        this(name, staminaCost, slotTier, description, castType,
                true, action);
    }

    /** Constructor with description; cast type guessed from unlock. */
    public Ability(String name, float staminaCost, int slotTier,
                   String description, Action action) {
        this(name, staminaCost, slotTier, description,
                CastType.defaultForSlotTier(slotTier), true, action);
    }

    /** Backwards-compatible constructor without a description. */
    public Ability(String name, float staminaCost, int slotTier, Action action) {
        this(name, staminaCost, slotTier, "",
                CastType.defaultForSlotTier(slotTier), true, action);
    }

    /** Cooldown ticks by slot budget (exceptions by name):
     *  Basic (slot 1) NO cooldown - stamina + cast lockout
     *  limit spam; Utility 15s (Thunder Throw 4s), Mid 14s,
     *  Strong 28s, Ult 120s. */
    public int cooldownTicks() {
        return switch (name) {
            case "Wood Build" -> 10;
            // Thunder Weapon Throw: 4s (v3.6.2 owner, was
            // utility 15s). Recall second cast is free and
            // bypasses this gate, so no cooldown-reset exploit:
            // the 4s starts on the throw itself.
            case "Thunder Weapon Throw" -> 80;
            // Storm Fly (dev12, replaces Thunder Dash):
            // 18s from cast - 12s flight + ~6s grounded.
            // Recast toggle-off is free and never resets it.
            case "Storm Fly" -> 0; // cooldown starts on land/end (StormFly.end)
            // Wood Whip + Blink are slot 1: NO cooldown
            // (chain grapple / blink spam limited by stamina
            // + cast lockout only).
            case "Ember Dash", "Ice Dash" -> 120;
            case "Phase Strike" -> 140;
            case "Spectral Hands" -> 240;
            case "Spectral Crossbow" -> 320;
            case "Chakrams" -> 240;
            // dev24 audit: manager cooldown governs
            // (120s Battle / 10s weak Normal) - generic
            // ult 120s shadowed the weak version.
            case "Sonic Boom" -> 0;
            case "Sculk Dive" -> 140;
            // TITANFIST (dev44 owner: a little less):
            // Stone Skin 15s->12s, Earth Wall 14s->11s,
            // Boulder Throw 28s->24s, Meteor Fist 120s->100s.
            case "Stone Skin" -> 240;
            case "Earth Wall" -> 20; // dev65 owner: 1s
            case "Boulder Throw" -> 160; // dev65 owner: less (8s)
            case "Meteor Fist" -> 2000;
            default -> switch (slotTier) {
                case 0 -> 0; // slot 1: no cooldown
                case 15 -> 300;
                case 35 -> 280;
                case 60 -> 560;
                default -> 2400;
            };
        };
    }

    @FunctionalInterface
    public interface Action {
        void use(ServerPlayer player, float scale, int powerTier);
    }
}
