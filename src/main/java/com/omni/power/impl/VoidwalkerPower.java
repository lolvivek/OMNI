package com.omni.power.impl;

import com.omni.power.Ability;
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
    @Override public String displayName() { return "UMBRA"; }
    @Override public String description() { return "You step between shadows."; }
    @Override public int color() { return 0x9B5DE5; }
    @Override public net.minecraft.core.particles.ParticleOptions auraParticle() {
        return ParticleTypes.PORTAL;
    }
    @Override public String originStory() { return "The fall / the void / an Enderman nearly erased you; you stepped sideways instead. Passive Void Sight: night vision, unseen in darkness, softer falls, Enderman eyes never provoke you."; }
    @Override public String passiveName() { return "Void Sight"; }
    @Override public String passiveDescription() {
        return "Night vision. UNSEEN: sneak in darkness, mobs lose you. Fall damage halved. Look Endermen in the eyes safely.";
    }
    @Override public String capstoneTitle() { return "Void Emperor"; }

    /** Purple void dust (shared with Blink Mark via VoidwalkerFx). */
    private static final DustParticleOptions VOID_DUST = com.omni.power.VoidwalkerFx.VOID_DUST;
    private static final DustParticleOptions VOID_DUST_BIG = com.omni.power.VoidwalkerFx.VOID_DUST_BIG;
    private static final DustParticleOptions VOID_DARK = com.omni.power.VoidwalkerFx.VOID_DARK;

    private static void implode(ServerLevel level, Vec3 center, int tier) {
        com.omni.power.VoidwalkerFx.implode(level, center, tier);
    }

    private static void explodeOut(ServerLevel level, Vec3 center, int tier) {
        com.omni.power.VoidwalkerFx.explodeOut(level, center, tier);
    }

    @Override
    public List<Ability> abilities() {
        return List.of(
            // Slot 0 - tier 0. Long blink (18->32 blocks by tier),
            // sneak+aim marks a target to drag along (BlinkMark).
            new Ability("Blink", 12f, 0,
                    "Teleport 18-32 blocks where you look. Sneak+aim+R marks a target - next Blink pulls them with you!",
                    CastType.POINT, false,
                    (player, scale, powerTier) ->
                            com.omni.power.BlinkMark.cast(player, scale, powerTier)),
            // Slot 1 - tier 15. Dark shroud explosion + vortex, then
            // wisps and afterimages while invisible.
            new Ability("Shadow Veil", 15f, 15, "Vanish 12s: mobs cannot target you (detection radius 2 blocks), existing targets lose you. Attacking or close contact breaks it. Boss/Warden still sense movement vibration. Move swiftly.", CastType.BUFF, false, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 240, 0, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 240, 0));
                // Real stealth state: mob AI checks veilEndTick
                // (invisibility alone does NOT stop targeting).
                com.omni.capability.OmniCapability.get(player)
                        .ifPresent(d -> d.veilEndTick =
                                level.getGameTime() + 240);
                for (var mob : level.getEntitiesOfClass(
                        net.minecraft.world.entity.Mob.class,
                        player.getBoundingBox().inflate(32),
                        m -> m.getTarget() == player && m.isAlive()
                                && !com.omni.power.ConnectionPassives
                                        .vibrationSenses(m, player))) {
                    mob.setTarget(null);
                    mob.setLastHurtByMob(null);
                }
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
                // Minimal shadow trail (footsteps only).
                Fx.aura(player, ParticleTypes.SMOKE, 240, 10, 1);
                Fx.afterimage(player, VOID_DARK, 40);
                AbilityUtil.sound(player, SoundEvents.ENDERMAN_AMBIENT, 0.8f, 0.6f);
                Fx.schedule(level, 5, () -> AbilityUtil.sound(player,
                        SoundEvents.ILLUSIONER_CAST_SPELL, 0.7f, 0.8f));
            }),
            // Slot 2 - tier 35. Phase through enemies, cutting them
            // with void energy as you pass.
            new Ability("Phase Strike", 20f, 35, "Dash through enemies, slashing with void energy.", CastType.SPIN, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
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
                        AbilityUtil.hurt(player, e, 7f * scale);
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
            // Slot 3 - tier 60. Tear open a rift that drags enemies
            // in and shreds them, then implodes.
            new Ability("Void Rift", 30f, 60, "Open a rift that drags enemies in and shreds them.", CastType.PULL, (player, scale, powerTier) -> {
                if (!(player.level() instanceof ServerLevel level)) return;
                int tier = Fx.tier(powerTier);
                Vec3 center = AbilityUtil.groundSnap(player, AbilityUtil.targetBlock(player, 26), 22).getCenter().add(0, 1.2, 0);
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
                                AbilityUtil.hurt(player, e, 1.2f * scale);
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
                            AbilityUtil.hurt(player, e, 5f * scale);
                            // Void withers what it shreds.
                            e.addEffect(new MobEffectInstance(
                                    MobEffects.WITHER, 60, 0));
                        }
                        // Implosion withers fragile surface
                        // matter in a cracked disc (dev12):
                        // plants/dirt/sand decay, stone and
                        // crafted blocks survive. Gated +
                        // repair-tracked.
                        com.omni.power.UltDestruction.crackSurface(
                                level, center.add(0, -1.2, 0),
                                4.0, 36, 0.65f, 0, 0x9B5DE5);
                    });
                });
            }),
            // Slot 4 - tier 85. ULT: charge-up (void gathers), then a
            // huge vortex opens and thick tendrils drag every enemy in.
            new Ability("Void Grasp", 40f, 85, "Grab targets in void tendrils, {cast} again to throw - impact destroys blocks! Sneak+{cast} = mass grab!", CastType.PULL,
                    (player, scale, powerTier) -> com.omni.power.VoidGrab.cast(
                            player, scale, powerTier,
                            com.omni.event.OmniLogic.lastPaidCost))
        );
    }
}
