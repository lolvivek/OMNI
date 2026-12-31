package com.omni.power;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * TEMPEST double-sneak electric charge toggle (dev44):
 * same gesture on/off. While ON (max 30s, 3 stamina/s,
 * 15s cooldown after it ends):
 *  - nearby redstone devices are powered (StormCharge
 *    chunk connection centred on you),
 *  - held redstone dust is charged/consumed 1/s into
 *    suit electricity (+250 charge each, no dupe),
 *  - a locked/worn ARCHEART suit gains +50 charge/s.
 * Double-sneak again = OFF immediately.
 */
public final class TempestCharge {
    private TempestCharge() {}

    public static final int MAX_TICKS = 600;       // 30s
    public static final int COOLDOWN_TICKS = 300;  // 15s
    public static final float STAMINA_PER_SEC = 3f;
    public static final float SUIT_CHARGE_PER_SEC = 50f;
    public static final float DUST_CHARGE = 250f;

    private static final Map<UUID, Long> ON_SINCE = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN_END = new HashMap<>();

    public static boolean isOn(ServerPlayer player) {
        return ON_SINCE.containsKey(player.getUUID());
    }

    /** Pure cooldown gate. */
    public static boolean canStart(long now, long cooldownEnd) {
        return now >= cooldownEnd;
    }

    /** Double-sneak toggle. */
    public static void toggle(ServerPlayer player) {
        if (isOn(player)) {
            stop(player, true);
            return;
        }
        long now = player.level().getGameTime();
        long cd = COOLDOWN_END.getOrDefault(player.getUUID(), 0L);
        if (!canStart(now, cd)) {
            player.displayClientMessage(Component.literal(
                    "⚡ Charge cooldown "
                            + ((cd - now + 19) / 20) + "s"), true);
            return;
        }
        ON_SINCE.put(player.getUUID(), now);
        // Nearby devices: chunk connection centred on you.
        StormCharge.connect(player, player.blockPosition());
        spark(player, true);
        AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER,
                0.35f, 1.8f);
        player.displayClientMessage(Component.literal(
                "⚡ Electric charge ON - double-sneak = OFF")
                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
    }

    public static void stop(ServerPlayer player, boolean tell) {
        if (ON_SINCE.remove(player.getUUID()) == null) return;
        COOLDOWN_END.put(player.getUUID(),
                player.level().getGameTime() + COOLDOWN_TICKS);
        StormCharge.disconnect(player);
        spark(player, false);
        if (tell) {
            player.displayClientMessage(Component.literal(
                    "⚡ Electric charge OFF")
                    .withStyle(net.minecraft.ChatFormatting.GRAY), true);
        }
    }

    public static void clear(ServerPlayer player) {
        ON_SINCE.remove(player.getUUID());
    }

    /** 1x/second tick while TEMPEST. */
    public static void tick(ServerPlayer player) {
        Long since = ON_SINCE.get(player.getUUID());
        if (since == null) return;
        long now = player.level().getGameTime();
        boolean[] stop = {now - since >= MAX_TICKS};
        com.omni.capability.OmniCapability.get(player).ifPresent(data -> {
            if (!"stormborn".equals(data.powerId)
                    || data.stamina < STAMINA_PER_SEC) {
                stop[0] = true;
                return;
            }
            data.stamina -= STAMINA_PER_SEC;
            float gain = 0f;
            if (data.hasLiveLockedSuit()) {
                gain += SUIT_CHARGE_PER_SEC;
            }
            // Held redstone dust charges into the suit:
            // exactly 1 dust consumed per second.
            var main = player.getMainHandItem();
            var off = player.getOffhandItem();
            // dev58: dust was eaten with no live suit.
            if (!data.hasLiveLockedSuit()) {
                // no suit to charge: keep the dust
            } else if (isDust(main)) {
                main.shrink(1);
                gain += DUST_CHARGE;
            } else if (isDust(off)) {
                off.shrink(1);
                gain += DUST_CHARGE;
            }
            if (gain > 0 && data.hasLiveLockedSuit()) {
                data.suitCharge = com.omni.power.armor
                        .SuitPowerMath.addCharge(data.suitCharge, gain);
                com.omni.power.armor.SuitWorkshop.storeWorn(data);
            }
            com.omni.event.OmniLogic.sync(player);
        });
        spark(player, true);
        if (stop[0]) stop(player, true);
    }

    private static boolean isDust(
            net.minecraft.world.item.ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && "item.minecraft.redstone".equals(
                        stack.getItem().getDescriptionId());
    }

    private static void spark(ServerPlayer player, boolean on) {
        if (!(player.level() instanceof ServerLevel level)) return;
        var at = player.position().add(0, 1.2, 0);
        Fx.burst(level, ParticleTypes.ELECTRIC_SPARK, at,
                on ? 22 : 8, 0.55, 0.09);
        Fx.burst(level, Fx.dust(0x2EA6FF, 1.4f), at,
                on ? 12 : 4, 0.5, 0.06);
        Fx.burst(level, Fx.dust(0xA855F7, 1.1f), at,
                on ? 6 : 2, 0.45, 0.05);
        if (on) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.LIGHTNING_BOLT_IMPACT,
                    SoundSource.PLAYERS, 0.35f, 1.7f);
        }
    }
}
