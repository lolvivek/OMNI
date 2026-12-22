package com.omni.event;

import com.omni.OmniMod;
import com.omni.capability.OmniCapability;
import com.omni.power.Powers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.omni.command.OmniCommands;

/** Forge event handlers (server/common side). */
@Mod.EventBusSubscriber(modid = OmniMod.MODID)
public class ModEvents {

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        OmniCapability.attach(event);
    }

    /** Keep your power/stats after death. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        event.getOriginal().reviveCaps();
        OmniCapability.get(event.getOriginal()).ifPresent(old ->
                OmniCapability.get(event.getEntity()).ifPresent(data -> {
                    data.copyFrom(old);
                    data.stamina = data.maxStamina();
                }));
        event.getOriginal().invalidateCaps();
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Peak level / heal / branch survive death via clone NBT.
            // Respawn in Normal Mode (safer), full basic HP.
            OmniCapability.get(player).ifPresent(data -> data.battleMode = false);
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
        }
    }

    /**
     * THE AWAKENING: a hit that drops you to 3 hearts (6 HP) or less,
     * but doesn't kill you, awakens a random power. Once only -
     * use a Catalyst to reroll later.
     */
    /**
     * Elemental immunity (v2.0.0): your own element does NOTHING to
     * you, whoever it came from.
     *  - Stormborn: no lightning damage (incl. vanilla lightning
     *    bolts and your own Tempest / hammer strikes)
     *  - Emberheart: no fire / lava / hot-floor / burning damage
     *  - Voidwalker: no wither (shadow) damage
     *  - Stonefist: no fall damage (earth does not hurt its own;
     *    covers Meteor Fist / World Breaker landings)
     *  - Everyone: your own ability magic damage never hits you.
     * Other players and mobs still take full damage.
     */
    private static boolean isOwnElement(ServerPlayer player,
                                        net.minecraft.world.damagesource.DamageSource source,
                                        String powerId) {
        if (source.getEntity() == player
                && source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)) {
            return true;
        }
        return switch (powerId) {
            case "stormborn" -> source.is(
                    net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT);
            case "emberheart" -> source.is(
                    net.minecraft.tags.DamageTypeTags.IS_FIRE);
            case "voidwalker" -> source.is(
                    net.minecraft.world.damagesource.DamageTypes.WITHER);
            case "stonefist" -> source.is(
                    net.minecraft.world.damagesource.DamageTypes.FALL);
            default -> false;
        };
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        // Elemental immunity first: cancel before anything else.
        if (event.getEntity() instanceof ServerPlayer victim) {
            boolean[] immune = {false};
            OmniCapability.get(victim).ifPresent(data -> {
                if (data.isAwakened()
                        && isOwnElement(victim, event.getSource(), data.powerId)) {
                    immune[0] = true;
                }
            });
            if (immune[0]) {
                event.setCanceled(true);
                // Also stop burning visuals for Emberheart.
                if (victim.isOnFire()) victim.clearFire();
                return;
            }
        }
        // Player taking damage
        if (event.getEntity() instanceof ServerPlayer player) {
            float healthAfter = player.getHealth() - event.getAmount();
            OmniCapability.get(player).ifPresent(data -> {
                if (!data.isAwakened() && healthAfter <= 6f && healthAfter > 0f) {
                    OmniLogic.grantPower(player, Powers.random(), true);
                } else if (data.isAwakened()) {
                    OmniLogic.gainMastery(player, 2); // learn by surviving
                }
            });
        }
        // Player dealing ability damage (within 1 second of pressing R)
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof ServerPlayer player && event.getEntity() != player) {
            OmniCapability.get(player).ifPresent(data -> {
                long now = player.level().getGameTime();
                if (data.isAwakened() && now - data.lastAbilityTick <= 20) {
                    OmniLogic.gainMastery(player, 3);
                }
            });
        }
    }

    /** Kills give character XP (+ mastery if awakened) + heal quest. */
    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        Entity killer = event.getSource().getEntity();
        if (killer instanceof ServerPlayer player && event.getEntity() != player) {
            OmniLogic.gainCharXp(player, 15);
            OmniLogic.gainMastery(player, 8);
            // Healing quest (v2.0.0): 3 Witches + 2 Iron Golems.
            boolean witch = event.getEntity().getType()
                    == net.minecraft.world.entity.EntityType.WITCH;
            boolean golem = event.getEntity().getType()
                    == net.minecraft.world.entity.EntityType.IRON_GOLEM;
            if (witch || golem) {
                OmniCapability.get(player).ifPresent(data -> {
                    if (data.healUnlocked) return;
                    boolean justUnlocked = data.addQuestKill(witch);
                    if (justUnlocked) {
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "💚 HEALING UNLOCKED! Press H to heal (costs stamina, "
                                        + "stronger as your level grows).")
                                .withStyle(net.minecraft.ChatFormatting.GREEN,
                                        net.minecraft.ChatFormatting.BOLD));
                        com.omni.power.AbilityUtil.sound(player,
                                net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.0f, 1.4f);
                    } else {
                        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                                "Heal quest: Witches " + data.witchKills + "/"
                                        + com.omni.capability.OmniData.HEAL_WITCHES_NEEDED
                                        + "  Iron Golems " + data.golemKills + "/"
                                        + com.omni.capability.OmniData.HEAL_GOLEMS_NEEDED)
                                .withStyle(net.minecraft.ChatFormatting.GREEN), true);
                    }
                    OmniLogic.sync(player);
                });
            }
        }
    }

    /** Stamina regen, server side, sync about twice a second. */
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) {
                if (player.tickCount % 20 == 0) OmniLogic.observeLevel(player);
                return;
            }
            int mastery = data.masteryLevel(data.powerId);
            float max = data.maxStamina();
            if (data.stamina < max) {
                data.stamina = Math.min(max,
                        data.stamina + data.effectiveRegenPerSecond(mastery) / 20f);
                if (player.tickCount % 10 == 0) OmniLogic.sync(player);
            }
            // Refresh M40 passive effects once a second.
            if (player.tickCount % 20 == 0) OmniLogic.applyPassives(player, data);
            // v2.0.0: NO constant M90/M100 aura particles (laggy,
            // removed on purpose). Capstone = damage + title only.
            // Keep peak level mirrored to vanilla XP level.
            if (player.tickCount % 20 == 0) OmniLogic.observeLevel(player);
        });
    }

    /** Runs scheduled ability visual effects (rings, trails, projectiles). */
    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            com.omni.power.Fx.tick();
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        OmniCommands.register(event.getDispatcher());
    }
}
