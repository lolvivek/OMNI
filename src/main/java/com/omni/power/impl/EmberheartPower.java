package com.omni.power.impl;

import com.omni.power.Ability;
import com.omni.power.Branch;
import com.omni.power.CastType;
import com.omni.power.AbilityUtil;
import com.omni.power.Fx;
import com.omni.power.Power;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Fire power. Use this file as the template for your own custom powers. */
public class EmberheartPower implements Power {
    @Override public String id() { return "emberheart"; }
    @Override public String displayName() { return "Emberheart"; }
    @Override public String description() { return "A living flame beats in your chest."; }
    @Override public int color() { return 0xFF6A00; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.SMALL_FLAME;
    }
    @Override public String passiveName() { return "Ember Blood"; }
    @Override public String passiveDescription() {
        return "Permanent fire resistance. Lava is a bath now.";
    }
    @Override public String capstoneTitle() { return "Phoenix Sovereign"; }
    @Override public String branchAName() { return "Phoenix Path"; }
    @Override public String branchBName() { return "Dragon Path"; }
    @Override public String branchADescription() { return "Wings, magma and rebirth in flame."; }
    @Override public String branchBDescription() { return "Dragon breath, cyclone and a solar flare."; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - mastery 0. Travelling fireball: layered flame core,
            // orange dust spiral winding around it, smoke trail, big
            // impact flash + rings + lingering embers. Damage lands on
            // visual impact. Everything scales with visual tier.
            new Ability("Flame Bolt", 15f, 0, "Hurl a bolt of fire that ignites your target.", CastType.RAISE, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                AbilityUtil.sound(player, SoundEvents.BLAZE_SHOOT, 1.0f, 1.0f);
                AbilityUtil.sound(player, SoundEvents.FIRECHARGE_USE, 0.8f, 1.4f);
                // Muzzle flash at the hand/eyes.
                Fx.flash(level, player.getEyePosition().add(player.getLookAngle().scale(0.6)),
                        0xFF6A00, tier);
                Fx.burst(level, ParticleTypes.FLAME, player.getEyePosition(),
                        Fx.n(16, tier), 0.25, 0.05);
                Fx.projectile(player, ParticleTypes.FLAME, ParticleTypes.LARGE_SMOKE,
                        Fx.dust(0xFF8C1A, 1.6f), 2.0, 26, Fx.n(14, tier), (pos, hit) -> {
                    Fx.flash(level, pos, 0xFF6A00, tier);
                    Fx.burst(level, ParticleTypes.FLAME, pos, Fx.n(60, tier), 0.7, 0.14);
                    Fx.burst(level, ParticleTypes.LAVA, pos, Fx.n(22, tier), 0.5, 0.09);
                    Fx.burst(level, ParticleTypes.LARGE_SMOKE, pos, Fx.n(24, tier), 0.55, 0.05);
                    Fx.burst(level, Fx.dust(0xFFB347, 2.0f), pos, Fx.n(20, tier), 0.6, 0.08);
                    double r = 3.0 * Fx.sizeMul(tier);
                    Fx.expandingRing(level, ParticleTypes.FLAME,
                            pos.add(0, -0.3, 0), 0.4, r, 7, 1);
                    Fx.expandingRing(level, Fx.dust(0xFF6A00, 1.8f),
                            pos.add(0, 0.2, 0), 0.3, r * 0.8, 6, 1);
                    Fx.afterglow(level, ParticleTypes.SMALL_FLAME,
                            pos.add(0, -0.4, 0), 1.6, 50, Fx.n(3, tier));
                    Fx.soundAt(level, pos, SoundEvents.FIRECHARGE_USE, 1.0f, 0.8f);
                    Fx.soundAt(level, pos, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.6f);
                    if (hit instanceof LivingEntity target) {
                        AbilityUtil.hurt(player, target, 7f * scale);
                        target.setSecondsOnFire(4);
                    }
                });
            }),
            // Slot 1 - mastery 15. Dash with afterimage silhouettes and a
            // thick ember trail, FOV kick so it feels fast.
            new Ability("Ember Dash", 20f, 15, "Dash forward in a burst of embers.", CastType.RAISE, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Vec3 from = player.position().add(0, 1, 0);
                Fx.flash(level, from, 0xFF6A00, tier);
                Fx.burst(level, ParticleTypes.FLAME, from, Fx.n(50, tier), 0.55, 0.1);
                Fx.burst(level, ParticleTypes.LAVA, from, Fx.n(16, tier), 0.5, 0.07);
                Fx.expandingRing(level, ParticleTypes.SMALL_FLAME,
                        player.position().add(0, 0.2, 0), 0.3, 1.8, 5, 1);
                player.setDeltaMovement(look.x * 1.7, Math.max(0.38, look.y * 1.25), look.z * 1.7);
                player.hurtMarked = true; // force velocity sync to client
                Fx.shake(player, 0.25f, 7f, 10); // speed FOV kick
                // Afterimage silhouettes + dense trail behind the dash.
                Fx.afterimage(player, Fx.dust(0xFF6A00, 1.7f), 14);
                Fx.aura(player, ParticleTypes.FLAME, 16, 1, Fx.n(10, tier));
                Fx.aura(player, ParticleTypes.LARGE_SMOKE, 16, 2, Fx.n(5, tier));
                Fx.aura(player, Fx.dust(0xFFB347, 1.4f), 16, 1, Fx.n(4, tier));
                Fx.schedule(level, 14, () -> {
                    if (!player.isAlive()) return;
                    Vec3 end = player.position();
                    Fx.flash(level, end.add(0, 1, 0), 0xFF6A00, tier);
                    Fx.burst(level, ParticleTypes.FLAME, end.add(0, 1, 0),
                            Fx.n(40, tier), 0.6, 0.09);
                    Fx.expandingRing(level, ParticleTypes.SMALL_FLAME,
                            end.add(0, 0.2, 0), 0.3, 2.0, 5, 1);
                    Fx.afterglow(level, ParticleTypes.SMALL_FLAME,
                            end, 1.2, 40, Fx.n(2, tier));
                });
                AbilityUtil.sound(player, SoundEvents.FIRECHARGE_USE, 1.0f, 1.3f);
                AbilityUtil.sound(player, SoundEvents.BLAZE_SHOOT, 0.7f, 1.5f);
            }),
            // Slot 2 - mastery 35. Phoenix launch: fiery wings burst
            // out, you rocket up/forward and glide down on embers.
            new Ability("Phoenix Wings", 28f, 35, "Launch into the sky on wings of fire and glide down.", CastType.CHARGE, Branch.A, false, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 look = player.getLookAngle();
                Vec3 center = player.position().add(0, 1.2, 0);
                Fx.flash(level, center, 0xFF6A00, tier);
                // Wing shapes: lines sweeping out and back on both sides.
                Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
                for (int wing = -1; wing <= 1; wing += 2) {
                    for (int feather = 0; feather < 4; feather++) {
                        Vec3 tip = center.add(side.scale(wing * (2.6 - feather * 0.35)))
                                .add(look.scale(-0.6 - feather * 0.45))
                                .add(0, 0.9 - feather * 0.4, 0);
                        Fx.line(level, ParticleTypes.FLAME, center, tip, 0.28);
                        Fx.line(level, Fx.dust(0xFFB347, 1.8f), center, tip, 0.45);
                    }
                }
                Fx.burst(level, ParticleTypes.FLAME, center, Fx.n(70, tier), 0.7, 0.14);
                Fx.burst(level, ParticleTypes.LAVA, center, Fx.n(24, tier), 0.6, 0.1);
                Fx.expandingRing(level, ParticleTypes.SMALL_FLAME,
                        player.position().add(0, 0.2, 0), 0.4, 2.6, 6, 1);
                player.setDeltaMovement(look.x * 1.1, 1.35, look.z * 1.1);
                player.hurtMarked = true;
                player.addEffect(new MobEffectInstance(
                        MobEffects.SLOW_FALLING, 130, 0, false, false));
                Fx.shake(player, 0.3f, 8f, 12);
                Fx.afterimage(player, Fx.dust(0xFF6A00, 1.7f), 22);
                Fx.aura(player, ParticleTypes.FLAME, 110, 2, Fx.n(6, tier));
                Fx.aura(player, ParticleTypes.SMALL_FLAME, 110, 3, Fx.n(4, tier));
                AbilityUtil.sound(player, SoundEvents.BLAZE_SHOOT, 1.1f, 0.8f);
                Fx.schedule(level, 6, () -> AbilityUtil.sound(player,
                        SoundEvents.FIRECHARGE_USE, 0.9f, 1.2f));
            }),
            // Slot 3 - mastery 60. Magma pillars erupt around the
            // target point, burning and launching enemies.
            new Ability("Magma Eruption", 40f, 60, "Lava pillars erupt from the ground around your target.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Vec3 center = AbilityUtil.targetBlock(player, 28).getCenter();
                Fx.charge(player, ParticleTypes.FLAME, Fx.dust(0xFF6A00, 1.8f),
                        7, 3.0 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.BLAZE_AMBIENT, 1.0f, 0.7f);
                Fx.schedule(level, 7, () -> {
                    if (!player.isAlive()) return;
                    int pillars = 6 + tier / 2;
                    for (int i = 0; i < pillars; i++) {
                        double a = Math.random() * Math.PI * 2;
                        double r = Math.sqrt(Math.random()) * 5.5 * Fx.sizeMul(tier);
                        Vec3 at = center.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                        Fx.schedule(level, i * 3, () -> {
                            Fx.flash(level, at.add(0, 0.6, 0), 0xFF6A00, tier);
                            Fx.repeat(level, 1, 12, step ->
                                    Fx.burst(level, step % 2 == 0
                                                    ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                                            at.add(0, 0.4 + step * 0.42, 0),
                                            Fx.n(16, tier), 0.42, 0.1));
                            Fx.burst(level, ParticleTypes.LARGE_SMOKE,
                                    at.add(0, 2.2, 0), Fx.n(18, tier), 0.6, 0.06);
                            Fx.expandingRing(level, ParticleTypes.FLAME,
                                    at.add(0, 0.25, 0), 0.3, 1.9, 5, 1);
                            Fx.lingerRing(level, ParticleTypes.SMALL_FLAME,
                                    at.add(0, 0.15, 0), 1.5, 55);
                            Fx.soundAt(level, at, SoundEvents.FIRECHARGE_USE, 0.9f, 0.7f);
                            for (LivingEntity e : AbilityUtil.nearby(player, at, 1.9)) {
                                AbilityUtil.hurt(player, e, 9f * scale);
                                e.setSecondsOnFire(5);
                                e.setDeltaMovement(e.getDeltaMovement().x, 0.85,
                                        e.getDeltaMovement().z);
                                e.hurtMarked = true;
                            }
                        });
                    }
                    Fx.afterglow(level, ParticleTypes.LAVA, center, 5.5, 70, Fx.n(5, tier));
                    Fx.shakeNearby(level, center, 15, 1.1f, 3f, 12);
                    AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.3f);
                });
            }),
            // Slot 4 - mastery 85. ULT: 0.4s charge-up (flames sucked
            // inward, rising sound), then a huge nova: flash, triple
            // rings, fire vortex, smoke column, scorched ground ring,
            // embers raining for seconds, screen shake.
            new Ability("Inferno Nova", 45f, 85, "Explode in flames, burning everything around you.", CastType.CHARGE, Branch.A, (player, scale, mastery) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(mastery);
                Fx.charge(player, ParticleTypes.FLAME, Fx.dust(0xFF6A00, 1.8f),
                        8, 3.2 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.BLAZE_AMBIENT, 1.0f, 0.6f);
                Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                        SoundEvents.BLAZE_AMBIENT, 1.0f, 1.1f));
                Fx.schedule(level, 8, () -> {
                    if (!player.isAlive()) return;
                    Vec3 center = player.position();
                    double radius = 6.5 * Fx.sizeMul(tier) * (mastery >= 100 ? 1.3 : 1.0);
                    for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                        AbilityUtil.hurt(player, e, 12f * scale);
                        e.setSecondsOnFire(6);
                        Vec3 push = e.position().subtract(center).normalize().scale(1.5);
                        e.setDeltaMovement(push.x, 0.75, push.z);
                        e.hurtMarked = true;
                    }
                    Fx.flash(level, center.add(0, 1.2, 0), 0xFF6A00, tier);
                    Fx.burst(level, ParticleTypes.EXPLOSION, center.add(0, 1, 0),
                            Fx.n(6, tier), 1.4, 0.0);
                    Fx.burst(level, ParticleTypes.FLAME, center.add(0, 1, 0),
                            Fx.n(130, tier), 2.0, 0.18);
                    Fx.burst(level, ParticleTypes.LAVA, center.add(0, 0.5, 0),
                            Fx.n(45, tier), 1.8, 0.13);
                    Fx.burst(level, Fx.dust(0xFFB347, 2.2f), center.add(0, 1, 0),
                            Fx.n(40, tier), 1.8, 0.12);
                    // Triple fire rings racing outward at different heights.
                    Fx.expandingRing(level, ParticleTypes.FLAME,
                            center.add(0, 0.3, 0), 0.8, radius, 11, 1);
                    Fx.schedule(level, 3, () -> Fx.expandingRing(level,
                            ParticleTypes.SMALL_FLAME, center.add(0, 0.9, 0),
                            0.8, radius * 0.85, 10, 1));
                    Fx.schedule(level, 6, () -> Fx.expandingRing(level,
                            Fx.dust(0xFF6A00, 2.0f), center.add(0, 1.6, 0),
                            0.8, radius * 0.7, 9, 1));
                    // Fire vortex + smoke column.
                    Fx.vortex(level, ParticleTypes.FLAME, Fx.dust(0xFF8C1A, 1.9f),
                            center, 1.9 * Fx.sizeMul(tier), 5.5, 3, 18);
                    Fx.repeat(level, 2, 12, step -> Fx.burst(level,
                            ParticleTypes.LARGE_SMOKE,
                            center.add(0, 1.5 + step * 0.45, 0),
                            Fx.n(12, tier), 0.9, 0.04));
                    // Scorched ground ring + ember afterglow.
                    Fx.lingerRing(level, ParticleTypes.LARGE_SMOKE,
                            center.add(0, 0.15, 0), radius * 0.9, 70);
                    Fx.afterglow(level, ParticleTypes.SMALL_FLAME,
                            center, radius * 0.85, 80, Fx.n(5, tier));
                    Fx.afterglow(level, ParticleTypes.LAVA,
                            center, radius * 0.6, 50, Fx.n(2, tier));
                    Fx.shakeNearby(level, center, 14, 1.5f, 5f, 14);
                    AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 1.2f, 1.1f);
                    Fx.schedule(level, 3, () -> AbilityUtil.sound(player,
                            SoundEvents.BLAZE_AMBIENT, 1.2f, 0.7f));
                    Fx.schedule(level, 8, () -> AbilityUtil.sound(player,
                            SoundEvents.FIRE_AMBIENT, 1.0f, 0.9f));
                });
            }),
            // ---- Branch B (Dragon Path): M35 / M60 / M85 ult ----
            new Ability("Dragon Breath", 32f, 35, "Breathe a cone of dragon fire that ignites everything ahead.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                AbilityUtil.sound(player, SoundEvents.ENDER_DRAGON_GROWL, 0.9f, 0.7f);
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle().normalize();
                Fx.repeat(level, 1, 12, step -> {
                    Vec3 tip = eye.add(look.scale(2 + step * 0.7));
                    Fx.burst(level, ParticleTypes.FLAME, tip, Fx.n(16, tier), 0.5 + step * 0.08, 0.05);
                    Fx.burst(level, Fx.dust(0xFF6A00, 1.6f), tip, Fx.n(8, tier), 0.4, 0.03);
                });
                for (LivingEntity e : AbilityUtil.nearby(player, eye.add(look.scale(5)), 5.5)) {
                    Vec3 to = e.position().subtract(player.position()).normalize();
                    if (to.dot(look) > 0.55) {
                        AbilityUtil.hurt(player, e, 10f * scale);
                        e.setSecondsOnFire(5);
                    }
                }
            }),
            new Ability("Flame Cyclone", 42f, 60, "A spinning firestorm around you burns and pushes enemies.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                AbilityUtil.sound(player, SoundEvents.BLAZE_SHOOT, 1.0f, 0.6f);
                Fx.vortex(level, ParticleTypes.FLAME, Fx.dust(0xFF6A00, 1.7f),
                        player.position(), 3.2, 3.4, 3, 40);
                Fx.repeat(level, 10, 6, step -> {
                    for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 4.2)) {
                        AbilityUtil.hurt(player, e, 4f * scale);
                        e.setSecondsOnFire(3);
                        Vec3 push = e.position().subtract(player.position()).normalize().scale(0.55);
                        e.setDeltaMovement(e.getDeltaMovement().add(push.x, 0.25, push.z));
                        e.hurtMarked = true;
                    }
                });
            }),
            new Ability("Solar Flare", 55f, 85, "ULT: gather a miniature sun, then detonate it.", CastType.CHARGE, Branch.B, (player, scale, mastery) -> {
                int tier = Fx.tier(mastery);
                if (!(player.level() instanceof ServerLevel level)) return;
                Fx.charge(player, ParticleTypes.FLAME, Fx.dust(0xFF6A00, 1.9f), 8, 3.4 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.BLAZE_AMBIENT, 1.0f, 0.5f);
                Vec3 center = player.position().add(0, 1.2, 0);
                Fx.schedule(level, 8, () -> {
                    Fx.flash(level, center, 0xFF6A00, tier);
                    Fx.expandingRing(level, Fx.dust(0xFFB347, 2.0f), player.position().add(0, 0.4, 0), 0.5, 9.0, 10, 1);
                    Fx.burst(level, ParticleTypes.FLAME, center, Fx.n(160, tier), 2.2, 0.25);
                    Fx.shake(player, 1.4f, 6f, 12);
                    AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 1.0f, 0.8f);
                    for (LivingEntity e : AbilityUtil.nearby(player, player.position(), 9)) {
                        AbilityUtil.hurt(player, e, 18f * scale);
                        e.setSecondsOnFire(8);
                    }
                });
            })
        );
    }
}
