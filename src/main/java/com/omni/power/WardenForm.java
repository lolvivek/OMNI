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

    // Carry state (one carried entity per warden).
    private static final Map<UUID, LivingEntity> CARRYING = new HashMap<>();
    private static final Map<UUID, Long> CARRY_SINCE = new HashMap<>();
    // Sculk patches: restore originals later.
    private record Patch(ServerLevel level, Map<BlockPos, BlockState> originals,
                         long restoreTick, BlockPos center) {}
    private static final Map<UUID, Patch> PATCHES = new HashMap<>();
    // Dive state.
    private record Dive(GameType prevMode, Vec3 origin, double surfaceY,
                        long expiryTick) {}
    private static final Map<UUID, Dive> DIVING = new HashMap<>();

    public static boolean isDiving(ServerPlayer p) { return DIVING.containsKey(p.getUUID()); }
    public static boolean isCarrying(ServerPlayer p) { return CARRYING.containsKey(p.getUUID()); }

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
        OmniLogic.applyHealthBonus(player, data); // +10 HP in form
        player.heal(10f);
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
        dropCarry(player, false);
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
        if (armor != null) {
            armor.removeModifier(ARMOR_MOD);
            if (form) armor.addPermanentModifier(new AttributeModifier(
                    ARMOR_MOD, "omni_warden_armor", 8,
                    AttributeModifier.Operation.ADDITION));
        }
        if (speed != null) {
            speed.removeModifier(SPEED_MOD);
            if (form) speed.addPermanentModifier(new AttributeModifier(
                    SPEED_MOD, "omni_warden_slow", -0.28,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        if (kb != null) {
            kb.removeModifier(KB_MOD);
            if (form) kb.addPermanentModifier(new AttributeModifier(
                    KB_MOD, "omni_warden_kb", 0.7,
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

    /** Tank: form takes 30% less damage (on top of +8 armor). */
    public static float reduceDamage(ServerPlayer player, float amount) {
        boolean[] form = {false};
        OmniCapability.get(player).ifPresent(d -> form[0] = d.wardenForm);
        return form[0] ? amount * 0.70f : amount;
    }

    // ---------------- abilities ----------------

    /**
     * 1 Super Punch (v2.3.0: a REAL punch). The arm visibly pulls
     * back and slams forward (CastType.PUNCH pose + vanilla swing,
     * first AND third person, warden arm in form). Melee reach
     * only (~3.5 blocks battle incl. small shockwave, ~3 normal) -
     * no more hitting things metres away. Normal = weak, 3s cd.
     */
    public static void punch(ServerPlayer player, float scale, int mastery) {
        OmniCapability.get(player).ifPresent(data -> {
            long now = player.level().getGameTime();
            if (now < data.punchCooldownEnd) return;
            boolean battle = data.battleMode && data.wardenForm;
            data.punchCooldownEnd = now + (battle ? 30 : 60); // 1.5s / 3s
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
                    float dmg = battle ? 5.5f * scale : 3f; // ~8-11 battle, 3 normal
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

    /** 2 Carry: pick up aimed entity overhead, cast again to throw. */
    public static void carry(ServerPlayer player, float scale, int mastery) {
        if (isCarrying(player)) { dropCarry(player, true); return; }
        LivingEntity target = AbilityUtil.targetEntity(player, 7);
        if (target == null || target.getBbWidth() > 2.2f
                || target.getMaxHealth() > 150f
                || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            player.displayClientMessage(Component.literal(
                    "Carry: aim at someone close to pick them up!")
                    .withStyle(ChatFormatting.RED), true);
            OmniCapability.get(player).ifPresent(d -> {
                d.stamina = Math.min(d.maxStamina(),
                        d.stamina + OmniLogic.lastPaidCost);
                OmniLogic.sync(player);
            });
            return;
        }
        CARRYING.put(player.getUUID(), target);
        OWNERS.put(player.getUUID(), player);
        CARRY_SINCE.put(player.getUUID(), player.level().getGameTime());
        target.setNoGravity(true);
        target.fallDistance = 0;
        AbilityUtil.sound(player, SoundEvents.WARDEN_AGITATED, 1.0f, 0.8f);
        player.displayClientMessage(Component.literal(
                "🦇 Carrying! Cast again to THROW")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD), true);
        if (target instanceof Player victim) {
            victim.displayClientMessage(Component.literal(
                    "Carried by the Warden! You break free in 3s...")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    public static void dropCarry(ServerPlayer player, boolean throwIt) {
        LivingEntity e = CARRYING.remove(player.getUUID());
        CARRY_SINCE.remove(player.getUUID());
        if (e == null || !e.isAlive()) return;
        e.setNoGravity(false);
        e.fallDistance = 0;
        if (throwIt) {
            Vec3 look = player.getLookAngle();
            e.setDeltaMovement(look.x * 1.7, Math.max(0.4, look.y * 1.7 + 0.5),
                    look.z * 1.7);
            AbilityUtil.hurt(player, e, 4f);
            AbilityUtil.sound(player, SoundEvents.WARDEN_ATTACK_IMPACT, 1.1f, 0.8f);
        } else {
            e.setDeltaMovement(0, -0.1, 0);
        }
        e.hurtMarked = true;
    }

    /** 3 Sculk Dive: place patch / sneak to burrow / sneak to emerge. */
    public static void sculkDive(ServerPlayer player, float scale, int mastery) {
        if (!(player.level() instanceof ServerLevel level)) return;
        if (isDiving(player)) { emerge(player, false); return; }
        if (player.isShiftKeyDown()) {
            // Burrow: must be on/near sculk (your patch or natural).
            BlockPos below = player.blockPosition().below();
            boolean onSculk = level.getBlockState(below).is(Blocks.SCULK)
                    || level.getBlockState(player.blockPosition()).is(Blocks.SCULK)
                    || (PATCHES.containsKey(player.getUUID())
                        && PATCHES.get(player.getUUID()).center()
                                .distSqr(player.blockPosition()) < 25);
            if (!onSculk) {
                player.displayClientMessage(Component.literal(
                        "Sculk Dive: place a sculk patch first (cast), stand on it, sneak+cast to burrow!")
                        .withStyle(ChatFormatting.RED), true);
                refund(player);
                return;
            }
            burrow(player);
            return;
        }
        // Place a temporary 3x3 sculk patch at feet (restores in 25s).
        restorePatch(player.getUUID());
        BlockPos center = player.blockPosition().below();
        Map<BlockPos, BlockState> originals = new HashMap<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos pos = center.offset(dx, 0, dz);
            BlockState old = level.getBlockState(pos);
            if (old.isAir() || level.getBlockEntity(pos) != null
                    || old.getDestroySpeed(level, pos) < 0) continue;
            originals.put(pos.immutable(), old);
            level.setBlock(pos, (dx == 0 && dz == 0
                    ? Blocks.SCULK_CATALYST : Blocks.SCULK).defaultBlockState(), 3);
        }
        PATCHES.put(player.getUUID(), new Patch(level, originals,
                level.getGameTime() + 500, center.immutable()));
        burst(player, 30);
        AbilityUtil.sound(player, SoundEvents.SCULK_BLOCK_SPREAD, 1.1f, 0.8f);
        AbilityUtil.sound(player, SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.6f, 0.9f);
        player.displayClientMessage(Component.literal(
                "🖤 Sculk patch placed! Sneak+cast on it to burrow underground")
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
        });
    }

    /** 4 Darkness Roar: blindness + darkness around you. */
    public static void roar(ServerPlayer player, float scale, int mastery) {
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
    public static void sonicBoom(ServerPlayer player, float scale, int mastery) {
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
                    level.sendParticles(ParticleTypes.SONIC_BOOM,
                            p.x, p.y, p.z, 1, 0, 0, 0, 0);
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
                    float dmg = battle ? 13f * scale : 3f; // ult ST budget / weak normal
                    AbilityUtil.hurt(player, e, dmg);
                    e.setDeltaMovement(dir.x * 1.2, 0.35, dir.z * 1.2);
                    e.hurtMarked = true;
                }
            });
            OmniLogic.sync(player);
        });
    }

    /** Cleanup on death/logout/switch. */
    public static void cleanup(ServerPlayer player) {
        dropCarry(player, false);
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

    /** Per server tick: carry steering, dive bounds, patch restore, drain. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        // Carry steering + player escape.
        List<UUID> drop = new ArrayList<>();
        CARRYING.forEach((ownerId, e) -> {
            ServerPlayer owner = findPlayer(server, ownerId);
            if (owner == null || !owner.isAlive() || !e.isAlive()) {
                drop.add(ownerId);
                if (e.isAlive()) { e.setNoGravity(false); e.fallDistance = 0; }
                return;
            }
            long since = CARRY_SINCE.getOrDefault(ownerId, 0L);
            if (e instanceof Player
                    && owner.level().getGameTime() - since >= 60) {
                drop.add(ownerId);
                e.setNoGravity(false);
                e.fallDistance = 0;
                ((Player) e).displayClientMessage(Component.literal(
                        "You broke free!").withStyle(ChatFormatting.GREEN), true);
                return;
            }
            Vec3 slot = owner.position().add(0, 2.6, 0)
                    .add(owner.getLookAngle().scale(0.8));
            e.setDeltaMovement(e.getDeltaMovement().scale(0.45)
                    .add(slot.subtract(e.position()).scale(0.32))); // damped carry
            e.hurtMarked = true;
            e.fallDistance = 0;
        });
        drop.forEach(id -> { CARRYING.remove(id); CARRY_SINCE.remove(id); });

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
        if (!data.wardenForm) return;
        // Keep the blindness continuous while transformed.
        if ((player.tickCount + player.getId()) % 20 == 0) {
            applyBlindness(player);
        }
        data.stamina -= FORM_DRAIN_PER_SEC / 20f;
        if ((player.tickCount + player.getId()) % 40 == 0) {
            AbilityUtil.sound(player, SoundEvents.WARDEN_HEARTBEAT, 0.9f, 1.0f);
            if (player.level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.SCULK_SOUL,
                        player.getX(), player.getY() + 1.6, player.getZ(),
                        3, 0.5, 0.5, 0.5, 0.02);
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
