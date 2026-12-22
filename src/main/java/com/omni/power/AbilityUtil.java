package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** Small helpers so writing a new ability stays short. All server-side. */
public final class AbilityUtil {
    private AbilityUtil() {}

    /** Nearest living entity roughly in front of the player's crosshair. */
    @Nullable
    public static LivingEntity targetEntity(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        LivingEntity best = null;
        double bestDot = 0.92; // how centred it must be
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive())) {
            Vec3 to = e.getEyePosition().subtract(eye).normalize();
            double dot = to.dot(look);
            if (dot > bestDot && e.distanceTo(player) <= range) {
                bestDot = dot;
                best = e;
            }
        }
        return best;
    }

    /** Block the player is looking at (or the end of the ray if air). */
    public static BlockPos targetBlock(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult hit = player.level().clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? BlockPos.containing(end) : hit.getBlockPos();
    }

    /** All living entities around a point, excluding the caster. */
    public static List<LivingEntity> nearby(ServerPlayer player, Vec3 center, double radius) {
        final double capped = Math.min(radius, 12); // perf cap on entity scans
        AABB box = new AABB(center, center).inflate(capped);
        return player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && e.distanceToSqr(center) <= capped * capped);
    }

    /**
     * Damage that counts as "your ability" for mastery gain.
     * NEVER damages the caster: your own element does nothing to you
     * (v2.0.0 - e.g. Stormborn standing in their own Tempest).
     */
    public static void hurt(ServerPlayer player, LivingEntity target, float damage) {
        if (target == player) return;
        target.hurt(player.damageSources().magic(), damage);
    }

    public static void particles(ServerPlayer player, ParticleOptions type,
                                 double x, double y, double z, int count, double spread) {
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(type, x, y, z, count, spread, spread, spread, 0.05);
        }
    }

    public static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound,
                SoundSource.PLAYERS, volume, pitch);
    }
}
