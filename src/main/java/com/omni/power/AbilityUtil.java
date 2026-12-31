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

    /** Speed projectile-speed multiplier (1.0 - 1.22). */
    public static float speedProjectileMul(ServerPlayer player) {
        float[] mul = {1f};
        com.omni.capability.OmniCapability.get(player)
                .ifPresent(d -> mul[0] = d.speedProjectileMul());
        return mul[0];
    }

    /** Living entity roughly in front of the crosshair.
     *  Dev34 audit: line-of-sight required (no targeting
     *  through walls), spectators excluded, and nearer
     *  targets win ties instead of a farther centred one. */
    @Nullable
    public static LivingEntity targetEntity(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        LivingEntity best = null;
        double bestScore = -1;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive()
                        && !e.isSpectator())) {
            double dist = e.distanceTo(player);
            if (dist > range) continue;
            Vec3 to = e.getEyePosition().subtract(eye).normalize();
            double dot = to.dot(look);
            if (dot <= 0.92) continue; // how centred it must be
            // Wall between eye and target = not targetable.
            BlockHitResult wall = player.level().clip(
                    new ClipContext(eye, e.getEyePosition(),
                            ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, player));
            if (wall.getType() != HitResult.Type.MISS
                    && wall.getLocation().distanceTo(eye)
                            < dist - 0.5) {
                continue;
            }
            double score = dot - dist / (range * 8.0);
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    /** Dev22 Lightning Strike point: entity feet, else
     *  block surface hit, else march the aim ray to the
     *  first ground surface under it - never air. */
    public static BlockPos strikePoint(ServerPlayer player,
                                       double range) {
        LivingEntity target = targetEntity(player, range);
        if (target != null) {
            return groundSnap(player,
                    target.blockPosition(), range);
        }
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult hit = player.level().clip(
                new ClipContext(eye, end,
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS) {
            BlockPos pos = hit.getBlockPos();
            // Strike on top of the hit surface.
            return groundSnap(player, pos.above(), range);
        }
        // Miss: walk the ray, strike where it meets ground.
        for (double d = 1; d <= range; d += 0.5) {
            Vec3 point = eye.add(look.scale(d));
            int gx = (int) Math.floor(point.x);
            int gz = (int) Math.floor(point.z);
            int groundY = player.level().getHeight(
                    net.minecraft.world.level.levelgen
                            .Heightmap.Types.MOTION_BLOCKING,
                    gx, gz);
            if (point.y <= groundY + 0.5) {
                return new BlockPos(gx, groundY, gz);
            }
        }
        int gx = (int) Math.floor(end.x);
        int gz = (int) Math.floor(end.z);
        int groundY = player.level().getHeight(
                net.minecraft.world.level.levelgen
                        .Heightmap.Types.MOTION_BLOCKING,
                gx, gz);
        return new BlockPos(gx, groundY, gz);
    }

    /** Block the player is looking at (or the end of the ray if air). */
    public static BlockPos targetBlock(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        BlockHitResult hit = player.level().clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? BlockPos.containing(end) : hit.getBlockPos();
    }

    /**
     * Aim-high safety (v3.5.0 bug hunt): clamp aim to max
     * horizontal range, cap height at playerY+14, snap down
     * to ground within 28 blocks. No ground (sky/void aim):
     * returns air point at player height at clamped range -
     * the ability still fires there (air slam), never
     * disappears into the sky. Pure clamp helper tested.
     */
    public static Vec3 clampAim(Vec3 playerPos, Vec3 aim,
                                double maxRange) {
        double dx = aim.x - playerPos.x, dz = aim.z - playerPos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        double scale = horiz > maxRange ? maxRange / horiz : 1.0;
        double y = Math.min(aim.y, playerPos.y + 14);
        return new Vec3(playerPos.x + dx * scale, y,
                playerPos.z + dz * scale);
    }

    public static BlockPos groundSnap(ServerPlayer player,
                                      BlockPos aim, double maxRange) {
        Vec3 clamped = clampAim(player.position(),
                aim.getCenter(), maxRange);
        int x = (int) Math.floor(clamped.x);
        int z = (int) Math.floor(clamped.z);
        int startY = (int) Math.floor(clamped.y);
        var level = player.level();
        for (int y = startY; y >= startY - 28; y--) {
            var pos = new BlockPos(x, y, z);
            var below = level.getBlockState(pos.below());
            var at = level.getBlockState(pos);
            if (!below.isAir()
                    && !below.getCollisionShape(level, pos.below()).isEmpty()
                    && (at.isAir() || at.canBeReplaced())) {
                return pos;
            }
        }
        // No ground: air point at player height (still fires).
        return new BlockPos(x, player.blockPosition().getY(), z);
    }

    /** All living entities around a point, excluding the caster. */
    public static List<LivingEntity> nearby(ServerPlayer player, Vec3 center, double radius) {
        final double capped = Math.min(radius, 12); // perf cap on entity scans
        AABB box = new AABB(center, center).inflate(capped);
        return player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && e.distanceToSqr(center) <= capped * capped);
    }

    /** Radius scan up to 16 (Giant Tree domain radius 14). */
    public static List<LivingEntity> nearbyRadius(ServerPlayer player,
                                                  Vec3 center,
                                                  double radius) {
        double capped = Math.min(radius, 16);
        AABB box = new AABB(center, center).inflate(capped);
        return player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive()
                        && e.distanceToSqr(center) <= capped * capped);
    }

    /** Own tamed pet (only ally class: no party system). */
    public static boolean isOwnPet(ServerPlayer player, LivingEntity e) {
        return e instanceof net.minecraft.world.entity.TamableAnimal pet
                && player.getUUID().equals(pet.getOwnerUUID());
    }

    /**
     * Damage that counts as "your ability".
     * NEVER damages the caster: your own element does nothing to you
     * (v2.0.0 - e.g. Stormborn standing in their own Tempest).
     */
    public static void hurt(ServerPlayer player, LivingEntity target, float damage) {
        if (target == player) return;
        // dev58 ECC hunt: indirectMagic carries the attacker
        // (plain magic() has none: PvP scale, veil-break,
        // kill credit and own-element checks never fired).
        target.hurt(player.damageSources()
                .indirectMagic(player, player), damage);
    }

    public static void particles(ServerPlayer player, ParticleOptions type,
                                 double x, double y, double z, int count, double spread) {
        if (player.level() instanceof ServerLevel level) {
            com.omni.power.Fx.burst(level, type, new net.minecraft.world.phys.Vec3(x, y, z), count, spread, 0.05);
        }
    }

    public static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        // +-5% pitch variation (dev12): repeated casts never
        // sound like the same sample stamped twice.
        float varied = pitch * (0.95f
                + player.getRandom().nextFloat() * 0.10f);
        player.level().playSound(null, player.blockPosition(), sound,
                SoundSource.PLAYERS, volume, varied);
    }
}
