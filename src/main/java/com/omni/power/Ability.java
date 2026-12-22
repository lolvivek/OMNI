package com.omni.power;

import net.minecraft.server.level.ServerPlayer;

/**
 * One usable ability. No cooldowns by design - stamina is the limiter.
 *
 * @param name          shown on the HUD / screen
 * @param staminaCost   stamina drained on use
 * @param unlockMastery mastery level needed (0, 25, 50 for the starter powers;
 *                      mastery caps at 100)
 * @param description   one line shown when hovering the move on the K
 *                      screen. Optional - the shorter constructor below
 *                      leaves it empty.
 * @param action        what happens, server-side. {@code scale} already
 *                      includes your Power stat + mastery bonus, so just
 *                      multiply your base damage by it. {@code mastery}
 *                      is your level in this power (0..100) - use
 *                      {@code Fx.tier(mastery)} to scale the visuals.
 */
public record Ability(String name, float staminaCost, int unlockMastery,
                      String description, Action action) {

    /** Backwards-compatible constructor without a description. */
    public Ability(String name, float staminaCost, int unlockMastery, Action action) {
        this(name, staminaCost, unlockMastery, "", action);
    }

    @FunctionalInterface
    public interface Action {
        void use(ServerPlayer player, float scale, int mastery);
    }
}
