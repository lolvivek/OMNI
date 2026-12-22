package com.omni.event;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.network.ModNetwork;
import com.omni.network.CastAnimPacket;
import com.omni.network.SyncDataPacket;
import com.omni.power.Ability;
import com.omni.power.Branches;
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
            // v2.0.0 branching: only COMMON + chosen branch abilities.
            java.util.List<Ability> visible =
                    Branches.visible(power, data.branchFor(power.id()));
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
            // Battle Mode gate: attacking abilities need Battle Mode.
            // Healing + non-violent moves work in Normal Mode.
            if (!data.battleMode && ability.violent()) {
                player.displayClientMessage(Component.literal(
                        "⚔ Enter Battle Mode [B] to use " + ability.name())
                        .withStyle(ChatFormatting.RED), true);
                AbilityUtil.sound(player, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.7f);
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
                    * OmniData.passiveDamageMul(mastery)
                    * OmniData.levelDamageMul(data.peakLevel);
            // Casting animation (v1.6.0): stamina is paid and the
            // ability is firing, so tell everyone who can see the
            // caster (plus the caster) to play the body pose. Sent
            // before the action so the pose starts on the same tick
            // as the charge-up particles. Visual only.
            ModNetwork.CHANNEL.send(
                    PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                    new CastAnimPacket(player.getId(), ability.castType()));
            ability.action().use(player, scale, mastery);
            sync(player);
        });
    }

    public static void cycleSlot(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            Power power = Powers.byId(data.powerId);
            if (power == null || power.abilities().isEmpty()) return;
            java.util.List<Ability> visible =
                    Branches.visible(power, data.branchFor(power.id()));
            data.selectedSlot = (data.selectedSlot + 1) % visible.size();
            Ability a = visible.get(data.selectedSlot);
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
        // Battle Mode: full max HP (20 + stat/level bonuses).
        // Normal Mode: exactly half of that. Growing max HP never
        // heals you by itself - current HP stays where it was
        // (toggleMode rescales proportionally on switch).
        double bonus = data.maxHealth(data.battleMode) - 20.0;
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
     * Branch choice from the skill tree (v2.0.0). Server validates:
     * mastery 35+, not already chosen. Forever - other branch locks.
     */
    public static void chooseBranch(ServerPlayer player, String branch) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) return;
            Power power = Powers.byId(data.powerId);
            if (power == null) return;
            int mastery = data.masteryLevel(power.id());
            String existing = data.branchFor(power.id());
            if (existing != null) {
                player.displayClientMessage(Component.literal(
                        "Branch already chosen: " + (existing.equals("A")
                                ? power.branchAName() : power.branchBName())
                                + " (locked forever)")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            if (!data.chooseBranch(power.id(), branch, mastery)) {
                player.displayClientMessage(Component.literal(
                        "Branch unlocks at Mastery " + Branches.BRANCH_MASTERY
                                + " (you are " + mastery + ")")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            data.selectedSlot = 0;
            String name = branch.equals("A")
                    ? power.branchAName() : power.branchBName();
            String other = branch.equals("A")
                    ? power.branchBName() : power.branchAName();
            player.sendSystemMessage(Component.literal(
                    "🌿 Branch chosen: " + name + " — " + other
                            + " is now locked forever.")
                    .withStyle(s -> s.withColor(power.color()).withBold(true)));
            AbilityUtil.sound(player, SoundEvents.PLAYER_LEVELUP, 0.8f, 1.2f);
            sync(player);
        });
    }

    /**
     * Battle / Normal mode toggle (press B, v2.0.0).
     * Normal: half max HP, attacks locked, heal + non-violent ok.
     * Battle: full max HP, all powers, ready to fight.
     * Current HP rescales proportionally - toggling never free-heals.
     * 3s cooldown. Burst + sound + pose on switch, no constant aura.
     */
    public static void toggleMode(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.isAwakened()) {
                player.displayClientMessage(Component.literal(
                        "Awaken a power first (survive at 3 hearts)")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            long now = player.level().getGameTime();
            if (now < data.modeCooldownEnd) return;
            data.modeCooldownEnd = now + OmniData.MODE_COOLDOWN_TICKS;
            float pct = player.getMaxHealth() > 0
                    ? player.getHealth() / player.getMaxHealth() : 1f;
            data.battleMode = !data.battleMode;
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
                    : "🕊 NORMAL MODE - basic HP, heal + movement only")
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
