package com.omni.power;

import com.omni.registry.ModSounds;

import com.omni.capability.OmniCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Meteor Call (v2.7.0, Emberheart slot 3 / M35) - replaces the
 * removed Phoenix Wings. Bare-hand: aim at the ground, press R.
 * A glowing target ring marks the spot, then a giant flaming
 * meteor falls diagonally from the sky and explodes.
 * Sneak+R = bigger, slower meteor (more damage/radius, longer
 * delay + cooldown, costs more stamina - see OmniLogic).
 *
 * Server-authoritative, no block destruction: the crater scorch
 * is temporary magma/blackstone on whitelisted natural ground
 * blocks only, and every changed block reverts after 10s.
 * The caster is immune to their own meteor (AbilityUtil.hurt
 * never damages the caster, and nearby() excludes them).
 */
public final class MeteorCall {
    private MeteorCall() {}

    public static final double RANGE = 56.0; // dev44 long range
    public static final int COOLDOWN_TICKS = 18 * 20;      // 18s
    public static final int BIG_COOLDOWN_TICKS = 26 * 20;  // 26s sneak
    public static final int DELAY_TICKS = 24;              // 1.2s warning
    public static final int BIG_DELAY_TICKS = 44;          // 2.2s warning

    // ---- pure balance maths (unit-tested, no MC imports needed) ----
    /** Impact radius: 5.5 at M35 growing to 7.5 at M100; sneak x1.4. */
    public static double radius(int tier, boolean big) {
        double r = 4.8 + Math.min(100, Math.max(0, tier)) * 0.027;
        return big ? r * 1.4 : r;
    }

    /**
     * Centre damage before falloff: ~11.4 at M35, 14 at M100
     * (sneak x1.35, max ~18.9 with the long telegraph). Deliberately
     * NOT multiplied by the full power scale - that would one-shot.
     */
    public static float centerDamage(int tier, boolean big) {
        float d = 10f + Math.min(100, Math.max(0, tier)) * 0.04f;
        return big ? d * 1.35f : d;
    }

    /** Damage at a distance: full at centre, 30% at the edge. */
    public static float damageAt(int tier, boolean big, double dist) {
        double r = radius(tier, big);
        if (dist >= r) return 0f;
        float fall = (float) (1.0 - 0.7 * (dist / r));
        return centerDamage(tier, big) * fall;
    }

    public static int delayTicks(boolean big) {
        return big ? BIG_DELAY_TICKS : DELAY_TICKS;
    }

    public static int cooldownTicks(boolean big) {
        return big ? BIG_COOLDOWN_TICKS : COOLDOWN_TICKS;
    }

    /** Meteor position t (0..1) along its fall: accelerating ease-in. */
    public static Vec3 fallPos(Vec3 start, Vec3 target, double t) {
        double e = t * t; // gravity feel: slow start, fast impact
        return start.lerp(target, e);
    }

