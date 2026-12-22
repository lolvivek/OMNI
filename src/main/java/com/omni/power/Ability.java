package com.omni.power;

import net.minecraft.server.level.ServerPlayer;

/**
 * One usable ability. No cooldowns by design - stamina is the limiter.
 *
 * @param name          shown on the HUD / screen
 * @param staminaCost   stamina drained on use
 * @param unlockMastery mastery level needed (0/15/35/60/85 for the
 *                      starter powers; mastery caps at 100)
 * @param description   one line shown when hovering the move on the K
 *                      screen. Optional - the shorter constructors
 *                      below leave it empty.
 * @param castType      body animation while casting (v1.6.0):
 *                      RAISE = small attack, one hand up; BUFF =
 *                      both hands up briefly; CHARGE = big attack,
 *                      both arms raised while power gathers, then a
 *                      thrust release. Optional - shorter
 *                      constructors guess from unlockMastery
 *                      (<= 15 RAISE, above CHARGE).
 * @param branch        skill-tree branch (v2.0.0): COMMON = shared
 *                      basics, A/B = the two fork paths chosen at
 *                      mastery 35 (other branch locked forever).
 *                      Optional - shorter constructors use COMMON.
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
                      String description, CastType castType, Branch branch,
                      boolean violent, Action action) {

    /** Constructor with branch; violent = true (attacking). */
    public Ability(String name, float staminaCost, int unlockMastery,
                   String description, CastType castType, Branch branch,
                   Action action) {
        this(name, staminaCost, unlockMastery, description, castType,
                branch, true, action);
    }

    /** Constructor with violent flag; branch = COMMON. */
    public Ability(String name, float staminaCost, int unlockMastery,
                   String description, CastType castType, boolean violent,
                   Action action) {
        this(name, staminaCost, unlockMastery, description, castType,
                Branch.COMMON, violent, action);
    }

    /** Constructor with cast type; branch = COMMON, violent = true. */
    public Ability(String name, float staminaCost, int unlockMastery,
                   String description, CastType castType, Action action) {
        this(name, staminaCost, unlockMastery, description, castType,
                Branch.COMMON, true, action);
    }

    /** Constructor with description; cast type guessed from unlock. */
    public Ability(String name, float staminaCost, int unlockMastery,
                   String description, Action action) {
        this(name, staminaCost, unlockMastery, description,
                CastType.defaultForUnlock(unlockMastery), Branch.COMMON,
                true, action);
    }

    /** Backwards-compatible constructor without a description. */
    public Ability(String name, float staminaCost, int unlockMastery, Action action) {
        this(name, staminaCost, unlockMastery, "",
                CastType.defaultForUnlock(unlockMastery), Branch.COMMON,
                true, action);
    }

    @FunctionalInterface
    public interface Action {
        void use(ServerPlayer player, float scale, int mastery);
    }
}
