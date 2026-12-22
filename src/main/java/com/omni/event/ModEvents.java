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
    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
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

    /** Kills give character XP (+ mastery if awakened). */
    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        Entity killer = event.getSource().getEntity();
        if (killer instanceof ServerPlayer player && event.getEntity() != player) {
            OmniLogic.gainCharXp(player, 15);
            OmniLogic.gainMastery(player, 8);
        }
    }

    /** Stamina regen, server side, sync about twice a second. */
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            int mastery = data.masteryLevel(data.powerId);
            float max = data.maxStamina();
            if (data.stamina < max) {
                data.stamina = Math.min(max,
                        data.stamina + data.effectiveRegenPerSecond(mastery) / 20f);
                if (player.tickCount % 10 == 0) OmniLogic.sync(player);
            }
            // Refresh M40 passive effects once a second.
            if (player.tickCount % 20 == 0) OmniLogic.applyPassives(player, data);
            // M90 aura / M100 capstone aura particles.
            if (mastery >= 90 && player.level() instanceof
                    net.minecraft.server.level.ServerLevel level) {
                com.omni.power.Power power = Powers.byId(data.powerId);
                if (power != null) {
                    boolean capstone = mastery >= 100;
                    if (player.tickCount % (capstone ? 3 : 6) == 0) {
                        com.omni.power.Fx.burst(level, power.auraParticle(),
                                player.position().add(0, 1.0, 0),
                                capstone ? 7 : 4, 0.5, 0.03);
                        com.omni.power.Fx.burst(level,
                                com.omni.power.Fx.dust(power.color(), 0.9f),
                                player.position().add(0, 0.6, 0),
                                capstone ? 5 : 3, 0.55, 0.02);
                    }
                    if (capstone && player.tickCount % 40 == 0) {
                        com.omni.power.Fx.expandingRing(level,
                                com.omni.power.Fx.dust(power.color(), 1.8f),
                                player.position().add(0, 0.2, 0), 0.4, 1.9, 6, 1);
                    }
                }
            }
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
