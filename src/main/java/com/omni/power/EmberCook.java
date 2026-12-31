package com.omni.power;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;

/**
 * PYREHEART hand-cooking passive (dev44 owner): hold raw
 * food, hold right-click 1s - your ember heart cooks ONE
 * piece in your hand. Exactly one raw is consumed and
 * exactly one cooked is given (inventory, else dropped at
 * your feet) - no dupe, works at full hunger (it cooks,
 * it does not eat). Sneak+right-click still eats normally
 * / does connection actions.
 */
public final class EmberCook {
    private EmberCook() {}

    public static final int COOK_TICKS = 20; // 1s hold

    // Name map (no Items constants at class-init: unit
    // tests load this class without Minecraft bootstrap).
    private static final Map<String, String> COOKED = Map.ofEntries(
            Map.entry("beef", "cooked_beef"),
            Map.entry("porkchop", "cooked_porkchop"),
            Map.entry("chicken", "cooked_chicken"),
            Map.entry("mutton", "cooked_mutton"),
            Map.entry("rabbit", "cooked_rabbit"),
            Map.entry("cod", "cooked_cod"),
            Map.entry("salmon", "cooked_salmon"),
            Map.entry("potato", "baked_potato"),
            Map.entry("kelp", "dried_kelp"),
            // dev44: hold a stick + hold right-click ->
            // one stick becomes one torch (same 1s hold,
            // exactly 1 consumed, exactly 1 given).
            Map.entry("stick", "torch"));

    /** Cooked result for a raw item, or null. */
    public static Item cookedFor(Item raw) {
        if (raw == null) return null;
        String id = raw.getDescriptionId()
                .replace("item.minecraft.", "")
                .replace("block.minecraft.", "");
        String out = COOKED.get(id);
        if (out == null) return null;
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .get(new net.minecraft.resources.ResourceLocation(
                        "minecraft", out));
    }

    public static boolean isCookable(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && cookedFor(stack.getItem()) != null;
    }

    /** Is this player cooking right now (gate for events)? */
    public static boolean canCook(ServerPlayer player,
                                  ItemStack stack) {
        if (player == null || player.isShiftKeyDown()
                || !isCookable(stack)
                || player.getCooldowns().isOnCooldown(stack.getItem())) {
            return false;
        }
        boolean[] ember = {false};
        com.omni.capability.OmniCapability.get(player)
                .ifPresent(d -> ember[0] =
                        "emberheart".equals(d.powerId));
        return ember[0];
    }

    /**
     * Cooking visual (dev44): flame particles touch the
     * food in the main hand; if a stick is in the offhand,
     * a flame line runs along the stick to the food -
     * food-on-a-stick over your own ember flame.
     */
    public static void cookParticles(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        var food = player.getEyePosition()
                .add(player.getLookAngle().scale(0.55))
                .add(0, -0.25, 0);
        Fx.burst(level, ParticleTypes.FLAME, food, 3, 0.13, 0.02);
        Fx.burst(level, ParticleTypes.SMALL_FLAME, food, 2, 0.1, 0.015);
        if ("item.minecraft.stick".equals(player.getOffhandItem().getItem().getDescriptionId())) {
            var stickBase = player.getEyePosition()
                    .add(player.getLookAngle().scale(0.35))
                    .add(0, -0.45, 0);
            Fx.line(level, ParticleTypes.SMALL_FLAME,
                    stickBase, food, 0.12);
            Fx.burst(level, Fx.dust(0xFF8C1A, 1.3f),
                    stickBase, 2, 0.08, 0.02);
        }
    }

    /**
     * Finish one cook: consume exactly 1 raw from the held
     * stack, give exactly 1 cooked. Returns the remaining
     * held stack (for the use-item finish event result).
     */
    public static ItemStack finishCook(ServerPlayer player,
                                       ItemStack held) {
        Item cooked = cookedFor(held.getItem());
        if (cooked == null) return held;
        player.getCooldowns().addCooldown(held.getItem(), 15);
        ItemStack remaining = held.copy();
        remaining.shrink(1); // exactly one raw consumed
        ItemStack out = new ItemStack(cooked, 1);
        if (!player.getInventory().add(out)) {
            player.drop(out, false);
        }
        if (player.level() instanceof ServerLevel level) {
            var at = player.getEyePosition()
                    .add(player.getLookAngle().scale(0.55))
                    .add(0, -0.25, 0);
            Fx.burst(level, ParticleTypes.FLAME, at, 16, 0.22, 0.035);
            Fx.burst(level, ParticleTypes.SMALL_FLAME, at, 10, 0.18, 0.02);
            Fx.burst(level, Fx.dust(0xFF8C1A, 1.5f), at, 8, 0.2, 0.03);
            level.playSound(null, player.blockPosition(),
                    SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS,
                    0.75f, 1.25f);
            level.playSound(null, player.blockPosition(),
                    SoundEvents.GENERIC_EAT, SoundSource.PLAYERS,
                    0.6f, 1.1f);
        }
        player.displayClientMessage(
                net.minecraft.network.chat.Component.literal(
                        "🔥 Cooked in hand: "
                                + out.getHoverName().getString()),
                true);
        return remaining;
    }
}
