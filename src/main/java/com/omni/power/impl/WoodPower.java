package com.omni.power.impl;

import com.omni.entity.WoodModelEntity;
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
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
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
 * Wood power (v3.0.0, ex-Thornweaver, renamed by owner).
 * Real models/blocks matching the concept
 * (docs/references/wood-concept.webp): giant tree, twisting
 * vine grabbing a zombie, roots, purple poison flower, dirt
 * debris - as close as Minecraft allows.
 *  - Wood Whip: animated vine-arm MODEL extends, hit + pull
 *  - Root Trap: root MODELS wrap and trap enemies
 *  - Poison Bloom: giant purple flower MODEL opens, poison
 *    cloud (small particle counts - owner: no swarms, lag)
 *  - Wood Wall: real oak-log wall grows block by block
 *  - Giant Tree (ult): massive tree grows, roots grab +
 *    poison enemies, heals caster/allies. LOGICAL
 *    destruction: holes only where trunk/roots burst through
 *    the ground. Tree is temporary and decays cleanly.
 * Passive: slow SILENT healing near a tree / in a forest -
 * absolutely no particle swarm (owner: "its leggi").
 * Awakens from poison near-death (witch / poison damage).
 * Own element: poison never hurts a Wood player.
 * Balance: whip base 5 = 3.5 dmg at M0, ult total base 7.6
 * = ~15.5 at M100, no one-shot (docs/BALANCE.md).
 */
public class WoodPower implements Power {
    @Override public String id() { return "wood"; }
    @Override public String displayName() { return "Wood"; }
    @Override public String description() {
        return "The forest answers when you call.";
    }
    @Override public int color() { return 0x3FA33F; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.HAPPY_VILLAGER;
    }
    @Override public String passiveName() { return "Forest Heart"; }
    @Override public String passiveDescription() {
        return "Slowly heal near trees and in forests. Poison never hurts you.";
    }
    @Override public String capstoneTitle() { return "Heart of the Forest"; }

    // ---- pure balance helpers (unit-tested) ----
    /** Wood Whip base damage (x scale): 3.5 at M0. */
    public static float whipBaseDamage() { return 5f; }
    /** Giant Tree total base damage over pulses: ~15.5 at M100. */
    public static float ultBaseDamage() { return 7.6f; }
    /** Root Trap duration: players break out sooner. */
    public static int rootTicks(boolean isPlayer, int mastery) {
        if (isPlayer) return 50;              // 2.5s
        return mastery >= 60 ? 110 : 90;      // 4.5-5.5s mobs
    }
    /** Passive forest heal per 2s check (half heart-ish, slow). */
    public static float forestHealPerCheck(int mastery) {
        return mastery >= 70 ? 1.0f : 0.5f;
    }

