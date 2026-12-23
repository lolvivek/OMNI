package com.omni.event;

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

/** All server-side gameplay rules in one place. */
public final class OmniLogic {
    private static final UUID HEALTH_MODIFIER =
            UUID.fromString("a1b2c3d4-1111-4222-8333-444455556666");

    private OmniLogic() {}

    /** Stamina paid for the cast currently executing (refund on whiff). */
    public static float lastPaidCost = 0f;

    public static void sync(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data ->
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new SyncDataPacket(data.serializeNBT())));
    }

    /**
     * Set the player's MAIN power with fanfare. Used by legacy
     * scrolls (only when they have no main power yet) and by
     * admin /omni commands (override). The normal route is
     * rare Awakening (v2.8.0, see awaken()). Bare-hand casting.
     * @return true if this was a NEW main power for the player.
     */
    public static boolean grantPower(ServerPlayer player, Power power, boolean fanfare) {
        clearPassives(player);
        com.omni.power.VoidGrab.release(player);
        com.omni.power.BoulderThrow.release(player);
        com.omni.power.WardenForm.cleanup(player);
        com.omni.power.BlinkMark.cleanup(player);
        boolean[] isNew = {false};
        OmniCapability.get(player).ifPresent(data -> {
            isNew[0] = data.adminSetPower(power.id());
            data.awakeningAttempts = 0;
            data.awakeningCooldownEnd = 0;
            data.selectedSlot = 0;
            data.stamina = data.maxStamina();
            data.mastery.computeIfAbsent(power.id(), k -> new int[]{0, 0});
            if (fanfare) {
                player.sendSystemMessage(Component.literal(isNew[0]
                        ? "✦ MAIN POWER LEARNED: " : "✦ Main Power: ")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                        .append(Component.literal(power.displayName())
                                .withStyle(s -> s.withColor(power.color()).withBold(true))));
                player.sendSystemMessage(Component.literal(power.description())
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                player.sendSystemMessage(Component.literal(
                        "Cast key = use (bare hand)   Z/X or V = switch move   stats key = stats (rebindable in Controls). Your Main Power cannot be changed.")
                        .withStyle(ChatFormatting.YELLOW));
                AbilityUtil.particles(player, ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1, player.getZ(), 120, 0.8);
                AbilityUtil.sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                AbilityUtil.sound(player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 1.4f);
            }
            applyPassives(player, data);
            sync(player);
        });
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
        AbilityUtil.sound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        AbilityUtil.sound(player, SoundEvents.WARDEN_SONIC_BOOM, 0.7f, 1.5f);
        // Title: big moment, tasteful - fade in, hold, fade out.
        player.connection.send(new net.minecraft.network.protocol.game
                .ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new net.minecraft.network.protocol.game
                .ClientboundSetTitleTextPacket(Component.literal("AWAKENED")
                        .withStyle(s -> s.withColor(power.color()).withBold(true))));
        player.connection.send(new net.minecraft.network.protocol.game
                .ClientboundSetSubtitleTextPacket(
                        Component.literal(power.displayName())
                                .withStyle(ChatFormatting.WHITE)));
        // Local detail + controls hint.
        player.sendSystemMessage(Component.literal("✦ AWAKENED — ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(power.displayName())
                        .withStyle(s -> s.withColor(power.color()).withBold(true)))
                .append(Component.literal(" is now your Main Power, forever.")
                        .withStyle(ChatFormatting.GOLD)));
        player.sendSystemMessage(Component.literal(power.description())
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        player.sendSystemMessage(Component.literal(
                "Cast key = use (bare hand)   Z/X or V = switch move   stats key = stats (rebindable in Controls).")
                .withStyle(ChatFormatting.YELLOW));
        // Server moment: everyone hears about an awakening.
        // (Broadcast via level players - same-dimension; the
        // manual reobf pipeline has no mapping for
        // MinecraftServer.getPlayerList().)
        Component announcement = Component.literal("[Omni] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(
                        player.getGameProfile().getName()
                                + " has awakened ")
                        .withStyle(ChatFormatting.WHITE))
                .append(Component.literal(power.displayName() + "!")
                        .withStyle(s -> s.withColor(power.color())
                                .withBold(true)));
        if (player.level() instanceof net.minecraft.server.level.ServerLevel lvl) {
            for (ServerPlayer p : lvl.players()) {
                p.sendSystemMessage(announcement);
            }
        } else {
            player.sendSystemMessage(announcement);
        }
        sync(player);
    }

    public static void useSelectedAbility(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            // Anti-spam: min 5 ticks (0.25s) between casts, server-side.
            long nowTick = player.level().getGameTime();
            if (nowTick - data.lastCastTick < 5) return;
            data.lastCastTick = nowTick;
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            // 5 moves, unlocked by mastery (v2.1.0, no branches).
            java.util.List<Ability> visible = power.abilities();
            int slot = Math.floorMod(data.selectedSlot, visible.size());
            Ability ability = visible.get(slot);
            int mastery = data.masteryLevel(power.id());

            if (mastery < ability.unlockMastery()) {
                player.displayClientMessage(Component.literal(
                        ability.name() + " unlocks at mastery " + ability.unlockMastery()
                                + " (you are " + mastery + ")")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            // Warden underground: only Sculk Dive (emerge) allowed.
            if (com.omni.power.WardenForm.isDiving(player)
                    && !(power.id().equals("warden") && slot == 2)) {
                player.displayClientMessage(Component.literal(
                        "Underground! Sneak+cast (Sculk Dive) to emerge")
                        .withStyle(ChatFormatting.DARK_AQUA), true);
                return;
            }
            // Carry throw is free (second cast).
            if (power.id().equals("warden") && slot == 1
                    && com.omni.power.WardenForm.isCarrying(player)) {
                com.omni.power.WardenForm.dropCarry(player, true);
                sync(player);
                return;
            }
            // Warden punch on cooldown: no stamina, no fake animation.
            if (power.id().equals("warden") && slot == 0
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
                AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.7f);
                return;
            }
            // v2.2.0 toggle abilities: second cast is FREE (throw/fold).
            boolean isVoidGrasp = power.id().equals("voidwalker") && slot == 4;
            boolean isMeteor = power.id().equals("emberheart") && slot == 2;
            boolean isBoulder = power.id().equals("stonefist") && slot == 3;
            if (isVoidGrasp && com.omni.power.VoidGrab.isHolding(player)) {
                ModNetwork.CHANNEL.send(
                        PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                        new CastAnimPacket(player.getId(), CastType.CHARGE, ability.name()));
                com.omni.power.VoidGrab.throwHeld(player);
                sync(player);
                return;
            }
            if (isBoulder && com.omni.power.BoulderThrow.isHolding(player)) {
                ModNetwork.CHANNEL.send(
                        PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                        new CastAnimPacket(player.getId(), CastType.CHARGE, ability.name()));
                com.omni.power.BoulderThrow.throwHeld(player);
                sync(player);
                return;
            }
            if (isMeteor && nowTick < data.meteorCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        "☄ Meteor Call ready in "
                        + ((data.meteorCooldownEnd - nowTick + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
                AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
                return;
            }
            if ((isVoidGrasp || isBoulder) && nowTick < data.grabCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        ability.name() + " ready in "
                        + ((data.grabCooldownEnd - nowTick + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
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
            float cost = OmniData.effectiveCost(baseCost, mastery);
            if (data.stamina < cost) {
                player.displayClientMessage(Component.literal("Not enough stamina!")
                        .withStyle(ChatFormatting.RED), true);
                AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
                return;
            }
            data.stamina -= cost;
            data.lastAbilityTick = player.level().getGameTime();
            // Damage scale: Power stat x mastery (1.0x at M0 .. 2.5x at
            // M100) x passive damage bonuses (M10/M55/M100).
            float scale = data.powerScale() * OmniData.masteryScale(mastery)
                    * OmniData.passiveDamageMul(mastery)
                    * OmniData.levelDamageMul(data.peakLevel);
            // Casting animation (v1.6.0): stamina is paid and the
            // ability is firing, so tell everyone who can see the
            // caster (plus the caster) to play the body pose. Sent
            // before the action so the pose starts on the same tick
            // as the charge-up particles. Visual only.
            ModNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                    new CastAnimPacket(player.getId(), ability.castType(), ability.name()));
            lastPaidCost = cost;
            ability.action().use(player, scale, mastery);
            sync(player);
        });
    }

    /** dir +1 = next move (V/X/Down), -1 = previous (Z/Up). Wraps
     *  around and selects locked moves too (shows requirement),
     *  same as V always did. */
    public static void cycleSlot(ServerPlayer player, int dir) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            long nowTick = player.level().getGameTime();
            if (nowTick - data.lastCycleTick < 3) return; // anti-spam
            data.lastCycleTick = nowTick;
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            java.util.List<Ability> visible = power.abilities();
            data.selectedSlot = Math.floorMod(data.selectedSlot + (dir < 0 ? -1 : 1), visible.size());
            // No action-bar text: the HUD name plate fades in on
            // selection change and disappears after ~2.5s (v2.7.0).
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
        // Battle: 20 + full bonus. Normal: 20 + half bonus
        // (never below vanilla 10 hearts). Growing max HP never
        // heals you by itself - current HP stays where it was
        // (toggleMode rescales proportionally on switch).
        double bonus = data.maxHealth(data.battleMode) - 20.0
                + (data.wardenForm ? 10.0 : 0.0); // Warden tank HP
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
     * Mastery passives that need applying to the player entity:
     * M40 power passive (fire resist / speed / night vision /
     * knockback resist). Called on login, respawn, power grant and
     * every second from the player tick (effects are refreshed).
     * Removing: effects expire in 3s; knockback modifier is removed
     * here whenever the passive no longer applies (switch/reset).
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

    /** Strip passive effects immediately (power switch / reset). */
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
                                "New ability unlocked: " + a.name() + " (select it with your move keys)")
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
                        "Character level " + data.charLevel + "! +1 stat point (open your stats screen)")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                AbilityUtil.sound(player, SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
            }
            sync(player);
        });
    }

    /**
     * Healing (v2.0.0): unlocked forever by killing 3 Witches +
     * 2 Iron Golems. Press H. Costs stamina, 8s cooldown, heals
     * more as your (peak) level grows. Low white particles only -
     * deliberately light, unlike the removed constant aura.
     */
    public static void heal(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            long now = player.level().getGameTime();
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
            if (now < data.healCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        "Heal ready in " + ((data.healCooldownEnd - now + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            if (player.getHealth() >= player.getMaxHealth()) {
                player.displayClientMessage(Component.literal("Already full HP")
                        .withStyle(ChatFormatting.YELLOW), true);
                return;
            }
            if (data.stamina < OmniData.HEAL_STAMINA_COST) {
                player.displayClientMessage(Component.literal(
                        "Not enough stamina to heal (" 
                        + (int) OmniData.HEAL_STAMINA_COST + ")")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            data.stamina -= OmniData.HEAL_STAMINA_COST;
            data.healCooldownEnd = now + OmniData.HEAL_COOLDOWN_TICKS;
            float amount = OmniData.healAmount(data.peakLevel);
            player.heal(amount);
            // Both-hands casting pose, visible to everyone nearby.
            ModNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                    new CastAnimPacket(player.getId(), CastType.BUFF));
            // LOW white particles: a few soft motes rising, nothing more.
            if (player.level() instanceof net.minecraft.server.level.ServerLevel level) {
                com.omni.power.Fx.burst(level, ParticleTypes.END_ROD,
                        player.position().add(0, 1.0, 0), 10, 0.35, 0.02);
                com.omni.power.Fx.burst(level,
                        com.omni.power.Fx.dust(0xFFFFFF, 1.1f),
                        player.position().add(0, 0.6, 0), 8, 0.4, 0.015);
            }
            AbilityUtil.sound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1.3f);
            player.displayClientMessage(Component.literal(
                    "+" + String.format("%.0f", amount) + " HP")
                    .withStyle(ChatFormatting.GREEN), true);
            sync(player);
        });
    }

    /**
     * Battle / Normal mode toggle (press B, v2.0.0).
     * Normal: vanilla 20 HP + half bonus, attacks locked.
     * Battle: 20 + full bonus, all powers, ready to fight.
     * Current HP rescales proportionally - toggling never free-heals.
     * 3s cooldown. Burst + sound + pose on switch, no constant aura.
     */
    public static void toggleMode(ServerPlayer player) {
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
            data.modeCooldownEnd = now + OmniData.MODE_COOLDOWN_TICKS;
            float pct = player.getMaxHealth() > 0
                    ? player.getHealth() / player.getMaxHealth() : 1f;
            data.battleMode = !data.battleMode;
            com.omni.power.WardenForm.onModeToggle(player, data, data.battleMode);
            applyHealthBonus(player, data);
            player.setHealth(Math.max(1f, player.getMaxHealth() * pct));
            Power power = Powers.byId(data.powerId);
            int color = power != null ? power.color() : 0xFFFFFF;
            // Transformation burst (switch only - NO constant aura).
            if (player.level() instanceof net.minecraft.server.level.ServerLevel level) {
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
                            data.battleMode ? CastType.CHARGE : CastType.BUFF));
            AbilityUtil.sound(player, data.battleMode
                    ? SoundEvents.LIGHTNING_BOLT_THUNDER
                    : SoundEvents.EXPERIENCE_ORB_PICKUP,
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
                        "Omni Level " + data.peakLevel + " (max HP "
                                + (int) player.getMaxHealth() + ")")
                        .withStyle(ChatFormatting.GOLD), true);
                sync(player);
            }
        });
    }
}
