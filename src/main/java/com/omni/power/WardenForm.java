package com.omni.power;

import com.omni.capability.OmniCapability;
import com.omni.capability.OmniData;
import com.omni.event.OmniLogic;
import com.omni.network.FormPacket;
import com.omni.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * THE WARDEN (v2.2.0, server manager). Tank balance - see
 * docs/BALANCE.md: hits hard-ish, takes low damage, but SLOW,
 * slow windups, high stamina costs, form drains charge, dark
 * vision, big target, weakness after a death-save.
 *
 * Battle Mode [B] = physically transform into Warden form.
 * Normal Mode = human; only weak Super Punch + weak Sonic Boom.
 * Lethal damage in form does NOT kill (once per transformation):
 * revert human at 4 hearts + Weakness 90s + battle locked.
 */
public final class WardenForm {
    private WardenForm() {}

    private static final UUID ARMOR_MOD = UUID.fromString("a1b2c3d4-3333-4333-8333-444455556666");
    private static final UUID SPEED_MOD = UUID.fromString("a1b2c3d4-4444-4444-8444-444455556666");
    private static final UUID KB_MOD = UUID.fromString("a1b2c3d4-5555-4555-8555-444455556666");
    private static final UUID TOUGH_MOD = UUID.fromString("a1b2c3d4-6666-4666-8666-444455556666");
    // dev61 owner: wiki Warden mob = 500 HP, melee 30
    // (Normal) / 45 (Hard), 1.8s melee cooldown, shield
    // disabled 5s, sonic boom ignores armor, knockback
    // immune. Owner died twice fighting one in form, so
    // the player form scales near the mob, still
    // killable: ~200 HP total (40% of mob), slow, blind,
    // form drains stamina, death-save exhausts.
    // Punch base 16 x fresh scale (~1.91) = ~30 = wiki
    // Normal melee; max Power stat reaches ~44 = Hard.
    public static final double FORM_HP_BONUS = 134.0;
    public static final double FORM_ARMOR = 14.0;
    public static final double FORM_TOUGHNESS = 8.0;
    public static final double FORM_KB_RESIST = 1.0;
    public static final float FORM_DAMAGE_TAKEN = 0.55f;
    public static final float PUNCH_DMG_BATTLE = 16f;
    // Sonic base 14 x scale, armor-piercing (sonic_boom
    // damage type, like the mob) - ult, 120s cooldown.
    public static final float SONIC_DMG_BATTLE = 14f;
    /** Attack-button fist in form: wiki melee 30 at full
     *  attack charge, vanilla charge curve below that. */
    public static final float ATTACK_PUNCH_DMG = 30f;
    public static final int SHIELD_DISABLE_TICKS = 100;
    public static final int PUNCH_CD_BATTLE_TICKS = 36;
    /** Pure: attack-button punch damage by charge 0..1. */
    public static float attackPunchDamage(float charge) {
        float c = Math.max(0f, Math.min(1f, charge));
        return ATTACK_PUNCH_DMG * (0.2f + 0.8f * c * c);
    }
    /** Wiki: Warden melee disables a raised shield 5s. */
    public static void disableShield(LivingEntity target) {
        if (target instanceof Player victim
                && victim.isBlocking()) {
            victim.disableShield(true);
            victim.getCooldowns().addCooldown(
                    net.minecraft.world.item.Items.SHIELD,
                    SHIELD_DISABLE_TICKS);
        }
    }
    public static final double SHOCKWAVE_RADIUS = 10.0;
    /** Shockwave damage: strong centre, weaker edge. Pure. */
    public static float shockwaveDamage(double dist, float scale) {
        double t = Math.max(0, Math.min(1, dist / SHOCKWAVE_RADIUS));
        return (float) ((9.0 - 5.0 * t) * scale);
    }
    public static final int WEAKNESS_TICKS = 90 * 20;
    /** How the form ended (drives exit exhaustion). */
    public enum Exit { VOLUNTARY, FORCED, DEATH_SAVE }
    private static final Map<UUID, Long> FORM_SINCE = new HashMap<>();

    /**
     * Exit exhaustion duration (seconds), scales with time
     * in form: voluntary 10s +1s/5s in form, cap 60;
     * stamina-forced x1.5, cap 90; death-save 90s +1s/5s,
     * cap 120. Pure for unit tests.
     */
    public static int weaknessSeconds(long formSeconds, Exit exit) {
        long base = 10 + Math.max(0, formSeconds) / 5;
        return switch (exit) {
            case VOLUNTARY -> (int) Math.min(60, base);
            case FORCED -> (int) Math.min(90, Math.round(base * 1.5));
            case DEATH_SAVE -> (int) Math.min(120,
                    90 + Math.max(0, formSeconds) / 5);
        };
    }

    /** Weakness amplifier: I normally, II if long form /
     *  forced / death-save. Pure for unit tests. */
    public static int weaknessAmp(long formSeconds, Exit exit) {
        return exit == Exit.VOLUNTARY && formSeconds <= 60 ? 0 : 1;
    }