    // ---- casting ----
    public static void cast(ServerPlayer player, int powerTier) {
        if (!(player.level() instanceof ServerLevel level)) return;
        boolean big = player.isShiftKeyDown();
        int tier = Fx.tier(powerTier);
        Vec3 target = aimPoint(player, level);
        double radius = radius(tier, big);
        int delay = delayTicks(big);

        // Cooldown starts on cast (saved + synced for the HUD timer).
        OmniCapability.get(player).ifPresent(data ->
                data.meteorCooldownEnd = level.getGameTime() + cooldownTicks(big));

        // Warning: shrinking target ring + rising warning sounds.
        AbilityUtil.sound(player, SoundEvents.BLAZE_AMBIENT, 1.0f, 0.55f);
        Fx.soundAt(level, target, ModSounds.POWER_CHARGE.get(), 0.65f, 0.8f);
        Fx.lingerRing(level, Fx.dust(0xFF6A00, 1.8f), target.add(0, 0.15, 0),
                radius, delay + 4);
        Fx.repeat(level, 3, Math.max(1, delay / 3), step -> {
            double shrink = radius * (1.0 - 0.55 * step / Math.max(1, delay / 3 - 1));
            Fx.ring(level, ParticleTypes.FLAME, target.add(0, 0.2, 0),
                    shrink, Math.max(16, (int) (shrink * 9)));
            Fx.burst(level, ParticleTypes.SMALL_FLAME, target.add(0, 0.3, 0),
                    Fx.n(6, tier), radius * 0.5, 0.02);
        });
        Fx.schedule(level, delay / 2, () ->
                Fx.soundAt(level, target, SoundEvents.BLAZE_AMBIENT, 1.1f, 0.85f));

        // The meteor: visible for the last ~55% of the delay,
        // falling diagonally with a pixel-flame trail + roar.
        int fallTicks = Math.max(10, (int) (delay * 0.55));
        Vec3 start = target.add(big ? -20 : -15, big ? 34 : 27, big ? -11 : -8);
        Fx.schedule(level, delay - fallTicks, () -> {
            Fx.soundAt(level, target.add(0, 12, 0),
                    SoundEvents.FIRECHARGE_USE, 1.4f, 0.45f);
            Fx.soundAt(level, target, SoundEvents.BLAZE_SHOOT, 1.2f, 0.5f);
            Vec3[] prev = {start};
            Fx.repeat(level, 1, fallTicks, step -> {
                double t = (step + 1) / (double) fallTicks;
                Vec3 pos = fallPos(start, target.add(0, 0.6, 0), t);
                // Rocky core: dark dust + white-hot flash, flame shell.
                Fx.burst(level, Fx.dust(0x3A2418, 2.2f), pos,
                        Fx.n(big ? 14 : 9, tier), 0.55, 0.02);
                Fx.burst(level, ParticleTypes.FLAME, pos,
                        Fx.n(big ? 26 : 17, tier), 0.8, 0.03);
                Fx.burst(level, ParticleTypes.LARGE_SMOKE, pos,
                        Fx.n(8, tier), 0.7, 0.02);
                Fx.flash(level, pos, 0xFF6A00, tier);
                // Continuous trail back along the path (no gaps).
                Fx.line(level, ParticleTypes.FLAME, prev[0], pos, 0.55);
                prev[0] = pos;
            });
        });

        Fx.schedule(level, delay, () -> impact(player, level, target, tier, big, powerTier));
    }

