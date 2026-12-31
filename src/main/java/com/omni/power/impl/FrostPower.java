package com.omni.power.impl;

import com.omni.registry.ModSounds;

import com.omni.entity.IceCrystalEntity;
import com.omni.power.Ability;
import com.omni.power.AbilityUtil;
import com.omni.power.CastType;
import com.omni.power.Fx;
import com.omni.power.Power;
import com.omni.power.UltDestruction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Frost power (v2.9.0). Ice-blue, real models/blocks, not
 * particles only (owner concept: docs/references/frost-concept.webp
 * - translucent spikes, zombie frozen in a clear ice prison,
 * flying crystal shard):
 *  - Frost Shard: flying ice-crystal MODEL projectile
 *  - Ice Dash: temporary real ice blocks form underfoot, melt
 *  - Glacial Prison: real ice-block cage around the target
 *  - Ice Spikes: ice-spike MODELS erupt from the ground in a line
 *  - Absolute Zero (ult): blizzard zone, ground freezes, spike
 *    ring. LOGICAL destruction: holes only where spikes pierce
 *    + fragile blocks shatter from cold. NO centre crater.
 * Awakens from freezing / powder snow / Stray near-death.
 * Own element: freezing damage never hurts a Frost player.
 * Balance (docs/BALANCE.md): shard base 5 = 3.5 dmg at M0,
 * ult total base 7.6 = ~15.5 at M100, no one-shot.
 */
public class FrostPower implements Power {
    @Override public String id() { return "frost"; }
    @Override public String displayName() { return "WINTERFALL"; }
    @Override public String description() {
        return "Winter lives in your veins.";
    }
    @Override public int color() { return 0x4FC3FF; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.SNOWFLAKE;
    }
    @Override public String originStory() { return "Freezing nearly stopped your heart; winter moved in instead. Passive Frostblood: cannot freeze at all, fast on ice, walk on water."; }
    @Override public String passiveName() { return "Frostblood"; }
    @Override public String passiveDescription() {
        return "You cannot freeze at all: powder snow, freeze damage and freeze effects never stick. Speed I on ice/snow. FROSTWALKER: walk on water (sneak = off).";
    }
    @Override public String capstoneTitle() { return "Winter Sovereign"; }

    // ---- pure balance helpers (unit-tested) ----
    /** Glacial Prison duration: players break out sooner. */
    public static int prisonTicks(boolean isPlayer, int tier) {
        if (isPlayer) return 40;              // 2s, and ice is mineable
        return tier >= 60 ? 100 : 80;      // 4-5s for mobs
    }
    /** Frost Shard base damage (x scale): 3.5 at M0. */
    public static float shardBaseDamage() { return 5f; }
    /** Absolute Zero total base damage over its pulses: ~15.5 at M100. */
    public static float ultBaseDamage() { return 12.5f; }

