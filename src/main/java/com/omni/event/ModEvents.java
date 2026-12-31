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

    /** Pure: is the player looking into the Enderman's
     *  eyes (vanilla uses dot > 1 - 0.025/dist)? */
    public static boolean lookingAtEyes(double dot, double dist) {
        return dist > 0 && dot > 1.0 - 0.025 / dist;
    }

    /** UMBRA passive (dev44): looking an Enderman in the
     *  eyes never provokes it. Damage still does. */
    @SubscribeEvent
    public static void onEndermanTarget(
            net.minecraftforge.event.entity.living
                    .LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.world
                .entity.monster.EnderMan enderman)) return;
        if (!(event.getNewTarget() instanceof net.minecraft
                .server.level.ServerPlayer player)) return;
        boolean[] umbra = {false};
        OmniCapability.get(player).ifPresent(
                d -> umbra[0] = "voidwalker".equals(d.powerId));
        if (!umbra[0]) return;
        // Only cancel look-provocation, not damage revenge:
        // if the player just hurt it, let it fight back.
        if (enderman.getLastHurtByMob() == player
                && enderman.tickCount
                        - enderman.getLastHurtByMobTimestamp() < 100) {
            return;
        }
        var toEyes = enderman.getEyePosition()
                .subtract(player.getEyePosition());
        double dist = toEyes.length();
        double dot = dist > 0 ? player.getLookAngle()
                .dot(toEyes.normalize()) : 0;
        if (lookingAtEyes(dot, dist)) {
            event.setCanceled(true);
            enderman.setRemainingPersistentAngerTime(0);
            enderman.setPersistentAngerTarget(null);
        }
    }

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
            com.omni.power.StormFly.clearState(player);
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                // Suit ability cooldowns reset on logout/login even
                // though they ride the sync NBT (VisorHud).
                data.suitAbilityCooldownEnd.clear();
                // Heal channel never survives login (it only
                // rides NBT for the client bar); healUse
                // itself persists - relog is not a reset.
                data.healChanneling = false;
                data.healHeld = false;
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
            com.omni.power.armor.SuitLogic.onJoin(player);
            com.omni.power.ThunderWeapon.onReturn(player);
            // Stat points reconcile (dev26 migration: old
            // mastery saves get former milestone + ungated
            // level points once; harmless every login).
            OmniCapability.get(player).ifPresent(data -> {
                boolean migrating = !data.noMasteryMigration;
                int grant = OmniLogic.reconcileStatPoints(player, data);
                if (data.isAwakened()) data.starterPointsGranted = true;
                if (migrating && grant > 0) {
                    player.sendSystemMessage(net.minecraft.network.chat
                            .Component.literal("Stat update: +" + grant
                                    + " stat points. All abilities unlocked!")
                            .withStyle(net.minecraft.ChatFormatting.GOLD));
                }
                OmniLogic.sync(player);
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
                // Death resets suit ability cooldowns (they
                // only ride NBT for the client sync).
                data.suitAbilityCooldownEnd.clear();
                // Death ends the channel, not the usage:
                // healUse persists through the clone NBT.
                data.healChanneling = false;
                data.healHeld = false;
            });
            com.omni.power.VoidGrab.release(player);
            com.omni.power.BoulderThrow.release(player);
            com.omni.power.BlinkMark.cleanup(player);
            com.omni.power.BlinkMark.clearMarksOn(player.getUUID());
            com.omni.power.StormCharge.clear(player);
            com.omni.power.EmberHeat.clear(player);
            com.omni.power.ThunderWeapon.cleanup(player);
            com.omni.power.WoodWhip.cleanup(player);
            com.omni.power.armor.TwinCharge.cleanup(player);
            com.omni.power.armor.RepulsorHold.cleanup(player);
            com.omni.power.armor.ThunderStream.cleanup(player);
            com.omni.power.SpectralArsenal.cleanup(player);
            com.omni.power.StormFly.clearState(player);
            com.omni.power.WardenForm.applyPending(player);
            OmniLogic.observeLevel(player);
            OmniCapability.get(player).ifPresent(data -> {
                OmniLogic.applyHealthBonus(player, data);
                OmniLogic.applyPassives(player, data);
            });
            OmniLogic.sync(player);
            com.omni.power.armor.SuitPassives.cleanup(player);
            com.omni.power.armor.SuitLogic.onJoin(player);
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
                && (source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC)
                || source.is(net.minecraft.world.damagesource
                        .DamageTypes.INDIRECT_MAGIC))) {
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

    // ---------- ARCHEART Broken Armor snapshot ----------
    // LivingHurtEvent fires BEFORE armor absorption damages
    // the worn pieces; LivingDamageEvent fires after. So:
    // snapshot worn armor here, compare in awakeningRoll -
    // a metal piece present before and gone after broke on
    // this hit. One entry per unawakened player, overwritten
    // every hostile hurt, tick-checked, dropped on
    // death/logout. No per-tick scan anywhere.
    private record ArmorSnapshot(long tick,
            net.minecraft.world.item.ItemStack[] pieces) {}
    private static final java.util.Map<java.util.UUID,
            ArmorSnapshot> ARMOR_SNAPSHOTS =
            new java.util.HashMap<>();
    private static final net.minecraft.world.entity
            .EquipmentSlot[] ARMOR_SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD,
            net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS,
            net.minecraft.world.entity.EquipmentSlot.FEET};

    /** Real hostile hit: mob/player attacker (not self, not
     *  own tamed pet) or explosion. Cactus/fall/fire/lava/
     *  drowning/self-grind have no such attacker and never
     *  count - that is the Broken Armor anti-farm rule. */
    private static boolean isHostileHit(ServerPlayer player,
            net.minecraft.world.damagesource.DamageSource source) {
        if (source.is(net.minecraft.tags.DamageTypeTags
                .IS_EXPLOSION)) {
            return source.getEntity() != player;
        }
        Entity attacker = source.getEntity();
        if (attacker == null || attacker == player) return false;
        if (attacker instanceof
                net.minecraft.world.entity.TamableAnimal pet
                && pet.isOwnedBy(player)) {
            return false; // own pet cannot farm your awakening
        }
        return attacker instanceof net.minecraft.world.entity.Mob
                || attacker instanceof ServerPlayer;
    }

    private static void snapshotArmor(ServerPlayer player,
            net.minecraft.world.damagesource.DamageSource source) {
        if (player.isCreative() || player.isSpectator()) return;
        if (!isHostileHit(player, source)) return;
        boolean[] unawakened = {false};
        OmniCapability.get(player).ifPresent(data ->
                unawakened[0] = !data.isAwakened());
        if (!unawakened[0]) return;
        var pieces = new net.minecraft.world.item
                .ItemStack[ARMOR_SLOTS.length];
        boolean anyMetal = false;
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            pieces[i] = player.getItemBySlot(ARMOR_SLOTS[i]).copy();
            anyMetal |= isMetalArmor(pieces[i]);
        }
        if (anyMetal) {
            ARMOR_SNAPSHOTS.put(player.getUUID(),
                    new ArmorSnapshot(
                            player.level().getGameTime(), pieces));
        } else {
            ARMOR_SNAPSHOTS.remove(player.getUUID());
        }
    }

    private static boolean isMetalArmor(
            net.minecraft.world.item.ItemStack stack) {
        return !stack.isEmpty()
                && stack.getItem() instanceof
                        net.minecraft.world.item.ArmorItem armor
                && com.omni.power.Awakening
                        .isMetalArmorMaterial(
                                armor.getMaterial().getName());
    }

    /** Did a snapshot metal piece break on this hit? */
    private static boolean metalPieceBroke(ServerPlayer player,
                                           long now) {
        ArmorSnapshot snap = ARMOR_SNAPSHOTS.remove(
                player.getUUID());
        if (snap == null || snap.tick() != now) return false;
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            if (!isMetalArmor(snap.pieces()[i])) continue;
            var current = player.getItemBySlot(ARMOR_SLOTS[i]);
            // Broke = slot now empty (vanilla removes the
            // stack at 0 durability during absorption).
            if (current.isEmpty()) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        // Dev22: empty standing suit never destroyed by
        // thunder/fire meant to charge it.
        if (event.getEntity() instanceof net.minecraft.world
                .entity.decoration.ArmorStand stand
                && com.omni.item.SuitItem.readSuit(stand
                        .getItemBySlot(net.minecraft.world
                                .entity.EquipmentSlot.CHEST))
                        != null
                && (event.getSource().is(net.minecraft.world
                                .damagesource.DamageTypes
                                .LIGHTNING_BOLT)
                    || event.getSource().is(net.minecraft
                                .tags.DamageTypeTags.IS_FIRE))) {
            event.setCanceled(true);
            stand.clearFire();
            return;
        }
        // Worn suit: fire ignited by the charging strike
        // cannot eat suit HP right after a charge.
        if (event.getEntity() instanceof ServerPlayer wearer
                && event.getSource().is(net.minecraft.tags
                        .DamageTypeTags.IS_FIRE)) {
            boolean[] shield = {false};
            OmniCapability.get(wearer).ifPresent(data ->
                    shield[0] = data.isSuitWorn()
                            && wearer.level().getGameTime()
                                    - data.lastSuitChargeTick
                                    < 120);
            if (shield[0]) {
                event.setCanceled(true);
                wearer.clearFire();
                return;
            }
        }
        // Thunder charging first: a suited Battle player
        // absorbs lightning-bolt damage (TEMPEST bolt entity
        // or natural lightning) into the charge buffer and
        // takes no damage from that strike. SuitCharge
        // dedupes the ability's bonus magic hit after it.
        if (event.getEntity() instanceof ServerPlayer wearer
                && event.getSource().is(net.minecraft.world
                        .damagesource.DamageTypes.LIGHTNING_BOLT)) {
            Entity cause = event.getSource().getEntity();
            if (com.omni.power.armor.SuitCharge.absorbLightning(
                    cause instanceof ServerPlayer sp ? sp : null,
                    wearer,
                    com.omni.power.armor.SuitPowerMath
                            .LIGHTNING_CHARGE)) {
                event.setCanceled(true);
                if (wearer.isOnFire()) wearer.clearFire();
                return;
            }
        }
        // Broken Armor awakening: snapshot before absorption.
        if (event.getEntity() instanceof ServerPlayer victim) {
            snapshotArmor(victim, event.getSource());
        }
        // Elemental immunity: cancel before anything else.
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
                && (event.getSource().is(net.minecraft.world
                        .damagesource.DamageTypes.MAGIC)
                || event.getSource().is(net.minecraft.world
                        .damagesource.DamageTypes
                        .INDIRECT_MAGIC))) {
            OmniCapability.get(pvpVictim).ifPresent(d ->
                    d.lastPvpTick = pvpVictim.tickCount);
            float scaled = com.omni.OmniConfig.pvpDamage(
                    event.getAmount(), com.omni.OmniConfig.pvpScale());
            // Single-hit cap: 35% of target max HP (PvP).
            event.setAmount(Math.min(scaled,
                    pvpVictim.getMaxHealth() * 0.35f));
        }
        // Storm Fly: no fall damage while flying or in
        // the landing grace after an airborne end.
        if (event.getEntity() instanceof ServerPlayer stormFaller
                && event.getSource().is(
                        net.minecraft.world.damagesource.DamageTypes.FALL)) {
            boolean[] stormSafe = {false};
            OmniCapability.get(stormFaller).ifPresent(data ->
                    stormSafe[0] = com.omni.power.StormFlyMath
                            .fallDamageCancelled(data.stormFlying,
                                    stormFaller.level().getGameTime(),
                                    data.stormFallGraceEnd));
            if (stormSafe[0]) {
                event.setCanceled(true);
                return;
            }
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
        // Deep Ear passive (dev44): sonic halved for Warden.
        if (event.getEntity() instanceof ServerPlayer sonicVictim
                && event.getSource().is(
                        net.minecraft.world.damagesource.DamageTypes.SONIC_BOOM)) {
            String[] pid = {""};
            OmniCapability.get(sonicVictim).ifPresent(
                    d -> pid[0] = d.powerId);
            event.setAmount(com.omni.power.WardenForm
                    .sonicPassiveDamage(event.getAmount(), pid[0]));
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
        // dev61: Warden form attack-button fist (wiki 30).
        com.omni.power.WardenForm.attackPunch(event);
        // Attacking breaks Shadow Veil.
        if (event.getSource().getEntity() instanceof ServerPlayer atk
                && event.getEntity() != atk) {
            com.omni.power.ConnectionPassives.breakVeil(atk,
                    "Shadow Veil broken - you attacked!");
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
        // Suit damage split FIRST (dev12): a worn suit
        // absorbs 70% of the hit into its persistent HP
        // (fall/fire/void 50%), the player takes the rest.
        // Suit HP at 0 or a lethal player share triggers
        // the destruction rule (totem first) exactly once,
        // before any awakening roll, so a suited player
        // never awakens off the hit their suit ate.
        // Internal damage (starve/dry/drown/kill) and
        // self-inflicted hits never split; void splits but
        // bypasses the death-save (SuitWorkshop).
        if (!source.is(net.minecraft.world.damagesource.DamageTypes.STARVE)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.DRY_OUT)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.DROWN)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)
                && source.getEntity() != player) {
            float[] playerShare = {event.getAmount()};
            boolean[] worn = {false};
            OmniCapability.get(player).ifPresent(data -> {
                // Worn locked suit at ANY condition: a suit
                // already at 0% must still reach the split
                // so destruction runs, not slip past the
                // hp>0 cast gate (DEFECT2).
                worn[0] = com.omni.power.armor.SuitWorkshop
                        .hasWornLockedSuit(data);
                if (worn[0]) {
                    playerShare[0] = com.omni.power.armor
                            .SuitWorkshop.applyDamageSplit(
                                    player, data, source,
                                    event.getAmount());
                }
            });
            if (worn[0]) {
                event.setAmount(playerShare[0]);
                if (playerShare[0] <= 0f) return; // suit ate it
            }
        }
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
            // ARCHEART Broken Armor first: metal piece broke
            // on this hostile hit + at/below half health.
            // Consumes the roll either way (success or silent
            // fail) so one hit never rolls twice.
            if (brokenArmorRoll(player, data, event, source,
                    after, now)) {
                return;
            }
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
     * ARCHEART Broken Armor roll. @return true if the roll
     * happened (success OR silent failure) and the generic
     * near-death roll must not also fire on this hit.
     * Failure sends NOTHING - no message/sound/particles/
     * packet, exactly like every awakening failure.
     */
    private static boolean brokenArmorRoll(ServerPlayer player,
            OmniData data,
            net.minecraftforge.event.entity.living
                    .LivingDamageEvent event,
            net.minecraft.world.damagesource.DamageSource source,
            float healthAfter, long now) {
        boolean broke = metalPieceBroke(player, now);
        boolean disabled = AdminSettings.get(player)
                .disabledPowers().contains("archeart");
        if (!com.omni.power.Awakening.brokenArmorShouldRoll(
                data.isAwakened(), disabled,
                isHostileHit(player, source), broke,
                healthAfter, player.getMaxHealth(), now,
                data.awakeningCooldownEnd)) {
            return false; // not eligible: generic roll may run
        }
        data.awakeningCooldownEnd = now
                + com.omni.OmniConfig.awakeningCooldownTicks();
        double chance = com.omni.power.Awakening
                .chanceForAttempt(data.awakeningAttempts);
        boolean success = data.awakeningForceNext
                || player.level().random.nextDouble() < chance;
        data.awakeningForceNext = false;
        if (!success) {
            data.awakeningAttempts++;
            return true; // SILENCE. That is the design.
        }
        var power = Powers.byId("archeart");
        if (power == null) {
            data.awakeningAttempts++;
            return true; // SILENCE, same as a failed roll.
        }
        // Survive the hit that broke your armor: cap lethal
        // damage, awaken() heals to half + protection, and
        // grantPower reforges the starter MODEL 10 suit
        // (empty slots, 16 dust) + Workshop unlock.
        float before = player.getHealth();
        if (healthAfter <= 0) {
            event.setAmount(Math.max(0f, before - 1f));
        }
        OmniLogic.awaken(player, power);
        // Dev47: no chat/keybinding text - screen shows
        // only ARCHEART (OmniLogic.revealPower).
        return true;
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

    /** Kills give character XP + heal quest. */
    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dead) {
            ARMOR_SNAPSHOTS.remove(dead.getUUID());
            com.omni.power.VoidGrab.release(dead);
            com.omni.power.StormCharge.clear(dead);
            com.omni.power.EmberHeat.clear(dead);
            com.omni.power.BoulderThrow.release(dead);
            com.omni.power.WardenForm.cleanup(dead);
            com.omni.power.BlinkMark.cleanup(dead);
            com.omni.power.ThunderWeapon.cleanup(dead);
            com.omni.power.WoodWhip.cleanup(dead);
            com.omni.power.SpectralArsenal.cleanup(dead);
            com.omni.power.StormFly.cleanup(dead);
            com.omni.power.armor.TwinCharge.cleanup(dead);
            com.omni.power.armor.RepulsorHold.cleanup(dead);
            com.omni.power.armor.ThunderStream.cleanup(dead);
            com.omni.power.WoodBuild.forget(dead);
            OmniCapability.get(dead).ifPresent(d -> {
                d.healChanneling = false;
                d.healHeld = false;
            });
            com.omni.power.armor.SuitPassives.cleanup(dead);
        }
        // A marked mob/player died: marks on it are gone.
        com.omni.power.BlinkMark.clearMarksOn(event.getEntity().getUUID());
        Entity killer = event.getSource().getEntity();
        if (killer instanceof ServerPlayer player && event.getEntity() != player) {
            OmniLogic.gainCharXp(player, 15);
            // Boss kill: +1 respec token (stat points come
            // from level distribution, 110 total).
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
                                com.omni.registry.ModSounds.POWER_LEVELUP.get(), 0.85f, 1.15f);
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
        // Broken-suit sweep FIRST (DEFECT2): condition at
        // 0% by any path destroys the suit this tick -
        // removed, lock/mirror cleared, Normal at half HP
        // if worn, all syncs - before passives/flight/HUD
        // can present it worn for another tick. No B press.
        com.omni.power.armor.SuitWorkshop
                .destroyBrokenSuit(player);
        trackDoubleSneak(player);
        com.omni.power.armor.SuitWorkshop.tickRecall(player);
        com.omni.power.armor.SuitPassives.tick(player);
        com.omni.power.StormFly.tick(player);
        com.omni.power.WoodWhip.tick(player);
        com.omni.power.armor.TwinCharge.tick(player);
        com.omni.power.armor.RepulsorHold.tick(player);
        com.omni.power.armor.ThunderStream.tick(player);
        com.omni.power.SpectralArsenal.tick(player);
        com.omni.power.ThunderWeapon.tick(player);
        OmniCapability.get(player).ifPresent(data -> {
            OmniLogic.healChannelTick(player, data);
            // HP stat passive recovery (in-combat 50%).
            if (data.statHp > 0 && player.isAlive()
                    && player.getHealth() < player.getMaxHealth()) {
                boolean combat = player.tickCount
                        - player.getLastHurtByMobTimestamp() < 100
                        || player.tickCount - data.lastPvpTick < 100;
                player.heal(data.hpRegenPerSecond() / 20f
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
            int tier = OmniData.FULL_TIER;
            float max = data.maxStamina();
            if (data.stamina != max) {
                // Storm Fly drain is exact: regen pauses
                // while flying (drain rates in StormFlyMath).
                if (!data.healChanneling && !data.stormFlying) data.stamina = OmniData.regenTick(data.stamina, max,
                        data.effectiveRegenPerSecond());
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
                    com.omni.power.TempestCharge.tick(player);
                } else {
                    com.omni.power.TempestCharge.clear(player);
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
                        .forestHealPerCheck(OmniData.FULL_TIER));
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
            // WINTERFALL cannot freeze at all: clear freeze
            // ticks EVERY tick so powder snow never builds
            // the freeze overlay/slow/damage.
            if (data.powerId.equals("frost")
                    && player.getTicksFrozen() > 0) {
                player.setTicksFrozen(0);
            }
            if (data.powerId.equals("frost")
                    && (player.tickCount + player.getId()) % 2 == 0) {
                com.omni.power.ConnectionPassives.frostTick(player);
            }
            if (data.powerId.equals("voidwalker")
                    && (player.tickCount + player.getId()) % 10 == 0) {
                com.omni.power.ConnectionPassives.voidTick(player);
                com.omni.power.ConnectionPassives.veilTick(player);
            }
            // Dev66 PYREHEART aim+sneak extinguish (only way).
            if (data.powerId.equals("emberheart")
                    && player.isShiftKeyDown()
                    && (player.tickCount % 4 == 0)) {
                com.omni.power.EmberHeat
                        .aimSneakExtinguish(player);
            }
            // Hand-cook flame visual while holding use.
            if (data.powerId.equals("emberheart")
                    && player.isUsingItem()
                    && com.omni.power.EmberCook.isCookable(
                            player.getUseItem())
                    && (player.tickCount % 2 == 0)) {
                com.omni.power.EmberCook.cookParticles(player);
            }
            // Refresh passive effects once a second.
            if ((player.tickCount + player.getId()) % 20 == 0) OmniLogic.applyPassives(player, data);
            // No constant aura particles (laggy, removed
            // on purpose). Capstone = damage + title only.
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
    private static final java.util.Map<String, Long>
            LAST_INTERACT = new java.util.HashMap<>();

    private static void trackDoubleSneak(ServerPlayer player) {
        boolean sneaking = player.isShiftKeyDown();
        boolean was = WAS_SNEAKING.getOrDefault(
                player.getUUID(), false);
        WAS_SNEAKING.put(player.getUUID(), sneaking);
        // Suit flight: Sneak is descend/land, so descend
        // taps must never complete a double-sneak (Soul
        // Sword / Wood Build / connection stop - a suit can
        // be worn by any Main Power). Clear the tap history
        // too, so a tap just before touchdown cannot pair
        // with one just after landing.
        boolean[] suitFlying = {false};
        OmniCapability.get(player).ifPresent(
                d -> suitFlying[0] = (d.suitFlying
                        && d.canUseSuitAbilities())
                        || d.stormFlying);
        if (suitFlying[0]) {
            LAST_SNEAK_START.put(player.getUUID(), -1L);
            LAST_SNEAK_TAP_END.put(player.getUUID(), -1L);
            SNEAK_HELD_SINCE.put(player.getUUID(), -1L);
            return;
        }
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
        // TEMPEST double-sneak = electric charge toggle
        // ON/OFF same gesture (dev44). Takes priority over
        // the old connection-stop for TEMPEST.
        boolean[] isTempest = {false};
        boolean[] isTitan = {false};
        long[] lastCastEarly = {-1000};
        OmniCapability.get(player).ifPresent(d -> {
            isTempest[0] = "stormborn".equals(d.powerId);
            isTitan[0] = "stonefist".equals(d.powerId);
            lastCastEarly[0] = d.lastAbilityTick;
        });
        // dev58 ECC hunt: Titan/Tempest/connection branches
        // lacked the tap+cast guards Spectral/Wood have -
        // sneak-tap then sneak+jump/cast double-fired.
        long tapEndEarly = LAST_SNEAK_TAP_END.getOrDefault(
                player.getUUID(), -1L);
        boolean tapGuard = tapEndEarly > last
                && now - lastCastEarly[0] > 10
                && !player.isUsingItem();
        // TITANFIST double-sneak = earthbender path.
        if (isTitan[0] && tapGuard
                && com.omni.power.DoubleSneak
                .isDouble(last, now)) {
            com.omni.power.EarthPath.open(player);
            LAST_SNEAK_START.put(player.getUUID(), -1L);
            LAST_SNEAK_TAP_END.put(player.getUUID(), -1L);
            return;
        }
        if (connected && tapGuard
                && !com.omni.power.TempestCharge.isOn(player)
                && com.omni.power.DoubleSneak
                .isDouble(last, now)) {
            com.omni.power.StormCharge.disconnect(player);
            com.omni.power.EmberHeat.disconnect(player);
            LAST_SNEAK_START.put(player.getUUID(), -1L);
            LAST_SNEAK_TAP_END.put(player.getUUID(), -1L);
            return;
        }
        if (isTempest[0] && tapGuard
                && com.omni.power.DoubleSneak
                .isDouble(last, now)) {
            com.omni.power.TempestCharge.toggle(player);
            LAST_SNEAK_START.put(player.getUUID(), -1L);
            LAST_SNEAK_TAP_END.put(player.getUUID(), -1L);
            return;
        }
        if (connected && tapGuard
                && com.omni.power.DoubleSneak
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
                    ;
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
            // Suit worn: sneak+jump is the faceplate
            // gesture (shared-suit Stonefist included),
            // never earth-sink at the same time.
            if (data.powerId.equals("stonefist")
                    && !data.suitFlying
                    && !data.canUseSuitAbilities()) {
                com.omni.power.EarthSink.trySink(player, data);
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

    // dev58 ECC hunt: Boulder/Spectral packet inputs
    // doubled with vanilla melee/use (both landed).
    @SubscribeEvent
    public static void cancelVanillaDoubleAttack(
            net.minecraftforge.event.entity.player
                    .AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && (com.omni.power.BoulderThrow.isHolding(player)
                || com.omni.power.SpectralArsenal
                        .hasActiveWeapon(player))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void cancelVanillaDoubleUse(
            PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player
                && com.omni.power.SpectralArsenal
                        .hasActiveWeapon(player)) {
            event.setCanceled(true);
            event.setCancellationResult(
                    net.minecraft.world.InteractionResult.SUCCESS);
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
        // dev58 ECC hunt: holding sneak+right-click
        // re-sends use every ~4t - campfire/furnace
        // toggled 5x/s. Same pos inside 10t = repeat.
        long nowTick = player.level().getGameTime();
        String key = player.getUUID() + "@" + pos.asLong();
        if (nowTick - LAST_INTERACT.getOrDefault(key, -9999L)
                < 10) {
            event.setCanceled(true);
            return;
        }
        LAST_INTERACT.put(key, nowTick);
        var state = player.level().getBlockState(pos);
        OmniCapability.get(player).ifPresent(data -> {
            boolean handled = false;
            if (data.powerId.equals("stormborn")
                    && com.omni.power.StormCharge
                            .isPowerable(state)) {
                com.omni.power.StormCharge.connect(player, pos);
                handled = true;
            } else if (data.powerId.equals("emberheart")) {
                // Dev66: sneak+right-click only lights /
                // connects. Extinguish = aim + sneak only.
                if (com.omni.power.EmberHeat.isFurnace(state)) {
                    com.omni.power.EmberHeat.connect(player, pos);
                    handled = true;
                } else if (com.omni.power.EmberHeat
                        .isLightable(state)) {
                    handled = com.omni.power.EmberHeat
                            .toggleLight(player, pos);
                } else if (state.getBlock() instanceof
                        net.minecraft.world.level.block.TntBlock) {
                    com.omni.power.EmberHeat.igniteTnt(player, pos);
                    handled = true;
                } else if (state.ignitedByLava()
                        || state.isFlammable(player.level(), pos,
                                net.minecraft.core.Direction.UP)
                        || state.isFlammable(player.level(), pos,
                                net.minecraft.core.Direction.NORTH)) {
                    // dev44: sneak+right-click a flammable
                    // block ignites it safely (EmberFire
                    // gates: mobGriefing/config/spawn, no
                    // containers, capped real fire).
                    handled = player.level()
                            instanceof net.minecraft.server.level.ServerLevel sl
                            && com.omni.power.EmberFire.igniteAimed(
                                    sl, player, pos.getCenter(), null);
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

    /** PYREHEART hand-cook (dev44): hold raw food +
     *  hold right-click 1s cooks one in hand, even at
     *  full hunger. Intercept before vanilla eating. */
    @SubscribeEvent
    public static void rightClickItem(
            PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getHand()
                != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (!com.omni.power.EmberCook.canCook(
                player, player.getMainHandItem())) return;
        event.setCanceled(true);
        event.setCancellationResult(
                net.minecraft.world.InteractionResult.CONSUME);
        player.startUsingItem(
                net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    @SubscribeEvent
    public static void useItemStart(
            net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Start event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (com.omni.power.EmberCook.canCook(player, event.getItem())) {
            event.setDuration(com.omni.power.EmberCook.COOK_TICKS);
        }
    }

    @SubscribeEvent
    public static void useItemFinish(
            net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!com.omni.power.EmberCook.canCook(player, event.getItem())) return;
        // Cook, don't eat: exactly 1 raw -> 1 cooked.
        event.setResultStack(com.omni.power.EmberCook
                .finishCook(player, event.getItem()));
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
            ARMOR_SNAPSHOTS.remove(player.getUUID());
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
            com.omni.power.armor.TwinCharge.cleanup(player);
            com.omni.power.armor.RepulsorHold.cleanup(player);
            com.omni.power.armor.ThunderStream.cleanup(player);
            com.omni.power.SpectralArsenal.cleanup(player);
            com.omni.power.StormFly.cleanup(player);
            // Built suit keeps the Power spent while worn.
            OmniCapability.get(player).ifPresent(data -> {
                com.omni.power.armor.SuitWorkshop
                        .storeWorn(data);
                // Logout resets suit ability cooldowns: cleared
                // before the capability is saved.
                data.suitAbilityCooldownEnd.clear();
                data.healChanneling = false;
                data.healHeld = false;
            });
            com.omni.power.armor.SuitPassives.cleanup(player);
            WAS_SNEAKING.remove(player.getUUID());
            LAST_SNEAK_START.remove(player.getUUID());
            SNEAK_HELD_SINCE.remove(player.getUUID());
            LAST_SNEAK_TAP_END.remove(player.getUUID());
            com.omni.power.WoodBuild.forget(player);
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
            com.omni.power.armor.TwinCharge.cleanup(player);
            com.omni.power.armor.RepulsorHold.cleanup(player);
            com.omni.power.armor.ThunderStream.cleanup(player);
            com.omni.power.WoodBuild.forget(player);
            OmniCapability.get(player).ifPresent(d -> {
                d.healChanneling = false;
                d.healHeld = false;
            });
            com.omni.power.WardenForm.applyPending(player);
            com.omni.power.ThunderWeapon.cleanup(player);
            com.omni.power.WoodWhip.cleanup(player);
            com.omni.power.SpectralArsenal.cleanup(player);
            com.omni.power.StormFly.cleanup(player);
            com.omni.power.ThunderWeapon.onReturn(player);
            com.omni.power.armor.SuitLogic.onJoin(player);
        }
    }

    /** New viewer starts tracking a player: send their form state. */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer owner
                && event.getEntity() instanceof ServerPlayer viewer) {
            com.omni.power.WardenForm.sendFormTo(owner, viewer);
            com.omni.power.armor.SuitLogic.sendSuitTo(owner, viewer);
            com.omni.power.StormFly.sendTo(owner, viewer);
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

    /** Armor stand suit display (dev8) + Leave Suit
     *  re-enter (dev15/21): right-click stand with a suit
     *  item places the display copy (possess + lock for a
     *  real item); sneak + EMPTY main hand enters a real
     *  left suit (anyone) or takes a display copy off.
     *  Every other click on a suit stand is handled too
     *  (SuitWorkshop.standAction BLOCK) and cancelled
     *  here, so vanilla armor-stand equip/swap can never
     *  take/swap the suit item off the stand. */
    @SubscribeEvent
    public static void interactEntity(
            // ArmorStand.interactAt fires EntityInteractSpecific
            // (a SIBLING of EntityInteract, not a subclass -
            // dev8 proof found the stand handler never fired).
            PlayerInteractEvent.EntityInteractSpecific event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(event.getTarget() instanceof
                net.minecraft.world.entity.decoration.ArmorStand
                        stand)) {
            return;
        }
        // Main hand only: the offhand event right after a
        // sneak-place would otherwise take the copy back off.
        if (event.getHand()
                != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        var held = player.getItemInHand(event.getHand());
        if (com.omni.power.armor.SuitWorkshop
                .handleStandInteract(player, stand, held)) {
            event.setCanceled(true);
            event.setCancellationResult(
                    net.minecraft.world.InteractionResult.SUCCESS);
        }
    }

    /** Dev34 audit: Leave-Suit stands are spawned free by
     *  the mod, so breaking one must not drop a vanilla
     *  armor-stand item (infinite stand farm). The suit
     *  item itself still drops. */
    @SubscribeEvent
    public static void suitStandDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof
                net.minecraft.world.entity.decoration.ArmorStand
                        stand)) {
            return;
        }
        var chest = stand.getItemBySlot(
                net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (com.omni.item.SuitItem.readSuit(chest) == null
                || com.omni.item.SuitItem.isDisplayCopy(chest)) {
            return;
        }
        event.getDrops().removeIf(drop -> drop.getItem()
                .is(net.minecraft.world.item.Items.ARMOR_STAND));
    }

    /** Lightning near an armor-stand suit charges it (dev8).
     *  Bolt joins are rare; SuitCharge scans stands nearby. */
    @SubscribeEvent
    public static void entityJoin(
            net.minecraftforge.event.entity.EntityJoinLevelEvent
                    event) {
        // Dev22 migration: left suits from older builds
        // become invisible stands (suit layer only).
        if (event.getEntity() instanceof
                net.minecraft.world.entity.decoration.ArmorStand stand
                && !event.getLevel().isClientSide()) {
            var chest = stand.getItemBySlot(
                    net.minecraft.world.entity.EquipmentSlot.CHEST);
            if (com.omni.item.SuitItem.readSuit(chest) != null
                    && !com.omni.item.SuitItem.isDisplayCopy(chest)) {
                stand.setInvisible(true);
                stand.setNoBasePlate(true);
                stand.setShowArms(false);
            }
        }
        if (event.getEntity() instanceof
                net.minecraft.world.entity.LightningBolt bolt
                && event.getLevel() instanceof ServerLevel level) {
            com.omni.power.armor.SuitCharge.onLightningBolt(
                    level, bolt);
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
