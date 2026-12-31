package com.omni.event;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.CastAnimPacket;
import com.omni.network.SyncDataPacket;
import com.omni.power.Ability;
import com.omni.power.CastType;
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
import net.minecraft.world.phys.Vec3;

/** All server-side gameplay rules in one place. */
public final class OmniLogic {
    private static final UUID HEALTH_MODIFIER =
            UUID.fromString("a1b2c3d4-1111-4222-8333-444455556666");

    private OmniLogic() {}

    /** Stamina paid for the cast currently executing (refund on whiff). */
    public static float lastPaidCost = 0f;

    /** Per-move identity signature (dev12): element timbre
     *  x slot contour, low under the move's own effect
     *  sound. Pitch marks the phase: 1.0 cast, >1 recall/
     *  throw, <1 cancel/collapse. */
    private static void moveSound(ServerPlayer player,
                                  String powerId, int slot,
                                  float pitch) {
        // Thunder abilities: vanilla thunder only, no
        // added custom SFX layer (dev24).
        if ("stormborn".equals(powerId)) return;
        var sound = ModSounds.move(powerId, slot);
        if (sound != null) {
            AbilityUtil.sound(player, sound,
                    slot == 4 ? 0.50f : 0.34f, pitch);
        }
    }

    public static void sync(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data ->
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new SyncDataPacket(data.serializeNBT())));
    }

    /** Dev48: grant/awakening plays that power's unique
     *  cinematic notification on the unlocking player's
     *  screen only. No chat, no broadcast. */
    private static void revealPower(ServerPlayer player,
                                    Power power) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new com.omni.network.PowerRevealPacket(
                        power.id()));
    }

    /**
     * End everything the OLD Main Power has running, before
     * a switch (dev12 fix: switching ARCHEART -> HEARTWOOD
     * changed powerId + synced, but the worn suit kept
     * covering the HUD/visor/flight because isSuitWorn
     * never looked at powerId and grantPower never folded
     * it - same class of bug for every form/entity).
     * Suit folds + stows (unless the new power IS
     * ARCHEART), Warden form reverts, Spectral entities,
     * Wood whip/domain, grabs, connections and passive
     * effects all end. Battle mode itself is KEPT, so the
     * new power's moves show immediately. Same-power
     * re-grant never reaches here (nothing to clean).
     */
    private static void cleanupForPowerSwitch(
            ServerPlayer player, String newPowerId) {
        clearPassives(player);
        com.omni.power.VoidGrab.release(player);
        com.omni.power.BoulderThrow.release(player);
        com.omni.power.WardenForm.cleanupForPowerSwitch(player);
        com.omni.power.BlinkMark.cleanup(player);
        com.omni.power.WoodWhip.cleanup(player);
        com.omni.power.impl.WoodPower.endDomain(player);
        com.omni.power.StormCharge.clear(player);
        com.omni.power.StormFly.cleanup(player);
        com.omni.power.EmberHeat.clear(player);
        com.omni.power.SpectralArsenal.cleanup(player);
        com.omni.power.ThunderWeapon.cleanup(player);
        com.omni.power.armor.TwinCharge.cleanup(player);
        com.omni.power.armor.RepulsorHold.cleanup(player);
        com.omni.power.armor.ThunderStream.cleanup(player);
        com.omni.power.WoodBuild.forget(player);
        // Owed thrown weapon flies straight back (v3.5.1):
        // power change must not strand it in PENDING.
        com.omni.power.ThunderWeapon.onReturn(player);
        if (!"archeart".equals(newPowerId)) {
            com.omni.power.armor.SuitLogic
                    .foldForPowerSwitch(player);
        }
        OmniCapability.get(player).ifPresent(data -> {
            data.healChanneling = false;
            data.healHeld = false;
            data.healOverTimeLeft = 0f;
            data.healOverTimeTicks = 0;
            data.castLockoutEnd = 0;
        });
    }

    /**
     * Set the player's MAIN power with fanfare. Used by
     * admin /omni power set (override: any power -> any
     * power, effective immediately - old form/entities/
     * suit fold away, Battle stays, HUD/moves/passives
     * are the new power's, all unlocked
     * immediately, stats preserved) and by rare Awakening (v2.8.0, see
     * awaken()). Bare-hand casting.
     * @return true if this was a NEW main power for the player.
     */
    public static boolean grantPower(ServerPlayer player, Power power, boolean fanfare) {
        String[] oldId = {""};
        OmniCapability.get(player).ifPresent(
                data -> oldId[0] = data.powerId);
        boolean changed = !power.id().equals(oldId[0]);
        if (changed) {
            cleanupForPowerSwitch(player, power.id());
        } else {
            clearPassives(player);
        }
        boolean[] isNew = {false};
        OmniCapability.get(player).ifPresent(data -> {
            isNew[0] = data.adminSetPower(power.id());
            data.awakeningAttempts = 0;
            data.awakeningCooldownEnd = 0;
            data.awakeningForceNext = false;
            data.selectedSlot = 0;
            if (!data.starterPointsGranted) {
                data.starterPointsGranted = true;
                data.statPoints += 12; // awakening points (dev26: incl. former milestones)
            }
            data.buildPiece = 0; // Wood Build starts on Block
            java.util.Arrays.fill(data.abilityCooldownEnd, 0);
            data.stamina = data.maxStamina();
            if (fanfare) {
                // Dev47: screen-only power name, zero chat.
                revealPower(player, power);
                AbilityUtil.particles(player, ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1, player.getZ(), 120, 0.8);
                AbilityUtil.sound(player, ModSounds.POWER_AWAKEN.get(), 0.9f, 1.0f);
                AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 1.4f);
            }
            // Max HP follows the new power (and
            // Warden form ending): clamp, never free-heal.
            applyHealthBonus(player, data);
            applyPassives(player, data);
            sync(player);
        });
        if (power.id().equals("archeart")) {
            // Workshop unlock + suit un-stow/re-assemble (or
            // starter MODEL 10 if suitless). syncAll inside
            // sends SyncData + SuitSync + Workshop list.
            com.omni.power.armor.SuitLogic
                    .grantStarterSuit(player);
        } else {
            // Viewers + self: suit view now (fold clip when
            // it was worn, design id kept, worn=false).
            com.omni.power.armor.SuitLogic.syncSuit(player);
        }
        // Switching TO THE WARDEN in Battle transforms now,
        // same as pressing B into Battle as Warden.
        if (changed && power.id().equals("warden")) {
            OmniCapability.get(player).ifPresent(data -> {
                if (data.battleMode && !data.wardenForm) {
                    com.omni.power.WardenForm
                            .onModeToggle(player, data, true);
                }
            });
        }
        return isNew[0];
    }

    /**
     * AWAKENING success (v2.8.0): the rare near-death roll hit.
     * Loud and epic - this is the moment the whole server hears
     * about. Grants the Main Power forever, heals to half, brief
     * Resistance + Slow Falling so the player does not instantly
     * die to the thing that nearly killed them.
     * (Failure never reaches here: it is total silence in
     * ModEvents - no message, sound, particles or packet.)
     */
    public static void awaken(ServerPlayer player, Power power) {
        grantPower(player, power, false);
        // Safety: half HP + brief protection.
        if (player.getHealth() < player.getMaxHealth() / 2f) {
            player.setHealth(player.getMaxHealth() / 2f);
        }
        player.addEffect(new MobEffectInstance(
                MobEffects.DAMAGE_RESISTANCE, 100, 1, false, false));
        player.addEffect(new MobEffectInstance(
                MobEffects.SLOW_FALLING, 200, 0, false, false));
        player.clearFire();
        // Burst in the power's colour: column spiral + ring + flash.
        if (player.level() instanceof net.minecraft.server.level.ServerLevel level) {
            var pos = player.position();
            com.omni.power.Fx.burst(level,
                    com.omni.power.Fx.dust(power.color(), 1.8f),
                    pos.add(0, 1.0, 0), 90, 0.7, 0.16);
            com.omni.power.Fx.spiral(level,
                    com.omni.power.Fx.dust(power.color(), 1.5f),
                    pos, 0.9, 2.6, 14, 1);
            com.omni.power.Fx.expandingRing(level,
                    com.omni.power.Fx.dust(power.color(), 1.6f),
                    pos.add(0, 0.25, 0), 0.4, 3.2, 8, 1);
            com.omni.power.Fx.flash(level, pos.add(0, 1.2, 0),
                    power.color(), 6);
            com.omni.power.Fx.shake(player, 0.9f, 4f, 14);
        }
        AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0f, 0.8f);
        AbilityUtil.sound(player, ModSounds.POWER_AWAKEN.get(), 0.9f, 1.0f);
        AbilityUtil.sound(player, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.5f);
        // Dev47 owner: ONLY the power name on screen.
        // No AWAKENED title, no chat declaration, no
        // keybinding text, no server broadcast.
        revealPower(player, power);
        sync(player);
    }

    /** Refund the just-paid cast cost (ability failed to
     *  activate: no target / blocked / dormant). Stamina is
     *  ONLY kept when the ability actually fires. */
    public static void refundLastCost(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina = OmniData.refundedStamina(
                    d.stamina, d.maxStamina(), lastPaidCost);
            sync(player);
        });
    }

    public static void useSelectedAbility(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            // Cast lockout (v3.3.0 bug fix): holding the cast
            // key must never recast while the animation /
            // active ability runs. Blocked recasts are silent
            // and deduct NO stamina. Client is edge-triggered
            // too; this is the server guarantee.
            long nowTick = player.level().getGameTime();
            // dev24 audit: emerge is ALWAYS free - never
            // trapped underground by cooldown/stamina/Battle
            // gate/form drain. Slot 3 cast while diving.
            if (data.powerId.equals("warden")
                    && Math.floorMod(data.selectedSlot, 5) == 2
                    && nowTick >= data.castLockoutEnd
                    && com.omni.power.WardenForm.isDiving(player)) {
                com.omni.power.WardenForm.emerge(player, false);
                data.castLockoutEnd = nowTick + 6;
                sync(player);
                return;
            }
            // Admin panel cooldown toggle (v3.6.5): FALSE =
            // every ability cooldown is 0 (stamina still limits).
            boolean cooldownsOn = AdminSettings.cooldownsOn(player);
            // Giant Tree recast: collapse domain early (free,
            // ult cooldown from first cast keeps running).
            if (data.powerId.equals("wood")
                    && Math.floorMod(data.selectedSlot, 5) == 4
                    && nowTick >= data.castLockoutEnd
                    && com.omni.power.impl.WoodPower.hasDomain(player)) {
                com.omni.power.impl.WoodPower.collapse(player);
                moveSound(player, "wood", 4, 0.75f);
                data.castLockoutEnd = nowTick + 6;
                sync(player);
                return;
            }
            if (nowTick < data.castLockoutEnd) return;
            data.lastCastTick = nowTick;
            // ARCHEART: slots 1-3 are the fixed universal
            // suit abilities. Route straight to
            // SuitAbilities: no stamina (suit Power pays),
            // no unlock gate, no generic CastAnimPacket
            // (SuitCastAnimPacket plays the suit pose),
            // slots 4-5 are per-suit exclusives. Battle + worn
            // suit is the form; Normal cannot cast.
            if (data.powerId.equals("archeart")) {
                int slot = Math.floorMod(data.selectedSlot, 5);
                // Destroyed/unlocked suit: abilities stay
                // unavailable until another suit is locked,
                // in Normal AND Battle (no "press B" loop
                // back into a suit that no longer exists).
                if (!data.hasLiveLockedSuit()) {
                    player.displayClientMessage(Component.literal(
                            "No suit locked in - lock another "
                                    + "suit in the Workshop (K)")
                            .withStyle(ChatFormatting.YELLOW),
                            true);
                    return;
                }
                if (!data.battleMode) {
                    player.displayClientMessage(Component.literal(
                            "⚔ Enter Battle Mode (your Battle key) "
                                    + "to wear your suit")
                            .withStyle(ChatFormatting.RED), true);
                    return;
                }
                var result = com.omni.power.armor.SuitAbilities
                        .cast(player, slot);
                // QA dev12: lockout + lastAbilityTick only on a
                // cast that actually fired. An empty slot (or a
                // cooldown/Power refusal) is a no-op and must
                // not lock the player out of switching slot and
                // casting straight away - same rule as the
                // generic path's early returns below.
                if (result == com.omni.power.armor.SuitAbilities
                        .Result.CAST) {
                    data.lastAbilityTick = nowTick;
                    data.castLockoutEnd = nowTick + 8;
                }
                switch (result) {
                    case CAST, CHARGING, EMPTY_SLOT -> { /* silent */ }
                    case NOT_WORN -> player.displayClientMessage(
                            Component.literal(
                                    "No suit locked in - build one "
                                            + "in the Workshop (K)")
                                    .withStyle(ChatFormatting.YELLOW),
                            true);
                    case ON_COOLDOWN -> player.displayClientMessage(
                            Component.literal("⏳ Ability recharging")
                                    .withStyle(ChatFormatting.YELLOW),
                            true);
                    case NOT_ENOUGH_POWER ->
                            player.displayClientMessage(
                                    Component.literal(
                                            data.isSuitDead()
                                                    ? "POWER EMPTY - reload "
                                                            + "redstone or take "
                                                            + "a thunder charge"
                                                    : "Not enough suit Power")
                                            .withStyle(
                                                    ChatFormatting.RED),
                                    true);
                    case BAD_SLOT -> { }
                }
                return;
            }
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            // 5 moves, ALL unlocked from awakening (dev26).
            java.util.List<Ability> visible = power.abilities();
            int slot = Math.floorMod(data.selectedSlot, visible.size());
            Ability ability = visible.get(slot);
            // Warden underground: only Sculk Dive (emerge) allowed.
            if (com.omni.power.WardenForm.isDiving(player)
                    && !(power.id().equals("warden") && slot == 2)) {
                player.displayClientMessage(Component.literal(
                        "Underground! Sneak+cast (Sculk Dive) to emerge")
                        .withStyle(ChatFormatting.DARK_AQUA), true);
                return;
            }
            // Thunder Weapon recall is free (second cast).
            if (power.id().equals("stormborn") && slot == 1
                    && com.omni.power.ThunderWeapon.isOut(player)) {
                ModNetwork.CHANNEL.send(
                        PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                        new CastAnimPacket(player.getId(), CastType.PULL, ability.name()));
                com.omni.power.ThunderWeapon.recall(player);
                moveSound(player, "stormborn", 1, 1.18f);
                data.castLockoutEnd = nowTick + 6;
                sync(player);
                return;
            }
            // Storm Fly recast is free (toggle off early;
            // the 18s cooldown from the launch keeps
            // running, no stamina, no fake launch pose).
            if (power.id().equals("stormborn") && slot == 3
                    && com.omni.power.StormFly.isFlying(player)) {
                com.omni.power.StormFly.toggleOff(player);
                moveSound(player, "stormborn", 3, 0.75f);
                data.castLockoutEnd = nowTick + 6;
                sync(player);
                return;
            }
            // Warden punch on cooldown: no stamina, no fake animation.
            if (cooldownsOn && power.id().equals("warden") && slot == 0
                    && nowTick < data.punchCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        "Super Punch ready in "
                        + ((data.punchCooldownEnd - nowTick + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            // Battle Mode gate: attacking abilities need Battle Mode.
            // Warden Punch/Sonic Boom are violent=false on purpose:
            // allowed in Normal Mode as WEAK versions (manager checks).
            // Healing + non-violent moves work in Normal Mode.
            if (!data.battleMode && ability.violent()) {
                player.displayClientMessage(Component.literal(
                        "⚔ Enter Battle Mode (your Battle key) to use " + ability.name())
                        .withStyle(ChatFormatting.RED), true);
                AbilityUtil.sound(player, ModSounds.POWER_DENY.get(), 0.6f, 0.7f);
                return;
            }
            // v2.2.0 toggle abilities: second cast is FREE (throw/fold).
            boolean isVoidGrasp = power.id().equals("voidwalker") && slot == 4;
            boolean isMeteor = power.id().equals("emberheart") && slot == 2;
            boolean isBoulder = power.id().equals("stonefist") && slot == 3;
            if (isVoidGrasp && com.omni.power.VoidGrab.isHolding(player)) {
                ModNetwork.CHANNEL.send(
                        PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                        new CastAnimPacket(player.getId(), CastType.PUSH, ability.name())); // throw thrust, not charge
                com.omni.power.VoidGrab.throwHeld(player);
                moveSound(player, "voidwalker", 4, 1.12f);
                data.castLockoutEnd = nowTick + 6;
                sync(player);
                return;
            }
            if (isBoulder && com.omni.power.BoulderThrow.isHolding(player)) {
                // Cast again while floating = DROP/cancel
                // (half stamina back). LEFT CLICK throws.
                com.omni.power.BoulderThrow.cancelDrop(player);
                moveSound(player, "stonefist", 3, 0.8f);
                data.castLockoutEnd = nowTick + 6;
                sync(player);
                return;
            }
            if (cooldownsOn && isMeteor && nowTick < data.meteorCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        "☄ Meteor Call ready in "
                        + ((data.meteorCooldownEnd - nowTick + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
                AbilityUtil.sound(player, ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
                return;
            }
            if (cooldownsOn && (isVoidGrasp || isBoulder) && nowTick < data.grabCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        ability.name() + " ready in "
                        + ((data.grabCooldownEnd - nowTick + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            // Target-required fail check BEFORE deducting:
            // Glacial Prison with no target = no stamina, no
            // fake animation (v3.3.0 playtest bug fix).
            if (power.id().equals("frost") && slot == 2
                    && com.omni.power.AbilityUtil.targetEntity(player, 24) == null) {
                player.displayClientMessage(Component.literal(
                        "❄ No target in sight - no stamina spent")
                        .withStyle(ChatFormatting.AQUA), true);
                AbilityUtil.sound(player,
                        ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
                return;
            }
            // Cooldown gate (v3.5.0): no stamina, no animation.
            if (cooldownsOn && slot < data.abilityCooldownEnd.length
                    && nowTick < data.abilityCooldownEnd[slot]) {
                player.displayClientMessage(Component.literal(
                        "⏳ " + ability.name() + " ready in "
                        + ((data.abilityCooldownEnd[slot] - nowTick + 19) / 20)
                        + "s").withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            float baseCost = ability.staminaCost();
            // Sneak variants cost more: mass grab / 2x2 chunk / big meteor.
            if (player.isShiftKeyDown() && isMeteor) baseCost = 50f;
            if (player.isShiftKeyDown() && isVoidGrasp) baseCost = 55f;
            if (player.isShiftKeyDown() && isBoulder) baseCost = 50f;
            // Blink Mark: standing Blink with a live mark drags the
            // target along - extra stamina for the passenger.
            boolean isBlink = power.id().equals("voidwalker") && slot == 0;
            if (isBlink && !player.isShiftKeyDown()
                    && com.omni.power.BlinkMark.hasValidMark(player)) {
                baseCost = com.omni.power.BlinkMark.BRING_COST;
            }
            float cost = OmniData.effectiveCost(baseCost);
            if (data.stamina < cost) {
                player.displayClientMessage(Component.literal("Not enough stamina!")
                        .withStyle(ChatFormatting.RED), true);
                AbilityUtil.sound(player, ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
                return;
            }
            data.stamina -= cost;
            data.lastAbilityTick = player.level().getGameTime();
            boolean woodBuild = power.id().equals("wood") && slot == 3;
            // Speed cast speed: lockout up to ~17% shorter
            // (min 5 ticks, animation still prevents spam).
            data.castLockoutEnd = nowTick + Math.max(5, Math.round(
                    OmniData.castLockoutTicks(woodBuild,
                            ability.castType().durationTicks)
                    * (1f - data.speedCooldownReductionPct() / 100f)));
            // Damage scale: Power stat x fixed full-power
            // scale x passive bonuses x level (dev26).
            float scale = data.powerScale() * OmniData.abilityDamageScale()
                    * OmniData.passiveDamageMul()
                    * OmniData.levelDamageMul(data.peakLevel);
            // Casting animation (v1.6.0): stamina is paid and the
            // ability is firing, so tell everyone who can see the
            // caster (plus the caster) to play the body pose. Sent
            // before the action so the pose starts on the same tick
            // as the charge-up particles. Visual only.
            // Wood Whip sneak = pull grapple (dev9): arms stay
            // extended on the taut vine (GRAPPLE pose), normal
            // cast keeps the PULL yank. Cast lockout above
            // still uses the ability's own 18t, so chaining
            // pulls is not locked out by the longer pose.
            boolean woodPull = power.id().equals("wood") && slot == 0
                    && player.isShiftKeyDown();
            ModNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                    woodPull
                            ? new CastAnimPacket(player.getId(),
                                    CastType.GRAPPLE, "Wood Whip Grapple",
                                    -1)
                            : new CastAnimPacket(player.getId(),
                                    ability.castType(), ability.name()));
            lastPaidCost = cost;
            float staminaBefore = data.stamina + cost;
            ability.action().use(player, scale, OmniData.FULL_TIER);
            moveSound(player, power.id(), slot, 1.0f);
            // Cooldown only on success: full refund = no cooldown.
            // Slot 1 (first move) has NO cooldown on any power:
            // stamina cost + cast lockout are the limiter.
            // Speed shaves other cooldowns up to ~17%.
            if (!cooldownsOn) {
                // No cooldown timers at all while FALSE (also
                // clears meteor/grab/punch/boom ends the
                // ability managers just set, so HUD stays clean).
                java.util.Arrays.fill(data.abilityCooldownEnd, 0);
                data.meteorCooldownEnd = 0;
                data.grabCooldownEnd = 0;
                data.punchCooldownEnd = 0;
                data.boomCooldownEnd = 0;
            } else if (slot == 0) {
                data.abilityCooldownEnd[0] = 0;
            } else if (data.stamina < staminaBefore - 0.01f
                    && slot < data.abilityCooldownEnd.length) {
                data.abilityCooldownEnd[slot] = nowTick + Math.round(
                        ability.cooldownTicks()
                        * (1f - data.speedCooldownReductionPct() / 100f));
            }
            sync(player);
        });
    }

    /** dir +1 = next move (V/X/Down), -1 = previous (Z/Up). Wraps
     *  around and selects locked moves too (shows requirement),
     *  same as V always did. */
    public static void cycleSlot(ServerPlayer player, int dir) {
        if (!player.isAlive() || player.isSpectator()) return;
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            long nowTick = player.level().getGameTime();
            if (nowTick - data.lastCycleTick < 3) return; // anti-spam
            data.lastCycleTick = nowTick;
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            // ARCHEART with no live locked suit (destroyed):
            // selection stays cleared - there is no feature
            // to select until another suit is locked.
            if (data.powerId.equals("archeart")
                    && !data.hasLiveLockedSuit()) {
                data.selectedSlot = 0;
                return;
            }
            java.util.List<Ability> visible = power.abilities();
            data.selectedSlot = Math.floorMod(data.selectedSlot + (dir < 0 ? -1 : 1), visible.size());
            // No action-bar text: the HUD name plate fades in on
            // selection change and disappears after ~2.5s (v2.7.0).
            sync(player);
        });
    }

    /** Universal 5 stats: 0 Strength, 1 Speed, 2 Stamina,
     *  3 Power, 4 HP. Packet: 0-4 add point, 10-14 refund
     *  point (K [-] button, undo/redo), 9 respec all.
     *  Server-validated always (cap + pool in changeStat). */
    public static void spendStat(ServerPlayer player, int stat) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (stat == 9) { respec(player); return; }
        if (stat >= 10 && stat <= 14) { refundStat(player, stat - 10); return; }
        OmniCapability.get(player).ifPresent(data -> {
            if (stat < 0 || stat >= OmniData.STAT_CAPS.length) return;
            if (data.statPoints > 0
                    && data.statValue(stat) >= OmniData.STAT_CAPS[stat]) {
                player.displayClientMessage(Component.literal(
                        OmniData.STAT_NAMES[stat] + " is capped at "
                                + OmniData.STAT_CAPS[stat])
                        .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            if (!data.changeStat(stat, 1)) return;
            applyHealthBonus(player, data);
            applyStatAttributes(player, data);
            sync(player);
        });
    }

    /** Refund 1 point from a stat (K [-] / undo). */
    public static void refundStat(ServerPlayer player, int stat) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.changeStat(stat, -1)) return;
            data.stamina = Math.min(data.stamina, data.maxStamina());
            applyHealthBonus(player, data);
            applyStatAttributes(player, data);
            sync(player);
        });
    }

    /**
     * Respec: free up to char level 15; after that free once
     * per 7 days, or spend a boss token. Locked in combat/PvP
     * (hurt by mob/player in last 10s).
     */
    public static void respec(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            // dev58 ECC hunt: duplicate respec packet with
            // nothing spent burned a boss token for 0 refund.
            if (data.spentStatPoints() == 0) return;
            long nowMs = System.currentTimeMillis();
            boolean inCombat = player.hurtTime > 0
                    || player.tickCount - player.getLastHurtByMobTimestamp() < 200
                    || player.tickCount - data.lastPvpTick < 200;
            if (inCombat) {
                player.sendSystemMessage(Component.literal(
                        "Respec locked in combat!")
                        .withStyle(ChatFormatting.RED));
                return;
            }
            boolean free = data.charLevel <= 15
                    || nowMs - data.lastRespecMillis >= 7L * 24 * 3600 * 1000;
            if (!free && data.respecTokens <= 0) {
                long days = (7L * 24 * 3600 * 1000
                        - (nowMs - data.lastRespecMillis)) / 86400000L + 1;
                player.sendSystemMessage(Component.literal(
                        "Respec free again in ~" + days
                                + " day(s), or kill a boss for a token")
                        .withStyle(ChatFormatting.YELLOW));
                return;
            }
            if (!free) data.respecTokens--;
            data.lastRespecMillis = nowMs;
            int refund = data.resetStats();
            applyStatAttributes(player, data);
            data.stamina = Math.min(data.stamina, data.maxStamina());
            applyHealthBonus(player, data);
            player.sendSystemMessage(Component.literal(
                    "Respec done: +" + refund + " stat points refunded")
                    .withStyle(ChatFormatting.GOLD));
            sync(player);
        });
    }

    /** Health stat = permanent max-health attribute modifier. */
    public static void applyHealthBonus(ServerPlayer player, OmniData data) {
        AttributeInstance attr = player.getAttribute(Attributes.MAX_HEALTH);
        if (attr == null) return;
        attr.removeModifier(HEALTH_MODIFIER);
        // Battle: 20 + full bonus. Normal: 20 + half bonus
        // (never below vanilla 10 hearts). Growing max HP never
        // heals you by itself - current HP stays where it was
        // (toggleMode rescales proportionally on switch).
        double bonus = data.maxHealth(data.battleMode) - 20.0
                + (data.wardenForm ? com.omni.power.WardenForm.FORM_HP_BONUS : 0.0);
        if (bonus != 0) {
            attr.addPermanentModifier(new AttributeModifier(HEALTH_MODIFIER,
                    "omni_health", bonus,
                    AttributeModifier.Operation.ADDITION));
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static final UUID KNOCKBACK_MODIFIER =
            UUID.fromString("a1b2c3d4-2222-4222-8333-444455556666");

    /**
     * Passives that need applying to the player entity:
     * power passive (fire resist / speed / night vision /
     * knockback resist). Called on login, respawn, power grant and
     * every second from the player tick (effects are refreshed).
     * Removing: effects expire in 3s; knockback modifier is removed
     * here whenever the passive no longer applies (switch/reset).
     */
    private static final UUID STR_MOD =
            UUID.fromString("a1b2c3d4-3333-4222-8333-444455556666");
    private static final UUID SPEED_MOD =
            UUID.fromString("a1b2c3d4-4444-4222-8333-444455556666");
    private static final UUID SPEED_ATK_MOD =
            UUID.fromString("a1b2c3d4-5555-4222-8333-444455556666");
    private static final UUID STR_KB_MOD =
            UUID.fromString("a1b2c3d4-6666-4222-8333-444455556666");
    private static final UUID STAMINA_KB_MOD =
            UUID.fromString("a1b2c3d4-7777-4222-8333-444455556666");

    private static void statMod(ServerPlayer player,
            net.minecraft.world.entity.ai.attributes.Attribute attr,
            UUID id, String name, double amount,
            AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(id);
        if (amount != 0) {
            inst.addPermanentModifier(new AttributeModifier(
                    id, name, amount, op));
        }
    }

    /** Universal stat attributes: Strength melee damage,
     *  Speed move/attack speed, Strength knockback,
     *  Stamina knockback resistance. Modifier UUIDs are
     *  unchanged from the old stat names (no stacking).
     *  Refreshed every second + on spend/respec/login. */
    public static void applyStatAttributes(ServerPlayer player,
                                           OmniData data) {
        statMod(player, Attributes.ATTACK_DAMAGE, STR_MOD,
                "omni_strength", data.strengthBonusPct() / 100.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        statMod(player, Attributes.MOVEMENT_SPEED, SPEED_MOD,
                "omni_speed", data.speedPct() / 100.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        statMod(player, Attributes.ATTACK_SPEED, SPEED_ATK_MOD,
                "omni_speed_attack", data.speedAttackPct() / 100.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        statMod(player, Attributes.ATTACK_KNOCKBACK, STR_KB_MOD,
                "omni_strength_kb", data.strengthKnockback(),
                AttributeModifier.Operation.ADDITION);
        statMod(player, Attributes.KNOCKBACK_RESISTANCE, STAMINA_KB_MOD,
                "omni_stamina_kb", data.staminaKbResist(),
                AttributeModifier.Operation.ADDITION);
    }

    public static void applyPassives(ServerPlayer player, OmniData data) {
        applyStatAttributes(player, data);
        boolean passive = true; // passives immediate
        // Stonefist passive: knockback resistance attribute.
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
            case "frost" -> {
                // Frostblood: never frozen; Speed I on ice/snow.
                if (player.getTicksFrozen() > 0) player.setTicksFrozen(0);
                var below = player.level().getBlockState(
                        player.blockPosition().below());
                if (below.is(net.minecraft.tags.BlockTags.ICE)
                        || below.is(net.minecraft.world.level.block.Blocks.SNOW)
                        || below.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK)
                        || below.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) {
                    player.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SPEED, 70, 0, false, false));
                }
            }
            default -> { /* custom powers: no built-in M40 effect */ }
        }
    }

    /** Strip passive effects immediately (power switch / reset):
     *  M40 fire resist / speed / night vision + Shadow Veil
     *  invisibility. applyPassives re-adds the new power's. */
    public static void clearPassives(ServerPlayer player) {
        player.removeEffect(MobEffects.FIRE_RESISTANCE);
        player.removeEffect(MobEffects.NIGHT_VISION);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        player.removeEffect(MobEffects.INVISIBILITY);
        AttributeInstance kb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) kb.removeModifier(KNOCKBACK_MODIFIER);
    }

    /** Grant banked stat points (earned - spent - unspent).
     *  Dev26 migration: first reconcile on an old save also
     *  grants the former milestone points + ungated level
     *  points, then marks the save migrated. Returns granted. */
    public static int reconcileStatPoints(ServerPlayer player,
                                          OmniData data) {
        int grant = OmniData.retroStatPoints(data.isAwakened(),
                data.charLevel,
                data.spentStatPoints(), data.statPoints);
        if (grant > 0) data.statPoints += grant;
        data.noMasteryMigration = true;
        return grant;
    }

    public static void gainCharXp(ServerPlayer player, int xp) {
        OmniCapability.get(player).ifPresent(data -> {
            int boosted = data.charLevel < 30
                    ? (int) Math.round(xp * com.omni.OmniConfig.catchUpRate())
                    : xp;
            if (data.addCharXp(boosted)) {
                reconcileStatPoints(player, data);
                player.sendSystemMessage(Component.literal(
                        OmniData.levelUpText(data.charLevel))
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                AbilityUtil.sound(player, ModSounds.POWER_LEVELUP.get(), 0.85f, 1.0f);
            }
            sync(player);
        });
    }

    /**
     * Hold-to-heal (v3.5.0, usage bar dev12): HOLD the heal
     * key, HP grows gradually while stamina drains; release
     * stops instantly. The limit is data.healUse 0..1
     * (power/HealUse): it fills by HP healed toward a 6s
     * burst budget, healing stops when full, and it drains
     * back over ~20s while not healing. No cooldown and no
     * per-press budget - release/re-press gains nothing,
     * only waiting drains the bar. A stopped channel (full
     * bar / full HP / empty stamina) never auto-resumes
     * while the key stays held; release + press again.
     * Damage halves the rate (and the fill), never cancels.
     * v3.6.1 (owner): NO hand-rising pose - arms stay
     * normal/idle. Visual is only a low amount of white +
     * golden glowing particles rising around the body.
     * Server-authoritative: the client only sends held /
     * released intent (HealPacket), all limits live here.
     */
    public static void healChannel(ServerPlayer player, boolean holding) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!holding || !player.isAlive()
                    || player.isSpectator()) {
                data.healHeld = false;
                if (data.healChanneling) {
                    data.healChanneling = false;
                    sync(player);
                }
                return;
            }
            data.healHeld = true;
            if (data.healChanneling) return;
            if (!data.healUnlocked) {
                player.displayClientMessage(Component.literal(
                        "Healing locked: kill " + OmniData.HEAL_WITCHES_NEEDED
                        + " Witches (" + data.witchKills + "/"
                        + OmniData.HEAL_WITCHES_NEEDED + ") and "
                        + OmniData.HEAL_GOLEMS_NEEDED + " Iron Golems ("
                        + data.golemKills + "/" + OmniData.HEAL_GOLEMS_NEEDED + ")")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            if (!com.omni.power.HealUse.canHeal(data.healUse)) {
                // Bar full: the HUD bar already says it.
                return;
            }
            if (player.getHealth() >= player.getMaxHealth()) {
                player.displayClientMessage(Component.literal("Already full HP")
                        .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            if (data.stamina < 1f) {
                player.displayClientMessage(Component.literal(
                        "Not enough stamina to heal")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            data.healChanneling = true;
            // No cast pose for healing (v3.6.1): arms normal.
            AbilityUtil.sound(player, ModSounds.POWER_HEAL.get(), 0.55f, 1.1f);
            sync(player);
        });
    }

    /**
     * Per-tick heal driver (ModEvents.playerTick): heals
     * while channeling, otherwise drains the usage bar.
     * Syncs at the stamina cadence (every 10 ticks) plus
     * on every stop/empty transition; the client
     * extrapolates between syncs, so the bar never jumps.
     */
    public static void healChannelTick(ServerPlayer player,
                                       com.omni.capability.OmniData data) {
        if (!data.healChanneling) {
            if (data.healUse > 0f) {
                data.healUse = com.omni.power.HealUse
                        .drained(data.healUse, 1);
                if (data.healUse <= 0f
                        || (player.tickCount + player.getId()) % 10 == 0) {
                    sync(player);
                }
            }
            return;
        }
        float budget = data.healBudget();
        boolean done = !player.isAlive()
                || player.getHealth() >= player.getMaxHealth()
                || data.stamina <= 0f
                || !com.omni.power.HealUse.canHeal(data.healUse);
        if (done) {
            data.healChanneling = false;
            sync(player);
            return;
        }
        boolean hurt = player.hurtTime > 0;
        boolean pvpHurt = player.tickCount - data.lastPvpTick < 200;
        // Rate scales level+HP; damage halves it.
        // Capped by HP missing AND by bar capacity left, so
        // the last tick lands exactly on full, never over.
        float rate = data.healRatePerSecond() / 20f;
        if (hurt) rate *= 0.5f;
        float heal = Math.min(rate,
                com.omni.power.HealUse.capacityLeftHp(
                        data.healUse, budget));
        heal = Math.min(heal,
                player.getMaxHealth() - player.getHealth());
        float applied = pvpHurt ? heal * 0.7f : heal; // PvP x0.7
        player.heal(applied);
        // QA dev12: the bar charges the APPLIED amount only
        // (like stamina below) - PvP healing is x0.7, so it
        // must not fill the bar at the full pre-PvP rate.
        data.healUse = com.omni.power.HealUse
                .afterHealing(data.healUse, applied, budget);
        // Stamina per HP constant at every rate.
        data.stamina = Math.max(0f, data.stamina
                - applied * OmniData.HEAL_STAMINA_PER_HP);
        if (com.omni.power.HealUse.isFull(data.healUse)) {
            // Limit reached: stop now, bar drains from here.
            data.healChanneling = false;
            sync(player);
            return;
        }
        if (player.tickCount % 6 == 0
                && player.level() instanceof net.minecraft.server.level.ServerLevel level) {
            // v3.6.1: only low white + golden glowing motes gently
            // rising around the body (3 per pulse, ~10/s). No pose,
            // no flash, no swarm, no hearts/green.
            boolean gold = (player.tickCount / 6) % 2 == 0;
            com.omni.power.Fx.emit(level,
                    com.omni.network.EmitterPacket.BURST,
                    com.omni.registry.ModParticles.S_GLOW,
                    player.position().add(0, 0.2, 0), Vec3.ZERO,
                    gold ? 0xFFD873 : 0xFFFFFF,
                    gold ? 0xC98A1B : 0xE8E4D8,
                    3, 0.5f, 0.012f, 0.10f, 38,
                    com.omni.particle.OmniParticleOptions.G_RISE,
                    0.0012f, 0.96f, 0f, 0.95f, 0.005f);
        }
        if ((player.tickCount + player.getId()) % 10 == 0) sync(player);
    }

    /**
     * Battle / Normal mode toggle (press B, v2.0.0).
     * Normal: vanilla 20 HP + half bonus, attacks locked.
     * Battle: 20 + full bonus, all powers, ready to fight.
     * Current HP rescales proportionally - toggling never free-heals.
     * 3s cooldown. Burst + sound + pose on switch, no constant aura.
     */
    public static void toggleMode(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        OmniCapability.get(player).ifPresent(data -> {
            // Battle/Normal works even with no power learned yet
            // (HP mode + healing); attacks simply don't exist.
            long now = player.level().getGameTime();
            if (now < data.modeCooldownEnd) return;
            if (!data.battleMode && now < data.wardenWeaknessEnd) {
                player.displayClientMessage(Component.literal(
                        "🦇 Weakness! Battle Mode locked for "
                        + OmniData.formatCooldown(data.wardenWeaknessEnd - now))
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            // Dev29: suit left standing far away - Battle
            // calls it back. It flies + attaches if it has
            // energy; no energy = "No Power", Battle cancels
            // (stays Normal, no HP/mode change).
            if (!data.battleMode
                    && com.omni.power.armor.SuitWorkshop
                            .tryRecallLeftSuit(player, data)) {
                data.modeCooldownEnd = now + 10;
                sync(player);
                return;
            }
            data.modeCooldownEnd = now + OmniData.MODE_COOLDOWN_TICKS;
            float pct = player.getMaxHealth() > 0
                    ? player.getHealth() / player.getMaxHealth() : 1f;
            data.battleMode = !data.battleMode;
            com.omni.power.WardenForm.onModeToggle(player, data, data.battleMode);
            // Workshop stage 2: entering Battle, the locked
            // suit flies in from its armor stand within 64
            // blocks if displayed there (copy consumed, stand
            // breaks dropping its item); otherwise plates
            // assemble in place, converging onto the body
            // (dev21 QA: no floating torso above the head).
            // Origin rides SuitSync.
            if (data.battleMode) {
                com.omni.power.armor.SuitWorkshop
                        .prepareFlyIn(player, data);
            }
            // Locked suit assembles on Battle, folds away +
            // attributes stripped on Normal.
            com.omni.power.armor.SuitLogic.onBattleToggle(player, data);
            applyHealthBonus(player, data);
            player.setHealth(Math.max(1f, player.getMaxHealth() * pct));
            Power power = Powers.byId(data.powerId);
            int color = power != null ? power.color() : 0xFFFFFF;
            // Transformation burst (switch only - NO constant
            // aura). Dev21 QA fix: when a suit is assembling
            // or folding, NO burst/ring at all - the proof
            // showed a huge gold particle blob covering the
            // player; suit-up/fold feedback is the small
            // orange snap sparks at each plate lock
            // (client/SuitFlames) and nothing else. Non-suit
            // powers keep their transform burst.
            boolean suitAssembling = !data.suitStowed
                    && data.hasLiveLockedSuit();
            if (!suitAssembling && player.level()
                    instanceof net.minecraft.server.level.ServerLevel level) {
                com.omni.power.Fx.burst(level,
                        com.omni.power.Fx.dust(color, 1.6f),
                        player.position().add(0, 1.0, 0),
                        data.battleMode ? 45 : 18, 0.6, 0.12);
                com.omni.power.Fx.expandingRing(level,
                        com.omni.power.Fx.dust(color, 1.5f),
                        player.position().add(0, 0.3, 0),
                        0.3, data.battleMode ? 2.6 : 1.6, 6, 1);
            }
            ModNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                    new CastAnimPacket(player.getId(),
                            data.battleMode ? CastType.ROAR : CastType.BUFF,
                            data.battleMode ? "Transform"
                                    : "TransformBack"));
            AbilityUtil.sound(player, data.battleMode
                    ? SoundEvents.LIGHTNING_BOLT_THUNDER
                    : ModSounds.POWER_HEAL.get(),
                    0.8f, data.battleMode ? 1.5f : 0.9f);
            player.displayClientMessage(Component.literal(data.battleMode
                    ? "⚔ BATTLE MODE - full HP, powers ready!"
                    : "🕊 NORMAL MODE - normal hearts, heal + movement only")
                    .withStyle(data.battleMode
                            ? ChatFormatting.RED : ChatFormatting.GREEN,
                            ChatFormatting.BOLD), true);
            sync(player);
        });
    }

    /**
     * Mirror vanilla XP level into peakLevel (never decreases, even
     * after death wipes vanilla XP). Reapplies HP bonus on growth
     * without healing. Called on login/respawn/XP change/tick.
     */
    public static void observeLevel(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.observeVanillaLevel(player.experienceLevel)) {
                applyHealthBonus(player, data);
                player.displayClientMessage(Component.literal(
                        OmniData.levelUpText(data.peakLevel))
                        .withStyle(ChatFormatting.GOLD), true);
                sync(player);
            }
        });
    }
}
