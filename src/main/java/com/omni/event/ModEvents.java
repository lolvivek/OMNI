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
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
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
            // v2.7.0 upgrade safety: wings are gone - if a player
            // logged out mid-flight in an old version, vanilla
            // abilities may still say "flying". Turn flight off
            // and give slow falling so they land safely.
            if (!player.isCreative() && !player.isSpectator()
                    && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.SLOW_FALLING,
                        200, 0, false, false));
            }
            com.omni.power.WardenForm.cleanup(player);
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
            // Peak level / heal survive death via clone NBT.
            // Respawn in Normal Mode (safer), full basic HP.
            OmniCapability.get(player).ifPresent(data -> {
                data.battleMode = false;
            });
            com.omni.power.VoidGrab.release(player);
            com.omni.power.BoulderThrow.release(player);
            com.omni.power.BlinkMark.cleanup(player);
            com.omni.power.BlinkMark.clearMarksOn(player.getUUID());
            com.omni.power.StormCharge.clear(player);
            com.omni.power.EmberHeat.clear(player);
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
        }
    }

    /**
     * Elemental immunity (v2.0.0): your own element does NOTHING to
     * you, whoever it came from.
     *  - Stormborn: no lightning damage (incl. vanilla lightning
     *    bolts and your own Tempest)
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
            case "frost" -> source.is(
                    net.minecraft.world.damagesource.DamageTypes.FREEZE);
            // Wood: poison damage (magic while poisoned) never hurts.
            case "wood" -> (source.is(
                    net.minecraft.world.damagesource.DamageTypes.MAGIC)
                    || source.is(net.minecraft.world.damagesource
                            .DamageTypes.INDIRECT_MAGIC))
                    && player.hasEffect(
                            net.minecraft.world.effect.MobEffects.POISON);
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
                // Frost: never stay frozen by your own element.
                if (victim.getTicksFrozen() > 0) victim.setTicksFrozen(0);
                // Wood: poison never sticks.
                victim.removeEffect(
                        net.minecraft.world.effect.MobEffects.POISON);
                return;
            }
        }
        // Warden tank + death-save (before anything else hurts).
        if (event.getEntity() instanceof ServerPlayer wardenVictim) {
            float reduced = com.omni.power.WardenForm.reduceDamage(
                    wardenVictim, event.getAmount());
            event.setAmount(reduced);
            if (com.omni.power.WardenForm.tryDeathSave(wardenVictim, reduced)) {
                event.setCanceled(true);
                return;
            }
        }
        // Player taking damage
        if (event.getEntity() instanceof ServerPlayer player) {
            // Awakening rolls in LivingDamageEvent below (final
            // damage after armor). Surviving damage teaches mastery.
            OmniCapability.get(player).ifPresent(data -> {
                if (data.isAwakened()) {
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


    /**
     * AWAKENING (v2.8.0): rare, cause-based, silent on failure.
     * LivingDamageEvent = final damage after armor, so the
     * 2-heart threshold is the HP the player actually loses.
     * Crossing to <=4 HP with no Main Power rolls once
     * (pity chance, 10-min cooldown, must heal above 6 HP to
     * re-arm - see Awakening.java). FAIL = TOTAL SILENCE: this
     * method sends no message, sound, particles or packet, and
     * does not even sync - the player never knows it happened.
     * A lethal crossing can awaken: success caps the damage so
     * the player survives at 1 HP, then awaken() heals to half.
     */
    @SubscribeEvent
    public static void awakeningRoll(
            net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.isCreative() || player.isSpectator()) return;
        if (event.getAmount() <= 0) return;
        var source = event.getSource();
        // No self-inflicted farming, no starving yourself awake.
        if (source.getEntity() == player) return;
        if (source.is(net.minecraft.world.damagesource.DamageTypes.STARVE)
                || source.is(net.minecraft.world.damagesource.DamageTypes.DRY_OUT)
                || source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) {
            return;
        }
        OmniCapability.get(player).ifPresent(data -> {
            float before = player.getHealth();
            float after = before - event.getAmount();
            long now = player.level().getGameTime();
            if (!com.omni.power.Awakening.shouldRoll(data.isAwakened(),
                    data.awakeningArmed, now, data.awakeningCooldownEnd,
                    before, after)) {
                return;
            }
            // The roll happens exactly once per crossing.
            data.awakeningArmed = false;
            data.awakeningCooldownEnd = now
                    + com.omni.power.Awakening.COOLDOWN_TICKS;
            double chance = com.omni.power.Awakening
                    .chanceForAttempt(data.awakeningAttempts);
            boolean success = data.awakeningForceNext
                    || player.level().random.nextDouble() < chance;
            data.awakeningForceNext = false;
            if (!success) {
                data.awakeningAttempts++;
                // SILENCE. Nothing here. That is the design.
                return;
            }
            // Survive the hit that awakened you.
            if (after <= 0) event.setAmount(Math.max(0f, before - 1f));
            var cause = causeOf(player, source);
            String powerId = com.omni.power.Awakening.powerForCause(
                    cause, player.level().random.nextDouble());
            var power = Powers.byId(powerId);
            if (power != null) OmniLogic.awaken(player, power);
        });
    }

    /**
     * Damage source/context -> awakening Cause. Priority order
     * matters: warden/deep-dark first (rarest), then the
     * element that nearly killed you, then attacker type,
     * then storm context, else GENERIC (weighted random).
     * Full table in docs/BALANCE.md.
     */
    private static com.omni.power.Awakening.Cause causeOf(
            ServerPlayer player,
            net.minecraft.world.damagesource.DamageSource source) {
        var attacker = source.getEntity();
        var attackerType = attacker != null ? attacker.getType() : null;
        boolean deepDark = player.level().getBiome(player.blockPosition())
                .is(net.minecraft.world.level.biome.Biomes.DEEP_DARK);
        boolean darkness = player.hasEffect(
                net.minecraft.world.effect.MobEffects.DARKNESS);
        if (source.is(net.minecraft.world.damagesource.DamageTypes.SONIC_BOOM)
                || attackerType == net.minecraft.world.entity.EntityType.WARDEN) {
            return com.omni.power.Awakening.Cause.WARDEN;
        }
        if (deepDark || darkness) {
            return com.omni.power.Awakening.Cause.DEEP_DARK;
        }
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)
                || player.isInLava() || player.isOnFire()
                || attackerType == net.minecraft.world.entity.EntityType.BLAZE
                || attackerType == net.minecraft.world.entity.EntityType.MAGMA_CUBE
                || attackerType == net.minecraft.world.entity.EntityType.GHAST) {
            return com.omni.power.Awakening.Cause.FIRE;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.FREEZE)
                || player.level().getBlockState(player.blockPosition())
                        .is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)
                || attackerType == net.minecraft.world.entity.EntityType.STRAY) {
            return com.omni.power.Awakening.Cause.FREEZE;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT)) {
            return com.omni.power.Awakening.Cause.LIGHTNING;
        }
        if (attackerType == net.minecraft.world.entity.EntityType.PHANTOM) {
            return com.omni.power.Awakening.Cause.PHANTOM;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)) {
            return com.omni.power.Awakening.Cause.VOID;
        }
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)
                || source.is(net.minecraft.world.damagesource.DamageTypes.FALL)) {
            return com.omni.power.Awakening.Cause.FALL;
        }
        if (attackerType == net.minecraft.world.entity.EntityType.ENDERMAN
                || attackerType == net.minecraft.world.entity.EntityType.ENDERMITE
                || attackerType == net.minecraft.world.entity.EntityType.SHULKER) {
            return com.omni.power.Awakening.Cause.ENDER;
        }
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            return com.omni.power.Awakening.Cause.EXPLOSION;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.FALLING_BLOCK)
                || source.is(net.minecraft.world.damagesource.DamageTypes.FALLING_ANVIL)
                || source.is(net.minecraft.world.damagesource.DamageTypes.FALLING_STALACTITE)
                || source.is(net.minecraft.world.damagesource.DamageTypes.STALAGMITE)
                || source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)
                || source.is(net.minecraft.world.damagesource.DamageTypes.CRAMMING)) {
            return com.omni.power.Awakening.Cause.CRUSH;
        }
        if (attackerType == net.minecraft.world.entity.EntityType.IRON_GOLEM
                || attackerType == net.minecraft.world.entity.EntityType.RAVAGER) {
            return com.omni.power.Awakening.Cause.GOLEM;
        }
        // Poison near-death (poison effect ticking, witch poison
        // potion) -> Wood. Checked before generic magic/shadow.
        if ((player.hasEffect(net.minecraft.world.effect.MobEffects.POISON)
                && (source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
                    || source.is(net.minecraft.world.damagesource
                            .DamageTypes.INDIRECT_MAGIC)))
                || attackerType == net.minecraft.world.entity.EntityType.WITCH) {
            return com.omni.power.Awakening.Cause.POISON;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.WITHER)
                || source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
                || source.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)
                || attackerType == net.minecraft.world.entity.EntityType.EVOKER
                || attackerType == net.minecraft.world.entity.EntityType.VEX) {
            return com.omni.power.Awakening.Cause.SHADOW;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.DROWN)
                || attackerType == net.minecraft.world.entity.EntityType.DROWNED
                || attackerType == net.minecraft.world.entity.EntityType.GUARDIAN
                || attackerType == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN) {
            return com.omni.power.Awakening.Cause.DROWN;
        }
        // High up in a thunderstorm: the storm claims you.
        if (player.level().isThundering() && player.getY() >= 100
                && player.level().canSeeSky(player.blockPosition())) {
            return com.omni.power.Awakening.Cause.STORM_CONTEXT;
        }
        return com.omni.power.Awakening.Cause.GENERIC;
    }

    /** Kills give character XP + mastery + heal quest. */
    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dead) {
            com.omni.power.VoidGrab.release(dead);
            com.omni.power.StormCharge.clear(dead);
            com.omni.power.EmberHeat.clear(dead);
            com.omni.power.BoulderThrow.release(dead);
            com.omni.power.WardenForm.cleanup(dead);
            com.omni.power.BlinkMark.cleanup(dead);
        }
        // A marked mob/player died: marks on it are gone.
        com.omni.power.BlinkMark.clearMarksOn(event.getEntity().getUUID());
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
            // v2.8.0: NO Main Power scroll drops anymore - the
            // Main Power comes from rare Awakening only.
        }
    }



    /**
     * Stamina regen, server side. LARGE-SERVER SAFE: per player
     * this is a few float ops per tick; sync only while stamina is
     * refilling, every 10 ticks, staggered by entity id so 50+
     * players never sync on the same tick. Passive/level checks
     * once a second, also staggered. No entity scans here.
     */
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        trackDoubleSneak(player);
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) {
                // Awakening re-arm: healed back above 6 HP since
                // the last roll -> next crossing may roll again.
                if (com.omni.power.Awakening.shouldRearm(
                        data.awakeningArmed, player.getHealth())) {
                    data.awakeningArmed = true;
                }
                // No power yet: stamina still regens (healing), level mirrors.
                if (data.stamina < data.maxStamina()) {
                    data.stamina = Math.min(data.maxStamina(),
                            data.stamina + data.staminaRegenPerSecond() / 20f);
                    if ((player.tickCount + player.getId()) % 10 == 0) OmniLogic.sync(player);
                }
                if ((player.tickCount + player.getId()) % 20 == 0) OmniLogic.observeLevel(player);
                return;
            }
            int mastery = data.masteryLevel(data.powerId);
            float max = data.maxStamina();
            if (data.stamina < max) {
                data.stamina = Math.min(max,
                        data.stamina + data.effectiveRegenPerSecond(mastery) / 20f);
                if ((player.tickCount + player.getId()) % 10 == 0) OmniLogic.sync(player);
            }
            com.omni.power.WardenForm.playerTick(player, data);
            // Storm redstone connection / Emberheart furnace
            // connection (v3.0.0): sneak+right-click opens,
            // double-sneak stops (see interact handler below).
            // Throttled 1x/second, staggered per player.
            if ((player.tickCount + player.getId()) % 20 == 0) {
                if (data.powerId.equals("stormborn")) {
                    com.omni.power.StormCharge.tick(player);
                } else {
                    com.omni.power.StormCharge.clear(player);
                }
                if (data.powerId.equals("emberheart")) {
                    com.omni.power.EmberHeat.tick(player);
                } else {
                    com.omni.power.EmberHeat.clear(player);
                }
            }
            // Wood Forest Heart: slow SILENT heal near trees /
            // in forest. Every 2s, staggered, NO particles
            // (owner: particle swarm = lag).
            if (data.powerId.equals("wood")
                    && (player.tickCount + player.getId()) % 40 == 0
                    && player.getHealth() < player.getMaxHealth()
                    && com.omni.power.impl.WoodPower.nearNature(player)) {
                player.heal(com.omni.power.impl.WoodPower
                        .forestHealPerCheck(mastery));
            }
            if (data.powerId.equals("wood")) {
                player.removeEffect(
                        net.minecraft.world.effect.MobEffects.POISON);
            }
            // Refresh M40 passive effects once a second.
            if ((player.tickCount + player.getId()) % 20 == 0) OmniLogic.applyPassives(player, data);
            // v2.0.0: NO constant M90/M100 aura particles (laggy,
            // removed on purpose). Capstone = damage + title only.
            // Keep peak level mirrored to vanilla XP level.
            if ((player.tickCount + player.getId()) % 20 == 0) OmniLogic.observeLevel(player);
        });
    }

    // ---- Connection passives (v3.0.0, owner controls) ----
    // Storm: sneak+right-click redstone = power 1 chunk.
    // Emberheart: sneak+right-click furnace = burn w/o fuel,
    // campfire/candle = light, TNT = ignite.
    // Double-sneak stops an active connection.
    private static final java.util.Map<java.util.UUID, Boolean>
            WAS_SNEAKING = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Long>
            LAST_SNEAK_START = new java.util.HashMap<>();

    private static void trackDoubleSneak(ServerPlayer player) {
        boolean sneaking = player.isShiftKeyDown();
        boolean was = WAS_SNEAKING.getOrDefault(
                player.getUUID(), false);
        WAS_SNEAKING.put(player.getUUID(), sneaking);
        if (!sneaking || was) return; // only sneak STARTS
        long now = player.level().getGameTime();
        long last = LAST_SNEAK_START.getOrDefault(
                player.getUUID(), -1L);
        boolean connected = com.omni.power.StormCharge
                .isConnected(player)
                || com.omni.power.EmberHeat.isConnected(player);
        if (connected && com.omni.power.DoubleSneak
                .isDouble(last, now)) {
            com.omni.power.StormCharge.disconnect(player);
            com.omni.power.EmberHeat.disconnect(player);
            LAST_SNEAK_START.put(player.getUUID(), -1L);
        } else {
            LAST_SNEAK_START.put(player.getUUID(), now);
        }
    }

    /** Stonefist: sneak + jump aiming at earth = earth sinks. */
    @SubscribeEvent
    public static void jump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.isShiftKeyDown()) return;
        OmniCapability.get(player).ifPresent(data -> {
            if (data.powerId.equals("stonefist")) {
                com.omni.power.EarthSink.trySink(player, data);
            }
        });
    }

    @SubscribeEvent
    public static void interactBlock(
            PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getHand()
                != net.minecraft.world.InteractionHand.MAIN_HAND
                || !player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty()) {
            return;
        }
        var pos = event.getPos();
        var state = player.level().getBlockState(pos);
        OmniCapability.get(player).ifPresent(data -> {
            boolean handled = false;
            if (data.powerId.equals("stormborn")
                    && com.omni.power.StormCharge
                            .isPowerable(state)) {
                com.omni.power.StormCharge.connect(player, pos);
                handled = true;
            } else if (data.powerId.equals("emberheart")) {
                if (com.omni.power.EmberHeat.isFurnace(state)) {
                    com.omni.power.EmberHeat.connect(player, pos);
                    handled = true;
                } else if (com.omni.power.EmberHeat
                        .isLightable(state)) {
                    handled = com.omni.power.EmberHeat
                            .light(player, pos);
                } else if (state.getBlock() instanceof
                        net.minecraft.world.level.block.TntBlock) {
                    com.omni.power.EmberHeat.igniteTnt(player, pos);
                    handled = true;
                }
            }
            if (handled) {
                event.setCanceled(true);
                event.setCancellationResult(
                        net.minecraft.world.InteractionResult.SUCCESS);
                player.swing(net.minecraft.world.InteractionHand
                        .MAIN_HAND, true);
                // The connecting sneak must not count as the
                // first tap of a double-sneak.
                LAST_SNEAK_START.put(player.getUUID(), -1L);
            }
        });
    }

    /** Runs scheduled ability visual effects (rings, trails, projectiles). */
    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            com.omni.power.Fx.tick();
            com.omni.power.VoidGrab.tick();
            com.omni.power.BoulderThrow.tick();
            com.omni.power.BlinkMark.tick();
            if (net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() != null) {
                com.omni.power.WardenForm.tick(
                        net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer());
            }
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.omni.power.VoidGrab.release(player);
            com.omni.power.BoulderThrow.release(player);
            com.omni.power.WardenForm.cleanup(player);
            com.omni.power.BlinkMark.cleanup(player);
            com.omni.power.BlinkMark.clearMarksOn(player.getUUID());
            com.omni.power.StormCharge.clear(player);
            com.omni.power.EmberHeat.clear(player);
        }
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            com.omni.power.VoidGrab.release(player);
            com.omni.power.BoulderThrow.release(player);
            com.omni.power.BlinkMark.cleanup(player);
            com.omni.power.BlinkMark.clearMarksOn(player.getUUID());
            com.omni.power.StormCharge.clear(player);
            com.omni.power.EmberHeat.clear(player);
        }
    }

    /** New viewer starts tracking a player: send their form state. */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer owner
                && event.getEntity() instanceof ServerPlayer viewer) {
            com.omni.power.WardenForm.sendFormTo(owner, viewer);
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        OmniCommands.register(event.getDispatcher());
    }
}