    private static BlockParticleOption dirtBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.DIRT.defaultBlockState());
    }
    private static BlockParticleOption leafBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.OAK_LEAVES.defaultBlockState());
    }

    /** Ground surface Y at x/z near startY. */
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

    private static boolean isBoss(LivingEntity e) {
        return e.getType() == EntityType.WARDEN
                || e.getType() == EntityType.ENDER_DRAGON
                || e.getType() == EntityType.WITHER;
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - mastery 0. Vine arm extends, hit + pull.
            new Ability("Wood Whip", 15f, 0,
                    "A vine arm lashes out, hitting and pulling your target.",
                    CastType.PULL, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                LivingEntity target = AbilityUtil.targetEntity(player, 18);
                Vec3 from = player.getEyePosition()
                        .add(player.getLookAngle().scale(0.6))
                        .add(0, -0.25, 0);
                Vec3 aim = target != null
                        ? target.position().add(0, target.getBbHeight() * 0.6, 0)
                        : player.getEyePosition()
                                .add(player.getLookAngle().scale(13));
                Vec3 dir = aim.subtract(from).normalize();
                double reach = Math.min(16, from.distanceTo(aim));
                WoodModelEntity vine =
                        WoodModelEntity.vine(level, from, dir, 22);
                AbilityUtil.sound(player, SoundEvents.VINE_PLACE, 1.0f, 0.8f);
                AbilityUtil.sound(player, SoundEvents.WOOD_BREAK, 0.7f, 1.3f);
                boolean[] hitDone = {false};
                Fx.repeat(level, 1, 20, step -> {
                    if (!vine.isAlive()) return;
                    // Extend fast (ease-out), hold, retract.
                    double f;
                    if (step <= 6) {
                        double t = step / 6.0;
                        f = 1 - Math.pow(1 - t, 3);
                    } else if (step <= 12) {
                        f = 1.0;
                    } else {
                        f = Math.max(0.15, 1 - (step - 12) / 8.0);
                    }
                    vine.setSize((float) Math.max(0.4, reach * f));
                    if (step == 6 && !hitDone[0]) {
                        hitDone[0] = true;
                        Vec3 tip = from.add(dir.scale(reach));
                        Fx.burst(level, leafBits(), tip,
                                Fx.n(16, tier), 0.45, 0.12);
                        Fx.burst(level, dirtBits(), tip, 8, 0.4, 0.1);
                        if (target != null && target.isAlive()
                                && !isBoss(target)) {
                            AbilityUtil.hurt(player, target,
                                    whipBaseDamage() * scale);
                            target.addEffect(new MobEffectInstance(
                                    MobEffects.POISON, 50, 0));
                            // Yank the target toward the caster.
                            Vec3 pull = player.position()
                                    .subtract(target.position())
                                    .normalize().scale(1.15);
                            target.setDeltaMovement(pull.x, 0.42, pull.z);
                            target.hurtMarked = true;
                            Fx.soundAt(level, tip, SoundEvents.WOOD_HIT,
                                    1.1f, 0.9f);
                        } else if (target != null && target.isAlive()) {
                            AbilityUtil.hurt(player, target,
                                    whipBaseDamage() * scale);
                        }
                    }
                });
            }),
            // Slot 1 - mastery 15. Roots trap enemies around you.
            new Ability("Root Trap", 30f, 15,
                    "Roots burst from the ground and trap enemies in place.",
                    CastType.SLAM, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 center = player.position();
                List<LivingEntity> targets = new ArrayList<>(
                        AbilityUtil.nearby(player, center, 7.5));
                if (targets.isEmpty()) {
                    player.displayClientMessage(Component.literal(
                            "🌿 No enemies near for Root Trap")
                            .withStyle(ChatFormatting.GREEN), true);
                    AbilityUtil.sound(player,
                            SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 0.6f);
                    return;
                }
                if (targets.size() > 8) targets = targets.subList(0, 8);
                AbilityUtil.sound(player, SoundEvents.ROOTED_DIRT_BREAK,
                        1.1f, 0.8f);
                Fx.shake(player, 0.5f, 3f, 9);
                for (LivingEntity target : targets) {
                    Vec3 at = target.position();
                    double gy = groundY(level, at.x, at.z, at.y);
                    int ticks = rootTicks(target instanceof Player, mastery);
                    WoodModelEntity.root(level, new Vec3(at.x, gy, at.z),
                            2.3f + tier * 0.08f,
                            level.random.nextFloat() * 360f, ticks);
                    // Dirt debris where roots burst through.
                    Fx.burst(level, dirtBits(), new Vec3(at.x, gy + 0.3, at.z),
                            Fx.n(22, tier), 0.55, 0.16);
                    Fx.burst(level, leafBits(), new Vec3(at.x, gy + 0.6, at.z),
                            8, 0.5, 0.08);
                    Fx.soundAt(level, at, SoundEvents.ROOTED_DIRT_BREAK,
                            1.0f, 0.9f);
                    if (isBoss(target)) {
                        target.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                        AbilityUtil.hurt(player, target, 3.5f * scale);
                        continue;
                    }
                    AbilityUtil.hurt(player, target, 2.2f * scale);
                    Vec3 holdAt = target.position();
                    int pulses = Math.max(1, ticks / 10);
                    Fx.repeat(level, 10, pulses, step -> {
                        if (!target.isAlive() || !player.isAlive()) return;
                        // Rooted: pinned in place, small DoT.
                        target.setDeltaMovement(0,
                                Math.min(0, target.getDeltaMovement().y), 0);
                        target.teleportTo(holdAt.x,
                                Math.max(holdAt.y, target.getY()), holdAt.z);
                        target.hurtMarked = true;
                        target.addEffect(new MobEffectInstance(
                                MobEffects.MOVEMENT_SLOWDOWN, 25, 6));
                        if (step % 2 == 0) {
                            AbilityUtil.hurt(player, target, 0.7f * scale);
                        }
                    });
                }
            }),
            // Slot 2 - mastery 35. Giant purple flower, poison cloud.
            new Ability("Poison Bloom", 35f, 35,
                    "A giant flower blooms, poisoning enemies around it.",
                    CastType.BUFF, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                BlockPos aim = AbilityUtil.targetBlock(player, 20);
                double gy = groundY(level, aim.getX() + 0.5,
                        aim.getZ() + 0.5, aim.getY());
                Vec3 at = new Vec3(aim.getX() + 0.5, gy, aim.getZ() + 0.5);
                WoodModelEntity.flower(level, at, 1.25f + tier * 0.06f, 115);
                Fx.burst(level, dirtBits(), at.add(0, 0.3, 0),
                        Fx.n(20, tier), 0.55, 0.15);
                AbilityUtil.sound(player, SoundEvents.AZALEA_PLACE, 1.0f, 0.8f);
                Fx.schedule(level, 10, () -> Fx.soundAt(level, at,
                        SoundEvents.SPORE_BLOSSOM_PLACE, 1.0f, 0.9f));
                // Poison cloud pulses. SMALL particle counts on
                // purpose (owner: no particle swarms, lag).
                Set<UUID> poisoned = new HashSet<>();
                Fx.repeat(level, 20, 5, step -> {
                    if (!player.isAlive()) return;
                    Vec3 cloud = at.add(0, 2.4, 0);
                    Fx.burst(level, Fx.dust(0x7AC74F, 1.7f), cloud,
                            10, 1.5, 0.03);
                    Fx.burst(level, Fx.dust(0x9B5DE5, 1.5f), cloud,
                            5, 1.2, 0.03);
                    for (LivingEntity e : AbilityUtil.nearby(
                            player, at, 4.6)) {
                        e.addEffect(new MobEffectInstance(
                                MobEffects.POISON, 70, mastery >= 70 ? 1 : 0));
                        AbilityUtil.hurt(player, e, 1.5f * scale);
                        poisoned.add(e.getUUID());
                    }
                });
            }),
            // Slot 3 - mastery 60. Real oak-log wall grows.
            new Ability("Wood Wall", 30f, 60,
                    "A wall of oak logs grows in front of you, blocking attacks.",
                    CastType.PUSH, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Vec3 dir = new Vec3(look.x, 0, look.z);
                if (dir.lengthSqr() < 0.001) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                Vec3 side = new Vec3(-dir.z, 0, dir.x);
                Vec3 origin = player.position().add(dir.scale(3.2));
                List<BlockPos> placed = new ArrayList<>();
                AbilityUtil.sound(player, SoundEvents.WOOD_PLACE, 1.1f, 0.7f);
                // Grow column by column, block by block.
                for (int w = -3; w <= 3; w++) {
                    int col = w;
                    Fx.schedule(level, (w + 3) * 2, () -> {
                        Vec3 at = origin.add(side.scale(col));
                        double gy = groundY(level, at.x, at.z,
                                player.position().y);
                        int height = col == 0 ? 4 : 3;
                        for (int h = 0; h < height; h++) {
                            BlockPos pos = BlockPos.containing(
                                    at.x, gy + h, at.z);
                            BlockState state = level.getBlockState(pos);
                            if (state.isAir() || state.canBeReplaced()) {
                                level.setBlock(pos,
                                        Blocks.OAK_LOG.defaultBlockState(), 3);
                                placed.add(pos);
                                Fx.burst(level, dirtBits(),
                                        pos.getCenter().add(0, -0.4, 0),
                                        5, 0.35, 0.1);
                            }
                        }
                        // Leafy top like the concept wall.
                        BlockPos top = BlockPos.containing(
                                at.x, gy + height, at.z);
                        if (level.getBlockState(top).isAir()) {
                            level.setBlock(top,
                                    Blocks.OAK_LEAVES.defaultBlockState(), 3);
                            placed.add(top);
                        }
                        Fx.soundAt(level, at, SoundEvents.WOOD_PLACE,
                                0.9f, 0.8f + (col + 3) * 0.05f);
                    });
                }
                // Temporary: decays after ~9s, only our blocks.
                Fx.schedule(level, 185, () -> {
                    for (BlockPos pos : placed) {
                        BlockState state = level.getBlockState(pos);
                        if (state.is(Blocks.OAK_LOG)
                                || state.is(Blocks.OAK_LEAVES)) {
                            level.setBlock(pos,
                                    Blocks.AIR.defaultBlockState(), 3);
                            Fx.burst(level, leafBits(), pos.getCenter(),
                                    4, 0.35, 0.06);
                        }
                    }
                });
            }),
            // Slot 4 - mastery 85. ULT: giant tree grows.
            new Ability("Giant Tree", 55f, 85,
                    "A giant tree erupts: roots grab and poison enemies, allies heal. Ult: roots destroy blocks.",
                    CastType.GROW, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Fx.charge(player, ParticleTypes.HAPPY_VILLAGER,
                        Fx.dust(0x3FA33F, 1.8f), 10,
                        3.4 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.ROOTED_DIRT_BREAK,
                        1.1f, 0.6f);
                Fx.schedule(level, 10, () -> {
                    if (!player.isAlive()) return;
                    Vec3 look = player.getLookAngle();
                    Vec3 dir = new Vec3(look.x, 0, look.z);
                    if (dir.lengthSqr() < 0.001) dir = new Vec3(0, 0, 1);
                    dir = dir.normalize();
                    Vec3 at = player.position().add(dir.scale(5.0));
                    double gy = groundY(level, at.x, at.z,
                            player.position().y);
                    Vec3 base = new Vec3(at.x, gy, at.z);
                    growGiantTree(level, player, base, scale, mastery, tier);
                });
            })
        );
    }

    /**
     * Giant Tree ult body: trunk + canopy grow block by block,
     * root models grab enemies, LOGICAL destruction only where
     * trunk/roots burst through ground, heal + poison pulses,
     * then the tree decays and removes itself cleanly (only
     * blocks it placed; destruction holes stay, like all ults).
     */
    private static void growGiantTree(ServerLevel level, ServerPlayer player,
                                      Vec3 base, float scale,
                                      int mastery, int tier) {
        List<BlockPos> placed = new ArrayList<>();
        BlockPos trunkBase = BlockPos.containing(base.x, base.y, base.z);
        int trunkHeight = 9;
        // Roots first: models + holes where they burst through.
        List<Vec3> burst = new ArrayList<>();
        burst.add(base.add(0, -0.3, 0)); // trunk base
        int roots = 7;
        for (int i = 0; i < roots; i++) {
            double a = Math.PI * 2 * i / roots + 0.4;
            double r = 3.6 + (i % 3) * 1.1;
            Vec3 at = base.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            double gy = groundY(level, at.x, at.z, base.y);
            Vec3 rootAt = new Vec3(at.x, gy, at.z);
            burst.add(rootAt.add(0, -0.3, 0));
            int idx = i;
            Fx.schedule(level, idx * 2, () -> {
                WoodModelEntity.root(level, rootAt, 2.8f,
                        (float) Math.toDegrees(-a), 200);
                Fx.burst(level, dirtBits(), rootAt.add(0, 0.3, 0),
                        Fx.n(24, tier), 0.6, 0.18);
                Fx.soundAt(level, rootAt, SoundEvents.ROOTED_DIRT_BREAK,
                        1.1f, 0.75f + idx * 0.04f);
            });
        }
        // LOGICAL destruction: only trunk/root burst points.
        UltDestruction.burstPoints(level, burst, 1.5, 1.6, 0x3FA33F);
        Fx.shakeNearby(level, base, 18, 1.7f, 5f, 16);
        // Trunk grows upward, 2x2, staggered.
        for (int h = 0; h < trunkHeight; h++) {
            int layer = h;
            Fx.schedule(level, 2 + h * 2, () -> {
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        placeTreeBlock(level,
                                trunkBase.offset(dx, layer, dz),
                                Blocks.OAK_LOG.defaultBlockState(), placed);
                    }
                }
                if (layer == 0 || layer == trunkHeight - 1) {
                    Fx.burst(level, dirtBits(),
                            base.add(0.5, layer + 0.4, 0.5),
                            Fx.n(18, tier), 0.8, 0.15);
                }
                Fx.soundAt(level, base.add(0, layer, 0),
                        SoundEvents.WOOD_PLACE, 0.9f, 0.7f + layer * 0.05f);
            });
        }
        // Branches + leaf canopy.
        Fx.schedule(level, 2 + trunkHeight * 2, () -> {
            for (int i = 0; i < 4; i++) {
                double a = Math.PI * 2 * i / 4 + 0.7;
                for (int j = 1; j <= 3; j++) {
                    placeTreeBlock(level, trunkBase.offset(
                                    (int) Math.round(Math.cos(a) * j),
                                    trunkHeight - 3 + j / 2,
                                    (int) Math.round(Math.sin(a) * j)),
                            Blocks.OAK_LOG.defaultBlockState(), placed);
                }
            }
            int canopyY = trunkHeight;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    for (int dy = 0; dy <= 2; dy++) {
                        double d = Math.sqrt(dx * dx + dz * dz)
                                + dy * 0.9;
                        if (d > 3.6) continue;
                        if (dx == 0 && dz == 0 && dy == 0) continue;
                        placeTreeBlock(level, trunkBase.offset(
                                        dx, canopyY + dy, dz),
                                Blocks.OAK_LEAVES.defaultBlockState(),
                                placed);
                    }
                }
            }
            Fx.burst(level, leafBits(),
                    base.add(0.5, canopyY + 1.2, 0.5),
                    Fx.n(30, tier), 1.8, 0.1);
            AbilityUtil.sound(player, SoundEvents.AZALEA_LEAVES_PLACE,
                    1.1f, 0.9f);
        });
        // Pulses: roots grab + poison enemies, heal caster/allies.
        float pulseDamage = ultBaseDamage() * scale / 5f;
        Fx.repeat(level, 20, 5, step -> {
            if (!player.isAlive()) return;
            for (LivingEntity e : AbilityUtil.nearby(player, base, 8.5)) {
                if (e instanceof Player) {
                    e.heal(1.5f); // ally under the tree
                    continue;
                }
                AbilityUtil.hurt(player, e, pulseDamage);
                e.addEffect(new MobEffectInstance(
                        MobEffects.POISON, 60, 1));
                if (!isBoss(e)) {
                    e.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 45, 4));
                    Vec3 pull = base.subtract(e.position())
                            .normalize().scale(0.35);
                    e.setDeltaMovement(pull.x, e.getDeltaMovement().y,
                            pull.z);
                    e.hurtMarked = true;
                }
            }
            player.heal(1.5f);
            Fx.burst(level, leafBits(), base.add(0.5, 6, 0.5),
                    10, 2.2, 0.05);
        });
        // Decay: leaves first, then trunk, clean removal.
        Fx.schedule(level, 240, () -> {
            List<BlockPos> leaves = new ArrayList<>();
            List<BlockPos> logs = new ArrayList<>();
            for (BlockPos pos : placed) {
                BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.OAK_LEAVES)) leaves.add(pos);
                else if (state.is(Blocks.OAK_LOG)) logs.add(pos);
            }
            for (BlockPos pos : leaves) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
            Fx.burst(level, leafBits(), base.add(0.5, trunkHeight, 0.5),
                    26, 2.0, 0.08);
            Fx.schedule(level, 20, () -> {
                for (BlockPos pos : logs) {
                    if (level.getBlockState(pos).is(Blocks.OAK_LOG)) {
                        level.setBlock(pos,
                                Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                Fx.burst(level, dirtBits(), base.add(0.5, 0.5, 0.5),
                        20, 1.0, 0.12);
                Fx.soundAt(level, base, SoundEvents.WOOD_BREAK, 1.0f, 0.7f);
            });
        });
    }

    private static void placeTreeBlock(ServerLevel level, BlockPos pos,
                                       BlockState block,
                                       List<BlockPos> placed) {
        if (placed.size() >= 260) return;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced()) {
            level.setBlock(pos, block, 3);
            placed.add(pos);
        }
    }

    /**
     * Forest Heart passive check (called throttled, every 2s,
     * from ModEvents): near a log or inside a forest biome.
     * Cheap: biome tag + small 9x5x9 log scan every 2 seconds.
     * SILENT heal - no particles at all (owner: lag).
     */
    public static boolean nearNature(ServerPlayer player) {
        var level = player.level();
        if (level.getBiome(player.blockPosition()).is(BiomeTags.IS_FOREST)) {
            return true;
        }
        BlockPos center = player.blockPosition();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -2; dy <= 3; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (level.getBlockState(center.offset(dx, dy, dz))
                            .is(BlockTags.LOGS)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
