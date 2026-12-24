package com.omni.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Connection passives v3.1.0 (world interaction, always on -
 * same family as Storm redstone / Ember furnace / Stone earth):
 *  - Frost FROSTWALKER: walking on still water freezes a small
 *    temporary ice disc under your feet; it melts back to water
 *    seconds after you leave. Sneak = off (so you can swim/dive).
 *    Lava never freezes, flowing water never freezes.
 *  - Voidwalker UNSEEN: sneak in darkness (light <= 7) and mobs
 *    cannot acquire you / lose you as a target, unless you hit
 *    them recently or they are right next to you. Fall damage
 *    halved (Stonefist keeps full fall immunity).
 * Warden Vibration Sense is client-only (WardenClient).
 * Server cost: frost = <=21 block checks every 2 ticks per Frost
 * player; void = one mob scan radius 24 every 10 ticks, only
 * while sneaking in darkness. Melt map capped.
 */
public final class ConnectionPassives {
    private ConnectionPassives() {}

    // ---- pure helpers (unit-tested) ----
    public static final int DARK_LIGHT = 7;
    public static boolean isDark(int light) { return light <= DARK_LIGHT; }
    /** Mobs this close still notice you (blocks). */
    public static final double UNSEEN_CLOSE = 4.0;
    /** Ticks after you hit a mob that it remembers you. */
    public static final int UNSEEN_MEMORY_TICKS = 100;
    public static boolean shouldLoseTarget(double dist, boolean hitRecently) {
        return !hitRecently && dist > UNSEEN_CLOSE;
    }
    public static float voidFallDamage(float amount) { return amount * 0.5f; }
    /** Frost disc: radius 2 (dx*dx+dz*dz <= 5 = 21 blocks). */
    public static boolean inFrostDisc(int dx, int dz) {
        return dx * dx + dz * dz <= 5;
    }
    public static final int FROST_MELT_TICKS = 60;   // 3s after leaving
    public static final int FROST_CAP = 512;         // global melt map cap
    public static final double VIBRATION_RADIUS = 16.0;
    public static final int VIBRATION_COOLDOWN = 60; // 3s
    public static final int VIBRATION_REVEAL = 40;   // 2s outlines

    // ---- Frostwalker ----
    private record Frozen(ServerLevel level, BlockPos pos) {}
    private static final Map<Frozen, Long> MELT = new HashMap<>();

    public static void frostTick(ServerPlayer player) {
        if (player.isShiftKeyDown() || player.isSpectator()
                || player.getAbilities().flying
                || player.isInWater() && player.getDeltaMovement().y < -0.2) {
            return; // sneak = off, dive/swim freely
        }
        if (!(player.level() instanceof ServerLevel level)) return;
        var spawnPos = level.getSharedSpawnPos();
        if (com.omni.OmniConfig.inSpawnProtection(
                player.getX(), player.getZ(),
                spawnPos.getX(), spawnPos.getZ(),
                com.omni.OmniConfig.spawnProtection())) return;
        // Surface layer: block under feet when standing on ice,
        // or the water block at feet when stepping onto water.
        int feetY = (int) Math.floor(player.getY() + 0.01);
        int cx = (int) Math.floor(player.getX());
        int cz = (int) Math.floor(player.getZ());
        int surfaceY = Integer.MIN_VALUE;
        for (int y : new int[]{feetY - 1, feetY}) {
            if (isStillWater(level, new BlockPos(cx, y, cz))
                    || level.getBlockState(new BlockPos(cx, y, cz))
                            .is(Blocks.FROSTED_ICE)) {
                surfaceY = y;
                break;
            }
        }
        if (surfaceY == Integer.MIN_VALUE) return;
        long now = level.getGameTime();
        int froze = 0;
        for (int dx = -2; dx <= 2; dx++)
        for (int dz = -2; dz <= 2; dz++) {
            if (!inFrostDisc(dx, dz)) continue;
            BlockPos pos = new BlockPos(cx + dx, surfaceY, cz + dz);
            if (level.getBlockState(pos).is(Blocks.FROSTED_ICE)) {
                MELT.put(new Frozen(level, pos), now + FROST_MELT_TICKS);
                continue;
            }
            if (!isStillWater(level, pos)) continue;
            if (!level.getBlockState(pos.above()).isAir()) continue;
            if (MELT.size() >= FROST_CAP) continue;
            TempBlocks.register(level, pos,
                    Blocks.WATER.defaultBlockState());
            level.setBlock(pos, Blocks.FROSTED_ICE.defaultBlockState(), 3);
            MELT.put(new Frozen(level, pos), now + FROST_MELT_TICKS);
            froze++;
        }
        if (froze > 0) passiveXp(player);
        // Sparse frost sparkle only, no swarm (owner rule).
        if (froze > 0 && (player.tickCount % 10 == 0)) {
            level.sendParticles(ParticleTypes.SNOWFLAKE,
                    player.getX(), player.getY() + 0.15, player.getZ(),
                    3, 0.7, 0.05, 0.7, 0.01);
        }
    }

    private static boolean isStillWater(ServerLevel level, BlockPos pos) {
        var fluid = level.getFluidState(pos);
        return fluid.is(Fluids.WATER) && fluid.isSource()
                && level.getBlockState(pos).is(Blocks.WATER);
    }

