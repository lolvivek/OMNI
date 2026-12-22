package com.omni.power;

import net.minecraft.server.level.ServerPlayer;

/**
 * One usable ability. No cooldowns by design - stamina is the limiter.
 *
 * @param name          shown on the HUD / screen
 * @param staminaCost   stamina drained on use
 * @param unlockMastery mastery level needed (0, 5, 10 for the starter powers)
 * @param action        what happens, server-side. {@code scale} already
 *                      includes your Power stat + mastery bonus, so just
 *                      multiply your base damage by it.
 */
public record Ability(String name, float staminaCost, int unlockMastery, Action action) {

    @FunctionalInterface
    public interface Action {
        void use(ServerPlayer player, float scale);
    }
}
