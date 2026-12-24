package com.omni.power;

import net.minecraft.server.level.ServerPlayer;

/**
 * One usable ability. Stamina + per-slot cooldowns (v3.5.0
 * balance pass) prevent spam: basic ~1.2s, utility 4s, mid
 * 6s, strong 11s, ult 60s. Toggle/recall second casts are
 * free and bypass cooldown.
 * Each power has 5 abilities unlocking at mastery 0/15/35/60/85
 * (v2.1.0 removed the branching skill tree - moves are simply
 * unlocked by mastery, like v1.5).
 *
 * @param name          shown on the HUD / screen
 * @param staminaCost   stamina drained on use
 * @param unlockMastery mastery level needed (0/15/35/60/85)
 * @param description   one line shown when hovering the move on the K
 *                      screen. Optional - shorter constructors
 *                      leave it empty.
 * @param castType      body animation while casting: RAISE = small
 *                      attack, one hand up; BUFF = both hands up
 *                      briefly; CHARGE = big attack, both arms
 *                      raised while power gathers, then a thrust
 *                      release. Optional - shorter constructors
 *                      guess from unlockMastery (<= 15 RAISE,
 *                      above CHARGE).
 * @param violent       attacking ability? Violent abilities need
 *                      BATTLE MODE (press B). Non-violent moves
 *                      (dash/blink/veil/shield/wall/flight) and
 *                      healing work in Normal Mode too. Default true.
 * @param action        what happens, server-side. {@code scale} already
 *                      includes your Power stat + mastery bonus, so just
 *                      multiply your base damage by it. {@code mastery}
 *                      is your level in this power (0..100) - use
 *                      {@code Fx.tier(mastery)} to scale the visuals.
 */
public record Ability(String name, float staminaCost, int unlockMastery,
                      String description, CastType castType,
                      boolean violent, Action action) {

    /** Constructor with cast type; violent = true. */
    public Ability(String name, float staminaCost, int unlockMastery,
                   String description, CastType castType, Action action) {
        this(name, staminaCost, unlockMastery, description, castType,
                true, action);
    }

    /** Constructor with description; cast type guessed from unlock. */
    public Ability(String name, float staminaCost, int unlockMastery,
                   String description, Action action) {
        this(name, staminaCost, unlockMastery, description,
                CastType.defaultForUnlock(unlockMastery), true, action);
    }

    /** Backwards-compatible constructor without a description. */
    public Ability(String name, float staminaCost, int unlockMastery, Action action) {
        this(name, staminaCost, unlockMastery, "",
                CastType.defaultForUnlock(unlockMastery), true, action);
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
            // Wood Whip + Blink are slot 1: NO cooldown
            // (chain grapple / blink spam limited by stamina
            // + cast lockout only).
            case "Spectral Hands" -> 240;
            case "Spectral Crossbow" -> 320;
            case "Chakrams" -> 240;
            default -> switch (unlockMastery) {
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
        void use(ServerPlayer player, float scale, int mastery);
    }
}
