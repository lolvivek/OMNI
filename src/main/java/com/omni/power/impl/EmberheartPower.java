package com.omni.power.impl;

import com.omni.power.Ability;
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
    @Override public String displayName() { return "PYREHEART"; }
    @Override public String description() { return "A living flame beats in your chest."; }
    @Override public int color() { return 0xFF6A00; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.SMALL_FLAME;
    }
    @Override public String originStory() { return "Fire nearly took you; your heart refused to go out. Passive Ember Blood: fire cannot hurt you, aimed fire burns, hold raw food to cook it in hand."; }
    @Override public String passiveName() { return "Ember Blood"; }
    @Override public String passiveDescription() {
        return "Permanent fire resistance. Hold raw food + hold right-click: cooks one in hand. Hold stick: makes a torch. Fire attacks ignite the aimed target/block. Sneak+right-click furnace/campfire/candle: light it. Aim at fire (block or burning entity) + sneak: extinguish it. Double-sneak stops furnace connection.";
    }
    @Override public String capstoneTitle() { return "Phoenix Sovereign"; }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - tier 0. FIREBALL (v3.5.0, replaces
            // Flame Bolt): one BIG fireball thrown overhand,
            // fat flame trail, small explosion + ignite on hit.
            new Ability("Fireball", 12f, 0, "Hurl a big fireball: explodes and ignites flammable blocks.", CastType.PUSH, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                AbilityUtil.sound(player, SoundEvents.BLAZE_SHOOT, 1.0f, 0.75f);
                AbilityUtil.sound(player, SoundEvents.FIRECHARGE_USE, 0.9f, 0.9f);
                Vec3 hand = player.getEyePosition()
                        .add(player.getLookAngle().scale(0.7)).add(0, -0.15, 0);
                Fx.burst(level, ParticleTypes.FLAME, hand,
                        Fx.n(18, tier), 0.35, 0.05);
                Fx.burst(level, Fx.dust(0xFFB347, 2.2f), hand,
                        Fx.n(8, tier), 0.3, 0.04);
                Fx.projectile(player, ParticleTypes.FLAME, ParticleTypes.LARGE_SMOKE,
                        Fx.dust(0xFF8C1A, 2.4f), 2.3 * AbilityUtil.speedProjectileMul(player), 64, Fx.n(22, tier), (pos, hit) -> {
                    // Small explosion: particle spread, NO flash.
                    Fx.burst(level, ParticleTypes.FLAME, pos, Fx.n(55, tier), 0.9, 0.16);
                    Fx.burst(level, ParticleTypes.LAVA, pos, Fx.n(18, tier), 0.7, 0.10);
                    Fx.burst(level, ParticleTypes.LARGE_SMOKE, pos, Fx.n(20, tier), 0.8, 0.06);
                    Fx.burst(level, Fx.dust(0xFF6A00, 2.4f), pos, Fx.n(16, tier), 0.9, 0.10);
                    double r = 3.4 * Fx.sizeMul(tier);
                    Fx.expandingRing(level, ParticleTypes.FLAME,
                            pos.add(0, -0.3, 0), 0.5, r, 8, 1);
                    Fx.afterglow(level, ParticleTypes.SMALL_FLAME,
                            pos.add(0, -0.4, 0), 1.9, 50, Fx.n(3, tier));
                    Fx.soundAt(level, pos, SoundEvents.GENERIC_EXPLODE, 0.85f, 1.25f);
                    Fx.shakeNearby(level, pos, 12, 0.7f, 3f, 9);
                    for (LivingEntity e : AbilityUtil.nearby(player, pos, 3.2)) {
                        double d = e.distanceToSqr(pos);
                        float fall = (float) Math.max(0.35, 1.0 - Math.sqrt(d) / 4.5);
                        AbilityUtil.hurt(player, e, 7.5f * scale * fall);
                        e.setSecondsOnFire(5);
                        Vec3 push = e.position().subtract(pos);
                        if (push.lengthSqr() > 0.01) {
                            push = push.normalize().scale(0.55 * fall);
                            e.push(push.x, 0.32 * fall, push.z);
                            e.hurtMarked = true;
                        }
                    }
                    // dev44: the aimed target/block MUST
                    // burn, then the splash ignites around.
                    com.omni.power.EmberFire.igniteAimed(
                            level, player, pos, hit);
                    com.omni.power.EmberFire.igniteAround(
                            level, player, pos, 3.4);
                });
            }),
            // Slot 1 - tier 15. Dash with afterimage silhouettes and a
            // thick ember trail, FOV kick so it feels fast.
            new Ability("Ember Dash", 15f, 15, "Dash forward in a burst of embers.", CastType.SPIN, false, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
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
            // Slot 2 - tier 35. Meteor Call (v2.7.0, replaced
            // Phoenix Wings): mark the ground, a meteor falls.
            // Sneak+{cast} = bigger meteor. 18s cooldown (26s sneak).
            new Ability("Meteor Call", 20f, 35, "Mark the ground - a meteor falls and explodes. Sneak+{cast}: bigger meteor.", CastType.SKY,
                    (player, scale, powerTier) -> com.omni.power.MeteorCall.cast(player, powerTier)),
            // Slot 3 - tier 60. Magma pillars erupt around the
            // target point, burning and launching enemies.
            new Ability("Magma Eruption", 30f, 60, "Lava pillars erupt from the ground around your target.", CastType.PUSH, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 center = AbilityUtil.groundSnap(player, AbilityUtil.targetBlock(player, 48), 40).getCenter();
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
                            // Pillar base ignites flammables
                            // where the lava actually erupts
                            // (dev12, gated in EmberFire).
                            com.omni.power.EmberFire.igniteAround(
                                    level, player, at, 1.9);
                            for (LivingEntity e : AbilityUtil.nearby(player, at, 1.9)) {
                                AbilityUtil.hurt(player, e, 10.5f * scale);
                                e.setSecondsOnFire(5);
                                e.setDeltaMovement(e.getDeltaMovement().x, 0.85,
                                        e.getDeltaMovement().z);
                                e.hurtMarked = true;
                            }
                        });
                    }
                    com.omni.power.EmberFire.igniteAimed(
                            level, player, center, null);
                    com.omni.power.EmberFire.igniteAround(
                            level, player, center, 4.2);
                    Fx.afterglow(level, ParticleTypes.LAVA, center, 5.5, 70, Fx.n(5, tier));
                    Fx.shakeNearby(level, center, 15, 1.1f, 3f, 12);
                    AbilityUtil.sound(player, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.3f);
                });
            }),
            // Slot 4 - tier 85. ULT: 0.4s charge-up (flames sucked
            // inward, rising sound), then a huge nova: flash, triple
            // rings, fire vortex, smoke column, scorched ground ring,
            // embers raining for seconds, screen shake.
            new Ability("Inferno Nova", 40f, 85, "Explode in flames, burning everything around you. Ult: destroys blocks.", CastType.SPREAD, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Fx.charge(player, ParticleTypes.FLAME, Fx.dust(0xFF6A00, 1.8f),
                        8, 3.2 * Fx.sizeMul(tier));
                AbilityUtil.sound(player, SoundEvents.BLAZE_AMBIENT, 1.0f, 0.6f);
                Fx.schedule(level, 4, () -> AbilityUtil.sound(player,
                        SoundEvents.BLAZE_AMBIENT, 1.0f, 1.1f));
                Fx.schedule(level, 8, () -> {
                    if (!player.isAlive()) return;
                    Vec3 center = player.position();
                    double radius = 6.5 * Fx.sizeMul(tier) * 1.3;
                    for (LivingEntity e : AbilityUtil.nearby(player, center, radius)) {
                        AbilityUtil.hurt(player, e, 13f * scale); // ult AoE budget
                        e.setSecondsOnFire(6);
                        Vec3 push = e.position().subtract(center).normalize().scale(1.5);
                        e.setDeltaMovement(push.x, 0.75, push.z);
                        e.hurtMarked = true;
                    }
                    // LOGICAL destruction: Inferno IS a radial
                    // explosion centred on you, so a blast crater
                    // here is correct - wider than deep (blast
                    // spreads out, not down a shaft).
                    // v3.2.1: wide shallow blast bowl + scorched rim.
                    com.omni.power.UltDestruction.blastBowl(level,
                            center.add(0, 0.5, 0));
                    com.omni.power.EmberFire.igniteAround(
                            level, player, center, radius);
                    Fx.flash(level, center.add(0, 1.2, 0), 0xFF6A00, tier);
                                        Fx.burst(level, ParticleTypes.FLAME, center.add(0, 1, 0),
                            Fx.n(80, tier), 2.0, 0.18);
                    Fx.burst(level, ParticleTypes.LAVA, center.add(0, 0.5, 0),
                            Fx.n(28, tier), 1.8, 0.13);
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
            })
        );
    }
}