    /** Where the meteor lands: aimed block top, else ground below ray end. */
    private static Vec3 aimPoint(ServerPlayer player, ServerLevel level) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 p = hit.getLocation();
            return new Vec3(p.x, Math.floor(p.y) + 1.0, p.z);
        }
        BlockPos ground = level.getHeightmapPos(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BlockPos.containing(end));
        double y = Math.max(ground.getY(), player.getY() - 24);
        return new Vec3(end.x, y, end.z);
    }

    private static void impact(ServerPlayer player, ServerLevel level, Vec3 target,
                               int tier, boolean big, int powerTier) {
        double radius = radius(tier, big);
        Vec3 center = target.add(0, 0.6, 0);
        EmberFire.igniteAimed(level, player, center, null);
        EmberFire.igniteAround(level, player, center, radius * 0.8);

        // Damage + knockback + ignite, falloff from centre.
        // nearby() excludes the caster: own meteor never hurts you.
        for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
            double dist = e.position().distanceTo(center);
            float dmg = damageAt(tier, big, dist);
            if (dmg <= 0) continue;
            AbilityUtil.hurt(player, e, dmg);
            e.setSecondsOnFire(big ? 6 : 4);
            Vec3 push = e.position().subtract(center);
            push = new Vec3(push.x, 0, push.z);
            if (push.lengthSqr() < 0.01) push = new Vec3(0.1, 0, 0);
            double strength = 1.15 * (1.0 - 0.6 * dist / radius);
            Vec3 v = push.normalize().scale(strength);
            e.setDeltaMovement(v.x, 0.72, v.z);
            e.hurtMarked = true;
        }

        // Explosion visuals: flash, fireball, rings, spokes, smoke.
        Fx.flash(level, center, 0xFF6A00, tier);
                Fx.burst(level, ParticleTypes.FLAME, center, Fx.n(big ? 100 : 75, tier), 1.9, 0.2);
        Fx.burst(level, ParticleTypes.LAVA, center, Fx.n(50, tier), 1.7, 0.15);
        Fx.burst(level, Fx.dust(0xFFB347, 2.2f), center, Fx.n(45, tier), 1.8, 0.13);
        Fx.burst(level, ParticleTypes.LARGE_SMOKE, center.add(0, 1.2, 0),
                Fx.n(36, tier), 1.5, 0.06);
        Fx.expandingRing(level, ParticleTypes.FLAME, target.add(0, 0.3, 0),
                0.8, radius, 11, 1);
        Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                Fx.dust(0xFF6A00, 2.0f), target.add(0, 0.7, 0),
                0.8, radius * 0.8, 10, 1));
        Fx.spokes(level, Fx.dust(0xFF8C1A, 1.8f), target.add(0, 0.25, 0),
                radius * 1.15, 9);
        Fx.repeat(level, 2, 10, step -> Fx.burst(level, ParticleTypes.LARGE_SMOKE,
                center.add(0, 1.4 + step * 0.5, 0), Fx.n(11, tier), 1.0, 0.04));
        Fx.shakeNearby(level, center, 20, big ? 1.9f : 1.4f, 4f, 14);
        Fx.soundAt(level, center, SoundEvents.GENERIC_EXPLODE, 1.5f, big ? 0.7f : 0.85f);
        Fx.soundAt(level, center, SoundEvents.FIRECHARGE_USE, 1.2f, 0.6f);

        // Burning crater: fire patch that ticks damage for ~4s.
        Fx.lingerRing(level, ParticleTypes.FLAME, target.add(0, 0.15, 0),
                radius * 0.62, 85);
        Fx.afterglow(level, ParticleTypes.SMALL_FLAME, target,
                radius * 0.6, 85, Fx.n(5, tier));
        Fx.afterglow(level, ParticleTypes.LAVA, target,
                radius * 0.4, 60, Fx.n(3, tier));
        if (player.isAlive()) {
            Fx.repeat(level, 10, 8, step -> {
                for (LivingEntity e : AbilityUtil.nearby(player, center, radius * 0.62)) {
                    AbilityUtil.hurt(player, e, big ? 2.0f : 1.5f);
                    e.setSecondsOnFire(3);
                }
            });
        }
        scorch(level, target, radius, big);
    }

    /**
     * Temporary crater scorch: whitelisted natural ground blocks
     * become magma (centre) / blackstone (rim) for 10s, then revert
     * exactly. No containers, no block entities, no player builds
     * (only natural terrain types), capped block count.
     */
    private static void scorch(ServerLevel level, Vec3 target, double radius, boolean big) {
        // dev12: temporary scorch is still a terrain change -
        // same gate as every other destruction/conversion.
        if (!UltDestruction.terrainAllowed(level, target)) return;
        int r = (int) Math.min(big ? 4 : 3, Math.ceil(radius * 0.55));
        BlockPos c = BlockPos.containing(target.x, target.y - 1, target.z);
        List<Object[]> changed = new ArrayList<>();
        for (int dx = -r; dx <= r && changed.size() < 49; dx++) {
            for (int dz = -r; dz <= r && changed.size() < 49; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                // Find the top ground block near the impact height.
                for (int dy = 1; dy >= -2; dy--) {
                    BlockPos pos = c.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    if (!isScorchable(state)) continue;
                    if (!level.getBlockState(pos.above()).isAir()
                            && !level.getBlockState(pos.above())
                                    .canBeReplaced()) continue;
                    if (!UltDestruction.allowedAt(level, pos)) continue;
                    BlockState scorchState = (dx * dx + dz * dz <= (r - 1) * (r - 1)
                            ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState();
                    // Crash-safe: original registered for
                    // restart restore (dev12).
                    TempBlocks.register(level, pos, state);
                    level.setBlock(pos, scorchState, 3);
                    changed.add(new Object[]{pos, state, scorchState});
                    break;
                }
            }
        }
        if (changed.isEmpty()) return;
        Fx.schedule(level, 200, () -> {
            for (Object[] entry : changed) {
                BlockPos pos = (BlockPos) entry[0];
                // Only revert if our scorch block is still there
                // (someone mining/building meanwhile wins).
                if (level.getBlockState(pos) == entry[2]) {
                    level.setBlock(pos, (BlockState) entry[1], 3);
                }
                TempBlocks.unregister(level, pos);
            }
        });
    }

    private static boolean isScorchable(BlockState state) {
        return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)
                || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.PODZOL)
                || state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.DEEPSLATE) || state.is(Blocks.SAND)
                || state.is(Blocks.RED_SAND) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.NETHERRACK) || state.is(Blocks.END_STONE)
                || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.MYCELIUM);
    }
}
