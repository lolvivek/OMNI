package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.Branch;
import com.omni.power.CastType;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.power.Power;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Earth / tank power. */
public class StonefistPower implements Power {
    @Override public String id() { return "stonefist"; }
    @Override public String displayName() { return "Stonefist"; }
    @Override public String description() { return "The ground itself fights for you."; }
    @Override public int color() { return 0xB08968; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.CRIT;
    }
    @Override public String passiveName() { return "Mountain Body"; }
    @Override public String passiveDescription() {
        return "Huge knockback resistance. You do not move.";
    }
    @Override public String capstoneTitle() { return "World Breaker"; }
    @Override public String branchAName() { return "Earthbender"; }
    @Override public String branchBName() { return "Titan"; }
    @Override public String branchADescription() { return "Earth walls, boulders and meteor fist."; }
    @Override public String branchBDescription() { return "Titan grip, ground shatter, world-breaking slam."; }

    /** Chunks of dirt/stone, used for cracks and debris. Built on demand
     *  (not static fields) so class loading never touches the particle
     *  registry before Minecraft has bootstrapped it. */
    private static BlockParticleOption dirtBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
    }
    private static BlockParticleOption stoneBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
    }
    private static BlockParticleOption cobbleBits() {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState());
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - mastery 0. Massive slam: flash, wide crack spokes,
            // debris fountain, triple dust shockwaves, lingering dust
            // ring, big screen shake.
            new Ability("Seismic Slam", 20f, 0, "Slam the ground, damaging everything nearby.", CastType.RAISE, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 center = player.position();
                double radius = 5.5 * Fx.sizeMul(tier);
                for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                    AbilityUtil.hurt(player, e, 8f * scale);
                    Vec3 push = e.position().subtract(center).normalize().scale(1.7);
                    e.setDeltaMovement(push.x, 0.85, push.z);
                    e.hurtMarked = true;
                }
                Fx.flash(level, center.add(0, 0.6, 0), 0xB08968, tier);
                // Wide crack lines radiating out, layered.
                Fx.spokes(level, dirtBits(), center.add(0, 0.15, 0), radius * 1.15, 12);
                Fx.spokes(level, stoneBits(), center.add(0, 0.3, 0), radius * 0.9, 9);
                Fx.spokes(level, Fx.dust(0x8A5A3B, 1.8f),
                        center.add(0, 0.45, 0), radius * 0.7, 7);
                // Debris fountain.
                Fx.burst(level, dirtBits(), center.add(0, 0.4, 0),
                        Fx.n(110, tier), 1.5, 0.24);
                Fx.burst(level, stoneBits(), center.add(0, 0.4, 0),
                        Fx.n(70, tier), 1.3, 0.2);
                Fx.burst(level, cobbleBits(), center.add(0, 0.5, 0),
                        Fx.n(40, tier), 1.1, 0.17);
                Fx.burst(level, ParticleTypes.CLOUD, center.add(0, 0.5, 0),
                        Fx.n(70, tier), 2.0, 0.12);
                // Triple dust shockwaves at rising heights.
                Fx.expandingRing(level, ParticleTypes.CLOUD,
                        center.add(0, 0.35, 0), 0.7, radius * 1.15, 10, 1);
                Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                        ParticleTypes.CLOUD, center.add(0, 0.9, 0),
                        0.7, radius * 0.95, 9, 1));
                Fx.schedule(level, 6, () -> Fx.expandingRing(level,
                        Fx.dust(0xB08968, 2.0f), center.add(0, 1.5, 0),
                        0.7, radius * 0.75, 8, 1));
                // Lingering dust ring + settling debris afterglow.
                Fx.lingerRing(level, ParticleTypes.CLOUD,
                        center.add(0, 0.25, 0), radius * 0.95, 65);
                Fx.afterglow(level, dirtBits(), center, radius * 0.8, 55, Fx.n(4, tier));
                Fx.shakeNearby(level, center, 15, 1.7f, 4f, 15);
                AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 1.2f, 0.55f);
                Fx.schedule(level, 2, () -> AbilityUtil.sound(player,
                        SoundEvents.STONE_BREAK, 1.2f, 0.55f));
                Fx.schedule(level, 5, () -> AbilityUtil.sound(player,
                        SoundEvents.GRAVEL_BREAK, 1.0f, 0.6f));
            }),
            // Slot 1 - mastery 15. Rock shell eruption: vortex of stone,
            // rings, flecks shedding + occasional ring pulse while active.
            new Ability("Stone Skin", 25f, 15, "Harden your skin: resistance and absorption.", CastType.BUFF, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 300, 1));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, 1));
                Vec3 center = player.position();
                Fx.flash(level, center.add(0, 1.2, 0), 0xB08968, tier);
                Fx.burst(level, stoneBits(), center.add(0, 1, 0),
                        Fx.n(95, tier), 0.65, 0.14);
                Fx.burst(level, cobbleBits(), center.add(0, 1, 0),
                        Fx.n(45, tier), 0.6, 0.11);
                Fx.burst(level, ParticleTypes.CRIT, center.add(0, 1, 0),
                        Fx.n(40, tier), 0.6, 0.1);
                Fx.burst(level, Fx.dust(0xB08968, 2.0f), center.add(0, 1, 0),
                        Fx.n(30, tier), 0.6, 0.08);
                Fx.expandingRing(level, stoneBits(), center.add(0, 0.25, 0),
                        0.3, 2.2, 6, 1);
                Fx.expandingRing(level, ParticleTypes.CLOUD, center.add(0, 0.6, 0),
                        0.3, 1.8, 6, 1);
                Fx.vortex(level, stoneBits(), Fx.dust(0x8A5A3B, 1.8f),
                        center, 1.0, 2.6, 3, 14);
                Fx.spokes(level, dirtBits(), center.add(0, 0.12, 0), 2.2, 8);
                // Stone flecks shedding off the shell + ring pulses.
                Fx.aura(player, stoneBits(), 300, 8, Fx.n(5, tier));
                Fx.aura(player, Fx.dust(0xB08968, 1.5f), 300, 12, Fx.n(3, tier));
                Fx.repeat(level, 40, 7, step -> {
                    if (player.isAlive()) Fx.expandingRing(level, stoneBits(),
                            player.position().add(0, 0.2, 0), 0.4, 1.6, 5, 1);
                });
                Fx.shake(player, 0.35f, 2f, 8);
                AbilityUtil.sound(player, SoundEvents.STONE_PLACE, 1.2f, 0.65f);
                Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                        SoundEvents.GRAVEL_BREAK, 1.0f, 0.75f));
                Fx.schedule(level, 8, () -> AbilityUtil.sound(player,
                        SoundEvents.ANVIL_LAND, 0.6f, 0.9f));
            }),
            // Slot 2 - mastery 35. Raise a temporary stone wall that
            // crumbles away after a few seconds. Only fills air, and
            // only removes blocks it placed (no griefing).
            new Ability("Earth Wall", 26f, 35, "Raise a temporary stone wall in front of you.", CastType.CHARGE, Branch.A, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
                Vec3 base = player.position().add(look.x * 3.2, 0, look.z * 3.2);
                java.util.List<net.minecraft.core.BlockPos> placed = new java.util.ArrayList<>();
                int width = 2 + tier / 4; // 5 wide, 7 at high tier
                for (int w = -width; w <= width; w++) {
                    for (int h = 0; h < 3; h++) {
                        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(
                                base.add(side.scale(w)).add(0, h, 0));
                        if (level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 3);
                            placed.add(pos);
                            Fx.burst(level, stoneBits(), pos.getCenter(),
                                    Fx.n(14, tier), 0.4, 0.12);
                            Fx.burst(level, dirtBits(), pos.getCenter(),
                                    Fx.n(10, tier), 0.4, 0.1);
                        }
                    }
                }
                Fx.expandingRing(level, ParticleTypes.CLOUD,
                        base.add(0, 0.25, 0), 0.5, 3.4, 6, 1);
                Fx.spokes(level, dirtBits(), base.add(0, 0.12, 0), 3.2, 8);
                Fx.shakeNearby(level, base, 10, 0.8f, 2f, 10);
                AbilityUtil.sound(player, SoundEvents.STONE_PLACE, 1.2f, 0.6f);
                Fx.schedule(level, 3, () -> AbilityUtil.sound(player,
                        SoundEvents.GRAVEL_BREAK, 1.0f, 0.7f));
                // Crumble after 6 seconds.
                Fx.schedule(level, 120, () -> {
                    for (net.minecraft.core.BlockPos pos : placed) {
                        if (level.getBlockState(pos).is(Blocks.COBBLESTONE)) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                            Fx.burst(level, stoneBits(), pos.getCenter(), 10, 0.35, 0.1);
                        }
                    }
                    Fx.soundAt(level, base, SoundEvents.STONE_BREAK, 0.9f, 0.8f);
                });
            }),
            // Slot 3 - mastery 60. Charge-up (rock gathers), then a
            // huge boulder with dust spiral; impact = debris explosion,
            // crack spokes, dust rings, shake for everyone nearby.
            new Ability("Boulder Throw", 35f, 60, "Hurl a crushing boulder at your target.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Fx.charge(player, stoneBits(), Fx.dust(0xB08968, 1.9f),
                        8, 3.0 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.GRAVEL_BREAK, 1.0f, 0.6f);
                Fx.schedule(level, 8, () -> {
                    if (!player.isAlive()) return;
                    AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 1.1f, 0.7f);
                    Fx.flash(level, player.getEyePosition()
                            .add(player.getLookAngle().scale(0.7)), 0xB08968, tier);
                    Fx.burst(level, stoneBits(), player.getEyePosition(),
                            Fx.n(26, tier), 0.4, 0.08);
                    Fx.projectile(player, stoneBits(), ParticleTypes.CLOUD,
                            Fx.dust(0x8A5A3B, 1.9f), 1.7, 30,
                            Fx.n(24, tier), (pos, hit) -> {
                        Fx.flash(level, pos, 0xB08968, tier);
                        Fx.burst(level, stoneBits(), pos, Fx.n(105, tier), 0.9, 0.26);
                        Fx.burst(level, dirtBits(), pos, Fx.n(65, tier), 0.8, 0.22);
                        Fx.burst(level, cobbleBits(), pos, Fx.n(45, tier), 0.75, 0.19);
                        Fx.burst(level, ParticleTypes.CLOUD, pos, Fx.n(55, tier), 1.0, 0.13);
                        Fx.burst(level, ParticleTypes.EXPLOSION, pos, Fx.n(4, tier), 0.8, 0.0);
                        double r = 3.4 * Fx.sizeMul(tier);
                        Fx.expandingRing(level, ParticleTypes.CLOUD,
                                pos.add(0, -0.3, 0), 0.4, r, 8, 1);
                        Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                                Fx.dust(0xB08968, 2.0f), pos.add(0, 0.4, 0),
                                0.4, r * 0.8, 7, 1));
                        Fx.spokes(level, dirtBits(), pos.add(0, -0.5, 0), r * 1.1, 10);
                        Fx.spokes(level, stoneBits(), pos.add(0, -0.3, 0), r * 0.8, 8);
                        Fx.lingerRing(level, ParticleTypes.CLOUD,
                                pos.add(0, -0.2, 0), r * 0.85, 60);
                        Fx.afterglow(level, dirtBits(), pos.add(0, -0.4, 0),
                                2.4, 55, Fx.n(4, tier));
                        Fx.shakeNearby(level, pos, 15, 1.5f, 4f, 14);
                        Fx.soundAt(level, pos, SoundEvents.ANVIL_LAND, 1.1f, 0.75f);
                        Fx.soundAt(level, pos, SoundEvents.STONE_BREAK, 1.2f, 0.65f);
                        Fx.soundAt(level, pos, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.3f);
                        if (hit instanceof LivingEntity target) {
                            AbilityUtil.hurt(player, target, 14f * scale);
                            target.addEffect(new MobEffectInstance(
                                    MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
                        }
                    });
                });
            }),
            // Slot 4 - mastery 85. ULT: leap skyward, then crash down
            // like a meteor. Huge AoE, debris fountain, massive shake.
            new Ability("Meteor Fist", 50f, 85, "Leap up and crash down like a meteor.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Fx.charge(player, stoneBits(), Fx.dust(0xB08968, 1.9f),
                        7, 3.0 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.GRAVEL_BREAK, 1.0f, 0.6f);
                Fx.schedule(level, 7, () -> {
                    if (!player.isAlive()) return;
                    Vec3 from = player.position();
                    Fx.flash(level, from.add(0, 1, 0), 0xB08968, tier);
                    Fx.burst(level, stoneBits(), from.add(0, 0.5, 0),
                            Fx.n(80, tier), 0.9, 0.18);
                    Fx.expandingRing(level, ParticleTypes.CLOUD,
                            from.add(0, 0.25, 0), 0.5, 3.2, 6, 1);
                    player.setDeltaMovement(look.x * 1.5, 1.55, look.z * 1.5);
                    player.hurtMarked = true;
                    player.fallDistance = 0;
                    Fx.shake(player, 0.3f, 8f, 11);
                    Fx.afterimage(player, Fx.dust(0xB08968, 1.9f), 20);
                    Fx.aura(player, stoneBits(), 26, 1, Fx.n(8, tier));
                    Fx.aura(player, ParticleTypes.CLOUD, 26, 2, Fx.n(5, tier));
                    AbilityUtil.sound(player, SoundEvents.STONE_BREAK, 1.1f, 0.8f);
                    // Crash down: slam wherever we land (~1.3s later).
                    Fx.schedule(level, 26, () -> {
                        if (!player.isAlive()) return;
                        player.fallDistance = 0;
                        Vec3 center = player.position();
                        double radius = 7.5 * Fx.sizeMul(tier)
                                * (mastery >= 100 ? 1.25 : 1.0);
                        for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                            AbilityUtil.hurt(player, e, 16f * scale);
                            Vec3 push = e.position().subtract(center).normalize().scale(2.0);
                            e.setDeltaMovement(push.x, 1.0, push.z);
                            e.hurtMarked = true;
                        }
                        Fx.flash(level, center.add(0, 0.8, 0), 0xB08968, tier);
                        Fx.burst(level, ParticleTypes.EXPLOSION, center.add(0, 0.8, 0),
                                Fx.n(7, tier), 1.6, 0.0);
                        Fx.burst(level, stoneBits(), center.add(0, 0.5, 0),
                                Fx.n(150, tier), 1.9, 0.3);
                        Fx.burst(level, dirtBits(), center.add(0, 0.5, 0),
                                Fx.n(100, tier), 1.7, 0.26);
                        Fx.burst(level, cobbleBits(), center.add(0, 0.6, 0),
                                Fx.n(60, tier), 1.5, 0.22);
                        Fx.burst(level, ParticleTypes.CLOUD, center.add(0, 0.6, 0),
                                Fx.n(90, tier), 2.4, 0.15);
                        Fx.spokes(level, dirtBits(), center.add(0, 0.15, 0), radius * 1.2, 14);
                        Fx.spokes(level, stoneBits(), center.add(0, 0.3, 0), radius, 11);
                        Fx.expandingRing(level, ParticleTypes.CLOUD,
                                center.add(0, 0.35, 0), 0.8, radius * 1.2, 11, 1);
                        Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                                ParticleTypes.CLOUD, center.add(0, 1.0, 0),
                                0.8, radius, 10, 1));
                        Fx.schedule(level, 6, () -> Fx.expandingRing(level,
                                Fx.dust(0xB08968, 2.1f), center.add(0, 1.7, 0),
                                0.8, radius * 0.8, 9, 1));
                        Fx.vortex(level, stoneBits(), Fx.dust(0x8A5A3B, 1.9f),
                                center, 2.0, 4.5, 3, 15);
                        Fx.lingerRing(level, ParticleTypes.CLOUD,
                                center.add(0, 0.25, 0), radius, 75);
                        Fx.afterglow(level, dirtBits(), center, radius * 0.85, 65, Fx.n(5, tier));
                        Fx.shakeNearby(level, center, 17, 2.2f, 5f, 17);
                        AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 1.3f, 0.5f);
                        AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 1.1f, 1.0f);
                        Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                                SoundEvents.STONE_BREAK, 1.2f, 0.55f));
                    });
                });
            }),
            // ---- Branch B (Titan): M35 / M60 / M85 ult ----
            new Ability("Titan Grip", 32f, 35, "Drag enemies to you and slam them down.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                AbilityUtil.sound(player, SoundEvents.GRAVEL_BREAK, 1.0f, 0.6f);
                Vec3 front = player.position().add(player.getLookAngle().scale(2.5));
                for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 9)) {
                    Vec3 pull = front.subtract(e.position()).normalize().scale(1.1);
                    e.setDeltaMovement(pull.x, 0.55, pull.z);
                    e.hurtMarked = true;
                }
                Fx.schedule(level, 8, () -> {
                    Fx.burst(level, stoneBits(), front.add(0, 0.5, 0), Fx.n(90, tier), 1.2, 0.15);
                    Fx.expandingRing(level, Fx.dust(0xB08968, 1.8f), front.add(0, 0.3, 0), 0.4, 4.5, 7, 1);
                    Fx.shake(player, 0.9f, 3f, 9);
                    AbilityUtil.sound(player, SoundEvents.ANVIL_LAND, 0.9f, 0.6f);
                    for (LivingEntity e : AbilityUtil.nearby(player, front, 4.5)) {
                        AbilityUtil.hurt(player, e, 12f * scale);
                    }
                });
            }),
            new Ability("Ground Shatter", 42f, 60, "A line of stone spikes erupts in front of you.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                AbilityUtil.sound(player, SoundEvents.GRAVEL_BREAK, 1.0f, 0.5f);
                Vec3 start = player.position();
                Vec3 look = player.getLookAngle();
                Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
                Fx.repeat(level, 2, 8, step -> {
                    Vec3 at = start.add(flat.scale(2 + step * 1.6));
                    Fx.burst(level, stoneBits(), at.add(0, 0.6, 0), Fx.n(45, tier), 0.7, 0.18);
                    Fx.spokes(level, Fx.dust(0xB08968, 1.6f), at.add(0, 0.3, 0), 1.8, 6);
                    for (LivingEntity e : AbilityUtil.nearby(player, at, 2.4)) {
                        AbilityUtil.hurt(player, e, 8f * scale);
                        e.setDeltaMovement(e.getDeltaMovement().add(0, 0.5, 0));
                        e.hurtMarked = true;
                    }
                });
            }),
            new Ability("World Breaker Slam", 58f, 85, "ULT: leap sky-high and crash down like a falling mountain.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                Fx.charge(player, stoneBits(), Fx.dust(0xB08968, 1.9f), 8, 3.4 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.GRAVEL_BREAK, 1.0f, 0.5f);
                Fx.schedule(level, 8, () -> {
                    player.setDeltaMovement(0, 1.5, 0);
                    player.hurtMarked = true;
                });
                Fx.schedule(level, 26, () -> {
                    player.setDeltaMovement(0, -2.2, 0);
                    player.hurtMarked = true;
                });
                Fx.schedule(level, 34, () -> {
                    Vec3 at = player.position();
                    Fx.flash(level, at.add(0, 0.8, 0), 0xB08968, tier);
                    Fx.burst(level, stoneBits(), at.add(0, 0.6, 0), Fx.n(220, tier), 2.4, 0.3);
                    Fx.expandingRing(level, Fx.dust(0xB08968, 2.0f), at.add(0, 0.3, 0), 0.5, 11.0, 11, 1);
                    Fx.spokes(level, Fx.dust(0xB08968, 1.8f), at.add(0, 0.3, 0), 9.0, 12);
                    Fx.shake(player, 1.8f, 8f, 16);
                    AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.6f);
                    for (LivingEntity e : AbilityUtil.nearby(player, at, 11)) {
                        AbilityUtil.hurt(player, e, 20f * scale);
                    }
                });
            })
        );
    }
}
