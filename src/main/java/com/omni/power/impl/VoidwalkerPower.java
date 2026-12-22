package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.Branch;
import com.omni.power.CastType;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.power.Power;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Shadow / teleport power. */
public class VoidwalkerPower implements Power {
    @Override public String id() { return "voidwalker"; }
    @Override public String displayName() { return "Voidwalker"; }
    @Override public String description() { return "You step between shadows."; }
    @Override public int color() { return 0x9B5DE5; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.PORTAL;
    }
    @Override public String passiveName() { return "Void Sight"; }
    @Override public String passiveDescription() {
        return "Permanent night vision. Darkness is home.";
    }
    @Override public String capstoneTitle() { return "Void Emperor"; }
    @Override public String branchAName() { return "Riftwalker"; }
    @Override public String branchBName() { return "Shadow Assassin"; }
    @Override public String branchADescription() { return "Phase, rifts and void grasp."; }
    @Override public String branchBDescription() { return "Shuriken, death mark and void execution."; }

    /** Purple void dust, used for tendrils and swirls. */
    private static final DustParticleOptions VOID_DUST = Fx.dust(0x9B5DE5, 1.9f);
    private static final DustParticleOptions VOID_DUST_BIG = Fx.dust(0xC77DFF, 2.6f);
    private static final DustParticleOptions VOID_DARK = Fx.dust(0x3C096C, 2.2f);

    /** Imploding vortex: rings + spiral arms collapse into the point. */
    private static void implode(ServerLevel level, Vec3 center, int tier) {
        double r = 2.4 * Fx.sizeMul(tier);
        Fx.expandingRing(level, ParticleTypes.PORTAL,
                center.add(0, 0.4, 0), r, 0.15, 7, 1);
        Fx.expandingRing(level, VOID_DUST, center.add(0, 1.3, 0),
                r * 0.8, 0.1, 7, 1);
        Fx.expandingRing(level, VOID_DARK, center.add(0, 0.9, 0),
                r * 0.6, 0.1, 6, 1);
        Fx.vortex(level, ParticleTypes.REVERSE_PORTAL, VOID_DUST,
                center, 1.1 * Fx.sizeMul(tier), 2.4, 3, 10);
        Fx.burst(level, ParticleTypes.REVERSE_PORTAL, center.add(0, 1, 0),
                Fx.n(55, tier), 0.55, 0.12);
        Fx.burst(level, VOID_DUST_BIG, center.add(0, 1, 0),
                Fx.n(20, tier), 0.5, 0.08);
    }

