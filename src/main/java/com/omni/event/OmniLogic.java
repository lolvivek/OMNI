package com.omni.event;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.SyncDataPacket;
import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.Power;
import com.omni.power.Powers;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.network.PacketDistributor;

import java.util.UUID;

/** All server-side gameplay rules in one place. */
public final class OmniLogic {
    private static final UUID HEALTH_MODIFIER =
            UUID.fromString("a1b2c3d4-1111-4222-8333-444455556666");

    private OmniLogic() {}

    public static void sync(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data ->
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new SyncDataPacket(data.serializeNBT())));
    }

    /** Give a power (awakening, catalyst, or command) with fanfare. */
    public static void grantPower(ServerPlayer player, Power power, boolean fanfare) {
        OmniCapability.get(player).ifPresent(data -> {
            data.powerId = power.id();
            data.selectedSlot = 0;
            data.stamina = data.maxStamina();
            data.mastery.computeIfAbsent(power.id(), k -> new int[]{0, 0});
            if (fanfare) {
                player.sendSystemMessage(Component.literal("⚡ YOU HAVE AWAKENED: ")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                        .append(Component.literal(power.displayName())
                                .withStyle(s -> s.withColor(power.color()).withBold(true))));
                player.sendSystemMessage(Component.literal(power.description())
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                player.sendSystemMessage(Component.literal(
                        "R = use ability   V = switch ability   K = stats screen")
                        .withStyle(ChatFormatting.YELLOW));
                AbilityUtil.particles(player, ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1, player.getZ(), 120, 0.8);
                AbilityUtil.sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 1.4f);
            }
            sync(player);
        });
    }

    public static void useSelectedAbility(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            int slot = Math.floorMod(data.selectedSlot, power.abilities().size());
            Ability ability = power.abilities().get(slot);
            int mastery = data.masteryLevel(power.id());

            if (mastery < ability.unlockMastery()) {
                player.displayClientMessage(Component.literal(
                        ability.name() + " unlocks at mastery " + ability.unlockMastery()
                                + " (you are " + mastery + ")")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            if (data.stamina < ability.staminaCost()) {
                player.displayClientMessage(Component.literal("Not enough stamina!")
                        .withStyle(ChatFormatting.RED), true);
                AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
                return;
            }
            data.stamina -= ability.staminaCost();
            data.lastAbilityTick = player.level().getGameTime();
            // Damage scale: Power stat + small mastery bonus.
            float scale = data.powerScale() * (1f + mastery * 0.02f);
            ability.action().use(player, scale);
            sync(player);
        });
    }

    public static void cycleSlot(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            data.selectedSlot = (data.selectedSlot + 1) % power.abilities().size();
            Ability a = power.abilities().get(data.selectedSlot);
            int mastery = data.masteryLevel(power.id());
            String lock = mastery < a.unlockMastery()
                    ? " (locked: mastery " + a.unlockMastery() + ")" : "";
            player.displayClientMessage(Component.literal(
                    "Ability: " + a.name() + "  [" + (int) a.staminaCost() + " stamina]" + lock)
                    .withStyle(s -> s.withColor(power.color())), true);
            sync(player);
        });
    }

    /** stat: 0 health 1 stamina 2 regen 3 power */
    public static void spendStat(ServerPlayer player, int stat) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.statPoints <= 0) return;
            switch (stat) {
                case 0 -> data.statHealth++;
                case 1 -> data.statStamina++;
                case 2 -> data.statRegen++;
                case 3 -> data.statPower++;
                default -> { return; }
            }
            data.statPoints--;
            applyHealthBonus(player, data);
            sync(player);
        });
    }

    /** Health stat = permanent max-health attribute modifier. */
    public static void applyHealthBonus(ServerPlayer player, OmniData data) {
        AttributeInstance attr = player.getAttribute(Attributes.MAX_HEALTH);
        if (attr == null) return;
        attr.removeModifier(HEALTH_MODIFIER);
        if (data.statHealth > 0) {
            attr.addPermanentModifier(new AttributeModifier(HEALTH_MODIFIER,
                    "omni_health", data.statHealth * 2.0,
                    AttributeModifier.Operation.ADDITION));
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    public static void gainMastery(ServerPlayer player, int xp) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            Power power = Powers.byId(data.powerId);
            if (power == null) return;
            if (data.addMasteryXp(power.id(), xp)) {
                int lvl = data.masteryLevel(power.id());
                player.sendSystemMessage(Component.literal(
                        power.displayName() + " mastery is now " + lvl + "!")
                        .withStyle(s -> s.withColor(power.color()).withBold(true)));
                for (Ability a : power.abilities()) {
                    if (a.unlockMastery() == lvl) {
                        player.sendSystemMessage(Component.literal(
                                "New ability unlocked: " + a.name() + " (press V to select it)")
                                .withStyle(ChatFormatting.GREEN));
                    }
                }
                AbilityUtil.sound(player, SoundEvents.PLAYER_LEVELUP, 0.8f, 1.4f);
            }
            sync(player);
        });
    }

    public static void gainCharXp(ServerPlayer player, int xp) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.addCharXp(xp)) {
                player.sendSystemMessage(Component.literal(
                        "Character level " + data.charLevel + "! +1 stat point (press K)")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                AbilityUtil.sound(player, SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
            }
            sync(player);
        });
    }
}