    private static BlockParticleOption iceBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.ICE.defaultBlockState());
    }

    /** WINTERFALL cannot freeze at all: powder snow, freeze
     *  damage and freeze effects never stick. */
    public static boolean cannotFreeze(LivingEntity e) {
        if (!(e instanceof net.minecraft.server.level.ServerPlayer sp))
            return false;
        boolean[] frost = {false};
        com.omni.capability.OmniCapability.get(sp).ifPresent(
                d -> frost[0] = "frost".equals(d.powerId));
        return frost[0];
    }

    /** Chill a target: slow + freeze ticks (never the caster,
     *  never a WINTERFALL player). */
    private static void chill(LivingEntity target, int slowTicks,
                              int amplifier, int freezeAdd) {
        if (cannotFreeze(target)) return;
        target.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SLOWDOWN, slowTicks, amplifier));
        target.setTicksFrozen(Math.min(
                target.getTicksRequiredToFreeze() + 60,
                target.getTicksFrozen() + freezeAdd));
    }

    /** Ground surface Y at x/z near startY (solid with air above). */
    private static double groundY(ServerLevel level, double x, double z,
                                  double startY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = (int) Math.floor(startY) + 3;
             y >= (int) Math.floor(startY) - 10; y--) {
            BlockPos pos = new BlockPos(bx, y, bz);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()
                    && !state.getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).isAir()) {
                return y + 1.0;
            }
        }
        return startY;
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - tier 0. Real crystal model projectile.
            new Ability("Frost Shard", 12f, 0,
                    "Hurl a flying ice crystal that slows and chills.",
                    CastType.POINT, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 from = player.getEyePosition()
                        .add(player.getLookAngle().scale(0.7));
                Fx.flash(level, from, 0x4FC3FF, tier);
                Fx.burst(level, ParticleTypes.SNOWFLAKE, from,
                        Fx.n(14, tier), 0.25, 0.05);
                IceCrystalEntity.shard(level, player, from,
                        player.getLookAngle(),
                        shardBaseDamage() * scale,
                        AbilityUtil.speedProjectileMul(player));
                AbilityUtil.sound(player, SoundEvents.GLASS_HIT, 0.9f, 1.8f);
                AbilityUtil.sound(player,
                        SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f, 1.6f);
            }),
            // Slot 1 - tier 15. Dash leaving real ice underfoot.
            new Ability("Ice Dash", 15f, 15,
                    "Slide forward on ice that forms under your feet.",
                    CastType.SPIN, false, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 look = player.getLookAngle();
                Vec3 from = player.position().add(0, 1, 0);
                Fx.flash(level, from, 0x4FC3FF, tier);
                Fx.burst(level, ParticleTypes.SNOWFLAKE, from,
                        Fx.n(36, tier), 0.55, 0.09);
                Fx.expandingRing(level, Fx.dust(0x9BE7FF, 1.6f),
                        player.position().add(0, 0.2, 0), 0.3, 1.9, 5, 1);
                player.setDeltaMovement(look.x * 1.75,
                        Math.max(0.36, look.y * 1.2), look.z * 1.75);
                player.hurtMarked = true;
                Fx.shake(player, 0.25f, 7f, 10);
                Fx.afterimage(player, Fx.dust(0x4FC3FF, 1.6f), 14);
                AbilityUtil.sound(player, SoundEvents.GLASS_STEP, 1.0f, 1.4f);
                AbilityUtil.sound(player,
                        SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.9f);
                // Temporary ice trail: convert the surface block
                // underfoot to ice (or freeze water), restore after
                // ~4.5s. Capped, protected blocks untouched.
                Set<BlockPos> trail = new HashSet<>();
                Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
                Fx.repeat(level, 1, 20, step -> {
                    if (!player.isAlive() || player.level() != level) return;
                    // Surface underfoot (dash is airborne briefly,
                    // so scan down a few blocks), 3 blocks wide.
                    for (int w = -1; w <= 1; w++) {
                    BlockPos under = null;
                    for (int d = 0; d <= 3 && under == null; d++) {
                        BlockPos cand = BlockPos.containing(
                                player.getX() + side.x * w,
                                player.getY() - 0.1 - d,
                                player.getZ() + side.z * w);
                        BlockState cs = level.getBlockState(cand);
                        if (cs.is(Blocks.WATER) || (!cs.isAir()
                                && !cs.getCollisionShape(level, cand)
                                        .isEmpty())) {
                            under = cand;
                        }
                    }
                    if (under != null && trail.size() < 42
                            && trail.add(under)) {
                        BlockState state = level.getBlockState(under);
                        boolean water = state.is(Blocks.WATER);
                        boolean solid = !state.isAir()
                                && !state.getCollisionShape(level, under).isEmpty()
                                && !state.is(Blocks.ICE)
                                && !state.is(Blocks.PACKED_ICE)
                                && !state.is(Blocks.BLUE_ICE)
                                && !UltDestruction.isProtected(state.getBlock(),
                                        state.getDestroySpeed(level, under),
                                        level.getBlockEntity(under) != null);
                        // dev12: converting the surface is a
                        // terrain change - gated, spawn-safe,
                        // crash-safe via TempBlocks.
                        if ((water || solid)
                                && UltDestruction.terrainAllowed(
                                        level, under.getCenter())
                                && UltDestruction.allowedAt(
                                        level, under)) {
                            BlockState original = state;
                            BlockPos placedAt = under;
                            com.omni.power.TempBlocks.register(
                                    level, under, original);
                            level.setBlock(under,
                                    Blocks.ICE.defaultBlockState(), 3);
                            Fx.burst(level, iceBits(), under.getCenter()
                                    .add(0, 0.55, 0), 5, 0.4, 0.06);
                            Fx.schedule(level, 90, () -> {
                                if (level.getBlockState(placedAt).is(Blocks.ICE)) {
                                    level.setBlock(placedAt, original, 3);
                                }
                                com.omni.power.TempBlocks
                                        .unregister(level, placedAt);
                            });
                        }
                    }
                    }
                    // Enemies you slide past get chilled.
                    for (LivingEntity e : AbilityUtil.nearby(
                            player, player.position(), 2.6)) {
                        chill(e, 45, 1, 50);
                    }
                });
            }),
            // Slot 2 - tier 35. Real ice-block cage.
            new Ability("Glacial Prison", 20f, 35,
                    "Trap your target inside real ice blocks.",
                    CastType.PUSH, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                LivingEntity target = AbilityUtil.targetEntity(player, 24);
                if (target == null) {
                    player.displayClientMessage(Component.literal(
                            "❄ No target in sight - no stamina spent")
                            .withStyle(ChatFormatting.AQUA), true);
                    com.omni.event.OmniLogic.refundLastCost(player);
                    AbilityUtil.sound(player,
                            ModSounds.POWER_DENY.get(), 0.6f, 0.6f);
                    return;
                }
                boolean isPlayer = target instanceof Player;
                boolean boss = target.getType() == EntityType.WARDEN
                        || target.getType() == EntityType.ENDER_DRAGON
                        || target.getType() == EntityType.WITHER;
                int ticks = prisonTicks(isPlayer, powerTier);
                Vec3 center = target.position();
                Fx.flash(level, center.add(0, 1, 0), 0x4FC3FF, tier);
                Fx.expandingRing(level, Fx.dust(0x9BE7FF, 1.7f),
                        center.add(0, 0.2, 0), 0.4, 2.2, 6, 1);
                Fx.burst(level, ParticleTypes.SNOWFLAKE,
                        center.add(0, 1, 0), Fx.n(40, tier), 0.8, 0.1);
                AbilityUtil.sound(player, SoundEvents.GLASS_PLACE, 1.1f, 0.8f);
                AbilityUtil.sound(player,
                        SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9f, 1.2f);
                if (boss) {
                    // Bosses cannot be caged - deep chill only.
                    chill(target, 100, 2, 140);
                    AbilityUtil.hurt(player, target, 4f * scale);
                    return;
                }
                // Cage: 3x3 ice ring, 2 high, ice cap. Target stands
                // in the air column (no suffocation), cannot walk or
                // jump out. Air cells only. QA dev12: a solid cage
                // is a terrain change, so it takes the full gate
                // (mobGriefing + ultBlockDestruction config +
                // spawn, like Giant Tree placement) plus the
                // per-block spawn check in placeIce. Gated = no
                // cage, but the chill/DoT below still land
                // (docs/DESTRUCTION.md gate rule: effects land,
                // terrain does not change - same as a boss cage).
                BlockPos base = target.blockPosition();
                List<BlockPos> placed = new ArrayList<>();
                if (UltDestruction.terrainAllowed(level, center)) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dz == 0) continue;
                            for (int dy = 0; dy <= 1; dy++) {
                                placeIce(level,
                                        base.offset(dx, dy, dz), placed);
                            }
                        }
                    }
                    placeIce(level, base.above(2), placed);
                }
                // Small damage over time + deep freeze while caged.
                int pulses = Math.max(1, ticks / 20);
                Fx.repeat(level, 20, pulses, step -> {
                    if (!target.isAlive() || !player.isAlive()) return;
                    if (target.position().distanceToSqr(center) > 9) return;
                    AbilityUtil.hurt(player, target, 1.1f * scale);
                    chill(target, 30, 4, 80);
                    Fx.burst(level, ParticleTypes.SNOWFLAKE,
                            target.position().add(0, 1, 0), 8, 0.5, 0.04);
                });
                // Melt: remove only ice we placed that is still ice.
                Fx.schedule(level, ticks, () -> {
                    for (BlockPos pos : placed) {
                        if (level.getBlockState(pos).is(Blocks.ICE)) {
                            level.setBlock(pos,
                                    Blocks.AIR.defaultBlockState(), 3);
                            Fx.burst(level, iceBits(), pos.getCenter(),
                                    6, 0.35, 0.08);
                        }
                        com.omni.power.TempBlocks
                                .unregister(level, pos);
                    }
                    Fx.soundAt(level, center, SoundEvents.GLASS_BREAK,
                            0.9f, 1.3f);
                });
            }),
            // Slot 3 - tier 60. Spike models erupt in a line.
            new Ability("Ice Spikes", 30f, 60,
                    "Ice spikes burst from the ground in front of you.",
                    CastType.SLAM, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 look = player.getLookAngle();
                Vec3 dir = new Vec3(look.x, 0, look.z);
                if (dir.lengthSqr() < 0.001) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                Vec3 origin = player.position();
                float yaw = player.getYRot();
                Set<UUID> hit = new HashSet<>();
                AbilityUtil.sound(player, SoundEvents.GLASS_BREAK, 1.0f, 0.7f);
                int spikes = 7;
                for (int i = 0; i < spikes; i++) {
                    int idx = i;
                    double dist = 2.4 + i * 1.8;
                    Vec3 side = new Vec3(-dir.z, 0, dir.x);
                    Vec3 at = origin.add(dir.scale(dist))
                            .add(side.scale(i % 2 == 0 ? 0.55 : -0.55));
                    Fx.schedule(level, i * 3, () -> {
                        if (!player.isAlive()) return;
                        double gy = groundY(level, at.x, at.z, origin.y);
                        boolean last = idx == spikes - 1;
                        float height = (last ? 3.9f : 2.5f)
                                + tier * 0.13f;
                        // Alternating lean like the concept art.
                        float tilt = (idx % 2 == 0 ? 13f : -10f);
                        IceCrystalEntity.spike(level,
                                new Vec3(at.x, gy, at.z), height,
                                tilt, yaw, 52);
                        // The spike pierces the ground at its
                        // own base (dev12): narrow, hardness-
                        // capped hole, far weaker than the
                        // Absolute Zero ring. Gated/recorded
                        // inside UltDestruction.
                        UltDestruction.burstPoints(level,
                                List.of(new Vec3(at.x, gy - 0.3,
                                        at.z)),
                                UltDestruction.ICE_SPIKE_SMALL,
                                0x4FC3FF); // cap 10/spike, 7 spikes
                        Vec3 center = new Vec3(at.x, gy + 0.4, at.z);
                        Fx.burst(level, iceBits(), center,
                                Fx.n(26, tier), 0.55, 0.16);
                        Fx.burst(level, ParticleTypes.SNOWFLAKE, center,
                                Fx.n(16, tier), 0.6, 0.08);
                        Fx.expandingRing(level, Fx.dust(0x9BE7FF, 1.6f),
                                new Vec3(at.x, gy + 0.15, at.z),
                                0.3, 1.7, 5, 1);
                        Fx.soundAt(level, center, SoundEvents.GLASS_BREAK,
                                1.0f, 0.9f + idx * 0.06f);
                        Fx.shakeNearby(level, center, 12, 0.55f, 2f, 7);
                        // Damage as the spike reaches full height.
                        Fx.schedule(level, 4, () -> {
                            for (LivingEntity e : AbilityUtil.nearby(
                                    player, center, 1.7)) {
                                if (!hit.add(e.getUUID())) continue;
                                AbilityUtil.hurt(player, e, 10f * scale); // strong slot
                                chill(e, 55, 2, 90);
                                Vec3 push = e.position().subtract(center)
                                        .normalize().scale(0.55);
                                e.setDeltaMovement(push.x, 0.85, push.z);
                                e.hurtMarked = true;
                            }
                        });
                    });
                }
            }),
            // Slot 4 - tier 85. ULT: blizzard + frozen ground +
            // spike ring + block destruction.
            new Ability("Absolute Zero", 40f, 85,
                    "A blizzard freezes everything; spikes pierce the ground, cold shatters fragile blocks.",
                    CastType.CHARGE, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Fx.charge(player, ParticleTypes.SNOWFLAKE,
                        Fx.dust(0x4FC3FF, 1.8f), 9, 3.4 * Fx.sizeMul(tier));
                AbilityUtil.sound(player,
                        SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f, 0.7f);
                Fx.schedule(level, 9, () -> {
                    if (!player.isAlive()) return;
                    Vec3 center = player.position();
                    double radius = 7.0 * Fx.sizeMul(tier)
                            * 1.2;
                    // LOGICAL destruction (v3.0.0, owner feedback:
                    // centre crater was illogical for a freezing
                    // attack). NO explosion, NO centre hole.
                    // Cold alone only shatters fragile surface
                    // blocks in a cracked pattern; the spike ring
                    // below pierces real holes at each spike base.
                    UltDestruction.freezeShatter(level, center, radius);
                    Fx.flash(level, center.add(0, 1.4, 0), 0x4FC3FF, tier);
                    Fx.burst(level, ParticleTypes.SNOWFLAKE,
                            center.add(0, 1.2, 0), Fx.n(90, tier), 2.2, 0.16);
                    Fx.burst(level, iceBits(), center.add(0, 0.6, 0),
                            Fx.n(60, tier), 1.9, 0.2);
                    Fx.expandingRing(level, Fx.dust(0x9BE7FF, 1.9f),
                            center.add(0, 0.3, 0), 0.8, radius, 12, 1);
                    Fx.schedule(level, 4, () -> Fx.expandingRing(level,
                            ParticleTypes.SNOWFLAKE,
                            center.add(0, 1.0, 0), 0.8, radius * 0.8, 11, 1));
                    Fx.vortex(level, ParticleTypes.SNOWFLAKE,
                            Fx.dust(0x4FC3FF, 1.8f), center,
                            2.4 * Fx.sizeMul(tier), 6.0, 3, 22);
                    // Spike ring erupting around the blizzard.
                    int ringSpikes = 10;
                    for (int i = 0; i < ringSpikes; i++) {
                        double a = Math.PI * 2 * i / ringSpikes;
                        double r = radius * 0.72;
                        Vec3 at = center.add(Math.cos(a) * r, 0,
                                Math.sin(a) * r);
                        int idx = i;
                        Fx.schedule(level, 2 + i, () -> {
                            double gy = groundY(level, at.x, at.z, center.y);
                            IceCrystalEntity.spike(level,
                                    new Vec3(at.x, gy, at.z),
                                    2.6f + tier * 0.1f,
                                    idx % 2 == 0 ? 16f : -12f,
                                    (float) Math.toDegrees(-a), 60);
                            // The spike PIERCES the ground here:
                            // a narrow hole at its own base only.
                            UltDestruction.burstPoints(level,
                                    List.of(new Vec3(at.x, gy - 0.3, at.z)),
                                    UltDestruction.FROST_SPIKE, 0x4FC3FF,
                                    UltDestruction
                                            .FROST_BURST_TOTAL_CAP);
                            Fx.burst(level, iceBits(),
                                    new Vec3(at.x, gy + 0.4, at.z),
                                    Fx.n(18, tier), 0.5, 0.14);
                        });
                    }
                    UltDestruction.freezeSurface(level, center,
                            radius, 160);
                    // Blizzard pulses: heavy chill + damage over 4s.
                    float pulseDamage = ultBaseDamage() * scale / 4f;
                    Fx.repeat(level, 20, 4, step -> {
                        if (!player.isAlive()) return;
                        for (LivingEntity e : AbilityUtil.nearby(
                                player, center, radius)) {
                            AbilityUtil.hurt(player, e, pulseDamage);
                            chill(e, 50, 3, 110);
                        }
                        Fx.burst(level, ParticleTypes.SNOWFLAKE,
                                center.add(0, 2.2, 0),
                                Fx.n(36, tier), radius * 0.55, 0.05);
                        Fx.soundAt(level, center, SoundEvents.GLASS_HIT,
                                0.8f, 1.1f + step * 0.12f);
                    });
                    Fx.shakeNearby(level, center, 16, 1.6f, 5f, 15);
                    AbilityUtil.sound(player, SoundEvents.GLASS_BREAK,
                            1.3f, 0.6f);
                    Fx.schedule(level, 5, () -> AbilityUtil.sound(player,
                            SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 0.8f));
                });
            })
        );
    }

    private static void placeIce(ServerLevel level, BlockPos pos,
                                 List<BlockPos> placed) {
        BlockState state = level.getBlockState(pos);
        // Air only (dev12): the cage never eats plants,
        // water or snow that happened to be replaceable,
        // and never crosses into spawn protection (QA
        // dev12 per-block check; centre gate at the cast).
        if (state.isAir()
                && UltDestruction.allowedAt(level, pos)) {
            com.omni.power.TempBlocks.register(level, pos, state);
            level.setBlock(pos, Blocks.ICE.defaultBlockState(), 3);
            placed.add(pos);
            Fx.burst(level, iceBits(), pos.getCenter(), 5, 0.35, 0.07);
        }
    }
}