    /** Exploding vortex: rings burst outward, spiral arms unwind. */
    private static void explodeOut(ServerLevel level, Vec3 center, int tier) {
        double r = 2.6 * Fx.sizeMul(tier);
        Fx.flash(level, center.add(0, 1.2, 0), 0x9B5DE5, tier);
        Fx.expandingRing(level, ParticleTypes.PORTAL,
                center.add(0, 0.4, 0), 0.15, r, 7, 1);
        Fx.expandingRing(level, VOID_DUST, center.add(0, 1.3, 0),
                0.1, r * 0.8, 7, 1);
        Fx.burst(level, ParticleTypes.PORTAL, center.add(0, 1, 0),
                Fx.n(75, tier), 0.55, 0.14);
        Fx.burst(level, VOID_DUST_BIG, center.add(0, 1, 0),
                Fx.n(26, tier), 0.5, 0.1);
        Fx.vortex(level, VOID_DUST, ParticleTypes.PORTAL,
                center, 1.2 * Fx.sizeMul(tier), 2.8, 3, 12);
        Fx.afterglow(level, ParticleTypes.PORTAL, center, 1.8, 45, Fx.n(3, tier));
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - mastery 0. Vanish in an implosion, afterimage
            // silhouettes along the path, reappear in a void explosion.
            new Ability("Blink", 15f, 0, "Teleport a short distance where you are looking.", CastType.RAISE, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Vec3 from = player.position();
                // Step forward until just before a wall so we don't suffocate.
                Vec3 dest = from;
                for (double d = 1; d <= 11; d += 0.5) {
                    Vec3 candidate = from.add(look.x * d, 0, look.z * d);
                    if (!player.level().noCollision(player,
                            player.getBoundingBox().move(candidate.subtract(from)))) {
                        break;
                    }
                    dest = candidate;
                }
                implode(level, from, tier);
                // Ghost silhouettes along the blink path + thick tendril.
                double dist = from.distanceTo(dest);
                for (double d = 1.2; d < dist; d += 1.4) {
                    Vec3 ghost = from.lerp(dest, d / Math.max(0.1, dist));
                    for (double y = 0.2; y <= 1.7; y += 0.35) {
                        level.sendParticles(VOID_DUST,
                                ghost.x, ghost.y + y, ghost.z, 2, 0.15, 0.04, 0.15, 0.0);
                    }
                }
                Fx.thickLine(level, ParticleTypes.PORTAL, VOID_DUST,
                        from.add(0, 1, 0), dest.add(0, 1, 0));
                player.teleportTo(dest.x, dest.y, dest.z);
                explodeOut(level, dest, tier);
                Fx.shake(player, 0.2f, 6f, 8);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 1.0f, 1.2f);
                Fx.soundAt(level, from, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.8f);
                Fx.schedule(level, 3, () -> AbilityUtil.sound(player,
                        SoundEvents.ILLUSIONER_CAST_SPELL, 0.5f, 1.3f));
            }),
            // Slot 1 - mastery 15. Dark shroud explosion + vortex, then
            // wisps and afterimages while invisible.
            new Ability("Shadow Veil", 25f, 15, "Vanish into shadow and move swiftly, unseen.", CastType.BUFF, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 240, 0, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 240, 0));
                Vec3 center = player.position();
                Fx.flash(level, center.add(0, 1.2, 0), 0x5A189A, tier);
                Fx.burst(level, ParticleTypes.LARGE_SMOKE, center.add(0, 1, 0),
                        Fx.n(85, tier), 0.75, 0.09);
                Fx.burst(level, ParticleTypes.PORTAL, center.add(0, 1, 0),
                        Fx.n(65, tier), 0.65, 0.12);
                Fx.burst(level, VOID_DARK, center.add(0, 1, 0),
                        Fx.n(35, tier), 0.6, 0.08);
                Fx.expandingRing(level, ParticleTypes.SMOKE,
                        center.add(0, 0.3, 0), 0.4, 3.2 * Fx.sizeMul(tier), 7, 1);
                Fx.expandingRing(level, VOID_DUST,
                        center.add(0, 1.1, 0), 0.3, 2.4, 6, 1);
                Fx.vortex(level, VOID_DUST, ParticleTypes.PORTAL,
                        center, 1.2, 2.8, 3, 14);
                Fx.lingerRing(level, ParticleTypes.SMOKE,
                        center.add(0, 0.15, 0), 2.6, 60);
                // Trailing wisps + faint afterimages (you ARE invisible,
                // but a shadow should still look cool).
                Fx.aura(player, ParticleTypes.SMOKE, 240, 4, Fx.n(4, tier));
                Fx.aura(player, ParticleTypes.PORTAL, 240, 7, Fx.n(3, tier));
                Fx.afterimage(player, VOID_DARK, 40);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 0.8f, 0.6f);
                Fx.schedule(level, 5, () -> AbilityUtil.sound(player,
                        SoundEvents.ILLUSIONER_CAST_SPELL, 0.7f, 0.8f));
            }),
            // Slot 2 - mastery 35. Phase through enemies, cutting them
            // with void energy as you pass.
            new Ability("Phase Strike", 30f, 35, "Dash through enemies, slashing with void energy.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Vec3 from = player.position();
                implode(level, from, tier);
                player.setDeltaMovement(look.x * 2.0, Math.max(0.25, look.y * 1.2), look.z * 2.0);
                player.hurtMarked = true;
                Fx.shake(player, 0.25f, 9f, 11);
                Fx.afterimage(player, VOID_DUST, 18);
                Fx.aura(player, ParticleTypes.PORTAL, 18, 1, Fx.n(9, tier));
                java.util.Set<LivingEntity> slashed = new java.util.HashSet<>();
                Fx.repeat(level, 1, 13, step -> {
                    if (!player.isAlive()) return;
                    for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 2.3)) {
                        if (!slashed.add(e)) continue;
                        AbilityUtil.hurt(player, e, 10f * scale);
                        Fx.flash(level, e.position().add(0, 1.1, 0), 0x9B5DE5, tier);
                        Fx.burst(level, ParticleTypes.PORTAL, e.position().add(0, 1, 0),
                                Fx.n(40, tier), 0.5, 0.13);
                        Fx.thickLine(level, VOID_DUST, ParticleTypes.PORTAL,
                                e.position().add(-0.9, 1.7, 0),
                                e.position().add(0.9, 0.4, 0));
                        Fx.soundAt(level, e.position(), SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.5f);
                    }
                });
                Fx.schedule(level, 14, () -> {
                    if (player.isAlive()) explodeOut(level, player.position(), tier);
                });
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 1.0f, 1.4f);
            }),
            // Slot 3 - mastery 60. Tear open a rift that drags enemies
            // in and shreds them, then implodes.
            new Ability("Void Rift", 42f, 60, "Open a rift that drags enemies in and shreds them.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 center = AbilityUtil.targetBlock(player, 26).getCenter().add(0, 1.2, 0);
                Fx.charge(player, ParticleTypes.PORTAL, VOID_DUST,
                        7, 3.2 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 1.0f, 0.6f);
                Fx.schedule(level, 7, () -> {
                    if (!player.isAlive()) return;
                    Fx.flash(level, center, 0x9B5DE5, tier);
                    Fx.burst(level, ParticleTypes.PORTAL, center, Fx.n(90, tier), 0.8, 0.16);
                    Fx.burst(level, VOID_DUST_BIG, center, Fx.n(35, tier), 0.7, 0.11);
                    AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_FLAP, 1.1f, 0.6f);
                    double radius = 7.5 * Fx.sizeMul(tier);
                    // Rift lives 2.5s: vortex + pull + shred ticks.
                    Fx.repeat(level, 5, 10, step -> {
                        Fx.vortex(level, ParticleTypes.PORTAL, VOID_DUST,
                                center.add(0, -1.2, 0), 1.9, 3.2, 4, 6);
                        Fx.expandingRing(level, VOID_DUST, center.add(0, -1.0, 0),
                                radius * 0.55, 0.6, 6, 1);
                        for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                            Vec3 pull = center.subtract(e.position().add(0, 1, 0))
                                    .normalize().scale(0.85);
                            e.setDeltaMovement(pull.x, Math.max(0.25, pull.y), pull.z);
                            e.hurtMarked = true;
                            if (e.distanceToSqr(center) < 9) {
                                AbilityUtil.hurt(player, e, 4f * scale);
                                Fx.burst(level, ParticleTypes.PORTAL,
                                        e.position().add(0, 1, 0), Fx.n(18, tier), 0.4, 0.1);
                            }
                            Fx.thickLine(level, VOID_DUST, ParticleTypes.PORTAL,
                                    e.position().add(0, 1, 0), center);
                        }
                    });
                    // Implosion finish.
                    Fx.schedule(level, 52, () -> {
                        Fx.flash(level, center, 0xC77DFF, tier);
                        Fx.expandingRing(level, ParticleTypes.PORTAL,
                                center.add(0, -0.6, 0), 3.4, 0.2, 7, 1);
                        Fx.burst(level, ParticleTypes.REVERSE_PORTAL, center,
                                Fx.n(70, tier), 0.8, 0.16);
                        Fx.shakeNearby(level, center, 14, 1.0f, 3f, 11);
                        Fx.soundAt(level, center, SoundEvents.ENDERMAN_TELEPORT, 1.1f, 0.6f);
                        for (LivingEntity e : AbilityUtil.nearby(player, center, 4)) {
                            AbilityUtil.hurt(player, e, 8f * scale);
                        }
                    });
                });
            }),
            // Slot 4 - mastery 85. ULT: charge-up (void gathers), then a
            // huge vortex opens and thick tendrils drag every enemy in.
            new Ability("Void Grasp", 40f, 85, "Drag nearby enemies toward you with void force.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Fx.charge(player, ParticleTypes.PORTAL, VOID_DUST,
                        8, 3.6 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 1.0f, 0.5f);
                Fx.schedule(level, 8, () -> {
                    if (!player.isAlive()) return;
                    Vec3 center = player.position().add(0, 1.2, 0);
                    double radius = 11 * Fx.sizeMul(tier) * (mastery >= 100 ? 1.3 : 1.0);
                    Fx.flash(level, center, 0x9B5DE5, tier);
                    for (LivingEntity e : AbilityUtil.nearby(player, player.position(), radius)) {
                        Vec3 pull = player.position().subtract(e.position()).normalize().scale(1.6);
                        e.setDeltaMovement(pull.x, 0.65, pull.z);
                        e.hurtMarked = true;
                        AbilityUtil.hurt(player, e, 8f * scale);
                        Fx.burst(level, ParticleTypes.PORTAL,
                                e.position().add(0, 1, 0), Fx.n(35, tier), 0.45, 0.1);
                        Fx.burst(level, VOID_DUST_BIG,
                                e.position().add(0, 1, 0), Fx.n(12, tier), 0.4, 0.07);
                        // Thick tendrils, redrawn as they get dragged in.
                        Fx.thickLine(level, VOID_DUST, ParticleTypes.PORTAL,
                                e.position().add(0, 1, 0), center);
                        for (int delay : new int[]{3, 6, 10}) {
                            Fx.schedule(level, delay, () -> {
                                if (e.isAlive()) Fx.thickLine(level,
                                        delay == 6 ? ParticleTypes.PORTAL : VOID_DUST,
                                        VOID_DUST_BIG,
                                        e.position().add(0, 1, 0),
                                        player.position().add(0, 1.2, 0));
                            });
                        }
                    }
                    // Giant gathering vortex around the player.
                    Fx.expandingRing(level, VOID_DUST,
                            player.position().add(0, 0.4, 0),
                            radius * 0.45, 0.5, 10, 1);
                    Fx.expandingRing(level, ParticleTypes.PORTAL,
                            player.position().add(0, 1.4, 0),
                            radius * 0.35, 0.4, 9, 1);
                    Fx.vortex(level, ParticleTypes.PORTAL, VOID_DUST,
                            player.position(), 1.7 * Fx.sizeMul(tier), 3.6, 4, 16);
                    Fx.burst(level, ParticleTypes.REVERSE_PORTAL, center,
                            Fx.n(60, tier), 0.8, 0.14);
                    Fx.afterglow(level, ParticleTypes.PORTAL,
                            player.position(), 3.5, 60, Fx.n(5, tier));
                    Fx.shakeNearby(level, player.position(), 13, 1.0f, 4f, 12);
                    AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_FLAP, 1.2f, 0.7f);
                    Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                            SoundEvents.EVOKER_CAST_SPELL, 0.9f, 0.6f));
                    Fx.schedule(level, 9, () -> AbilityUtil.sound(player,
                            SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.7f));
                });
            }),
            // ---- Branch B (Shadow Assassin): M35 / M60 / M85 ult ----
            new Ability("Umbral Shuriken", 28f, 35, "Throw three spinning shadow blades.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.6f);
                for (int i = 0; i < 3; i++) {
                    Fx.projectile(player, ParticleTypes.PORTAL, VOID_DUST, 1.6, 26, 5,
                            (pos, hit) -> {
                                if (hit instanceof LivingEntity target && target != player) {
                                    AbilityUtil.hurt(player, target, 7f * scale);
                                }
                                if (player.level() instanceof ServerLevel level) {
                                    Fx.burst(level, ParticleTypes.PORTAL, pos, Fx.n(24, tier), 0.4, 0.08);
                                }
                            });
                }
            }),
            new Ability("Death Mark", 40f, 60, "Teleport behind your target and strike from shadow.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                LivingEntity target = AbilityUtil.targetEntity(player, 24);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_TELEPORT, 1.0f, 0.8f);
                Fx.burst(level, ParticleTypes.PORTAL, player.position().add(0, 1, 0), Fx.n(50, tier), 0.6, 0.1);
                if (target != null) {
                    Vec3 behind = target.position().subtract(target.getLookAngle().scale(1.6));
                    player.teleportTo(behind.x, target.getY(), behind.z);
                    AbilityUtil.hurt(player, target, 14f * scale);
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
                } else {
                    Vec3 dest = player.position().add(player.getLookAngle().scale(8));
                    player.teleportTo(dest.x, player.getY(), dest.z);
                }
                Fx.burst(level, ParticleTypes.PORTAL, player.position().add(0, 1, 0), Fx.n(50, tier), 0.6, 0.1);
                Fx.flash(level, player.position().add(0, 1, 0), 0x9B5DE5, tier);
            }),
            new Ability("Void Execution", 55f, 85, "ULT: open the abyss - everything nearby is shredded by void.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                Fx.charge(player, ParticleTypes.PORTAL, VOID_DUST, 8, 3.6 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 1.0f, 0.5f);
                Vec3 center = player.position();
                Fx.schedule(level, 8, () -> {
                    Fx.vortex(level, ParticleTypes.PORTAL, VOID_DUST, center, 5.5, 5.0, 4, 36);
                    Fx.expandingRing(level, VOID_DUST, center.add(0, 0.4, 0), 0.5, 9.0, 10, 1);
                    Fx.shake(player, 1.4f, 6f, 12);
                    AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_GROWL, 0.8f, 0.6f);
                    for (LivingEntity e : AbilityUtil.nearby(player, center, 9)) {
                        AbilityUtil.hurt(player, e, 17f * scale);
                        e.addEffect(new MobEffectInstance(MobEffects.WITHER, 120, 1));
                        Vec3 pull = center.subtract(e.position()).normalize().scale(0.7);
                        e.setDeltaMovement(e.getDeltaMovement().add(pull.x, 0.3, pull.z));
                        e.hurtMarked = true;
                    }
                });
            })
        );
    }
}
