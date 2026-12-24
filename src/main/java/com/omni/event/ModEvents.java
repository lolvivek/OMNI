package com.omni.event;

import com.omni.OmniMod;
import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.power.Powers;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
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
            AdminLogic.register(player); // online tracking
            AdminSettings.get(player); // warm admin settings cache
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
            com.omni.power.WardenForm.applyPending(player);
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
            com.omni.power.ThunderWeapon.onReturn(player);
            // Retro stat points (v3.5.0 distribution, once):
            // grant = earned - spent - unspent.
            OmniCapability.get(player).ifPresent(data -> {
                if (!data.statMigrationV35c) {
                    int mastery = data.isAwakened()
                            ? data.masteryLevel(data.powerId) : 0;
                    int grant = OmniData.retroStatPoints(
                            data.isAwakened(), data.charLevel, mastery,
                            data.bossPointsEarned,
                            data.spentStatPoints(), data.statPoints);
                    data.statPoints += grant;
                    int claimed = data.claimMasteryMilestones(mastery);
                    data.statPoints -= claimed;
                    if (data.isAwakened()) data.starterPointsGranted = true;
                    data.statMigrationV35c = true;
                    data.statMigrationV35b = true;
                    data.statMigrationV35 = true;
                    if (grant > 0) {
                        player.sendSystemMessage(net.minecraft.network.chat
                                .Component.literal("Stat update: +" + grant
                                        + " retro stat points (~100 by Lv50/M85). Free respec in K screen!")
                                .withStyle(net.minecraft.ChatFormatting.GOLD));
                    }
                    OmniLogic.sync(player);
                }
            });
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
            com.omni.power.ThunderWeapon.cleanup(player);
            com.omni.power.WoodWhip.cleanup(player);
            com.omni.power.SpectralArsenal.cleanup(player);
            com.omni.power.WardenForm.applyPending(player);
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
            // Thrown weapon flies back on respawn (floats if inv full).
            com.omni.power.ThunderWeapon.onReturn(player);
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
        // PvP ability scaling (v3.1.0): magic ability damage
        // vs players x config (default 60%).
        if (event.getEntity() instanceof ServerPlayer pvpVictim
                && event.getSource().getEntity() instanceof ServerPlayer
                && event.getSource().getEntity() != pvpVictim
                && event.getSource().is(net.minecraft.world
                        .damagesource.DamageTypes.MAGIC)) {
            OmniCapability.get(pvpVictim).ifPresent(d ->
                    d.lastPvpTick = pvpVictim.tickCount);
            float scaled = com.omni.OmniConfig.pvpDamage(
                    event.getAmount(), com.omni.OmniConfig.pvpScale());
            // Single-hit cap: 35% of target max HP (PvP).
            event.setAmount(Math.min(scaled,
                    pvpVictim.getMaxHealth() * 0.35f));
        }
        // Voidwalker: fall damage halved (Stone = immune).
        if (event.getEntity() instanceof ServerPlayer faller
                && event.getSource().is(
                        net.minecraft.world.damagesource.DamageTypes.FALL)) {
            boolean[] isVoid = {false};
            OmniCapability.get(faller).ifPresent(data ->
                    isVoid[0] = data.powerId.equals("voidwalker"));
            if (isVoid[0]) event.setAmount(
                    com.omni.power.ConnectionPassives
                            .voidFallDamage(event.getAmount()));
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
        // Player taking damage: survive XP only from HOSTILE
        // sources (mob/player), 5s cooldown - no cactus/fire/
        // self farm (v3.1.0).
        if (event.getEntity() instanceof ServerPlayer player) {
            Entity src = event.getSource().getEntity();
            boolean hostile = src != null && src != player
                    && (src instanceof net.minecraft.world.entity.Mob
                        || src instanceof ServerPlayer);
            if (hostile) {
                OmniCapability.get(player).ifPresent(data -> {
                    long now = player.level().getGameTime();
                    if (data.isAwakened() && com.omni.power.MasteryXp
                            .canSurviveXp(now, data.lastSurviveXpTick)) {
                        data.lastSurviveXpTick = now;
                        OmniLogic.gainMastery(player,
                                com.omni.power.MasteryXp.SURVIVE_XP);
                    }
                });
            }
        }
        // Attacking breaks Shadow Veil.
        if (event.getSource().getEntity() instanceof ServerPlayer atk
                && event.getEntity() != atk) {
            com.omni.power.ConnectionPassives.breakVeil(atk,
                    "Shadow Veil broken - you attacked!");
        }
        // Player dealing ability damage (within 1 second of pressing R)
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof ServerPlayer player && event.getEntity() != player) {
            OmniCapability.get(player).ifPresent(data -> {
                long now = player.level().getGameTime();
                if (data.isAwakened() && now - data.lastAbilityTick <= 20) {
                    // Per-CAST cap (v3.1.0): 4+2+1, then 0.
                    if (data.hitXpCastTick != data.lastAbilityTick) {
                        data.hitXpCastTick = data.lastAbilityTick;
                        data.hitXpThisCast = 0;
                    }
                    int xp = com.omni.power.MasteryXp
                            .hitXp(data.hitXpThisCast++);
                    if (xp > 0) OmniLogic.gainMastery(player, xp);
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
                    + com.omni.OmniConfig.awakeningCooldownTicks();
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
            var cause = causeOf(player, source);
            // Admin-disabled powers (v3.6.5) never awaken new
            // players; a disabled cause rerolls to enabled
            // starters, all-disabled = silent failed roll.
            String powerId = com.omni.power.Awakening
                    .powerForCauseEnabled(cause,
                            player.level().random.nextDouble(),
                            AdminSettings.get(player).disabledPowers());
            var power = powerId == null ? null : Powers.byId(powerId);
            if (power == null) {
                data.awakeningAttempts++;
                return; // SILENCE, same as a failed roll.
            }
            // Survive the hit that awakened you.
            if (after <= 0) event.setAmount(Math.max(0f, before - 1f));
            OmniLogic.awaken(player, power);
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
        if (deepDark) {
            return com.omni.power.Awakening.Cause.DEEP_DARK;
        }
        // Spectral (v3.4.0): wither / soul fire / soul sand
        // valley / soul blocks / darkness effect (outside the
        // deep dark, which stays Warden). Checked BEFORE fire
        // so soul fire does not become Emberheart.
        var feet = player.level().getBlockState(player.blockPosition());
        var below = player.level().getBlockState(
                player.blockPosition().below());
        boolean soulBlock = feet.is(net.minecraft.world.level.block.Blocks.SOUL_FIRE)
                || feet.is(net.minecraft.world.level.block.Blocks.SOUL_SAND)
                || feet.is(net.minecraft.world.level.block.Blocks.SOUL_SOIL)
                || below.is(net.minecraft.world.level.block.Blocks.SOUL_SAND)
                || below.is(net.minecraft.world.level.block.Blocks.SOUL_SOIL);
        if (darkness || soulBlock
                || player.level().getBiome(player.blockPosition())
                        .is(net.minecraft.world.level.biome.Biomes.SOUL_SAND_VALLEY)
                || source.is(net.minecraft.world.damagesource.DamageTypes.WITHER)
                || player.hasEffect(net.minecraft.world.effect.MobEffects.WITHER)
                || attackerType == net.minecraft.world.entity.EntityType.WITHER
                || attackerType == net.minecraft.world.entity.EntityType.WITHER_SKELETON) {
            return com.omni.power.Awakening.Cause.SOUL;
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
        if (source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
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
            com.omni.power.ThunderWeapon.cleanup(dead);
            com.omni.power.WoodWhip.cleanup(dead);
            com.omni.power.SpectralArsenal.cleanup(dead);
        }
        // A marked mob/player died: marks on it are gone.
        com.omni.power.BlinkMark.clearMarksOn(event.getEntity().getUUID());
        Entity killer = event.getSource().getEntity();
        if (killer instanceof ServerPlayer player && event.getEntity() != player) {
            OmniLogic.gainCharXp(player, 15);
            // Boss kill: +1 respec token (stat points come
            // from level/mastery distribution, 110 total).
            {
                var bt = event.getEntity().getType();
                boolean isBoss = bt == net.minecraft.world.entity.EntityType.WARDEN
                        || bt == net.minecraft.world.entity.EntityType.WITHER
                        || bt == net.minecraft.world.entity.EntityType.ENDER_DRAGON
                        || bt == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN;
                if (isBoss) {
                    OmniCapability.get(player).ifPresent(d -> {
                        d.respecTokens++;
                        player.sendSystemMessage(net.minecraft.network.chat
                                .Component.literal("Boss slain: +1 respec token ("
                                        + d.respecTokens + ")")
                                .withStyle(net.minecraft.ChatFormatting.GOLD,
                                        net.minecraft.ChatFormatting.BOLD));
                        OmniLogic.sync(player);
                    });
                }
            }
            // Kill XP scales with mob strength (v3.1.0).
            var deadType = event.getEntity().getType();
            boolean boss = deadType
                    == net.minecraft.world.entity.EntityType.WARDEN
                    || deadType == net.minecraft.world.entity
                            .EntityType.ENDER_DRAGON
                    || deadType == net.minecraft.world.entity
                            .EntityType.WITHER;
            float maxHp = event.getEntity().getMaxHealth();
            OmniLogic.gainMastery(player, com.omni.power.MasteryXp
                    .killXp(maxHp, boss,
                            event.getEntity() instanceof ServerPlayer));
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
        com.omni.power.WoodWhip.tick(player);
        com.omni.power.SpectralArsenal.tick(player);
        com.omni.power.ThunderWeapon.tick(player);
        OmniCapability.get(player).ifPresent(data -> {
            OmniLogic.healChannelTick(player, data);
            // Regen stat passive HP regen (in-combat 50%).
            if (data.statRegen > 0 && player.isAlive()
                    && player.getHealth() < player.getMaxHealth()) {
                boolean combat = player.tickCount
                        - player.getLastHurtByMobTimestamp() < 100
                        || player.tickCount - data.lastPvpTick < 100;
                player.heal(data.regenHpPerSecond() / 20f
                        * (combat ? 0.5f : 1f));
            }
            if (!data.isAwakened()) {
                // Awakening re-arm: healed back above 6 HP since
                // the last roll -> next crossing may roll again.
                if (com.omni.power.Awakening.shouldRearm(
                        data.awakeningArmed, player.getHealth())) {
                    data.awakeningArmed = true;
                }
                // No power yet: stamina still regens (healing), level mirrors.
                if (data.stamina != data.maxStamina()) {
                    data.stamina = OmniData.regenTick(data.stamina,
                            data.maxStamina(),
                            data.staminaRegenPerSecond());
                    // Sync on the tick it FILLS too, else the
                    // client bar sticks at 98/100 forever.
                    if (data.stamina >= data.maxStamina()
                            || (player.tickCount + player.getId()) % 10 == 0) {
                        OmniLogic.sync(player);
                    }
                }
                if ((player.tickCount + player.getId()) % 20 == 0) OmniLogic.observeLevel(player);
                return;
            }
            int mastery = data.masteryLevel(data.powerId);
            float max = data.maxStamina();
            if (data.stamina != max) {
                if (!data.healChanneling) data.stamina = OmniData.regenTick(data.stamina, max,
                        data.effectiveRegenPerSecond(mastery));
                // v3.3.0 fix: always sync the tick stamina
                // reaches full (bar never showed 100 before).
                if (data.stamina >= max
                        || (player.tickCount + player.getId()) % 10 == 0) {
                    OmniLogic.sync(player);
                }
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
                // Root Drink: +1 hunger/2s in water/rain.
                if ((player.tickCount + player.getId()) % 40 == 0) {
                    com.omni.power.impl.WoodPower.rootDrinkTick(player);
                }
            }
            // Connection passives v3.1.0: Frostwalker (every
            // 2 ticks) + Voidwalker Unseen (every 10 ticks).
            if (data.powerId.equals("frost")
                    && (player.tickCount + player.getId()) % 2 == 0) {
                com.omni.power.ConnectionPassives.frostTick(player);
            }
            if (data.powerId.equals("voidwalker")
                    && (player.tickCount + player.getId()) % 10 == 0) {
                com.omni.power.ConnectionPassives.voidTick(player);
                com.omni.power.ConnectionPassives.veilTick(player);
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
    private static final java.util.Map<java.util.UUID, Long>
            SNEAK_HELD_SINCE = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, Long>
            LAST_SNEAK_TAP_END = new java.util.HashMap<>();

    /** Connection-passive use XP: +5, shared 60s cooldown. */
    public static void passiveXp(ServerPlayer player,
            com.omni.capability.OmniData data) {
        long now = player.level().getGameTime();
        if (data.isAwakened() && com.omni.power.MasteryXp
                .canPassiveXp(now, data.lastPassiveXpTick)) {
            data.lastPassiveXpTick = now;
            OmniLogic.gainMastery(player,
                    com.omni.power.MasteryXp.PASSIVE_XP);
        }
    }

    private static void trackDoubleSneak(ServerPlayer player) {
        boolean sneaking = player.isShiftKeyDown();
        boolean was = WAS_SNEAKING.getOrDefault(
                player.getUUID(), false);
        WAS_SNEAKING.put(player.getUUID(), sneaking);
        long now = player.level().getGameTime();
        if (!sneaking && was) {
            // Sneak released: was it a short TAP (<=10 ticks)?
            long since = SNEAK_HELD_SINCE.getOrDefault(
                    player.getUUID(), -1L);
            if (since >= 0 && now - since <= 10) {
                LAST_SNEAK_TAP_END.put(player.getUUID(), now);
            }
            return;
        }
        if (!sneaking || was) return; // only sneak STARTS
        SNEAK_HELD_SINCE.put(player.getUUID(), now);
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
            return;
        }
        // Spectral Soul Sword toggle: double TAP (two short
        // sneak taps, second start within 0.6s of first start).
        // Spectral only - Warden pulse / Wood sneak casts /
        // Storm-Ember connection are other powers, no conflict.
        // Guards: not while using item, not right after a
        // sneak-cast ability (lastAbilityTick), hold != tap.
        boolean[] isSpectral = {false};
        boolean[] woodBuild = {false};
        long[] lastCast = {-1000};
        OmniCapability.get(player).ifPresent(d -> {
            isSpectral[0] = "spectral".equals(d.powerId);
            woodBuild[0] = "wood".equals(d.powerId)
                    && Math.floorMod(d.selectedSlot, 5) == 3
                    && d.masteryLevel("wood") >= 60;
            lastCast[0] = d.lastAbilityTick;
        });
        long lastTapEnd = LAST_SNEAK_TAP_END.getOrDefault(
                player.getUUID(), -1L);
        // HEARTWOOD Wood Build (v3.6.4): double-sneak tap-tap
        // ONLY (second start within 0.6s, first tap short)
        // cycles the structure piece. Owner tried it and it
        // did nothing at the old 0.4s window - widened, and
        // cast stays instant place (NO double-tap cast).
        // Guards mirror Soul Sword:
        // holding sneak never cycles (tap must be short),
        // and a sneak+cast placement just before (lastCast)
        // does not turn into a cycle. Spectral-only sword
        // toggle below cannot conflict (different power).
        if (woodBuild[0]
                && com.omni.power.DoubleSneak.isDouble(last, now,
                        com.omni.power.DoubleSneak.SWORD_WINDOW_TICKS)
                && lastTapEnd > last
                && now - lastCast[0] > 10
                && !player.isUsingItem()) {
            com.omni.power.WoodBuild.cyclePiece(player);
            LAST_SNEAK_START.put(player.getUUID(), -1L);
            LAST_SNEAK_TAP_END.put(player.getUUID(), -1L);
            return;
        }
        if (isSpectral[0]
                && com.omni.power.DoubleSneak.isDouble(last, now,
                        com.omni.power.DoubleSneak.SWORD_WINDOW_TICKS)
                && lastTapEnd > last
                && now - lastCast[0] > 10
                && !player.isUsingItem()) {
            com.omni.power.SpectralArsenal.toggleSword(player);
            LAST_SNEAK_START.put(player.getUUID(), -1L);
            LAST_SNEAK_TAP_END.put(player.getUUID(), -1L);
            return;
        }
        LAST_SNEAK_START.put(player.getUUID(), now);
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
                passiveXp(player, data);
            }
        });
    }

    /** Sneak+attack (left click) your own Wood Build piece
     *  dismantles it for a partial stamina refund. */
    @SubscribeEvent
    public static void leftClickBlock(
            PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isShiftKeyDown()) return;
        boolean[] wood = {false};
        OmniCapability.get(player)
                .ifPresent(d -> wood[0] = d.powerId.equals("wood"));
        if (!wood[0]) return;
        if (com.omni.power.WoodBuild.dismantle(player, event.getPos())) {
            event.setCanceled(true);
        }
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
                // Toggle: lit -> extinguish, unlit -> light.
                if (com.omni.power.EmberHeat.isFurnace(state)) {
                    if (!com.omni.power.EmberHeat
                            .extinguishFurnace(player, pos)) {
                        com.omni.power.EmberHeat.connect(player, pos);
                    }
                    handled = true;
                } else if (com.omni.power.EmberHeat
                        .isLightable(state)) {
                    handled = com.omni.power.EmberHeat
                            .toggleLight(player, pos);
                } else if (state.getBlock() instanceof
                        net.minecraft.world.level.block.TntBlock) {
                    com.omni.power.EmberHeat.igniteTnt(player, pos);
                    handled = true;
                } else {
                    // Aimed fire block in front of a solid block.
                    handled = com.omni.power.EmberHeat
                            .extinguishAimed(player);
                }
            }
            if (handled) {
                passiveXp(player, data);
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
            com.omni.power.ConnectionPassives.tickMelt();
            if (net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() != null) {
                com.omni.power.WardenForm.tick(
                        net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer());
            }
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            AdminLogic.unregister(player);
            com.omni.power.VoidGrab.release(player);
            com.omni.power.BoulderThrow.release(player);
            com.omni.power.WardenForm.cleanup(player);
            com.omni.power.BlinkMark.cleanup(player);
            com.omni.power.BlinkMark.clearMarksOn(player.getUUID());
            com.omni.power.StormCharge.clear(player);
            com.omni.power.EmberHeat.clear(player);
            com.omni.power.ThunderWeapon.cleanup(player);
            com.omni.power.WoodWhip.cleanup(player);
            com.omni.power.SpectralArsenal.cleanup(player);
            WAS_SNEAKING.remove(player.getUUID());
            LAST_SNEAK_START.remove(player.getUUID());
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
            com.omni.power.WardenForm.cleanup(player);
            com.omni.power.WardenForm.applyPending(player);
            com.omni.power.ThunderWeapon.cleanup(player);
            com.omni.power.WoodWhip.cleanup(player);
            com.omni.power.SpectralArsenal.cleanup(player);
            com.omni.power.ThunderWeapon.onReturn(player);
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

    /** Voidwalker Unseen: mobs can't acquire you in darkness. */
    @SubscribeEvent
    public static void changeTarget(
            net.minecraftforge.event.entity.living
                    .LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof ServerPlayer player
                && event.getEntity() instanceof
                        net.minecraft.world.entity.Mob mob) {
            boolean[] isVoid = {false};
            OmniCapability.get(player).ifPresent(data ->
                    isVoid[0] = data.powerId.equals("voidwalker"));
            if (isVoid[0] && com.omni.power.ConnectionPassives
                    .blocksTarget(mob, player)) {
                event.setNewTarget(null);
            }
        }
    }

    /** Temp blocks left by a restart restore on level load. */
    @SubscribeEvent
    public static void levelLoad(
            net.minecraftforge.event.level.LevelEvent.Load event) {
        if (event.getLevel() instanceof
                net.minecraft.server.level.ServerLevel level) {
            com.omni.power.TempBlocks.restoreAll(level);
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        OmniCommands.register(event.getDispatcher());
    }
}