    /** Melt expired frost back to water (never under a player). */
    public static void tickMelt() {
        if (MELT.isEmpty()) return;
        Iterator<Map.Entry<Frozen, Long>> it = MELT.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            ServerLevel level = e.getKey().level();
            BlockPos pos = e.getKey().pos();
            if (level.getGameTime() < e.getValue()) continue;
            if (!level.getBlockState(pos).is(Blocks.FROSTED_ICE)) {
                it.remove();
                continue;
            }
            // Someone standing on it? Wait, don't drop them.
            boolean occupied = !level.getEntitiesOfClass(
                    ServerPlayer.class,
                    new AABB(pos).move(0, 1, 0).inflate(0.3, 0.2, 0.3),
                    p -> true).isEmpty();
            if (occupied) {
                e.setValue(level.getGameTime() + 20);
                continue;
            }
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 3);
            TempBlocks.unregister(level, pos);
            it.remove();
        }
    }

    /** +5 mastery XP for passive use, shared 60s cooldown. */
    static void passiveXp(ServerPlayer player) {
        com.omni.capability.OmniCapability.get(player)
                .ifPresent(data -> com.omni.event.ModEvents
                        .passiveXp(player, data));
    }

    // ---- UMBRA Shadow Veil + Unseen ----
    /** Shadow Veil active (slot 2 cast, 12s)? */
    public static boolean veilActive(ServerPlayer player) {
        boolean[] active = {false};
        com.omni.capability.OmniCapability.get(player).ifPresent(d ->
                active[0] = d.powerId.equals("voidwalker")
                        && player.level().getGameTime() < d.veilEndTick);
        return active[0];
    }

    /** Boss/Warden vibration sense counters veil if moving. */
    public static boolean vibrationSenses(
            net.minecraft.world.entity.Mob mob, ServerPlayer player) {
        boolean boss = mob.getType()
                == net.minecraft.world.entity.EntityType.WARDEN
                || mob.getMaxHealth() > 150f;
        return boss && player.getDeltaMovement()
                .horizontalDistanceSqr() > 0.0025;
    }

    /** End veil (attack / close contact / expiry cleanup). */
    public static void breakVeil(ServerPlayer player, String why) {
        boolean[] was = {false};
        com.omni.capability.OmniCapability.get(player).ifPresent(d -> {
            was[0] = player.level().getGameTime() < d.veilEndTick;
            d.veilEndTick = 0;
        });
        if (!was[0]) return;
        player.removeEffect(
                net.minecraft.world.effect.MobEffects.INVISIBILITY);
        player.displayClientMessage(
                net.minecraft.network.chat.Component.literal(why)
                        .withStyle(net.minecraft.ChatFormatting
                                .DARK_PURPLE), true);
    }

    /** Veil tick (every 10t): mobs lose you, detection radius
     *  2 blocks (close contact reveals), boss/Warden still
     *  sense movement vibration. */
    public static void veilTick(ServerPlayer player) {
        if (!veilActive(player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        for (Mob mob : level.getEntitiesOfClass(Mob.class,
                player.getBoundingBox().inflate(32),
                m -> m.isAlive())) {
            double dist = mob.distanceTo(player);
            if (dist <= 2.0 && mob.getTarget() == player) {
                breakVeil(player, "Shadow Veil broken - too close!");
                return;
            }
            if (mob.getTarget() == player
                    && !vibrationSenses(mob, player)) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
            }
        }
        // Minimal footstep shadow motes (no swarm).
        if (player.tickCount % 20 == 0
                && player.getDeltaMovement()
                        .horizontalDistanceSqr() > 0.001) {
            level.sendParticles(ParticleTypes.SMOKE,
                    player.getX(), player.getY() + 0.15, player.getZ(),
                    1, 0.15, 0.05, 0.15, 0.005);
        }
    }

    public static boolean unseenActive(ServerPlayer player) {
        return player.isShiftKeyDown()
                && isDark(player.level().getMaxLocalRawBrightness(
                        player.blockPosition()));
    }

    private static boolean hitRecently(Mob mob, ServerPlayer player) {
        return mob.getLastHurtByMob() == player
                && player.tickCount - mob.getLastHurtByMobTimestamp()
                        < UNSEEN_MEMORY_TICKS;
    }

    /** Periodic: mobs targeting you in darkness lose you. */
    public static void voidTick(ServerPlayer player) {
        if (!unseenActive(player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        for (Mob mob : level.getEntitiesOfClass(Mob.class,
                player.getBoundingBox().inflate(24),
                m -> m.getTarget() == player && m.isAlive())) {
            if (shouldLoseTarget(mob.distanceTo(player),
                    hitRecently(mob, player))) {
                mob.setTarget(null);
                passiveXp(player);
            }
        }
        // Sparse faint purple motes, not a swarm.
        if (player.tickCount % 20 == 0) {
            level.sendParticles(ParticleTypes.PORTAL,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    2, 0.3, 0.4, 0.3, 0.01);
        }
    }

    /** Block new target acquisition: Shadow Veil (detection
     *  radius 2, boss/Warden vibration counter) or Unseen. */
    public static boolean blocksTarget(Mob mob, ServerPlayer player) {
        if (veilActive(player)) {
            return mob.distanceTo(player) > 2.0
                    && !vibrationSenses(mob, player);
        }
        return unseenActive(player)
                && shouldLoseTarget(mob.distanceTo(player),
                        hitRecently(mob, player));
    }
}
