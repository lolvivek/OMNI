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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
        clearPassives(player);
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
            applyPassives(player, data);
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
            float cost = OmniData.effectiveCost(ability.staminaCost(), mastery);
            if (data.stamina < cost) {
                player.displayClientMessage(Component.literal("Not enough stamina!")
                        .withStyle(ChatFormatting.RED), true);
                AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
                return;
            }
            data.stamina -= cost;
            data.lastAbilityTick = player.level().getGameTime();
            // Damage scale: Power stat x mastery (1.0x at M0 .. 2.5x at
            // M100) x skill-tree passive damage nodes (M10/M55/M100).
            float scale = data.powerScale() * OmniData.masteryScale(mastery)
                    * OmniData.passiveDamageMul(mastery);
            ability.action().use(player, scale, mastery);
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
                    "Ability: " + a.name() + "  ["
                            + (int) OmniData.effectiveCost(a.staminaCost(), mastery)
                            + " stamina]" + lock)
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

    private static final UUID KNOCKBACK_MODIFIER =
            UUID.fromString("a1b2c3d4-2222-4222-8333-444455556666");

    /**
     * Skill-tree passives that need applying to the player entity:
     * M40 power passive (fire resist / speed / night vision /
     * knockback resist). Called on login, respawn, power grant and
     * every second from the player tick (effects are refreshed).
     * Removing: effects expire in 3s; knockback modifier is removed
     * here whenever the passive no longer applies (reroll/reset).
     */
    public static void applyPassives(ServerPlayer player, OmniData data) {
        int mastery = data.isAwakened() ? data.masteryLevel(data.powerId) : 0;
        boolean passive = mastery >= 40;
        // Stonefist M40: knockback resistance attribute.
        AttributeInstance kb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) {
            kb.removeModifier(KNOCKBACK_MODIFIER);
            if (passive && data.powerId.equals("stonefist")) {
                kb.addPermanentModifier(new AttributeModifier(KNOCKBACK_MODIFIER,
                        "omni_stone_skin_passive", 0.6,
                        AttributeModifier.Operation.ADDITION));
            }
        }
        if (!passive) return;
        switch (data.powerId) {
            case "emberheart" -> player.addEffect(new MobEffectInstance(
                    MobEffects.FIRE_RESISTANCE, 70, 0, false, false));
            case "stormborn" -> player.addEffect(new MobEffectInstance(
                    MobEffects.MOVEMENT_SPEED, 70, 0, false, false));
            case "voidwalker" -> player.addEffect(new MobEffectInstance(
                    MobEffects.NIGHT_VISION, 300, 0, false, false));
            default -> { /* custom powers: no built-in M40 effect */ }
        }
    }

    /** Strip passive effects immediately (reroll / reset). */
    public static void clearPassives(ServerPlayer player) {
        player.removeEffect(MobEffects.FIRE_RESISTANCE);
        player.removeEffect(MobEffects.NIGHT_VISION);
        AttributeInstance kb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) kb.removeModifier(KNOCKBACK_MODIFIER);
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
                if (lvl % 10 == 0) {
                    player.sendSystemMessage(Component.literal(
                            "Visual tier " + OmniData.fxTier(lvl)
                                    + " - your abilities look stronger now!")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
                }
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