    private static long formSeconds(ServerPlayer player) {
        Long since = FORM_SINCE.get(player.getUUID());
        if (since == null) return 0;
        return Math.max(0,
                (player.level().getGameTime() - since) / 20);
    }

    /** Apply exhaustion now: Weakness + slight Slowness,
     *  Battle locked for the duration, "Exhausted Xs". */
    private static void applyExhaustion(ServerPlayer player,
                                        OmniData data, int seconds,
                                        int amp) {
        int ticks = seconds * 20;
        data.wardenWeaknessEnd = player.level().getGameTime() + ticks;
        player.addEffect(new MobEffectInstance(
                MobEffects.WEAKNESS, ticks, amp));
        player.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SLOWDOWN, ticks, 0));
        player.displayClientMessage(Component.literal(
                "🦇 Exhausted " + seconds + "s")
                .withStyle(ChatFormatting.GRAY), true);
    }

    /** Apply exhaustion owed from logout/death in form. */
    public static void applyPending(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(data -> {
            if (data.pendingWeaknessSeconds <= 0) return;
            int seconds = data.pendingWeaknessSeconds;
            int amp = data.pendingWeaknessAmp;
            data.pendingWeaknessSeconds = 0;
            data.pendingWeaknessAmp = 0;
            applyExhaustion(player, data, seconds, amp);
            OmniLogic.sync(player);
        });
    }
    public static final float FORM_DRAIN_PER_SEC = 1.4f;
    // v2.3.0 punch is a REAL melee punch: fist reach, not a
    // ranged shockwave. Battle gets a small shockwave radius.
    public static final double PUNCH_FRONT_BATTLE = 1.6;
    public static final double PUNCH_RADIUS_BATTLE = 1.9; // max reach ~3.5
    public static final double PUNCH_FRONT_NORMAL = 1.4;
    public static final double PUNCH_RADIUS_NORMAL = 1.6; // max reach ~3.0
    public static final int PUNCH_HIT_TICK = 5; // arm fully extended

    // Sculk patches: restore originals later.
    private record Patch(ServerLevel level, Map<BlockPos, BlockState> originals,
                         long restoreTick, BlockPos center) {}
    private static final Map<UUID, Patch> PATCHES = new HashMap<>();
    // Dive state.
    private record Dive(GameType prevMode, Vec3 origin, double surfaceY,
                        long expiryTick) {}
    private static final Map<UUID, Dive> DIVING = new HashMap<>();
    // dev23: sneak-on-sculk dive hold timer + message throttle.
    private static final Map<UUID, Integer> SNEAK_DIVE_TICKS = new HashMap<>();
    private static final Map<UUID, Long> SNEAK_DIVE_MSG = new HashMap<>();
    public static final int SNEAK_DIVE_HOLD_TICKS = 10;
    public static final float DIVE_STAMINA_COST = 20f;

    public static boolean isDiving(ServerPlayer p) { return DIVING.containsKey(p.getUUID()); }

    private static void sendForm(ServerPlayer player, boolean form) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new FormPacket(player.getId(), form));
    }
    public static void sendFormTo(ServerPlayer owner, ServerPlayer viewer) {
        OmniCapability.get(owner).ifPresent(data ->
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                        new FormPacket(owner.getId(), data.wardenForm)));
    }

    /**
     * v2.3.0: in Warden form you are truly BLIND. Continuous
     * Blindness + Darkness (refreshed in playerTick) plus a heavy
     * black client overlay (ClientSetup) - the world is not
     * visible, ONLY the teal sculk-sense outlines + HUD remain.
     */
    public static void applyBlindness(ServerPlayer player) {
        // dev60: OLD masterpiece vision restored exactly -
        // Blindness + Darkness + heavy black overlay, world
        // invisible, only vibration-lit blocks + red glow.
        // (dev44 clearer vision rejected by owner.)
        player.addEffect(new MobEffectInstance(
                MobEffects.BLINDNESS, 60, 0, false, false));
        player.addEffect(new MobEffectInstance(
                MobEffects.DARKNESS, 60, 0, false, false));
    }

    public static void clearBlindness(ServerPlayer player) {
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(MobEffects.DARKNESS);
    }

    private static void burst(ServerPlayer player, int count) {
        if (player.level() instanceof ServerLevel level) {
            Fx.burst(level, ParticleTypes.SCULK_SOUL,
                    player.position().add(0, 1.2, 0), count, 0.8, 0.1);
            Fx.burst(level, Fx.dust(0x0E3B3B, 2.0f),
                    player.position().add(0, 0.8, 0), count / 2, 0.7, 0.06);
            Fx.burst(level, ParticleTypes.SONIC_BOOM,
                    player.position().add(0, 1.4, 0), 3, 0.5, 0.0);
            Fx.expandingRing(level, Fx.dust(0x14B8A6, 1.8f),
                    player.position().add(0, 0.3, 0), 0.4, 3.0, 7, 1);
        }
    }

    /** Battle toggle hook (called from OmniLogic.toggleMode). */
    public static void onModeToggle(ServerPlayer player, OmniData data, boolean battle) {
        if (!data.powerId.equals("warden")) return;
        if (battle) transform(player, data);
        else revert(player, data, Exit.VOLUNTARY);
    }

    public static void transform(ServerPlayer player, OmniData data) {
        data.wardenForm = true;
        FORM_SINCE.put(player.getUUID(), player.level().getGameTime());
        OmniLogic.sync(player);
        applyFormStats(player, true);
        OmniLogic.applyHealthBonus(player, data); // +134 HP in form (~200 total)
        player.heal(50f);
        applyBlindness(player); // blind in form - outlines only
        burst(player, 70);
        AbilityUtil.sound(player, SoundEvents.WARDEN_EMERGE, 1.2f, 0.9f);
        AbilityUtil.sound(player, SoundEvents.WARDEN_HEARTBEAT, 1.2f, 1.0f);
        sendForm(player, true);
        player.displayClientMessage(Component.literal(
                "🦇 THE WARDEN AWAKENS - you are BLIND, only teal outlines show!")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), true);
    }

    public static void revert(ServerPlayer player, OmniData data, Exit exit) {
        if (!data.wardenForm) return;
        long inForm = formSeconds(player);
        FORM_SINCE.remove(player.getUUID());
        data.wardenForm = false;
        clearBlindness(player);
        applyFormStats(player, false);
        burst(player, 50);
        AbilityUtil.sound(player, SoundEvents.WARDEN_DIG, 1.1f, 0.9f);
        sendForm(player, false);
        OmniLogic.applyHealthBonus(player, data);
        // Every exit costs exhaustion (death-save longest,
        // applied by tryDeathSave messaging on top).
        applyExhaustion(player, data,
                weaknessSeconds(inForm, exit),
                weaknessAmp(inForm, exit));
        OmniLogic.sync(player);
    }

    private static void applyFormStats(ServerPlayer player, boolean form) {
        AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance kb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        AttributeInstance tough = player.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (armor != null) {
            armor.removeModifier(ARMOR_MOD);
            if (form) armor.addPermanentModifier(new AttributeModifier(
                    ARMOR_MOD, "omni_warden_armor", FORM_ARMOR,
                    AttributeModifier.Operation.ADDITION));
        }
        if (speed != null) {
            speed.removeModifier(SPEED_MOD);
            if (form) speed.addPermanentModifier(new AttributeModifier(
                    SPEED_MOD, "omni_warden_heavy", -0.08,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        if (kb != null) {
            kb.removeModifier(KB_MOD);
            if (form) kb.addPermanentModifier(new AttributeModifier(
                    KB_MOD, "omni_warden_kb", FORM_KB_RESIST,
                    AttributeModifier.Operation.ADDITION));
        }
        if (tough != null) {
            tough.removeModifier(TOUGH_MOD);
            if (form) tough.addPermanentModifier(new AttributeModifier(
                    TOUGH_MOD, "omni_warden_tough", FORM_TOUGHNESS,
                    AttributeModifier.Operation.ADDITION));
        }
    }

    /**
     * Death-save: lethal hit in form reverts you instead of killing.
     * @return true if the hit should be cancelled.
     */
    public static boolean tryDeathSave(ServerPlayer player, float amount) {
        boolean[] saved = {false};
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.wardenForm || !data.powerId.equals("warden")) return;
            if (player.getHealth() - amount > 0) return;
            saved[0] = true;
            data.battleMode = false;
            revert(player, data, Exit.DEATH_SAVE);
            player.setHealth(8f); // 4 hearts
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
            burst(player, 90);
            AbilityUtil.sound(player, SoundEvents.WARDEN_DEATH, 1.2f, 0.8f);
            player.sendSystemMessage(Component.literal(
                    "🦇 The Warden form shattered instead of you dying! "
                            + "Exhausted - Battle Mode locked.")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            OmniLogic.sync(player);
        });
        return saved[0];
    }

    /** Tank: form takes 45% less damage (on top of armor). */
    /** Deep Ear passive (dev44): THE WARDEN takes half
     *  sonic-boom damage in any form. Pure. */
    public static float sonicPassiveDamage(float amount,
                                           String powerId) {
        return "warden".equals(powerId) ? amount * 0.5f : amount;
    }

    public static float reduceDamage(ServerPlayer player, float amount) {
        boolean[] form = {false};
        OmniCapability.get(player).ifPresent(d -> form[0] = d.wardenForm);
        return form[0] ? amount * FORM_DAMAGE_TAKEN : amount;
    }

    // ---------------- abilities ----------------

    /**
     * 1 Super Punch (v2.3.0: a REAL punch). The arm visibly pulls
     * back and slams forward (CastType.PUNCH pose + vanilla swing,
     * first AND third person, warden arm in form). Melee reach
     * only (~3.5 blocks battle incl. small shockwave, ~3 normal) -
     * no more hitting things metres away. Normal = weak, 3s cd.
     */
    public static void punch(ServerPlayer player, float scale, int powerTier) {
        OmniCapability.get(player).ifPresent(data -> {
            long now = player.level().getGameTime();
            if (now < data.punchCooldownEnd) return;
            boolean battle = data.battleMode && data.wardenForm;
            data.punchCooldownEnd = now + (battle ? PUNCH_CD_BATTLE_TICKS : 60); // wiki 1.8s / 3s
            if (!(player.level() instanceof ServerLevel level)) return;
            // Windup whoosh while the fist pulls back.
            AbilityUtil.sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 0.7f);
            if (battle) {
                Fx.charge(player, ParticleTypes.SCULK_SOUL,
                        Fx.dust(0x14B8A6, 1.8f), 5, 1.6);
            }
            // Hit lands at tick 5, exactly when the arm is extended.
            Fx.schedule(level, PUNCH_HIT_TICK, () -> {
                if (!player.isAlive()) return;
                // Vanilla swing too: first-person hand + arm motion
                // for everyone, on top of the PUNCH pose.
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
                Vec3 look = player.getLookAngle();
                double frontDist = battle ? PUNCH_FRONT_BATTLE : PUNCH_FRONT_NORMAL;
                double radius = battle ? PUNCH_RADIUS_BATTLE : PUNCH_RADIUS_NORMAL;
                Vec3 front = player.position()
                        .add(look.x * frontDist, 0.4, look.z * frontDist);
                Fx.burst(level, Fx.dust(0x0E3B3B, 2.0f),
                        front.add(0, 0.8, 0), battle ? 22 : 10, 0.45, 0.1);
                if (battle) {
                    // Battle fist cracks the ground in front
                    // (dev12): spoke pattern, stone/soft only,
                    // gated + repair-tracked. Normal punch:
                    // no terrain (weak human fist).
                    UltDestruction.crackSurface(level,
                            front, 2.2, 12, 1.6f, 6, 0x14B8A6);
                    Fx.burst(level, ParticleTypes.SONIC_BOOM,
                            front.add(0, 0.8, 0), 1, 0.2, 0);
                    // Small shockwave ring - fist range, not ranged.
                    Fx.expandingRing(level, Fx.dust(0x14B8A6, 1.7f),
                            player.position().add(0, 0.2, 0), 0.4, 3.0, 6, 1);
                }
                Fx.shake(player, battle ? 0.45f : 0.2f, 5f, 9);
                boolean hit = false;
                for (LivingEntity e : AbilityUtil.nearby(player, front, radius)) {
                    // Must actually be in front of the fist.
                    Vec3 to = e.position().subtract(player.position());
                    if (to.lengthSqr() > 0.01
                            && to.normalize().dot(new Vec3(look.x, 0, look.z)
                                    .normalize()) < 0.25) continue;
                    float dmg = battle ? PUNCH_DMG_BATTLE * scale : 4f;
                    if (battle) disableShield(e);
                    AbilityUtil.hurt(player, e, dmg);
                    e.setDeltaMovement(look.x * (battle ? 1.9 : 1.0), 0.55,
                            look.z * (battle ? 1.9 : 1.0));
                    e.hurtMarked = true;
                    hit = true;
                }
                AbilityUtil.sound(player, hit
                        ? SoundEvents.WARDEN_ATTACK_IMPACT
                        : SoundEvents.PLAYER_ATTACK_SWEEP,
                        1.1f, hit ? 0.7f : 1.1f);
            });
            OmniLogic.sync(player);
        });
    }

    /**
     * dev61 owner: in Warden mode the ATTACK button also
     * punches like the mob - empty-hand melee in Battle
     * form deals wiki 30 at full charge (vanilla charge
     * curve when spammed) and disables raised shields.
     * Held weapons keep their own damage (fist is best).
     * Called from ModEvents LivingHurtEvent.
     */
    public static void attackPunch(
            net.minecraftforge.event.entity.living
                    .LivingHurtEvent event) {
        if (!(event.getSource().getEntity()
                instanceof ServerPlayer attacker)) return;
        if (!event.getSource().is(net.minecraft.world
                .damagesource.DamageTypes.PLAYER_ATTACK)) return;
        if (event.getEntity() == attacker) return;
        if (!attacker.getMainHandItem().isEmpty()) return;
        boolean[] form = {false};
        OmniCapability.get(attacker).ifPresent(d ->
                form[0] = d.wardenForm && d.battleMode
                        && d.powerId.equals("warden"));
        if (!form[0]) return;
        float dmg = attackPunchDamage(
                attacker.getAttackStrengthScale(0.5f));
        if (dmg > event.getAmount()) event.setAmount(dmg);
        disableShield(event.getEntity());
        AbilityUtil.sound(attacker,
                SoundEvents.WARDEN_ATTACK_IMPACT, 1.0f, 0.75f);
    }

    /** 2 Sculk Shockwave (dev59, replaces Carry): detect +
     *  highlight every mob/player within 10 blocks, then a
     *  sculk shockwave damages + knocks them back. */
    public static void shockwave(ServerPlayer player, float scale,
                                 int powerTier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        List<LivingEntity> targets = AbilityUtil.nearby(
                player, player.position(), SHOCKWAVE_RADIUS);
        // Detect first: bright outline on everyone nearby.
        for (LivingEntity e : targets) {
            e.addEffect(new MobEffectInstance(
                    MobEffects.GLOWING, 80, 0, false, false));
        }
        AbilityUtil.sound(player, SoundEvents.WARDEN_ROAR, 1.2f, 0.8f);
        Fx.schedule(level, 6, () -> {
            if (!player.isAlive()) return;
            AbilityUtil.sound(player,
                    SoundEvents.WARDEN_SONIC_BOOM, 1.2f, 0.7f);
            // Sculk rings rolling out to the full 10 blocks.
            for (int i = 0; i < 3; i++) {
                Fx.expandingRing(level, Fx.dust(0x14B8A6, 2.0f),
                        player.position().add(0, 0.25, 0),
                        0.5 + i * 2.5, 3.5 + i * 3.0, 8, 1);
                Fx.expandingRing(level, Fx.dust(0x0E3B3B, 2.2f),
                        player.position().add(0, 0.7, 0),
                        0.3 + i * 2.5, 3.0 + i * 3.0, 8, 1);
            }
            Fx.burst(level, ParticleTypes.SCULK_SOUL,
                    player.position().add(0, 1.0, 0), 40, 2.5, 0.12);
            Fx.shake(player, 0.7f, 5f, 10);
            for (LivingEntity e : AbilityUtil.nearby(
                    player, player.position(), SHOCKWAVE_RADIUS)) {
                Vec3 away = e.position().subtract(player.position());
                double dist = Math.sqrt(away.x * away.x
                        + away.z * away.z);
                AbilityUtil.hurt(player, e,
                        shockwaveDamage(dist, scale));
                Vec3 dir = dist > 0.01
                        ? new Vec3(away.x / dist, 0, away.z / dist)
                        : player.getLookAngle();
                double push = 1.6 - 0.8 * Math.min(1,
                        dist / SHOCKWAVE_RADIUS);
                e.setDeltaMovement(dir.x * push, 0.55,
                        dir.z * push);
                e.hurtMarked = true;
            }
        });
    }

    /** Any sculk-family block counts: natural deep-dark spread,
     *  catalyst-grown spread, or the patch this move places.
     *  Pure block test, unit-pinned via the family list below. */
    public static boolean isSculkFamily(net.minecraft.world.level.block.Block block) {
        return block == Blocks.SCULK || block == Blocks.SCULK_VEIN
                || block == Blocks.SCULK_CATALYST
                || block == Blocks.SCULK_SENSOR
                || block == Blocks.CALIBRATED_SCULK_SENSOR
                || block == Blocks.SCULK_SHRIEKER;
    }

    /** Standing on sculk: feet block, block below, or any of the
     *  3x3 below (edge of a natural spread still counts). */
    public static boolean standingOnSculk(ServerLevel level, ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        if (isSculkFamily(level.getBlockState(feet).getBlock())) return true;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (isSculkFamily(level.getBlockState(
                    feet.offset(dx, -1, dz)).getBlock())) return true;
        }
        return false;
    }

    /** Sculk spread effect: teal rings crawl outward over the
     *  ground with soul motes - reads as sculk spreading, no flash. */
    private static void spreadEffect(ServerLevel level, Vec3 center) {
        Vec3 ground = new Vec3(center.x, Math.floor(center.y) + 0.15, center.z);
        for (int step = 0; step < 3; step++) {
            final int s = step;
            Fx.schedule(level, s * 4, () -> {
                Fx.expandingRing(level, Fx.dust(0x14B8A6, 1.9f),
                        ground, 0.5 + s * 0.9, 1.6 + s * 0.9, 6, 1);
                Fx.burst(level, ParticleTypes.SCULK_SOUL,
                        ground.add(0, 0.25, 0), 10, 0.7 + s * 0.5, 0.04);
                Fx.burst(level, ParticleTypes.SCULK_CHARGE_POP,
                        ground.add(0, 0.1, 0), 8, 0.6 + s * 0.5, 0.02);
            });
        }
    }

    /** 3 Sculk Dive: cast spreads a patch; sneak ON any sculk
     *  (natural spread included) to dive; sneak+cast to emerge. */
    public static void sculkDive(ServerPlayer player, float scale, int powerTier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (isDiving(player)) { emerge(player, false); return; }
        if (player.isShiftKeyDown()) {
            // Burrow: on any sculk - natural, spread, or your patch.
            boolean onSculk = standingOnSculk(level, player)
                    || (PATCHES.containsKey(player.getUUID())
                        && PATCHES.get(player.getUUID()).center()
                                .distSqr(player.blockPosition()) < 25);
            if (!onSculk) {
                player.displayClientMessage(Component.literal(
                        "Sculk Dive: sneak on sculk (natural spread works), or cast to spread a patch!")
                        .withStyle(ChatFormatting.RED), true);
                refund(player);
                return;
            }
            burrow(player);
            return;
        }
        // Spread a temporary 3x3 sculk patch at feet (restores
        // in 25s), centre first then ring - visible spread.
        // Natural ground only: gated, protected/valuable/hard
        // blocks never convert, originals crash-registered.
        restorePatch(player.getUUID());
        BlockPos center = player.blockPosition().below();
        if (!UltDestruction.terrainAllowed(level,
                center.getCenter())) {
            refund(player);
            return;
        }
        Map<BlockPos, BlockState> originals = new HashMap<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos pos = center.offset(dx, 0, dz);
            BlockState old = level.getBlockState(pos);
            float hardness = old.getDestroySpeed(level, pos);
            if (old.isAir() || level.getBlockEntity(pos) != null
                    || hardness < 0 || hardness > 3.0f
                    || UltDestruction.isProtected(old.getBlock(),
                            hardness, false)
                    || !UltDestruction.allowedAt(level, pos)) {
                continue;
            }
            originals.put(pos.immutable(), old);
            TempBlocks.register(level, pos, old);
            BlockState sculk = (dx == 0 && dz == 0
                    ? Blocks.SCULK_CATALYST : Blocks.SCULK).defaultBlockState();
            if (dx == 0 && dz == 0) {
                level.setBlock(pos, sculk, 3);
            } else {
                // Ring converts a beat later = spread, only if
                // the original block is still untouched.
                Fx.schedule(level, 5, () -> {
                    if (level.getBlockState(pos).equals(old)) {
                        level.setBlock(pos, sculk, 3);
                    }
                });
            }
        }
        PATCHES.put(player.getUUID(), new Patch(level, originals,
                level.getGameTime() + 500, center.immutable()));
        spreadEffect(level, player.position());
        burst(player, 30);
        AbilityUtil.sound(player, SoundEvents.SCULK_BLOCK_SPREAD, 1.1f, 0.8f);
        AbilityUtil.sound(player, SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.6f, 0.9f);
        player.displayClientMessage(Component.literal(
                "🖤 Sculk spreads! Sneak on it to dive underground")
                .withStyle(ChatFormatting.DARK_AQUA), true);
    }

    private static void refund(ServerPlayer player) {
        OmniCapability.get(player).ifPresent(d -> {
            d.stamina = Math.min(d.maxStamina(), d.stamina + OmniLogic.lastPaidCost);
            OmniLogic.sync(player);
        });
    }

    private static void burrow(ServerPlayer player) {
        GameType prev = player.gameMode.getGameModeForPlayer();
        OWNERS.put(player.getUUID(), player);
        DIVING.put(player.getUUID(), new Dive(prev, player.position(),
                player.getY(), player.level().getGameTime() + 300)); // 15s air
        burst(player, 60);
        if (player.level() instanceof ServerLevel lvl) {
            spreadEffect(lvl, player.position());
        }
        AbilityUtil.sound(player, SoundEvents.WARDEN_DIG, 1.2f, 0.8f);
        player.setGameMode(GameType.SPECTATOR);
        player.teleportTo(player.getX(), player.getY() - 2.5, player.getZ());
        player.displayClientMessage(Component.literal(
                "🖤 Underground! Move below the surface, sneak+cast to emerge (15s air)")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), true);
    }

    public static void emerge(ServerPlayer player, boolean forced) {
        Dive dive = DIVING.remove(player.getUUID());
        if (dive == null) return;
        // Rise to the surface above current position.
        if (player.level() instanceof ServerLevel level) {
            BlockPos pos = player.blockPosition();
            int y = pos.getY();
            while (y < level.getMaxBuildHeight() - 2
                    && !level.getBlockState(new BlockPos(pos.getX(), y, pos.getZ())).isAir()) {
                y++;
            }
            player.setGameMode(dive.prevMode() == GameType.SPECTATOR
                    ? GameType.SURVIVAL : dive.prevMode());
            player.teleportTo(pos.getX() + 0.5, y + 0.1, pos.getZ() + 0.5);
        }
        player.fallDistance = 0;
        applyBlindness(player); // blind in form - outlines only
        burst(player, 70);
        if (player.level() instanceof ServerLevel lvl) {
            spreadEffect(lvl, player.position());
        }
        AbilityUtil.sound(player, SoundEvents.WARDEN_EMERGE, 1.2f, 0.9f);
        AbilityUtil.sound(player, SoundEvents.WARDEN_ROAR, 0.9f, 1.0f);
        player.displayClientMessage(Component.literal(forced
                ? "🖤 Out of air - you burst from the ground!"
                : "🖤 The Warden emerges!")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), true);
    }

    private static void restorePatch(UUID owner) {
        Patch patch = PATCHES.remove(owner);
        if (patch == null) return;
        patch.originals().forEach((pos, state) -> {
            // Only restore if our sculk is still there (don't undo edits).
            if (patch.level().getBlockState(pos).is(Blocks.SCULK)
                    || patch.level().getBlockState(pos).is(Blocks.SCULK_CATALYST)) {
                patch.level().setBlock(pos, state, 3);
            }
            TempBlocks.unregister(patch.level(), pos);
        });
    }

    /** 4 Darkness Roar: blindness + darkness around you. */
    public static void roar(ServerPlayer player, float scale, int powerTier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        AbilityUtil.sound(player, SoundEvents.WARDEN_ROAR, 1.3f, 0.9f);
        Fx.burst(level, ParticleTypes.SONIC_BOOM,
                player.position().add(0, 1.5, 0), 4, 0.6, 0);
        Fx.expandingRing(level, Fx.dust(0x0E3B3B, 2.2f),
                player.position().add(0, 1.2, 0), 0.5, 10, 10, 1);
        Fx.shakeNearby(level, player.position(), 12, 0.8f, 3f, 12);
        for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 10)) {
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0));
            e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0));
            if (e instanceof Player victim) {
                victim.displayClientMessage(Component.literal(
                        "🦇 Darkness! The Warden roars...")
                        .withStyle(ChatFormatting.DARK_AQUA), true);
            }
        }
    }

    /** 5 Sonic Boom: piercing beam. Battle strong, normal weak. */
    public static void sonicBoom(ServerPlayer player, float scale, int powerTier) {
        OmniCapability.get(player).ifPresent(data -> {
            long now = player.level().getGameTime();
            if (now < data.boomCooldownEnd) {
                player.displayClientMessage(Component.literal(
                        "Sonic Boom ready in "
                        + ((data.boomCooldownEnd - now + 19) / 20) + "s")
                        .withStyle(ChatFormatting.YELLOW), true);
                refund(player);
                return;
            }
            boolean battle = data.battleMode && data.wardenForm;
            data.boomCooldownEnd = now + (battle ? 2400 : 200); // ult 120s battle / weak 10s
            if (!(player.level() instanceof ServerLevel level)) return;
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            double range = battle ? 22 : 15;
            AbilityUtil.sound(player, SoundEvents.WARDEN_SONIC_CHARGE, 1.1f, 1.0f);
            Fx.schedule(level, 6, () -> {
                if (!player.isAlive()) return;
                AbilityUtil.sound(player, SoundEvents.WARDEN_SONIC_BOOM, 1.3f, 1.0f);
                Vec3 from = player.getEyePosition();
                Vec3 dir = player.getLookAngle();
                for (double d = 1; d <= range; d += 1.1) {
                    Vec3 p = from.add(dir.scale(d));
                    com.omni.power.Fx.burst(level, ParticleTypes.SONIC_BOOM, new net.minecraft.world.phys.Vec3(p.x, p.y, p.z), 1, 0, 0);
                }
                Fx.shake(player, battle ? 1.1f : 0.4f, 6f, 12);
                // ULT destruction (v2.8.0): battle-form boom tears
                // a tunnel through blocks. Weak normal boom: none.
                if (battle && player.level() instanceof ServerLevel lvl) {
                    UltDestruction.destroyBeam(lvl, from, dir, range,
                            UltDestruction.SONIC.rx(), 0x14B8A6);
                }
                // Piercing: everyone in the beam line takes it.
                for (LivingEntity e : AbilityUtil.nearby(player,
                        from.add(dir.scale(range / 2)), range / 2 + 2)) {
                    Vec3 to = e.getEyePosition().subtract(from);
                    double along = to.dot(dir);
                    if (along < 0 || along > range) continue;
                    double perp = to.subtract(dir.scale(along)).length();
                    if (perp > 1.6) continue;
                    float dmg = battle ? SONIC_DMG_BATTLE * scale : 5f;
                    if (battle) {
                        // Wiki sonic boom ignores armor (and
                        // shields): real sonic_boom type.
                        e.hurt(player.damageSources()
                                .sonicBoom(player), dmg);
                    } else {
                        AbilityUtil.hurt(player, e, dmg);
                    }
                    e.setDeltaMovement(dir.x * 1.2, 0.35, dir.z * 1.2);
                    e.hurtMarked = true;
                }
            });
            OmniLogic.sync(player);
        });
    }

    /**
     * Main Power switched away from THE WARDEN (dev12):
     * form ends NOW - blindness/stats/carry/dive stripped,
     * viewers told - but Battle mode stays (the new power
     * shows immediately) and no exhaustion is owed (an
     * admin override is not a voluntary revert; cleanup()
     * below is the death/logout path that owes it and
     * forces Normal). Caller re-applies health + syncs.
     */
    public static void cleanupForPowerSwitch(ServerPlayer player) {
        if (isDiving(player)) emerge(player, true);
        restorePatch(player.getUUID());
        OmniCapability.get(player).ifPresent(data -> {
            if (!data.wardenForm) return;
            FORM_SINCE.remove(player.getUUID());
            data.wardenForm = false;
            clearBlindness(player);
            applyFormStats(player, false);
            sendForm(player, false);
        });
    }

    /** Cleanup on death/logout/dimension. */
    public static void cleanup(ServerPlayer player) {
        SNEAK_DIVE_TICKS.remove(player.getUUID());
        SNEAK_DIVE_MSG.remove(player.getUUID());
        if (isDiving(player)) emerge(player, true);
        restorePatch(player.getUUID());
        OmniCapability.get(player).ifPresent(data -> {
            if (data.wardenForm) {
                // Logout/death/dimension in form: exhaustion is
                // OWED, applied on login/respawn (no bypass).
                long inForm = formSeconds(player);
                FORM_SINCE.remove(player.getUUID());
                data.pendingWeaknessSeconds =
                        weaknessSeconds(inForm, Exit.VOLUNTARY);
                data.pendingWeaknessAmp =
                        weaknessAmp(inForm, Exit.VOLUNTARY);
                data.wardenForm = false;
                data.battleMode = false;
                clearBlindness(player);
                applyFormStats(player, false);
                sendForm(player, false);
            }
        });
    }

    private static final Map<UUID, ServerPlayer> OWNERS = new HashMap<>();
    private static ServerPlayer findPlayer(
            net.minecraft.server.MinecraftServer server, UUID id) {
        ServerPlayer p = OWNERS.get(id);
        return p != null && !p.isRemoved() ? p : null;
    }

    /** Per server tick: dive bounds, patch restore, drain. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        // Dive bounds: stay underground, near origin, air timer.
        List<UUID> emergeList = new ArrayList<>();
        DIVING.forEach((ownerId, dive) -> {
            ServerPlayer owner = findPlayer(server, ownerId);
            if (owner == null) { emergeList.add(ownerId); return; }
            long now = owner.level().getGameTime();
            if (now >= dive.expiryTick()) { emergeList.add(ownerId); return; }
            double maxY = dive.surfaceY() - 1.2;
            double dx = owner.getX() - dive.origin().x;
            double dz = owner.getZ() - dive.origin().z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double x = owner.getX(), z = owner.getZ();
            if (dist > 24) {
                x = dive.origin().x + dx / dist * 24;
                z = dive.origin().z + dz / dist * 24;
            }
            if (owner.getY() > maxY || dist > 24) {
                owner.teleportTo(x, Math.min(owner.getY(), maxY), z);
            }
            if (now % 20 == 0) {
                owner.displayClientMessage(Component.literal(
                        "🖤 Air: " + ((dive.expiryTick() - now) / 20) + "s")
                        .withStyle(ChatFormatting.DARK_AQUA), true);
            }
        });
        emergeList.forEach(id -> {
            ServerPlayer owner = findPlayer(server, id);
            if (owner != null) emerge(owner, true);
            else DIVING.remove(id);
        });

        // Patch restore timers.
        List<UUID> expired = new ArrayList<>();
        PATCHES.forEach((ownerId, patch) -> {
            if (patch.level().getGameTime() >= patch.restoreTick()) expired.add(ownerId);
        });
        expired.forEach(WardenForm::restorePatch);
    }

    /** Per-player tick (staggered by caller): form drain + heartbeat. */
    public static void playerTick(ServerPlayer player, OmniData data) {
        if (!data.wardenForm) { SNEAK_DIVE_TICKS.remove(player.getUUID()); return; }
        // dev23 owner: sneak ON sculk to dive - natural deep-dark
        // spread counts, no patch/cast needed. Hold sneak 0.5s
        // standing on sculk in Battle form (20 stamina).
        if (!isDiving(player) && player.isShiftKeyDown()
                && player.onGround()
                && player.level() instanceof ServerLevel lvl
                && standingOnSculk(lvl, player)) {
            int held = SNEAK_DIVE_TICKS.merge(player.getUUID(), 1, Integer::sum);
            if (held == 5) spreadEffect(lvl, player.position());
            if (held >= SNEAK_DIVE_HOLD_TICKS) {
                SNEAK_DIVE_TICKS.remove(player.getUUID());
                if (data.stamina >= DIVE_STAMINA_COST) {
                    data.stamina -= DIVE_STAMINA_COST;
                    burrow(player);
                    OmniLogic.sync(player);
                } else {
                    long now = player.level().getGameTime();
                    if (now - SNEAK_DIVE_MSG.getOrDefault(player.getUUID(), 0L) > 60) {
                        SNEAK_DIVE_MSG.put(player.getUUID(), now);
                        player.displayClientMessage(Component.literal(
                                "Sculk Dive needs " + (int) DIVE_STAMINA_COST + " stamina!")
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
            }
        } else {
            SNEAK_DIVE_TICKS.remove(player.getUUID());
        }
        // Keep the blindness continuous while transformed.
        if ((player.tickCount + player.getId()) % 20 == 0) {
            applyBlindness(player);
        }
        data.stamina -= FORM_DRAIN_PER_SEC / 20f;
        if ((player.tickCount + player.getId()) % 40 == 0) {
            AbilityUtil.sound(player, SoundEvents.WARDEN_HEARTBEAT, 0.9f, 1.0f);
            if (player.level() instanceof ServerLevel level) {
                com.omni.power.Fx.burst(level, ParticleTypes.SCULK_SOUL, new net.minecraft.world.phys.Vec3(player.getX(), player.getY() + 1.6, player.getZ()), 3, 0.5, 0.02);
            }
        }
        if (data.stamina <= 0) {
            data.stamina = 0;
            data.battleMode = false;
            revert(player, data, Exit.FORCED);
            player.displayClientMessage(Component.literal(
                    "🦇 Charge empty - Warden form ended.")
                    .withStyle(ChatFormatting.YELLOW), true);
            OmniLogic.sync(player);
        }
    }
}
